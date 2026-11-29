package com.overboard3d.game

import android.content.Context
import android.opengl.GLSurfaceView

class GameSurfaceView(
    context: Context,
    world: GameWorld,
    input: InputState,
    onHudUpdated: (HudSnapshot) -> Unit
) : GLSurfaceView(context) {

    val gameRenderer: GameRenderer

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        gameRenderer = GameRenderer(world, input, onHudUpdated)
        setRenderer(gameRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }
}
