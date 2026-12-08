package com.example.isoworld;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameRenderer implements GLSurfaceView.Renderer {
    volatile int move = 0;
    private float cameraYaw = 0f, heading = 0f;
    private float targetCameraYaw = 0f, targetHeading = 0f;
    private float x = 0f, z = 0f, walk = 0f;
    private boolean faceCamera = false;
    private int program, posLoc, colorLoc, mvpLoc;
    private final float[] projection = new float[16], view = new float[16];
    private final float[] model = new float[16], vp = new float[16], mvp = new float[16];
    private long last = 0;
    private FloatBuffer cube;

    private static final float[] CUBE = {
        -0.5f,-0.5f,0.5f, 0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f,
        -0.5f,-0.5f,0.5f, 0.5f,0.5f,0.5f, -0.5f,0.5f,0.5f,
        0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f,
        0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f, 0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, -0.5f,-0.5f,0.5f, -0.5f,0.5f,0.5f,
        -0.5f,-0.5f,-0.5f, -0.5f,0.5f,0.5f, -0.5f,0.5f,-0.5f,
        0.5f,-0.5f,0.5f, 0.5f,-0.5f,-0.5f, 0.5f,0.5f,-0.5f,
        0.5f,-0.5f,0.5f, 0.5f,0.5f,-0.5f, 0.5f,0.5f,0.5f,
        -0.5f,0.5f,0.5f, 0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f,
        -0.5f,0.5f,0.5f, 0.5f,0.5f,-0.5f, -0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f,
        -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,0.5f
    };

    private static final String VS =
        "uniform mat4 uMVP; attribute vec3 aPos; void main(){ gl_Position=uMVP*vec4(aPos,1.0); }";
    private static final String FS =
        "precision mediump float; uniform vec4 uColor; void main(){ gl_FragColor=uColor; }";

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.57f, 0.77f, 0.91f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        program = link(VS, FS);
        posLoc = GLES20.glGetAttribLocation(program, "aPos");
        colorLoc = GLES20.glGetUniformLocation(program, "uColor");
        mvpLoc = GLES20.glGetUniformLocation(program, "uMVP");
        cube = ByteBuffer.allocateDirect(CUBE.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        cube.put(CUBE).position(0);
        last = System.nanoTime();
    }

    @Override public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        float ratio = (float)width / (float)Math.max(1, height);
        Matrix.perspectiveM(projection, 0, 42f, ratio, 0.1f, 100f);
    }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;

        float blend = Math.min(1f, dt * 9f);
        cameraYaw += wrap(targetCameraYaw - cameraYaw) * blend;
        heading += wrap(targetHeading - heading) * blend;

        if (move != 0) {
            float speed = 3.1f;
            int direction = faceCamera ? -move : move;
            x += (float)Math.sin(heading) * speed * dt * direction;
            z += (float)Math.cos(heading) * speed * dt * direction;
            walk += dt * 10f;
        } else {
            walk = 0f;
        }

        float distance = 8.2f, elevation = 5.8f;
        float cx = x - (float)Math.sin(cameraYaw) * distance;
        float cz = z - (float)Math.cos(cameraYaw) * distance;
        Matrix.setLookAtM(view, 0, cx, elevation, cz, x, 0.7f, z, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        drawBox(0, -0.22f, 0, 60f, 0.35f, 60f, 0.28f, 0.57f, 0.31f);

        for (int i = -5; i <= 5; i++) {
            for (int j = -5; j <= 5; j++) {
                if ((i * 7 + j * 3) % 4 == 0 && Math.abs(i) + Math.abs(j) > 2) {
                    float tx = i * 3.2f + 1.2f, tz = j * 3.1f - 0.7f;
                    drawBox(tx, 0.45f, tz, 0.34f, 1.4f, 0.34f, 0.39f, 0.24f, 0.14f);
                    drawBox(tx, 1.45f, tz, 1.45f, 1.55f, 1.45f, 0.13f, 0.43f, 0.19f);
                    drawBox(tx + 0.35f, 2.05f, tz + 0.1f, 0.95f, 0.95f, 0.95f, 0.18f, 0.53f, 0.22f);
                }
            }
        }

        for (int i = -7; i <= 7; i++) {
            drawBox(i * 0.8f, -0.025f, 0f, 0.72f, 0.035f, 0.72f, 0.66f, 0.65f, 0.55f);
        }

        float bob = move == 0 ? 0f : (float)Math.abs(Math.sin(walk)) * 0.07f;
        drawRotBox(x, 0.93f + bob, z, 0.48f, 0.72f, 0.28f, heading, 0.18f, 0.39f, 0.78f);
        drawRotBox(x, 1.55f + bob, z, 0.43f, 0.43f, 0.43f, heading, 0.91f, 0.72f, 0.52f);
        float swing = move == 0 ? 0f : (float)Math.sin(walk) * 0.23f;
        drawRotBox(x - 0.14f, 0.36f + bob, z + swing, 0.16f, 0.55f, 0.18f, heading, 0.16f, 0.20f, 0.28f);
        drawRotBox(x + 0.14f, 0.36f + bob, z - swing, 0.16f, 0.55f, 0.18f, heading, 0.16f, 0.20f, 0.28f);
        drawRotBox(x - 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f, heading, 0.84f, 0.61f, 0.43f);
        drawRotBox(x + 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f, heading, 0.84f, 0.61f, 0.43f);
    }

    private void drawBox(float px, float py, float pz, float sx, float sy, float sz,
                         float r, float g, float b) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.scaleM(model, 0, sx, sy, sz);
        draw(r, g, b);
    }

    private void drawRotBox(float px, float py, float pz, float sx, float sy, float sz,
                            float angle, float r, float g, float b) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.rotateM(model, 0, (float)Math.toDegrees(angle), 0, 1, 0);
        Matrix.scaleM(model, 0, sx, sy, sz);
        draw(r, g, b);
    }

    private void draw(float r, float g, float b) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0);
        GLES20.glUniform4f(colorLoc, r, g, b, 1f);
        GLES20.glEnableVertexAttribArray(posLoc);
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, cube);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CUBE.length / 3);
        GLES20.glDisableVertexAttribArray(posLoc);
    }

    void rotateBy(float delta) {
        targetCameraYaw += delta;
        targetHeading += delta;
    }

    void toggleFaceCamera() {
        faceCamera = !faceCamera;
        targetHeading = faceCamera
            ? targetCameraYaw + (float)Math.PI
            : targetCameraYaw;
    }

    private float wrap(float angle) {
        while (angle > Math.PI) angle -= (float)(Math.PI * 2.0);
        while (angle < -Math.PI) angle += (float)(Math.PI * 2.0);
        return angle;
    }

    private int link(String vertexSource, String fragmentSource) {
        int vertex = shader(GLES20.GL_VERTEX_SHADER, vertexSource);
        int fragment = shader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
        int result = GLES20.glCreateProgram();
        GLES20.glAttachShader(result, vertex);
        GLES20.glAttachShader(result, fragment);
        GLES20.glLinkProgram(result);
        int[] status = new int[1];
        GLES20.glGetProgramiv(result, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            throw new RuntimeException("Shader link failed: " + GLES20.glGetProgramInfoLog(result));
        }
        return result;
    }

    private int shader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            throw new RuntimeException("Shader compile failed: " + GLES20.glGetShaderInfoLog(shader));
        }
        return shader;
    }
}
