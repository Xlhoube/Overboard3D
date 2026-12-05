package com.overboard3d.updater

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

data class ReleaseInfo(
    val versionTag: String,
    val releaseNotes: String,
    val apkDownloadUrl: String
)

/**
 * Verifica no GitHub Releases por versões mais recentes do Overboard 3D
 * e descarrega/instala o APK actualizado directamente na aplicação com interface temática.
 */
object UpdateManager {
    private const val GITHUB_REPO = "Xlhoube/Overboard3D"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

    fun checkForUpdates(activity: Activity) {
        val currentVersion = getInstalledVersionName(activity)
        thread(name = "OverboardUpdateCheck", isDaemon = true) {
            try {
                val release = fetchLatestRelease() ?: return@thread
                if (isNewerVersion(currentVersion, release.versionTag)) {
                    Handler(Looper.getMainLooper()).post {
                        if (!activity.isFinishing && !activity.isDestroyed) {
                            showUpdateDialog(activity, currentVersion, release)
                        }
                    }
                }
            } catch (_: Throwable) {
                // Falha silenciosa offline para não interromper a experiência de jogo
            }
        }
    }

    private fun getInstalledVersionName(activity: Activity): String {
        return try {
            val pInfo = activity.packageManager.getPackageInfo(activity.packageName, 0)
            pInfo.versionName ?: "1.0.0"
        } catch (_: Throwable) {
            "1.0.0"
        }
    }

    private fun fetchLatestRelease(): ReleaseInfo? {
        val conn = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Overboard3D-Android")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tag = json.optString("tag_name", "").trim()
            val notes = json.optString("body", "").trim()
            val assets = json.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkUrl = asset.optString("browser_download_url", "")
                    break
                }
            }
            if (tag.isEmpty() || apkUrl.isNullOrEmpty()) return null
            return ReleaseInfo(tag, notes, apkUrl)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Compara versões semânticas como "1.0.0" vs "v1.1.0" ou "1.0.2".
     */
    fun isNewerVersion(current: String, latest: String): Boolean {
        val curParts = parseVersion(current)
        val latParts = parseVersion(latest)
        val maxLen = maxOf(curParts.size, latParts.size)
        for (i in 0 until maxLen) {
            val c = curParts.getOrElse(i) { 0 }
            val l = latParts.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    private fun parseVersion(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".").map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    /**
     * Transforma as notas automáticas do GitHub numa lista limpa de tópicos:
     * retira cabeçalhos, linhas de changelog, hiperligações e créditos desnecessários.
     */
    fun cleanReleaseNotes(raw: String, maxChars: Int = 400): String {
        val urlRegex = Regex("https?://\\S+")
        val creditRegex = Regex("\\s+by\\s+@[\\w-]+(\\s+in)?\\s*$")
        val bulletRegex = Regex("^[*\\-+]\\s+")
        val bullets = ArrayList<String>()
        for (line in raw.lines()) {
            var s = line.trim()
            if (s.isEmpty() || s.startsWith("#")) continue
            if (s.contains("Full Changelog", ignoreCase = true)) continue
            if (s.contains("New Contributors", ignoreCase = true)) continue
            s = urlRegex.replace(s, "").trim()
            s = s.replace("**", "").replace("`", "")
            s = bulletRegex.replace(s, "")
            s = creditRegex.replace(s, "").trim()
            if (s.isEmpty()) continue
            bullets.add("• $s")
        }
        val out = StringBuilder()
        for (b in bullets) {
            val extra = if (out.isEmpty()) b.length else b.length + 1
            if (out.length + extra > maxChars) break
            if (out.isNotEmpty()) out.append('\n')
            out.append(b)
        }
        return out.toString()
    }

    private fun showUpdateDialog(activity: Activity, currentVersion: String, release: ReleaseInfo) {
        val notes = cleanReleaseNotes(release.releaseNotes)
        val message = buildString {
            append("Versão instalada: v").append(currentVersion.removePrefix("v")).append('\n')
            append("Nova versão: ").append(release.versionTag)
            if (notes.isNotEmpty()) {
                append("\n\nNovidades:\n").append(notes)
            }
        }

        val dialog = GameDialog.build(
            activity,
            title = "⚓ NOVA VERSÃO DISPONÍVEL ⚓",
            content = GameDialog.messageView(activity, message),
            positive = GameDialog.Action("ACTUALIZAR") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !activity.packageManager.canRequestPackageInstalls()
                ) {
                    promptInstallPermission(activity)
                } else {
                    downloadAndInstall(activity, release)
                }
            },
            negative = GameDialog.Action("MAIS TARDE")
        )
        GameDialog.show(activity, dialog)
    }

    private fun promptInstallPermission(activity: Activity) {
        val msg = "Para actualizar directamente na app, activa a opção 'Permitir desta fonte' e regressa ao jogo."
        val dialog = GameDialog.build(
            activity,
            title = "PERMISSÃO NECESSÁRIA",
            content = GameDialog.messageView(activity, msg),
            positive = GameDialog.Action("DEFINIÇÕES") {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activity.packageName}")
                )
                activity.startActivity(intent)
            },
            negative = GameDialog.Action("CANCELAR")
        )
        GameDialog.show(activity, dialog)
    }

    private fun downloadAndInstall(activity: Activity, release: ReleaseInfo) {
        val mainHandler = Handler(Looper.getMainLooper())
        val dp12 = GameDialog.dp(activity, 12f)
        val dp16 = GameDialog.dp(activity, 16f)

        val statusText = TextView(activity).apply {
            text = "A descarregar ${release.versionTag}..."
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setPadding(0, 0, 0, dp12)
        }

        val progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp12, 0, dp16)
            addView(statusText)
            addView(progressBar)
        }

        val dialog = GameDialog.build(
            activity,
            title = "A ACTUALIZAR JOJO OVERBOARD",
            content = container,
            cancelable = false
        )
        GameDialog.show(activity, dialog)

        thread(name = "OverboardUpdateDownload", isDaemon = true) {
            try {
                val updatesDir = File(activity.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(updatesDir, "overboard3d-update.apk")

                val conn = (URL(release.apkDownloadUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 10000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "Overboard3D-Android")
                }

                try {
                    val totalBytes = conn.contentLengthLong
                    conn.inputStream.use { input ->
                        FileOutputStream(apkFile).use { output ->
                            val buf = ByteArray(8192)
                            var downloaded = 0L
                            var read: Int
                            while (input.read(buf).also { read = it } != -1) {
                                output.write(buf, 0, read)
                                downloaded += read
                                if (totalBytes > 0) {
                                    val pct = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                                    mainHandler.post {
                                        progressBar.progress = pct
                                        statusText.text = "A descarregar ${release.versionTag}... $pct%"
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                mainHandler.post {
                    dialog.dismiss()
                    launchInstaller(activity, apkFile)
                }
            } catch (e: Throwable) {
                mainHandler.post {
                    dialog.dismiss()
                    val errDialog = GameDialog.build(
                        activity,
                        title = "ERRO NA ACTUALIZAÇÃO",
                        content = GameDialog.messageView(activity, "Não foi possível descarregar a actualização: ${e.message ?: "falha de rede"}"),
                        positive = GameDialog.Action("ENTENDIDO")
                    )
                    GameDialog.show(activity, errDialog)
                }
            }
        }
    }

    private fun launchInstaller(activity: Activity, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            activity,
            "${activity.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        activity.startActivity(intent)
    }
}
