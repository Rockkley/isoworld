package com.example.isoworld;

import android.opengl.GLSurfaceView;

/**
 * Boundary between the Android view and the game renderer.
 * Keeps GameView independent from the concrete renderer implementation.
 */
interface GameRendererPort extends GLSurfaceView.Renderer {
    void setSunAngle(float degrees);
    void setMove(int direction);
    void turn(int direction);
    void turnAround();
    void toggleFaceCamera();
}
