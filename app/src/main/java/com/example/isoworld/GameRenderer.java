package com.example.isoworld;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * 2.5D isometric renderer: real depth-tested geometry with an orthographic,
 * fixed-elevation camera. Camera and character rotate in 45-degree steps.
 */
public class GameRenderer implements GLSurfaceView.Renderer {
    volatile int move = 0;

    private static final float PI = (float)Math.PI;
    private static final float HALF_PI = PI * 0.5f;
    private static final float BUILDING_HALF = 2.45f;
    private static final float PLAYER_CLEARANCE = 0.62f;

    private float cameraYaw = 0f;
    private float heading = 0f;
    private float targetCameraYaw = 0f;
    private float targetHeading = 0f;
    private float x = 0f;
    private float z = -8.0f;
    private float walk = 0f;
    private boolean faceCamera = false;

    private int program, posLoc, colorLoc, mvpLoc, modelLoc, eyeLoc, forwardLoc, buildingMinLoc, buildingMaxLoc;
    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] model = new float[16];
    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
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
        "uniform mat4 uMVP; uniform mat4 uModel; attribute vec3 aPos; " +
        "varying vec3 vWorldPos; " +
        "void main(){ vec4 world=uModel*vec4(aPos,1.0); vWorldPos=world.xyz; gl_Position=uMVP*vec4(aPos,1.0); }";
    private static final String FS =
        "precision highp float; uniform vec4 uColor; " +
        "uniform vec3 uEye; uniform vec2 uForward; " +
        "uniform vec3 uBuildingMin; uniform vec3 uBuildingMax; " +
        "varying vec3 vWorldPos; " +
        "bool blockedByBuilding(vec3 origin, vec3 target) { " +
        " vec3 ray=target-origin; vec3 inv=1.0/ray; " +
        " vec3 t0=(uBuildingMin-origin)*inv; vec3 t1=(uBuildingMax-origin)*inv; " +
        " vec3 lo=min(t0,t1); vec3 hi=max(t0,t1); " +
        " float nearT=max(max(lo.x,lo.y),lo.z); " +
        " float farT=min(min(hi.x,hi.y),hi.z); " +
        " return farT>=max(nearT,0.0) && nearT<0.995 && farT>0.0; " +
        "} " +
        "void main(){ " +
        " vec2 delta=vWorldPos.xz-uEye.xz; " +
        " float forwardDistance=dot(delta,uForward); " +
        " float cone=smoothstep(-0.5,0.0,forwardDistance); " +
        " float blocked=blockedByBuilding(uEye,vWorldPos)?0.055:1.0; " +
        " float visibility=mix(0.055,1.0,cone)*blocked; " +
        " gl_FragColor=vec4(uColor.rgb*visibility,uColor.a); " +
        " }";

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        program = link(VS, FS);
        posLoc = GLES20.glGetAttribLocation(program, "aPos");
        colorLoc = GLES20.glGetUniformLocation(program, "uColor");
        mvpLoc = GLES20.glGetUniformLocation(program, "uMVP");
        modelLoc = GLES20.glGetUniformLocation(program, "uModel");
        eyeLoc = GLES20.glGetUniformLocation(program, "uEye");
        forwardLoc = GLES20.glGetUniformLocation(program, "uForward");
        buildingMinLoc = GLES20.glGetUniformLocation(program, "uBuildingMin");
        buildingMaxLoc = GLES20.glGetUniformLocation(program, "uBuildingMax");

        cube = ByteBuffer.allocateDirect(CUBE.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        cube.put(CUBE).position(0);
        last = System.nanoTime();
    }

    @Override public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        float aspect = (float)width / (float)Math.max(1, height);
        float halfHeight = 10.0f;
        float halfWidth = halfHeight * aspect;
        // Orthographic projection removes perspective convergence: the scene
        // reads as an isometric game world rather than a full-perspective 3D scene.
        Matrix.orthoM(projection, 0, -halfWidth, halfWidth,
            -halfHeight, halfHeight, 0.1f, 100f);
    }

    @Override public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, (now - last) / 1e9f);
        last = now;

        float blend = Math.min(1f, dt * 8.5f);
        cameraYaw += wrap(targetCameraYaw - cameraYaw) * blend;
        heading += wrap(targetHeading - heading) * blend;

        if (move != 0) {
            float speed = 3.0f;
            int direction = faceCamera ? -move : move;
            float nextX = x + (float)Math.sin(heading) * speed * dt * direction;
            float nextZ = z + (float)Math.cos(heading) * speed * dt * direction;
            if (!hitsBuilding(nextX, nextZ)) {
                x = nextX;
                z = nextZ;
            }
            walk += dt * 10f;
        } else {
            walk = 0f;
        }

        // Fixed 45-degree elevation + orthographic projection = isometric view.
        float distance = 13.0f;
        float elevation = 13.0f;
        float cx = x - (float)Math.sin(cameraYaw) * distance;
        float cz = z - (float)Math.cos(cameraYaw) * distance;
        Matrix.setLookAtM(view, 0, cx, elevation, cz, x, 0.65f, z, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0);

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        drawWorld();
        drawBuilding();
        drawCharacter();
    }

    private boolean hitsBuilding(float px, float pz) {
        float limit = BUILDING_HALF + PLAYER_CLEARANCE;
        return Math.abs(px) < limit && Math.abs(pz) < limit;
    }

    private void drawWorld() {
        // Small ground tiles allow line-of-sight checks without hiding
        // large visible areas together with a single occluded tile center.
        for (int gx = -24; gx <= 24; gx++) {
            for (int gz = -24; gz <= 24; gz++) {
                drawBox(gx * 2f, -0.28f, gz * 2f, 2f, 0.45f, 2f,
                    0.34f, 0.58f, 0.37f);
            }
        }

        // Build the paved square from small tiles for precise occlusion.
        for (int gx = -6; gx <= 6; gx++) {
            for (int gz = -6; gz <= 6; gz++) {
                drawBox(gx, -0.015f, gz, 1f, 0.08f, 1f, 0.68f, 0.66f, 0.59f);
                drawBox(gx, 0.035f, gz, 0.96f, 0.025f, 0.96f,
                    0.75f, 0.73f, 0.66f);
            }
        }

        // Sparse trees outside the paved area establish scale without clutter.
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawBox(tx, 0.75f, 5.7f, 0.28f, 1.5f, 0.28f, 0.42f, 0.27f, 0.16f);
            drawBox(tx, 1.85f, 5.7f, 1.45f, 1.65f, 1.45f, 0.17f, 0.48f, 0.22f);
            drawBox(tx + 0.18f, 2.55f, 5.7f, 1.0f, 1.0f, 1.0f, 0.21f, 0.56f, 0.25f);
        }
    }

    private void drawBuilding() {
        // Four-sided compact building. Every facade has its own entrance and
        // windows, so rotating around it visibly reveals all four sides.
        drawBox(0, 0.12f, 0, 5.45f, 0.24f, 5.45f, 0.40f, 0.39f, 0.35f);
        drawBox(0, 2.08f, 0, 4.8f, 3.85f, 4.8f, 0.78f, 0.68f, 0.53f);

        // Corner pilasters.
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                drawBox(sx * 2.34f, 2.05f, sz * 2.34f,
                    0.18f, 3.9f, 0.18f, 0.88f, 0.79f, 0.63f);
            }
        }

        // Flat roof and raised edge.
        drawBox(0, 4.08f, 0, 5.15f, 0.28f, 5.15f, 0.34f, 0.36f, 0.38f);
        drawBox(0, 4.26f, 0, 4.75f, 0.10f, 4.75f, 0.49f, 0.48f, 0.43f);

        // Front and rear facades (faces toward -Z and +Z).
        drawDoorFront(0, -2.435f, 0.95f, 0.70f, 1.9f, 0.30f, 0.19f, 0.13f);
        drawDoorFront(0, 2.435f, 0.95f, 0.70f, 1.9f, 0.22f, 0.28f, 0.34f);
        drawWindowFront(-1.25f, -2.445f, 2.55f);
        drawWindowFront(1.25f, -2.445f, 2.55f);
        drawWindowFront(-1.25f, 2.445f, 2.55f);
        drawWindowFront(1.25f, 2.445f, 2.55f);

        // Left and right facades (faces toward -X and +X).
        drawDoorSide(-2.435f, 0, 0.95f, 0.70f, 1.9f, 0.27f, 0.20f, 0.14f);
        drawDoorSide(2.435f, 0, 0.95f, 0.70f, 1.9f, 0.19f, 0.27f, 0.33f);
        drawWindowSide(-2.445f, -1.25f, 2.55f);
        drawWindowSide(-2.445f, 1.25f, 2.55f);
        drawWindowSide(2.445f, -1.25f, 2.55f);
        drawWindowSide(2.445f, 1.25f, 2.55f);

        // A small sign above the front entrance helps identify the front side.
        drawBox(0, 2.25f, -2.49f, 1.05f, 0.34f, 0.08f, 0.22f, 0.30f, 0.34f);
        drawBox(0, 2.25f, 2.49f, 1.05f, 0.34f, 0.08f, 0.34f, 0.25f, 0.20f);
    }

    private void drawDoorFront(float px, float pz, float py, float sx, float sy,
                               float r, float g, float b) {
        drawBox(px, py, pz, sx, sy, 0.10f, r, g, b);
        drawBox(px, py + sy * 0.5f + 0.08f, pz, sx + 0.18f, 0.12f, 0.16f,
            0.88f, 0.78f, 0.62f);
        drawBox(px + sx * 0.28f, py, pz - 0.07f, 0.07f, 0.07f, 0.04f,
            0.88f, 0.72f, 0.30f);
    }

    private void drawDoorSide(float px, float pz, float py, float sz, float sy,
                              float r, float g, float b) {
        drawBox(px, py, pz, 0.10f, sy, sz, r, g, b);
        drawBox(px, py + sy * 0.5f + 0.08f, pz, 0.16f, 0.12f, sz + 0.18f,
            0.88f, 0.78f, 0.62f);
        drawBox(px + 0.07f, py, pz + sz * 0.28f, 0.04f, 0.07f, 0.07f,
            0.88f, 0.72f, 0.30f);
    }

    private void drawWindowFront(float px, float pz, float py) {
        drawBox(px, py, pz, 0.88f, 0.92f, 0.10f, 0.91f, 0.84f, 0.69f);
        drawBox(px, py, pz - 0.065f, 0.70f, 0.74f, 0.035f, 0.30f, 0.62f, 0.72f);
        drawBox(px, py, pz - 0.09f, 0.045f, 0.74f, 0.025f, 0.88f, 0.84f, 0.70f);
        drawBox(px, py, pz - 0.09f, 0.70f, 0.045f, 0.025f, 0.88f, 0.84f, 0.70f);
    }

    private void drawWindowSide(float px, float pz, float py) {
        drawBox(px, py, pz, 0.10f, 0.92f, 0.88f, 0.91f, 0.84f, 0.69f);
        drawBox(px - Math.signum(px) * 0.065f, py, pz, 0.035f, 0.74f, 0.70f,
            0.30f, 0.62f, 0.72f);
        drawBox(px - Math.signum(px) * 0.09f, py, pz, 0.025f, 0.74f, 0.045f,
            0.88f, 0.84f, 0.70f);
        drawBox(px - Math.signum(px) * 0.09f, py, pz, 0.025f, 0.045f, 0.70f,
            0.88f, 0.84f, 0.70f);
    }

    private void drawCharacter() {
        float bob = move == 0 ? 0f : (float)Math.abs(Math.sin(walk)) * 0.07f;
        float swing = move == 0 ? 0f : (float)Math.sin(walk) * 0.20f;

        // Compact, readable character proportions suited to the isometric view.
        drawRotBox(x, 0.94f + bob, z, 0.48f, 0.72f, 0.30f,
            heading, 0.18f, 0.39f, 0.78f);
        drawRotBox(x, 1.55f + bob, z, 0.43f, 0.43f, 0.43f,
            heading, 0.91f, 0.72f, 0.52f);

        drawRotBox(x - 0.14f, 0.36f + bob, z + swing, 0.16f, 0.55f, 0.18f,
            heading, 0.16f, 0.20f, 0.28f);
        drawRotBox(x + 0.14f, 0.36f + bob, z - swing, 0.16f, 0.55f, 0.18f,
            heading, 0.16f, 0.20f, 0.28f);
        drawRotBox(x - 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f,
            heading, 0.84f, 0.61f, 0.43f);
        drawRotBox(x + 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f,
            heading, 0.84f, 0.61f, 0.43f);
    }

    private void drawBox(float px, float py, float pz, float sx, float sy, float sz,
                         float r, float g, float b) {
        // Keep the building itself visible as the solid occluder.
        // Tree occlusion is still tested per object. The view cone and building
        // self-occlusion are evaluated per fragment in the shader.
        if (!hasClearLineOfSight(px, py, pz)) {
            r *= 0.055f;
            g *= 0.055f;
            b *= 0.055f;
        }

        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.scaleM(model, 0, sx, sy, sz);
        draw(r, g, b);
    }

    private boolean hasClearLineOfSight(float tx, float ty, float tz) {
        // Approximate the character's eye position, not the elevated camera.
        float ox = x, oy = 1.45f, oz = z;
        float dx = tx - ox, dy = ty - oy, dz = tz - oz;

        if (rayHitsBox(ox, oy, oz, dx, dy, dz,
                -BUILDING_HALF, 0f, -BUILDING_HALF,
                BUILDING_HALF, 4.5f, BUILDING_HALF)) {
            return false;
        }

        // Trees block sight, but a tree must not hide its own trunk/canopy.
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float treeX = i * 4.8f;
            float minX = treeX - 0.82f, maxX = treeX + 0.82f;
            float minY = 0f, maxY = 3.15f;
            float minZ = 4.88f, maxZ = 6.52f;

            boolean targetBelongsToThisTree =
                tx >= minX && tx <= maxX &&
                ty >= minY && ty <= maxY &&
                tz >= minZ && tz <= maxZ;
            if (targetBelongsToThisTree) continue;

            if (rayHitsBox(ox, oy, oz, dx, dy, dz,
                    minX, minY, minZ, maxX, maxY, maxZ)) {
                return false;
            }
        }
        return true;
    }

    private boolean rayHitsBox(float ox, float oy, float oz, float dx, float dy, float dz,
            float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        float tMin = 0f, tMax = 0.985f;
        if (Math.abs(dx) < 0.00001f) {
            if (ox < minX || ox > maxX) return false;
        } else {
            float a = (minX - ox) / dx, b = (maxX - ox) / dx;
            if (a > b) { float q = a; a = b; b = q; }
            tMin = Math.max(tMin, a); tMax = Math.min(tMax, b);
        }
        if (Math.abs(dy) < 0.00001f) {
            if (oy < minY || oy > maxY) return false;
        } else {
            float a = (minY - oy) / dy, b = (maxY - oy) / dy;
            if (a > b) { float q = a; a = b; b = q; }
            tMin = Math.max(tMin, a); tMax = Math.min(tMax, b);
        }
        if (Math.abs(dz) < 0.00001f) {
            if (oz < minZ || oz > maxZ) return false;
        } else {
            float a = (minZ - oz) / dz, b = (maxZ - oz) / dz;
            if (a > b) { float q = a; a = b; b = q; }
            tMin = Math.max(tMin, a); tMax = Math.min(tMax, b);
        }
        return tMax >= 0f && tMin <= tMax;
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
        GLES20.glUniformMatrix4fv(modelLoc, 1, false, model, 0);
        GLES20.glUniform3f(eyeLoc, x, 1.45f, z);
        GLES20.glUniform2f(forwardLoc, (float)Math.sin(heading), (float)Math.cos(heading));
        GLES20.glUniform3f(buildingMinLoc, -BUILDING_HALF, 0f, -BUILDING_HALF);
        GLES20.glUniform3f(buildingMaxLoc, BUILDING_HALF, 4.5f, BUILDING_HALF);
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
        targetHeading = faceCamera ? targetCameraYaw + PI : targetCameraYaw;
    }

    private float wrap(float angle) {
        while (angle > PI) angle -= PI * 2f;
        while (angle < -PI) angle += PI * 2f;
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
