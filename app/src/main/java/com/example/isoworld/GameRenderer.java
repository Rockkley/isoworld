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
 * OpenGL ES 2.0 renderer with geometry-based visibility and shadow mapping.
 *
 * Visibility and illumination are deliberately separate:
 * - the player's eye renders a depth map of the world, which determines
 *   whether each visible surface has an unobstructed ray to the player;
 * - the sun renders a second depth map, which determines direct-light
 *   visibility and therefore cast shadows;
 * - diffuse lighting follows Lambert's cosine law, with a small ambient term.
 *
 * Both maps are generated from the same world-space occluder geometry used
 * for collision and scene construction. This avoids per-fragment hard-coded
 * building tests and keeps the roof and every facade in the same model.
 */
public class GameRenderer implements GLSurfaceView.Renderer {
    volatile int move = 0;

    private static final float PI = (float) Math.PI;
    private static final float BUILDING_HALF = 2.725f;
    private static final float PLAYER_CLEARANCE = 0.62f;
    private static final int MAP_SIZE = 768;
    private static final float VISION_RANGE = 42.0f;
    private static final float VISION_FOV = 160.0f;

    private float cameraYaw = 0f;
    private float heading = 0f;
    private float targetCameraYaw = 0f;
    private float targetHeading = 0f;
    private float x = 0f;
    private float z = -8.0f;
    private float walk = 0f;
    private boolean faceCamera = false;
    private volatile float sunAngle = 225f;

    private int colorProgram;
    private int depthProgram;
    private int positionLoc;
    private int normalLoc;
    private int colorLoc;
    private int mvpLoc;
    private int modelLoc;
    private int scaleLoc;
    private int ignoreVisionLoc;
    private int eyeLoc;
    private int forwardLoc;
    private int sunDirectionLoc;
    private int visionMatrixLoc;
    private int sunMatrixLoc;
    private int visionDepthLoc;
    private int sunDepthLoc;
    private int visionTexelLoc;
    private int sunTexelLoc;
    private int depthPositionLoc;
    private int depthMvpLoc;

    private int visionFbo;
    private int visionTexture;
    private int visionDepthBuffer;
    private int sunFbo;
    private int sunTexture;
    private int sunDepthBuffer;

    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] model = new float[16];
    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
    private final float[] visionProjection = new float[16];
    private final float[] visionView = new float[16];
    private final float[] visionVP = new float[16];
    private final float[] sunProjection = new float[16];
    private final float[] sunView = new float[16];
    private final float[] sunVP = new float[16];

    private int surfaceWidth;
    private int surfaceHeight;
    private long lastFrameNanos;
    private FloatBuffer cube;
    private FloatBuffer cubeNormals;

    private static final float[] CUBE = {
        -0.5f,-0.5f,0.5f,  0.5f,-0.5f,0.5f,  0.5f,0.5f,0.5f,
        -0.5f,-0.5f,0.5f,  0.5f,0.5f,0.5f, -0.5f,0.5f,0.5f,
         0.5f,-0.5f,-0.5f, -0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f,
         0.5f,-0.5f,-0.5f, -0.5f,0.5f,-0.5f,  0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, -0.5f,-0.5f,0.5f, -0.5f,0.5f,0.5f,
        -0.5f,-0.5f,-0.5f, -0.5f,0.5f,0.5f, -0.5f,0.5f,-0.5f,
         0.5f,-0.5f,0.5f,  0.5f,-0.5f,-0.5f,  0.5f,0.5f,-0.5f,
         0.5f,-0.5f,0.5f,  0.5f,0.5f,-0.5f,  0.5f,0.5f,0.5f,
        -0.5f,0.5f,0.5f,  0.5f,0.5f,0.5f,  0.5f,0.5f,-0.5f,
        -0.5f,0.5f,0.5f,  0.5f,0.5f,-0.5f, -0.5f,0.5f,-0.5f,
        -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f,
        -0.5f,-0.5f,-0.5f, 0.5f,-0.5f,0.5f, -0.5f,-0.5f,0.5f
    };

    private static final float[] CUBE_NORMALS = {
        0,0,1, 0,0,1, 0,0,1, 0,0,1, 0,0,1, 0,0,1,
        0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1,
        -1,0,0, -1,0,0, -1,0,0, -1,0,0, -1,0,0, -1,0,0,
        1,0,0, 1,0,0, 1,0,0, 1,0,0, 1,0,0, 1,0,0,
        0,1,0, 0,1,0, 0,1,0, 0,1,0, 0,1,0, 0,1,0,
        0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0
    };

    private static final String COLOR_VS =
        "uniform mat4 uMVP; uniform mat4 uModel; uniform vec3 uScale; " +
        "attribute vec3 aPosition; attribute vec3 aNormal; " +
        "varying vec3 vWorldPosition; varying vec3 vWorldNormal; " +
        "void main(){ vec4 world=uModel*vec4(aPosition,1.0); " +
        "vWorldPosition=world.xyz; " +
        "vWorldNormal=normalize(mat3(uModel)*(aNormal/uScale)); " +
        "gl_Position=uMVP*vec4(aPosition,1.0); }";

    private static final String COLOR_FS =
        "precision mediump float; " +
        "uniform vec4 uColor; uniform vec3 uEye; uniform vec2 uForward; " +
        "uniform vec3 uSunDirection; uniform float uIgnoreVision; " +
        "uniform mat4 uVisionVP; uniform mat4 uSunVP; " +
        "uniform sampler2D uVisionDepth; uniform sampler2D uSunDepth; " +
        "uniform vec2 uVisionTexel; uniform vec2 uSunTexel; " +
        "varying vec3 vWorldPosition; varying vec3 vWorldNormal; " +
        "float unpackDepth(vec2 packed){ return packed.y+packed.x/256.0; } " +
        "float playerLineOfSight(vec3 world){ " +
        " vec4 clip=uVisionVP*vec4(world,1.0); " +
        " if(clip.w<=0.0) return 0.0; " +
        " vec3 p=clip.xyz/clip.w*0.5+0.5; " +
        " if(p.x<0.0||p.x>1.0||p.y<0.0||p.y>1.0||p.z<0.0||p.z>1.0) return 0.0; " +
        " float visible=0.0; " +
        " for(int ix=-1;ix<=1;ix++){ for(int iy=-1;iy<=1;iy++){ " +
        "  vec2 uv=p.xy+vec2(float(ix),float(iy))*uVisionTexel; " +
        "  float nearestDepth=unpackDepth(texture2D(uVisionDepth,uv).rg); " +
        "  visible+=step(p.z-0.0024,nearestDepth); " +
        " }} return visible/9.0; } " +
        "float sunlightVisibility(vec3 world,float ndotl){ " +
        " vec4 clip=uSunVP*vec4(world,1.0); " +
        " vec3 p=clip.xyz/clip.w*0.5+0.5; " +
        " if(p.x<0.0||p.x>1.0||p.y<0.0||p.y>1.0||p.z<0.0||p.z>1.0) return 1.0; " +
        " float bias=0.0014+0.0018*(1.0-ndotl); float visible=0.0; " +
        " for(int ix=-1;ix<=1;ix++){ for(int iy=-1;iy<=1;iy++){ " +
        "  vec2 uv=p.xy+vec2(float(ix),float(iy))*uSunTexel; " +
        "  float nearestDepth=unpackDepth(texture2D(uSunDepth,uv).rg); " +
        "  visible+=step(p.z-bias,nearestDepth); " +
        " }} return visible/9.0; } " +
        "void main(){ " +
        " vec3 N=normalize(vWorldNormal); " +
        " float ndotl=max(dot(N,normalize(uSunDirection)),0.0); " +
        " float sunVis=sunlightVisibility(vWorldPosition,ndotl); " +
        " float ambient=0.27+0.08*max(N.y,0.0); " +
        " float illumination=ambient+0.65*ndotl*sunVis; " +
        " vec3 color=uColor.rgb*illumination; " +
        " if(uIgnoreVision<0.5){ " +
        "  vec2 delta=vWorldPosition.xz-uEye.xz; " +
        "  float distanceToEye=length(delta); " +
        "  float facing=dot(delta/max(distanceToEye,0.001),uForward); " +
        "  float fov=smoothstep(0.12,0.19,facing); " +
        "  float los=playerLineOfSight(vWorldPosition); " +
        "  float visibility=mix(0.10,1.0,los*fov); " +
        "  color*=visibility; " +
        " } " +
        " gl_FragColor=vec4(color,1.0); }";

    // Two-channel 16-bit depth encoding is precise enough for this scene and
    // remains compatible with GLES 2.0 devices lacking fragment highp support.
    private static final String DEPTH_VS =
        "uniform mat4 uDepthMVP; attribute vec3 aPosition; " +
        "void main(){ gl_Position=uDepthMVP*vec4(aPosition,1.0); }";

    private static final String DEPTH_FS =
        "precision mediump float; " +
        "void main(){ float d=gl_FragCoord.z; " +
        " vec2 enc=fract(d*vec2(256.0,1.0)); enc.y-=enc.x/256.0; " +
        " gl_FragColor=vec4(enc,0.0,1.0); }";

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LEQUAL);
        GLES20.glDisable(GLES20.GL_CULL_FACE);
        GLES20.glDisable(GLES20.GL_BLEND);

        colorProgram = link(COLOR_VS, COLOR_FS);
        depthProgram = link(DEPTH_VS, DEPTH_FS);

        positionLoc = GLES20.glGetAttribLocation(colorProgram, "aPosition");
        normalLoc = GLES20.glGetAttribLocation(colorProgram, "aNormal");
        colorLoc = GLES20.glGetUniformLocation(colorProgram, "uColor");
        mvpLoc = GLES20.glGetUniformLocation(colorProgram, "uMVP");
        modelLoc = GLES20.glGetUniformLocation(colorProgram, "uModel");
        scaleLoc = GLES20.glGetUniformLocation(colorProgram, "uScale");
        ignoreVisionLoc = GLES20.glGetUniformLocation(colorProgram, "uIgnoreVision");
        eyeLoc = GLES20.glGetUniformLocation(colorProgram, "uEye");
        forwardLoc = GLES20.glGetUniformLocation(colorProgram, "uForward");
        sunDirectionLoc = GLES20.glGetUniformLocation(colorProgram, "uSunDirection");
        visionMatrixLoc = GLES20.glGetUniformLocation(colorProgram, "uVisionVP");
        sunMatrixLoc = GLES20.glGetUniformLocation(colorProgram, "uSunVP");
        visionDepthLoc = GLES20.glGetUniformLocation(colorProgram, "uVisionDepth");
        sunDepthLoc = GLES20.glGetUniformLocation(colorProgram, "uSunDepth");
        visionTexelLoc = GLES20.glGetUniformLocation(colorProgram, "uVisionTexel");
        sunTexelLoc = GLES20.glGetUniformLocation(colorProgram, "uSunTexel");

        depthPositionLoc = GLES20.glGetAttribLocation(depthProgram, "aPosition");
        depthMvpLoc = GLES20.glGetUniformLocation(depthProgram, "uDepthMVP");

        cube = ByteBuffer.allocateDirect(CUBE.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        cube.put(CUBE).position(0);
        cubeNormals = ByteBuffer.allocateDirect(CUBE_NORMALS.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        cubeNormals.put(CUBE_NORMALS).position(0);

        createDepthTarget(true);
        createDepthTarget(false);
        lastFrameNanos = System.nanoTime();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        surfaceWidth = Math.max(1, width);
        surfaceHeight = Math.max(1, height);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        float aspect = (float) surfaceWidth / (float) surfaceHeight;
        float halfHeight = 10.0f;
        float halfWidth = halfHeight * aspect;
        Matrix.orthoM(projection, 0, -halfWidth, halfWidth,
            -halfHeight, halfHeight, 0.1f, 100f);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0f, (now - lastFrameNanos) / 1e9f));
        lastFrameNanos = now;

        float blend = Math.min(1f, dt * 8.5f);
        cameraYaw += wrap(targetCameraYaw - cameraYaw) * blend;
        heading += wrap(targetHeading - heading) * blend;

        if (move != 0) {
            float speed = 3.0f;
            int direction = faceCamera ? -move : move;
            float nextX = x + (float) Math.sin(heading) * speed * dt * direction;
            float nextZ = z + (float) Math.cos(heading) * speed * dt * direction;
            if (!hitsBuilding(nextX, nextZ)) {
                x = nextX;
                z = nextZ;
            }
            walk += dt * 10f;
        } else {
            walk = 0f;
        }

        updateCameraMatrices();
        updateVisionMatrix();
        updateSunMatrix();

        // The depth passes use rasterized world geometry instead of evaluating
        // a list of guessed building bounds for every color fragment.
        renderDepthMap(visionFbo, visionVP, false);
        renderDepthMap(sunFbo, sunVP, true);

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthMask(true);
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        beginColorPass();
        drawWorld();
        drawBuilding();
        drawTestBuildings();
        drawTrees();
        drawCharacter();
        endColorPass();
    }

    private void updateCameraMatrices() {
        float distance = 13.0f;
        float elevation = 13.0f;
        float cx = x - (float) Math.sin(cameraYaw) * distance;
        float cz = z - (float) Math.cos(cameraYaw) * distance;
        float frameShift = 5.0f;
        float upX = (float) Math.sin(cameraYaw) * 0.689f * frameShift;
        float upY = 0.724f * frameShift;
        float upZ = (float) Math.cos(cameraYaw) * 0.689f * frameShift;
        Matrix.setLookAtM(view, 0,
            cx + upX, elevation + upY, cz + upZ,
            x + upX, 0.65f + upY, z + upZ,
            0f, 1f, 0f);
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0);
    }

    private void updateVisionMatrix() {
        float fx = (float) Math.sin(heading);
        float fz = (float) Math.cos(heading);
        Matrix.setLookAtM(visionView, 0,
            x, 1.45f, z,
            x + fx, 1.45f, z + fz,
            0f, 1f, 0f);
        Matrix.perspectiveM(visionProjection, 0, VISION_FOV, 1f, 0.12f, VISION_RANGE);
        Matrix.multiplyMM(visionVP, 0, visionProjection, 0, visionView, 0);
    }

    private void updateSunMatrix() {
        float angle = (float) Math.toRadians(sunAngle);
        float sx = (float) Math.cos(angle) * 0.68f;
        float sy = 0.72f;
        float sz = (float) Math.sin(angle) * 0.68f;
        float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sx /= length;
        sy /= length;
        sz /= length;

        float centerX = 0f;
        float centerY = 2.0f;
        float centerZ = 5.0f;
        Matrix.setLookAtM(sunView, 0,
            centerX + sx * 48f, centerY + sy * 48f, centerZ + sz * 48f,
            centerX, centerY, centerZ,
            0f, 1f, 0f);
        Matrix.orthoM(sunProjection, 0, -36f, 36f, -36f, 36f, 0.1f, 110f);
        Matrix.multiplyMM(sunVP, 0, sunProjection, 0, sunView, 0);
    }

    private void createDepthTarget(boolean vision) {
        int[] ids = new int[1];
        if (vision) {
            if (visionTexture != 0) GLES20.glDeleteTextures(1, new int[]{visionTexture}, 0);
            if (visionDepthBuffer != 0) GLES20.glDeleteRenderbuffers(1, new int[]{visionDepthBuffer}, 0);
            if (visionFbo != 0) GLES20.glDeleteFramebuffers(1, new int[]{visionFbo}, 0);
            GLES20.glGenTextures(1, ids, 0);
            visionTexture = ids[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, visionTexture);
        } else {
            if (sunTexture != 0) GLES20.glDeleteTextures(1, new int[]{sunTexture}, 0);
            if (sunDepthBuffer != 0) GLES20.glDeleteRenderbuffers(1, new int[]{sunDepthBuffer}, 0);
            if (sunFbo != 0) GLES20.glDeleteFramebuffers(1, new int[]{sunFbo}, 0);
            GLES20.glGenTextures(1, ids, 0);
            sunTexture = ids[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sunTexture);
        }

        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            MAP_SIZE, MAP_SIZE, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);

        GLES20.glGenRenderbuffers(1, ids, 0);
        int depthBuffer = ids[0];
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depthBuffer);
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER,
            GLES20.GL_DEPTH_COMPONENT16, MAP_SIZE, MAP_SIZE);

        GLES20.glGenFramebuffers(1, ids, 0);
        int fbo = ids[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo);
        int texture = vision ? visionTexture : sunTexture;
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texture, 0);
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER,
            GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depthBuffer);
        int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);

        if (vision) {
            visionDepthBuffer = depthBuffer;
            visionFbo = fbo;
        } else {
            sunDepthBuffer = depthBuffer;
            sunFbo = fbo;
        }
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Depth-map framebuffer incomplete: " + status);
        }
    }

    private void renderDepthMap(int framebuffer, float[] lightOrEyeVP, boolean includePlayer) {
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffer);
        GLES20.glViewport(0, 0, MAP_SIZE, MAP_SIZE);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDepthFunc(GLES20.GL_LESS);
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
        // (R,G) encodes depth=1.0 as (0,1).
        GLES20.glClearColor(0f, 1f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);

        GLES20.glUseProgram(depthProgram);
        GLES20.glEnableVertexAttribArray(depthPositionLoc);
        GLES20.glVertexAttribPointer(depthPositionLoc, 3, GLES20.GL_FLOAT, false, 0, cube);

        drawStaticOccluders(lightOrEyeVP);
        if (includePlayer) drawCharacterDepth(lightOrEyeVP);

        GLES20.glDisableVertexAttribArray(depthPositionLoc);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
    }

    /**
     * Geometry submitted to both visibility and sunlight depth passes.
     * Every occluding volume corresponds to an actual scene mesh. Roof
     * overhangs are never expanded into fictional full-height wall volumes.
     */
    private void drawStaticOccluders(float[] depthVP) {
        // Main building: the foundation, wall body, four columns and roof.
        drawDepthBox(depthVP, 0f, 0.12f, 0f, 5.45f, 0.24f, 5.45f);
        drawDepthBox(depthVP, 0f, 2.08f, 0f, 4.8f, 3.85f, 4.8f);
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                drawDepthBox(depthVP, sx * 2.34f, 2.05f, sz * 2.34f,
                    0.18f, 3.9f, 0.18f);
            }
        }
        drawDepthBox(depthVP, 0f, 4.08f, 0f, 5.15f, 0.28f, 5.15f);
        drawDepthBox(depthVP, 0f, 4.26f, 0f, 4.75f, 0.10f, 4.75f);

        // Test buildings: wall bodies and roof slabs are separate occluders.
        drawDepthBox(depthVP, -10f, 1.9f, 0f, 4f, 3.8f, 4f);
        drawDepthBox(depthVP, -10f, 3.92f, 0f, 4.35f, 0.24f, 4.35f);
        drawDepthBox(depthVP, 10f, 1.9f, 6f, 4f, 3.8f, 4f);
        drawDepthBox(depthVP, 10f, 3.92f, 6f, 4.35f, 0.24f, 4.35f);
        drawDepthBox(depthVP, -8f, 1.9f, 14f, 4f, 3.8f, 4f);
        drawDepthBox(depthVP, -8f, 3.92f, 14f, 4.35f, 0.24f, 4.35f);

        // Tree trunks and crowns are genuine occluders, not screen-space masks.
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawDepthBox(depthVP, tx, 0.75f, 5.7f, 0.28f, 1.5f, 0.28f);
            drawDepthBox(depthVP, tx, 1.85f, 5.7f, 1.45f, 1.65f, 1.45f);
            drawDepthBox(depthVP, tx + 0.18f, 2.55f, 5.7f, 1.0f, 1.0f, 1.0f);
        }
    }

    private void drawDepthBox(float[] depthVP, float px, float py, float pz,
                              float sx, float sy, float sz) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.scaleM(model, 0, sx, sy, sz);
        Matrix.multiplyMM(mvp, 0, depthVP, 0, model, 0);
        GLES20.glUniformMatrix4fv(depthMvpLoc, 1, false, mvp, 0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CUBE.length / 3);
    }

    private void drawCharacterDepth(float[] depthVP) {
        float bob = move == 0 ? 0f : (float) Math.abs(Math.sin(walk)) * 0.07f;
        float swing = move == 0 ? 0f : (float) Math.sin(walk) * 0.20f;
        drawDepthRotBox(depthVP, x, 0.94f + bob, z, 0.48f, 0.72f, 0.30f, heading);
        drawDepthRotBox(depthVP, x, 1.55f + bob, z, 0.43f, 0.43f, 0.43f, heading);
        drawDepthRotBox(depthVP, x - 0.14f, 0.36f + bob, z + swing, 0.16f, 0.55f, 0.18f, heading);
        drawDepthRotBox(depthVP, x + 0.14f, 0.36f + bob, z - swing, 0.16f, 0.55f, 0.18f, heading);
        drawDepthRotBox(depthVP, x - 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f, heading);
        drawDepthRotBox(depthVP, x + 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f, heading);
    }

    private void drawDepthRotBox(float[] depthVP, float px, float py, float pz,
                                 float sx, float sy, float sz, float angle) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.rotateM(model, 0, (float) Math.toDegrees(angle), 0f, 1f, 0f);
        Matrix.scaleM(model, 0, sx, sy, sz);
        Matrix.multiplyMM(mvp, 0, depthVP, 0, model, 0);
        GLES20.glUniformMatrix4fv(depthMvpLoc, 1, false, mvp, 0);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CUBE.length / 3);
    }

    private void beginColorPass() {
        GLES20.glUseProgram(colorProgram);
        GLES20.glEnableVertexAttribArray(positionLoc);
        GLES20.glEnableVertexAttribArray(normalLoc);
        GLES20.glVertexAttribPointer(positionLoc, 3, GLES20.GL_FLOAT, false, 0, cube);
        GLES20.glVertexAttribPointer(normalLoc, 3, GLES20.GL_FLOAT, false, 0, cubeNormals);

        GLES20.glUniformMatrix4fv(visionMatrixLoc, 1, false, visionVP, 0);
        GLES20.glUniformMatrix4fv(sunMatrixLoc, 1, false, sunVP, 0);
        GLES20.glUniform3f(eyeLoc, x, 1.45f, z);
        GLES20.glUniform2f(forwardLoc, (float) Math.sin(heading), (float) Math.cos(heading));

        float angle = (float) Math.toRadians(sunAngle);
        float sx = (float) Math.cos(angle) * 0.68f;
        float sy = 0.72f;
        float sz = (float) Math.sin(angle) * 0.68f;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        GLES20.glUniform3f(sunDirectionLoc, sx / len, sy / len, sz / len);

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, visionTexture);
        GLES20.glUniform1i(visionDepthLoc, 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sunTexture);
        GLES20.glUniform1i(sunDepthLoc, 1);
        GLES20.glUniform2f(visionTexelLoc, 1f / MAP_SIZE, 1f / MAP_SIZE);
        GLES20.glUniform2f(sunTexelLoc, 1f / MAP_SIZE, 1f / MAP_SIZE);
    }

    private void endColorPass() {
        GLES20.glDisableVertexAttribArray(positionLoc);
        GLES20.glDisableVertexAttribArray(normalLoc);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
    }

    private boolean hitsBuilding(float px, float pz) {
        if (circleHitsRectangle(px, pz, BUILDING_HALF, BUILDING_HALF, PLAYER_CLEARANCE)) return true;
        return circleHitsRectangle(px, pz, -12f, -2f, 0f, 2f, PLAYER_CLEARANCE)
            || circleHitsRectangle(px, pz, 8f, 12f, 4f, 8f, PLAYER_CLEARANCE)
            || circleHitsRectangle(px, pz, -10f, -6f, 12f, 16f, PLAYER_CLEARANCE);
    }

    private boolean circleHitsRectangle(float px, float pz, float halfX, float halfZ, float radius) {
        return circleHitsRectangle(px, pz, -halfX, halfX, -halfZ, halfZ, radius);
    }

    private boolean circleHitsRectangle(float px, float pz,
                                        float minX, float maxX, float minZ, float maxZ,
                                        float radius) {
        float closestX = Math.max(minX, Math.min(maxX, px));
        float closestZ = Math.max(minZ, Math.min(maxZ, pz));
        float dx = px - closestX;
        float dz = pz - closestZ;
        return dx * dx + dz * dz < radius * radius;
    }

    private void drawWorld() {
        // One ground mesh replaces more than two thousand per-frame tile draws.
        drawBox(0f, -0.28f, 0f, 80f, 0.45f, 80f, 0.34f, 0.58f, 0.37f);
        drawBox(0f, -0.015f, 0f, 13f, 0.08f, 13f, 0.68f, 0.66f, 0.59f);
        drawBox(0f, 0.035f, 0f, 12.88f, 0.025f, 12.88f, 0.75f, 0.73f, 0.66f);
    }

    private void drawTrees() {
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawBox(tx, 0.75f, 5.7f, 0.28f, 1.5f, 0.28f, 0.42f, 0.27f, 0.16f);
            drawBox(tx, 1.85f, 5.7f, 1.45f, 1.65f, 1.45f, 0.17f, 0.48f, 0.22f);
            drawBox(tx + 0.18f, 2.55f, 5.7f, 1.0f, 1.0f, 1.0f, 0.21f, 0.56f, 0.25f);
        }
    }

    private void drawBuilding() {
        drawBox(0, 0.12f, 0, 5.45f, 0.24f, 5.45f, 0.40f, 0.39f, 0.35f);
        drawBox(0, 2.08f, 0, 4.8f, 3.85f, 4.8f, 0.78f, 0.68f, 0.53f);

        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                drawBox(sx * 2.34f, 2.05f, sz * 2.34f,
                    0.18f, 3.9f, 0.18f, 0.88f, 0.79f, 0.63f);
            }
        }

        drawBox(0, 4.08f, 0, 5.15f, 0.28f, 5.15f, 0.34f, 0.36f, 0.38f);
        drawBox(0, 4.26f, 0, 4.75f, 0.10f, 4.75f, 0.49f, 0.48f, 0.43f);

        drawDoorFront(0, -2.435f, 0.95f, 0.70f, 1.9f, 0.30f, 0.19f, 0.13f);
        drawDoorFront(0, 2.435f, 0.95f, 0.70f, 1.9f, 0.22f, 0.28f, 0.34f);
        drawWindowFront(-1.25f, -2.445f, 2.55f);
        drawWindowFront(1.25f, -2.445f, 2.55f);
        drawWindowFront(-1.25f, 2.445f, 2.55f);
        drawWindowFront(1.25f, 2.445f, 2.55f);

        drawDoorSide(-2.435f, 0, 0.95f, 0.70f, 1.9f, 0.27f, 0.20f, 0.14f);
        drawDoorSide(2.435f, 0, 0.95f, 0.70f, 1.9f, 0.19f, 0.27f, 0.33f);
        drawWindowSide(-2.445f, -1.25f, 2.55f);
        drawWindowSide(-2.445f, 1.25f, 2.55f);
        drawWindowSide(2.445f, -1.25f, 2.55f);
        drawWindowSide(2.445f, 1.25f, 2.55f);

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

    private void drawTestBuildings() {
        drawTestBuilding(-10.0f, 0.0f, 4.0f, 3.8f, 0.48f, 0.57f, 0.66f);
        drawTestBuilding(10.0f, 6.0f, 4.0f, 3.8f, 0.68f, 0.48f, 0.37f);
        drawTestBuilding(-8.0f, 14.0f, 4.0f, 3.8f, 0.62f, 0.62f, 0.48f);
    }

    private void drawTestBuilding(float px, float pz, float sx, float height,
                                  float r, float g, float b) {
        drawBox(px, height * 0.5f, pz, sx, height, sx, r, g, b);
        drawBox(px, height + 0.12f, pz, sx + 0.35f, 0.24f, sx + 0.35f,
            r * 0.62f, g * 0.62f, b * 0.62f);
        drawBox(px, 1.45f, pz - sx * 0.501f, 0.95f, 1.25f, 0.08f, 0.22f, 0.48f, 0.58f);
        drawBox(px - 1.25f, 1.45f, pz - sx * 0.501f, 0.75f, 0.9f, 0.08f, 0.78f, 0.84f, 0.76f);
        drawBox(px + 1.25f, 1.45f, pz - sx * 0.501f, 0.75f, 0.9f, 0.08f, 0.78f, 0.84f, 0.76f);
    }

    private void drawCharacter() {
        float bob = move == 0 ? 0f : (float) Math.abs(Math.sin(walk)) * 0.07f;
        float swing = move == 0 ? 0f : (float) Math.sin(walk) * 0.20f;

        drawRotBox(x, 0.94f + bob, z, 0.48f, 0.72f, 0.30f,
            heading, 0.18f, 0.39f, 0.78f, true);
        drawRotBox(x, 1.55f + bob, z, 0.43f, 0.43f, 0.43f,
            heading, 0.91f, 0.72f, 0.52f, true);
        drawRotBox(x - 0.14f, 0.36f + bob, z + swing, 0.16f, 0.55f, 0.18f,
            heading, 0.16f, 0.20f, 0.28f, true);
        drawRotBox(x + 0.14f, 0.36f + bob, z - swing, 0.16f, 0.55f, 0.18f,
            heading, 0.16f, 0.20f, 0.28f, true);
        drawRotBox(x - 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f,
            heading, 0.84f, 0.61f, 0.43f, true);
        drawRotBox(x + 0.34f, 0.95f + bob, z, 0.15f, 0.63f, 0.16f,
            heading, 0.84f, 0.61f, 0.43f, true);
    }

    private void drawBox(float px, float py, float pz, float sx, float sy, float sz,
                         float r, float g, float b) {
        drawBox(px, py, pz, sx, sy, sz, r, g, b, false);
    }

    private void drawBox(float px, float py, float pz, float sx, float sy, float sz,
                         float r, float g, float b, boolean ignoreVision) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.scaleM(model, 0, sx, sy, sz);
        drawColorGeometry(sx, sy, sz, r, g, b, ignoreVision);
    }

    private void drawRotBox(float px, float py, float pz, float sx, float sy, float sz,
                            float angle, float r, float g, float b, boolean ignoreVision) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, px, py, pz);
        Matrix.rotateM(model, 0, (float) Math.toDegrees(angle), 0f, 1f, 0f);
        Matrix.scaleM(model, 0, sx, sy, sz);
        drawColorGeometry(sx, sy, sz, r, g, b, ignoreVision);
    }

    private void drawColorGeometry(float sx, float sy, float sz,
                                   float r, float g, float b, boolean ignoreVision) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(modelLoc, 1, false, model, 0);
        GLES20.glUniform3f(scaleLoc, sx, sy, sz);
        GLES20.glUniform4f(colorLoc, r, g, b, 1f);
        GLES20.glUniform1f(ignoreVisionLoc, ignoreVision ? 1f : 0f);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CUBE.length / 3);
    }

    void setSunAngle(float degrees) {
        sunAngle = ((degrees % 360f) + 360f) % 360f;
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
        int vertex = compileShader(GLES20.GL_VERTEX_SHADER, vertexSource);
        int fragment = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSource);
        int program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, vertex);
        GLES20.glAttachShader(program, fragment);
        GLES20.glLinkProgram(program);
        int[] status = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetProgramInfoLog(program);
            GLES20.glDeleteProgram(program);
            throw new RuntimeException("Shader link failed: " + log);
        }
        GLES20.glDeleteShader(vertex);
        GLES20.glDeleteShader(fragment);
        return program;
    }

    private int compileShader(int type, String source) {
        int shader = GLES20.glCreateShader(type);
        GLES20.glShaderSource(shader, source);
        GLES20.glCompileShader(shader);
        int[] status = new int[1];
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES20.glGetShaderInfoLog(shader);
            GLES20.glDeleteShader(shader);
            throw new RuntimeException("Shader compile failed: " + log);
        }
        return shader;
    }
}
