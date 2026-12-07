package com.overboard3d

import android.os.Bundle
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.overboard3d.engine.AmbientMusicEngine
import com.overboard3d.engine.AudioController
import com.overboard3d.engine.SoundEngine
import com.overboard3d.game.GameSettingsDialogs
import com.overboard3d.game.GameSurfaceView
import com.overboard3d.game.GameWorld
import com.overboard3d.game.HudOverlayView
import com.overboard3d.game.InputState
import com.overboard3d.game.PlayerShipClass
import com.overboard3d.updater.UpdateManager

class MainActivity : AppCompatActivity() {

    private lateinit var soundEngine: SoundEngine
    private lateinit var ambientMusic: AmbientMusicEngine
    private lateinit var audioController: AudioController
    private lateinit var gameWorld: GameWorld
    private lateinit var inputState: InputState
    private lateinit var glView: GameSurfaceView
    private lateinit var hudView: HudOverlayView
    private var lastUpdateCheckMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        soundEngine = SoundEngine()
        ambientMusic = AmbientMusicEngine()
        audioController = AudioController(this, soundEngine, ambientMusic)
        gameWorld = GameWorld(soundEngine)
        inputState = InputState()

        val versionTag = try {
            val vName = packageManager.getPackageInfo(packageName, 0).versionName ?: "2.0.0"
            "v$vName"
        } catch (_: Throwable) {
            "v2.0.0"
        }

        val progressPrefs = getSharedPreferences("jojo_overboard_progress", MODE_PRIVATE)
        var highestUnlockedLevel = progressPrefs.getInt("highest_unlocked_level", 1).coerceIn(1, 4)
        val savedShipOrd = progressPrefs.getInt("selected_ship_class", 0)
            .coerceIn(0, PlayerShipClass.entries.lastIndex)
        val initialShipClass = PlayerShipClass.entries[savedShipOrd]
        gameWorld.selectShipClass(initialShipClass)

        hudView = HudOverlayView(
            context = this,
            input = inputState,
            versionLabel = versionTag,
            onStartLevel = { levelIndex ->
                synchronized(gameWorld) {
                    gameWorld.startAtLevel(levelIndex.coerceAtMost(highestUnlockedLevel))
                }
            },
            onPreviewLevel = { levelIndex ->
                synchronized(gameWorld) {
                    gameWorld.previewLevel(levelIndex.coerceAtMost(highestUnlockedLevel))
                }
            },
            onSelectShip = { shipClass ->
                progressPrefs.edit().putInt("selected_ship_class", shipClass.ordinal).apply()
                synchronized(gameWorld) {
                    gameWorld.selectShipClass(shipClass)
                }
            },
            onReturnToTitle = {
                synchronized(gameWorld) {
                    gameWorld.previewLevel(gameWorld.levelIndex.coerceAtMost(highestUnlockedLevel))
                }
            },
            onChooseSkill = { index ->
                synchronized(gameWorld) {
                    gameWorld.chooseSkill(index)
                }
            },
            onBattleAction = { action ->
                synchronized(gameWorld) {
                    gameWorld.performBattleAction(action)
                }
            },
            onSelectBattleTarget = { targetIdx ->
                synchronized(gameWorld) {
                    gameWorld.selectBattleTarget(targetIdx)
                }
            },
            onBuyRecruit = { recruitIdx ->
                synchronized(gameWorld) {
                    gameWorld.buyRecruit(recruitIdx)
                }
            },
            onBuyCrewTraining = {
                synchronized(gameWorld) {
                    gameWorld.buyCrewTraining()
                }
            },
            onBuyShipUpgrade = { upgradeIdx ->
                synchronized(gameWorld) {
                    gameWorld.buyShipUpgrade(upgradeIdx)
                }
            },
            onProceedFromPort = {
                synchronized(gameWorld) {
                    gameWorld.proceedFromPort()
                }
            },
            onOpenAudioSettings = { openAudioDialog() },
            onToggleQuickMute = {
                val updated = audioController.toggleMute()
                hudView.updateAudioState(updated)
            },
            onOpenControlsGuide = { openControlsDialog() }
        )
        hudView.updateAudioState(audioController.state)
        hudView.updateUnlockedLevel(highestUnlockedLevel)
        hudView.updateSelectedShip(initialShipClass)
        gameWorld.onLevelUnlocked = { unlockedLevel ->
            if (unlockedLevel > highestUnlockedLevel) {
                highestUnlockedLevel = unlockedLevel.coerceIn(1, 4)
                progressPrefs.edit().putInt("highest_unlocked_level", highestUnlockedLevel).apply()
                runOnUiThread { hudView.updateUnlockedLevel(highestUnlockedLevel) }
            }
        }

        glView = GameSurfaceView(
            context = this,
            world = gameWorld,
            input = inputState,
            onHudUpdated = { snapshot -> hudView.updateHud(snapshot) }
        )

        val root = FrameLayout(this)
        root.addView(glView)
        root.addView(hudView)
        setContentView(root)

        lastUpdateCheckMs = System.currentTimeMillis()
        UpdateManager.checkForUpdates(this)
    }

    private fun openAudioDialog() {
        runOnUiThread {
            hudView.clearActiveControls()
            gameWorld.pausedByUi = true
            GameSettingsDialogs.showAudioDialog(
                activity = this,
                audioController = audioController,
                onStateChanged = { state -> hudView.updateAudioState(state) },
                onDismiss = {
                    gameWorld.pausedByUi = false
                    hideSystemBars()
                }
            )
        }
    }

    private fun openControlsDialog() {
        runOnUiThread {
            hudView.clearActiveControls()
            gameWorld.pausedByUi = true
            GameSettingsDialogs.showControlsDialog(
                activity = this,
                onDismiss = {
                    gameWorld.pausedByUi = false
                    hideSystemBars()
                }
            )
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        glView.onResume()
        ambientMusic.resume()
        val now = System.currentTimeMillis()
        if (now - lastUpdateCheckMs > 30_000L) {
            lastUpdateCheckMs = now
            UpdateManager.checkForUpdates(this)
        }
    }

    override fun onPause() {
        super.onPause()
        ambientMusic.pause()
        glView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        ambientMusic.release()
        soundEngine.release()
    }
}
