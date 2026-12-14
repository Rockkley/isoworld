package com.example.isoworld;

import android.content.Context;
import android.opengl.GLSurfaceView;

public class GameView extends GLSurfaceView {
    private final GameRendererPort renderer;

    public GameView(Context context) {
        this(context, new GameRendererAdapter());
    }

    GameView(Context context, GameRendererPort renderer) {
        super(context);
        setEGLContextClientVersion(2);
        this.renderer = renderer;
        setRenderer(renderer);
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }

    public void setSunAngle(float degrees) { renderer.setSunAngle(degrees); }
    public void setMove(int direction) { renderer.setMove(direction); }
    public void turn(int direction) { renderer.turn(direction); }
    public void turnAround() { renderer.turnAround(); }
    public void toggleFaceCamera() { renderer.toggleFaceCamera(); }
}
