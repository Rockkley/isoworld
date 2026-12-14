package com.example.isoworld;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Adapts the existing GameRenderer to the view-facing renderer contract.
 * Rendering and gameplay behavior remain in GameRenderer unchanged.
 */
final class GameRendererAdapter implements GameRendererPort {
    private final GameRenderer renderer;

    GameRendererAdapter() {
        this(new GameRenderer());
    }

    GameRendererAdapter(GameRenderer renderer) {
        if (renderer == null) {
            throw new IllegalArgumentException("renderer must not be null");
        }
        this.renderer = renderer;
    }

    @Override public void setSunAngle(float degrees) {
        renderer.setSunAngle(degrees);
    }

    @Override public void setMove(int direction) {
        renderer.move = direction;
    }

    @Override public void turn(int direction) {
        renderer.rotateBy(direction * (float)Math.PI / 4f);
    }

    @Override public void turnAround() {
        renderer.rotateBy((float)Math.PI);
    }

    @Override public void toggleFaceCamera() {
        renderer.toggleFaceCamera();
    }

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        renderer.onSurfaceCreated(gl, config);
    }

    @Override public void onSurfaceChanged(GL10 gl, int width, int height) {
        renderer.onSurfaceChanged(gl, width, height);
    }

    @Override public void onDrawFrame(GL10 gl) {
        renderer.onDrawFrame(gl);
    }
}
