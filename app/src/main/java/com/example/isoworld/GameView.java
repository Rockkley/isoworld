package com.example.isoworld;

import android.content.Context;
import android.opengl.GLSurfaceView;

public class GameView extends GLSurfaceView {
    private final GameRenderer renderer;

    public GameView(Context context) {
        super(context);
        setEGLContextClientVersion(2);
        renderer = new GameRenderer();
        setRenderer(renderer);
        setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
    }

    public void setSunAngle(float degrees) { renderer.setSunAngle(degrees); }
    public void setBlurStrength(float value) { renderer.setBlurStrength(value); }
    public void setLightStrength(float value) { renderer.setLightStrength(value); }
    public void setMove(int direction) { renderer.move = direction; }
    public void turn(int direction) { renderer.rotateBy(direction * (float)Math.PI / 4f); }
    public void turnAround() { renderer.rotateBy((float)Math.PI); }
    public void toggleFaceCamera() { renderer.toggleFaceCamera(); }
}
