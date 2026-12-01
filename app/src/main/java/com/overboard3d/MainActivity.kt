package com.overboard3d

import android.os.Bundle
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.overboard3d.engine.AmbientMusicEngine
import com.overboard3d.engine.SoundEngine
import com.overboard3d.game.GameSurfaceView
import com.overboard3d.game.GameWorld
import com.overboard3d.game.HudOverlayView
import com.overboard3d.game.InputState
import com.overboard3d.updater.UpdateManager

class MainActivity : AppCompatActivity() {

    private lateinit var soundEngine: SoundEngine
    private lateinit var ambientMusic: AmbientMusicEngine
    private lateinit var gameWorld: GameWorld
    private lateinit var inputState: InputState
    private lateinit var glView: GameSurfaceView
    private lateinit var hudView: HudOverlayView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        soundEngine = SoundEngine()
        ambientMusic = AmbientMusicEngine()
        gameWorld = GameWorld(soundEngine)
        inputState = InputState()

        hudView = HudOverlayView(
            context = this,
            input = inputState,
            onStartOrRestart = {
                synchronized(gameWorld) {
                    gameWorld.startNewGame()
                }
            },
            onChooseSkill = { index ->
                synchronized(gameWorld) {
                    gameWorld.chooseSkill(index)
                }
            }
        )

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

        UpdateManager.checkForUpdates(this)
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
