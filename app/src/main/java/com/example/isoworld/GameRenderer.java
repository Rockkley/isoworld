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
    private static final float PLAYER_CLEARANCE = 0.34f;
    private static final float LAMP0_X = 5.7f;
    private static final float LAMP0_Z = -3.8f;
    private static final float LAMP1_X = -5.8f;
    private static final float LAMP1_Z = 8.7f;
    private static final float STREET_SIDEWALK_Z = -8.0f;
    // Approximate solid footprints for the furniture along the promenade.
    private static final float[][] STREET_COLLIDERS = {
        {-5.4f, STREET_SIDEWALK_Z, 0.82f},
        {-10.3f, STREET_SIDEWALK_Z, 0.72f},
        {-7.6f, STREET_SIDEWALK_Z - 0.15f, 0.28f},
        {5.4f, STREET_SIDEWALK_Z, 0.82f},
        {10.3f, STREET_SIDEWALK_Z, 0.72f},
        {7.6f, STREET_SIDEWALK_Z - 0.15f, 0.28f},
        {15.5f, STREET_SIDEWALK_Z, 0.32f},
        {-15.5f, STREET_SIDEWALK_Z, 0.32f}
    };

    /**
     * One source of truth for a building's render dimensions, orientation,
     * collision footprint and shadow footprint. Rotation is expressed in degrees.
     */
    private static final class BuildingSpec {
        final float x, z, width, depth, height, rotationDegrees;
        final int roofStyle;
        final float r, g, b;

        BuildingSpec(float x, float z, float width, float depth, float height,
                     float rotationDegrees, int roofStyle, float r, float g, float b) {
            this.x = x;
            this.z = z;
            this.width = width;
            this.depth = depth;
            this.height = height;
            this.rotationDegrees = rotationDegrees;
            this.roofStyle = roofStyle;
            this.r = r;
            this.g = g;
            this.b = b;
        }
    }

    // Deliberately varied proportions, rotations and roof silhouettes.
    private static final BuildingSpec[] BUILDINGS = {
        new BuildingSpec(  0.0f,  0.0f, 4.8f, 4.1f, 3.25f,   0f, 1, 0.76f, 0.66f, 0.51f),
        new BuildingSpec(-10.0f,  0.0f, 3.8f, 4.3f, 2.95f,  18f, 0, 0.48f, 0.58f, 0.66f),
        new BuildingSpec( 10.0f,  6.0f, 4.5f, 3.8f, 4.05f, -16f, 2, 0.67f, 0.46f, 0.35f),
        new BuildingSpec( -8.0f, 14.0f, 4.4f, 3.8f, 3.35f,  12f, 1, 0.64f, 0.63f, 0.48f),
        new BuildingSpec( 10.0f,-12.0f, 3.6f, 4.0f, 2.85f,  34f, 3, 0.49f, 0.62f, 0.48f),
        new BuildingSpec( 18.0f, 14.0f, 4.7f, 4.2f, 3.75f, -28f, 0, 0.54f, 0.57f, 0.63f)
    };

    private float cameraYaw = 0f;
    private float heading = 0f;
    private float targetCameraYaw = 0f;
    private float targetHeading = 0f;
    private float x = 0f;
    private float z = -8.0f;
    private float walk = 0f;
    private boolean faceCamera = false;

    private int program, posLoc, normalLoc, shadowAlphaLoc, colorLoc, mvpLoc, modelLoc, eyeLoc, forwardLoc, buildingMinLoc, buildingMaxLoc, memoryLoc, memoryTexture, sunDirectionLoc, playerLoc, buildingLoc, shadowLoc, shadowPolygonLoc, shadowCenterLoc, shadowAxisLoc, shadowRadiiLoc;
    private int lamp0Loc, lamp1Loc, lampColorLoc, emissiveLoc, normalMatrixLoc;
    private int postProgram, sceneFbo, sceneTexture, sceneDepth, surfaceWidth, surfaceHeight;
    private FloatBuffer screenQuad;
    private boolean drawingShadow = false;
    private float shadowCenterX, shadowCenterZ, shadowAxisX, shadowAxisZ, shadowRadiusX, shadowRadiusZ;
    private boolean drawingPlayer = false;
    private boolean drawingBuilding = false;
    private boolean drawingEmissive = false;
    private volatile float sunAngle = 225f;
    private static final int MEMORY_SIZE = 256;
    private static final float MEMORY_WORLD_SIZE = 96.0f;
    private final byte[] explored = new byte[MEMORY_SIZE * MEMORY_SIZE];
    private ByteBuffer memoryBuffer;
    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] model = new float[16];
    private final float[] inverseModel = new float[16];
    private final float[] normalMatrix = new float[16];
    private int memoryScanRow = 0;
    private final float[] vp = new float[16];
    private final float[] mvp = new float[16];
    private long last = 0;
    private FloatBuffer cube;
    private FloatBuffer cubeNormals;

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

    private static final float[] CUBE_NORMALS = {
        0,0,1, 0,0,1, 0,0,1, 0,0,1, 0,0,1, 0,0,1,
        0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1, 0,0,-1,
        -1,0,0, -1,0,0, -1,0,0, -1,0,0, -1,0,0, -1,0,0,
        1,0,0, 1,0,0, 1,0,0, 1,0,0, 1,0,0, 1,0,0,
        0,1,0, 0,1,0, 0,1,0, 0,1,0, 0,1,0, 0,1,0,
        0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0, 0,-1,0
    };

    private static final String VS =
        "uniform mat4 uMVP; uniform mat4 uModel; uniform mat4 uNormalMatrix; attribute vec3 aPos; attribute vec3 aNormal; " +
        "attribute float aShadowAlpha; varying float vShadowAlpha; varying vec3 vWorldPos; varying vec3 vNormal; " +
        "void main(){ vec4 world=uModel*vec4(aPos,1.0); vWorldPos=world.xyz; vShadowAlpha=aShadowAlpha; " +
        "vNormal=normalize(mat3(uNormalMatrix)*aNormal); gl_Position=uMVP*vec4(aPos,1.0); }";
    private static final String POST_VS =
        "attribute vec2 aPosition; varying vec2 vUv; void main(){ vUv=aPosition*0.5+0.5; gl_Position=vec4(aPosition,0.0,1.0); }";
    private static final String POST_FS =
        "precision mediump float; uniform sampler2D uScene; uniform vec2 uTexel; varying vec2 vUv; " +
        "void main(){ vec4 c=texture2D(uScene,vUv); float r=smoothstep(0.12,0.92,c.a)*2.15; " +
        "vec2 d=uTexel*r; vec3 sum=c.rgb*0.24; " +
        "sum+=texture2D(uScene,vUv+vec2(d.x,0.0)).rgb*0.19; " +
        "sum+=texture2D(uScene,vUv-vec2(d.x,0.0)).rgb*0.19; " +
        "sum+=texture2D(uScene,vUv+vec2(0.0,d.y)).rgb*0.19; " +
        "sum+=texture2D(uScene,vUv-vec2(0.0,d.y)).rgb*0.19; " +
        "gl_FragColor=vec4(mix(c.rgb,sum,smoothstep(0.16,0.90,c.a)),1.0); }";
    private static final String FS =
        "precision mediump float; uniform vec4 uColor; " +
        "uniform vec3 uEye; uniform vec2 uForward; uniform vec3 uSunDirection; uniform float uPlayer; " +
        "uniform vec4 uLamp0; uniform vec4 uLamp1; uniform vec3 uLampColor; uniform float uEmissive; " +
        "uniform float uBuilding; uniform float uShadow; uniform float uShadowPolygon; " +
        "uniform vec2 uShadowCenter; uniform vec2 uShadowAxis; uniform vec2 uShadowRadii; " +
        "varying float vShadowAlpha; varying vec3 vWorldPos; varying vec3 vNormal; " +
        "vec3 pointLamp(vec4 lamp, vec3 n){ " +
        " vec3 delta=lamp.xyz-vWorldPos; float d=length(delta); " +
        " vec3 L=delta/max(d,0.001); float diffuse=0.28+0.72*max(dot(n,L),0.0); " +
        " float attenuation=1.0/(1.0+0.20*d+0.095*d*d); " +
        " vec3 fromLamp=-L; float downBeam=0.22+0.78*smoothstep(0.02,0.88,dot(fromLamp,vec3(0.0,-1.0,0.0))); " +
        " return uLampColor*(lamp.w*diffuse*attenuation*downBeam); } " +
        "void main(){ " +
        " if(uShadow>0.5){ vec2 d=vWorldPos.xz-uShadowCenter; " +
        "  float side=dot(d,vec2(uShadowAxis.y,-uShadowAxis.x))/uShadowRadii.x; " +
        "  float along=dot(d,uShadowAxis)/uShadowRadii.y; float radius=length(vec2(side,along)); " +
        "  float ellipseAlpha=(1.0-smoothstep(0.42,1.0,radius))*0.19; " +
        "  ellipseAlpha*=1.0-0.12*smoothstep(0.25,1.0,abs(along)); " +
        "  float alpha=mix(ellipseAlpha,vShadowAlpha*uColor.a,uShadowPolygon); " +
        "  gl_FragColor=vec4(0.055,0.070,0.060,alpha); return; } " +
        " vec3 N=normalize(vNormal); " +
        " float sunDiffuse=max(dot(N,normalize(uSunDirection)),0.0); " +
        " float skyFill=0.12+0.12*max(N.y,0.0); " +
        " float sunlight=0.32+0.70*sunDiffuse+skyFill; " +
        " vec3 color=uColor.rgb*sunlight + pointLamp(uLamp0,N) + pointLamp(uLamp1,N); " +
        " color=mix(color,uColor.rgb*1.65,uEmissive); " +
        " vec3 V=normalize(uEye-vWorldPos); float rim=pow(1.0-abs(dot(N,V)),3.0); " +
        " color+=vec3(0.022,0.028,0.034)*rim; " +
        " float distanceMask=clamp(length(vWorldPos-uEye)/36.0,0.0,1.0); " +
        " float visibility=1.0; " +
        " if(uBuilding<0.5 && uPlayer<0.5){ " +
        "  vec2 delta=vWorldPos.xz-uEye.xz; float dist=length(delta); " +
        "  float facing=dot(delta/max(dist,0.001),uForward); " +
        "  visibility=smoothstep(-0.42,0.10,facing)*(1.0-smoothstep(34.0,42.0,dist)); " +
        " } " +
        " gl_FragColor=vec4(color*visibility,distanceMask); }";

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 0f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        program = link(VS, FS);
        postProgram = link(POST_VS, POST_FS);
        screenQuad = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        screenQuad.put(new float[]{-1f,-1f, 1f,-1f, -1f,1f, 1f,1f}).position(0);
        posLoc = GLES20.glGetAttribLocation(program, "aPos");
        colorLoc = GLES20.glGetUniformLocation(program, "uColor");
        mvpLoc = GLES20.glGetUniformLocation(program, "uMVP");
        modelLoc = GLES20.glGetUniformLocation(program, "uModel");
        normalMatrixLoc = GLES20.glGetUniformLocation(program, "uNormalMatrix");
        eyeLoc = GLES20.glGetUniformLocation(program, "uEye");
        forwardLoc = GLES20.glGetUniformLocation(program, "uForward");
        buildingMinLoc = GLES20.glGetUniformLocation(program, "uBuildingMin");
        buildingMaxLoc = GLES20.glGetUniformLocation(program, "uBuildingMax");
        memoryLoc = GLES20.glGetUniformLocation(program, "uMemory");
        sunDirectionLoc = GLES20.glGetUniformLocation(program, "uSunDirection");
        playerLoc = GLES20.glGetUniformLocation(program, "uPlayer");
        buildingLoc = GLES20.glGetUniformLocation(program, "uBuilding");
        shadowLoc = GLES20.glGetUniformLocation(program, "uShadow");
        shadowCenterLoc = GLES20.glGetUniformLocation(program, "uShadowCenter");
        shadowAxisLoc = GLES20.glGetUniformLocation(program, "uShadowAxis");
        shadowRadiiLoc = GLES20.glGetUniformLocation(program, "uShadowRadii");
        lamp0Loc = GLES20.glGetUniformLocation(program, "uLamp0");
        lamp1Loc = GLES20.glGetUniformLocation(program, "uLamp1");
        lampColorLoc = GLES20.glGetUniformLocation(program, "uLampColor");
        emissiveLoc = GLES20.glGetUniformLocation(program, "uEmissive");
        normalLoc = GLES20.glGetAttribLocation(program, "aNormal");
        shadowAlphaLoc = GLES20.glGetAttribLocation(program, "aShadowAlpha");
        shadowPolygonLoc = GLES20.glGetUniformLocation(program, "uShadowPolygon");
        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        memoryTexture = tex[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memoryTexture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        memoryBuffer = ByteBuffer.allocateDirect(MEMORY_SIZE * MEMORY_SIZE).order(ByteOrder.nativeOrder());
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, MEMORY_SIZE, MEMORY_SIZE, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, memoryBuffer);

        cube = ByteBuffer.allocateDirect(CUBE.length * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer();
        cube.put(CUBE).position(0);
        cubeNormals = ByteBuffer.allocateDirect(CUBE_NORMALS.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        cubeNormals.put(CUBE_NORMALS).position(0);
        last = System.nanoTime();
    }

    @Override public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES20.glViewport(0, 0, width, height);
        createSceneTarget(width, height);
        float aspect = (float)width / (float)Math.max(1, height);
        // The world uses an orthographic camera, so this is the actual zoom control.
        // A smaller half-height brings the character roughly 28% closer on screen.
        float halfHeight = 7.8f;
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
            float dx = (float)Math.sin(heading) * speed * dt * direction;
            float dz = (float)Math.cos(heading) * speed * dt * direction;
            float previousX = x;
            float previousZ = z;
            moveWithCollision(dx, dz);
            // Drive the gait from actual distance travelled, not frame time.
            // This keeps the stride stable through frame-rate fluctuations and wall sliding.
            float travelled = (float)Math.sqrt((x - previousX) * (x - previousX)
                + (z - previousZ) * (z - previousZ));
            walk += travelled * 3.33f;
        } else walk = 0f;

        float distance = 9.5f, elevation = 10.5f;
        float cx = x - (float)Math.sin(cameraYaw) * distance;
        float cz = z - (float)Math.cos(cameraYaw) * distance;
        float frameShift = 5.0f;
        float upX = (float)Math.sin(cameraYaw) * 0.689f * frameShift;
        float upY = 0.724f * frameShift;
        float upZ = (float)Math.cos(cameraYaw) * 0.689f * frameShift;
        Matrix.setLookAtM(view, 0, cx + upX, elevation + upY, cz + upZ,
            x + upX, 0.65f + upY, z + upZ, 0, 1, 0);
        Matrix.multiplyMM(vp, 0, projection, 0, view, 0);

        updateExploredMemory();
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 0f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        drawWorld();
        drawSceneShadows();
        drawBuildings();
        drawStreetLamps();
        drawStreetFurniture();
        drawCharacter();

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glUseProgram(postProgram);
        int postPos = GLES20.glGetAttribLocation(postProgram, "aPosition");
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTexture);
        GLES20.glUniform1i(GLES20.glGetUniformLocation(postProgram, "uScene"), 0);
        GLES20.glUniform2f(GLES20.glGetUniformLocation(postProgram, "uTexel"),
            1f / Math.max(1, surfaceWidth), 1f / Math.max(1, surfaceHeight));
        GLES20.glEnableVertexAttribArray(postPos);
        GLES20.glVertexAttribPointer(postPos, 2, GLES20.GL_FLOAT, false, 0, screenQuad);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(postPos);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
    }

    private void createSceneTarget(int width, int height) {
        surfaceWidth = Math.max(1, width);
        surfaceHeight = Math.max(1, height);
        int[] ids = new int[1];
        if (sceneTexture != 0) GLES20.glDeleteTextures(1, new int[]{sceneTexture}, 0);
        if (sceneDepth != 0) GLES20.glDeleteRenderbuffers(1, new int[]{sceneDepth}, 0);
        if (sceneFbo != 0) GLES20.glDeleteFramebuffers(1, new int[]{sceneFbo}, 0);
        GLES20.glGenTextures(1, ids, 0); sceneTexture = ids[0];
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, sceneTexture);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, surfaceWidth, surfaceHeight,
            0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
        GLES20.glGenRenderbuffers(1, ids, 0); sceneDepth = ids[0];
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, sceneDepth);
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, surfaceWidth, surfaceHeight);
        GLES20.glGenFramebuffers(1, ids, 0); sceneFbo = ids[0];
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo);
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, sceneTexture, 0);
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT,
            GLES20.GL_RENDERBUFFER, sceneDepth);
        int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE)
            throw new RuntimeException("Scene framebuffer incomplete: " + status);
    }

    /**
     * Sweep movement in short increments and resolve the two axes separately.
     * This prevents tunnelling at high frame times and allows wall sliding.
     */
    private void moveWithCollision(float dx, float dz) {
        int steps = Math.max(1, (int)Math.ceil(Math.max(Math.abs(dx), Math.abs(dz)) / 0.075f));
        float stepX = dx / steps;
        float stepZ = dz / steps;
        for (int i = 0; i < steps; i++) {
            if (!hitsBuilding(x + stepX, z)) x += stepX;
            if (!hitsBuilding(x, z + stepZ)) z += stepZ;
        }
    }

    private boolean hitsBuilding(float px, float pz) {
        float radius = PLAYER_CLEARANCE;
        for (BuildingSpec b : BUILDINGS) {
            float angle = (float)Math.toRadians(b.rotationDegrees);
            float c = (float)Math.cos(angle);
            float sn = (float)Math.sin(angle);
            float dx = px - b.x;
            float dz = pz - b.z;
            // Transform the player point into the building's local coordinate system.
            float lx = c * dx + sn * dz;
            float lz = -sn * dx + c * dz;
            float closestX = clamp(lx, -b.width * 0.5f - 0.12f, b.width * 0.5f + 0.12f);
            float closestZ = clamp(lz, -b.depth * 0.5f - 0.12f, b.depth * 0.5f + 0.12f);
            float ox = lx - closestX;
            float oz = lz - closestZ;
            if (ox * ox + oz * oz < radius * radius) return true;
        }

        // Tree trunks and street-lamp posts are also solid.
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            if (circleOverlaps(px, pz, i * 4.8f, 5.7f, 0.20f)) return true;
        }
        if (circleOverlaps(px, pz, LAMP0_X, LAMP0_Z, 0.16f)
                || circleOverlaps(px, pz, LAMP1_X, LAMP1_Z, 0.16f)) return true;
        for (float[] obstacle : STREET_COLLIDERS) {
            if (circleOverlaps(px, pz, obstacle[0], obstacle[1], obstacle[2])) return true;
        }
        return false;
    }

    private boolean circleOverlaps(float px, float pz, float cx, float cz, float obstacleRadius) {
        float dx = px - cx;
        float dz = pz - cz;
        float radius = PLAYER_CLEARANCE + obstacleRadius;
        return dx * dx + dz * dz < radius * radius;
    }

    private float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private void drawWorld() {
        // One large ground mesh replaces thousands of individual grass cubes.
        // The paved square remains tiled, but uses one draw per tile.
        drawBox(0f, -0.28f, 0f, 96f, 0.45f, 96f, 0.34f, 0.58f, 0.37f);
        drawBox(0f, -0.015f, 0f, 13.0f, 0.08f, 13.0f, 0.68f, 0.66f, 0.59f);

        // A broad paved promenade connects the starting point to the central square.
        // Its raised outer curb makes the pavement read as a deliberate city walkway.
        drawBox(0f, -0.005f, STREET_SIDEWALK_Z, 52.0f, 0.12f, 4.5f,
            0.64f, 0.63f, 0.57f);
        drawBox(0f, 0.045f, STREET_SIDEWALK_Z - 2.30f, 52.0f, 0.18f, 0.22f,
            0.43f, 0.43f, 0.41f);
        for (int gx = -6; gx <= 6; gx++) {
            for (int gz = -6; gz <= 6; gz++) {
                drawBox(gx, 0.035f, gz, 0.96f, 0.025f, 0.96f,
                    0.75f, 0.73f, 0.66f);
            }
        }

        // Low-poly trees with trunks and layered crowns.
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawBox(tx, 0.75f, 5.7f, 0.22f, 1.5f, 0.22f, 0.39f, 0.25f, 0.15f);
            drawBox(tx, 1.85f, 5.7f, 1.35f, 1.45f, 1.35f, 0.16f, 0.44f, 0.20f);
            drawBox(tx + 0.12f, 2.48f, 5.7f, 0.92f, 0.94f, 0.92f, 0.20f, 0.52f, 0.24f);
        }
    }

    private void drawSceneShadows() {
        float angle = (float)Math.toRadians(sunAngle);
        float dirX = -(float)Math.cos(angle);
        float dirZ = -(float)Math.sin(angle);
        float horizontal = 0.68f;
        float vertical = 0.72f;
        for (BuildingSpec b : BUILDINGS) {
            float roofExtra = b.roofStyle == 1 ? Math.min(b.width, b.depth) * 0.20f : 0.28f;
            drawBuildingShadow(b.x, b.z, b.width * 0.5f + 0.12f,
                b.depth * 0.5f + 0.12f, b.height + roofExtra, b.rotationDegrees,
                dirX, dirZ, horizontal, vertical);
        }
        drawShadow(LAMP0_X, LAMP0_Z, 0.20f, 0.20f, 3.15f, dirX, dirZ, horizontal, vertical);
        drawShadow(LAMP1_X, LAMP1_Z, 0.20f, 0.20f, 3.15f, dirX, dirZ, horizontal, vertical);
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawShadow(tx, 5.7f, 1.55f, 1.55f, 3.35f, dirX, dirZ, horizontal, vertical);
        }
    }

    private void drawBuildingShadow(float cx, float cz, float halfX, float halfZ, float height,
                                    float rotationDegrees, float dirX, float dirZ,
                                    float horizontal, float vertical) {
        float len = height * horizontal / Math.max(vertical, 0.01f);
        float mag = (float)Math.sqrt(dirX * dirX + dirZ * dirZ);
        float ox = dirX / Math.max(mag, 0.001f) * len;
        float oz = dirZ / Math.max(mag, 0.001f) * len;
        float a = (float)Math.toRadians(rotationDegrees);
        float c = (float)Math.cos(a);
        float sn = (float)Math.sin(a);
        float[][] local = {
            {-halfX,-halfZ},{halfX,-halfZ},{halfX,halfZ},{-halfX,halfZ}
        };
        float[][] p = new float[8][2];
        for (int i = 0; i < 4; i++) {
            float wx = cx + c * local[i][0] - sn * local[i][1];
            float wz = cz + sn * local[i][0] + c * local[i][1];
            p[i][0] = wx;
            p[i][1] = wz;
            p[i + 4][0] = wx + ox;
            p[i + 4][1] = wz + oz;
        }
        float[][] hull = convexHull(p);
        if (hull.length < 3) return;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        drawingShadow = true;
        drawShadowHull(hull, 1.30f, 0.025f);
        drawShadowHull(hull, 1.20f, 0.035f);
        drawShadowHull(hull, 1.11f, 0.045f);
        drawShadowHull(hull, 1.045f, 0.055f);
        drawShadowHull(hull, 1.0f, 0.065f);
        drawingShadow = false;
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private float[][] convexHull(float[][] points) {
        for (int i=1;i<points.length;i++) {
            float[] v=points[i]; int j=i-1;
            while(j>=0 && (points[j][0]>v[0] || (points[j][0]==v[0] && points[j][1]>v[1]))) {
                points[j+1]=points[j]; j--;
            }
            points[j+1]=v;
        }
        float[][] h=new float[points.length*2][2]; int k=0;
        for(int i=0;i<points.length;i++) {
            while(k>=2 && cross(h[k-2],h[k-1],points[i])<=0f) k--;
            h[k++]=points[i];
        }
        int lower=k;
        for(int i=points.length-2;i>=0;i--) {
            while(k>lower && cross(h[k-2],h[k-1],points[i])<=0f) k--;
            h[k++]=points[i];
        }
        if(k>1) k--;
        float[][] out=new float[k][2];
        for(int i=0;i<k;i++) out[i]=h[i];
        return out;
    }

    private float cross(float[] o,float[] a,float[] b) {
        return (a[0]-o[0])*(b[1]-o[1])-(a[1]-o[1])*(b[0]-o[0]);
    }

    private void drawShadowHull(float[][] hull,float scale,float alpha) {
        int n=hull.length; float cx=0f,cz=0f;
        for(int i=0;i<n;i++){cx+=hull[i][0];cz+=hull[i][1];}
        cx/=n; cz/=n;
        float[] tri=new float[(n-2)*9], triN=new float[(n-2)*9], triA=new float[(n-2)*3];
        int t=0;
        for(int i=1;i<n-1;i++) {
            int[] ids={0,i,i+1};
            for(int id:ids) {
                tri[t]=cx+(hull[id][0]-cx)*scale;
                tri[t+1]=0.064f;
                tri[t+2]=cz+(hull[id][1]-cz)*scale;
                triN[t]=0f;triN[t+1]=1f;triN[t+2]=0f;
                triA[t/3]=alpha; t+=3;
            }
        }
        FloatBuffer vb=ByteBuffer.allocateDirect(tri.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        FloatBuffer nb=ByteBuffer.allocateDirect(triN.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        FloatBuffer ab=ByteBuffer.allocateDirect(triA.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vb.put(tri).position(0);nb.put(triN).position(0);ab.put(triA).position(0);
        Matrix.setIdentityM(model,0);Matrix.multiplyMM(mvp,0,vp,0,model,0);
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(mvpLoc,1,false,mvp,0);
        GLES20.glUniformMatrix4fv(modelLoc,1,false,model,0);
        GLES20.glUniform3f(eyeLoc,x,1.45f,z);
        GLES20.glUniform2f(forwardLoc,(float)Math.sin(heading),(float)Math.cos(heading));
        GLES20.glUniform4f(colorLoc,0.025f,0.032f,0.040f,1f);
        GLES20.glUniform1f(shadowLoc,1f);GLES20.glUniform1f(shadowPolygonLoc,1f);GLES20.glUniform1i(memoryLoc,0);GLES20.glUniform1f(playerLoc,0f);
        GLES20.glUniform2f(shadowCenterLoc,0f,0f);GLES20.glUniform2f(shadowAxisLoc,0f,1f);
        GLES20.glUniform2f(shadowRadiiLoc,1f,1f);
        float a=(float)Math.toRadians(sunAngle);
        GLES20.glUniform3f(sunDirectionLoc,(float)Math.cos(a)*0.68f,0.72f,(float)Math.sin(a)*0.68f);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glBindTexture(GLES20.GL_TEXTURE_2D,memoryTexture);
        GLES20.glEnableVertexAttribArray(posLoc);GLES20.glVertexAttribPointer(posLoc,3,GLES20.GL_FLOAT,false,0,vb);
        GLES20.glEnableVertexAttribArray(normalLoc);GLES20.glVertexAttribPointer(normalLoc,3,GLES20.GL_FLOAT,false,0,nb);
        GLES20.glEnableVertexAttribArray(shadowAlphaLoc);GLES20.glVertexAttribPointer(shadowAlphaLoc,1,GLES20.GL_FLOAT,false,0,ab);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES,0,tri.length/3);
        GLES20.glDisableVertexAttribArray(shadowAlphaLoc);GLES20.glDisableVertexAttribArray(posLoc);GLES20.glDisableVertexAttribArray(normalLoc);
    }

    private void drawShadow(float px, float pz, float width, float depth, float height,
                            float dirX, float dirZ, float horizontal, float vertical) {
        // A single soft elliptical penumbra replaces the old hard-edged box.
        // Its axis and reach follow the sun; the fragment shader feathers every edge.
        float length = height * horizontal / vertical;
        float axisLength = (float)Math.sqrt(dirX * dirX + dirZ * dirZ);
        float ax = dirX / Math.max(axisLength, 0.001f);
        float az = dirZ / Math.max(axisLength, 0.001f);
        shadowCenterX = px + ax * length * 0.52f;
        shadowCenterZ = pz + az * length * 0.52f;
        shadowAxisX = ax;
        shadowAxisZ = az;
        shadowRadiusX = Math.max(width * 0.66f, 0.42f);
        shadowRadiusZ = Math.max((depth + length) * 0.53f, 0.65f);

        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, shadowCenterX, 0.065f, shadowCenterZ);
        Matrix.rotateM(model, 0, (float)Math.toDegrees(Math.atan2(ax, az)), 0f, 1f, 0f);
        Matrix.scaleM(model, 0, shadowRadiusX * 2.0f, 0.018f, shadowRadiusZ * 2.0f);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glDepthMask(false);
        drawingShadow = true;
        draw(0.035f, 0.045f, 0.052f, 1f);
        drawingShadow = false;
        GLES20.glDepthMask(true);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    private void drawBuildings() {
        for (BuildingSpec building : BUILDINGS) drawBuilding(building);
    }

    private void drawBuilding(BuildingSpec b) {
        drawingBuilding = true;
        float w = b.width;
        float d = b.depth;
        float h = b.height;
        float trim = 0.88f;
        float baseR = b.r * 0.72f;
        float baseG = b.g * 0.72f;
        float baseB = b.b * 0.72f;

        // Foundation, walls and corner quoins are aligned to the collider.
        drawBuildingBox(b, 0f, 0.13f, 0f, w + 0.24f, 0.26f, d + 0.24f,
            0.37f, 0.36f, 0.35f);
        drawBuildingBox(b, 0f, h * 0.5f + 0.16f, 0f, w, h,
            d, b.r, b.g, b.b);

        float corner = 0.10f;
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                drawBuildingBox(b, sx * (w * 0.5f - corner * 0.5f),
                    h * 0.5f + 0.16f, sz * (d * 0.5f - corner * 0.5f),
                    corner, h + 0.02f, corner, trim, trim * 0.94f, trim * 0.82f);
            }
        }

        // A narrow horizontal belt gives taller homes a readable floor break.
        if (h > 3.55f) {
            drawBuildingBox(b, 0f, 2.35f, 0f, w + 0.07f, 0.10f, d + 0.07f,
                baseR * 0.92f, baseG * 0.92f, baseB * 0.92f);
        }

        if (b.roofStyle == 1) {
            // Gable roof: two pitched slabs meet at a ridge and extend beyond the walls.
            float rise = Math.min(w, d) * 0.22f;
            float halfRun = w * 0.5f + 0.22f;
            float slopeLength = (float)Math.sqrt(halfRun * halfRun + rise * rise);
            float pitch = (float)Math.toDegrees(Math.atan2(rise, halfRun));
            drawBuildingPart(b, -w * 0.25f, h + rise * 0.5f + 0.16f, 0f,
                slopeLength, 0.18f, d + 0.34f, 0f, pitch, 0.38f, 0.32f, 0.27f);
            drawBuildingPart(b, w * 0.25f, h + rise * 0.5f + 0.16f, 0f,
                slopeLength, 0.18f, d + 0.34f, 0f, -pitch, 0.38f, 0.32f, 0.27f);
            drawBuildingBox(b, 0f, h + rise + 0.16f, 0f,
                0.18f, 0.16f, d + 0.40f, 0.31f, 0.27f, 0.23f);
        } else if (b.roofStyle == 2) {
            // Hip-inspired roof cap with a deep eave and a raised central crown.
            drawBuildingBox(b, 0f, h + 0.20f, 0f, w + 0.42f, 0.30f,
                d + 0.42f, 0.32f, 0.25f, 0.22f);
            drawBuildingBox(b, 0f, h + 0.43f, 0f, w * 0.72f, 0.20f,
                d * 0.72f, 0.41f, 0.31f, 0.26f);
            drawBuildingBox(b, 0f, h + 0.57f, 0f, w * 0.54f, 0.10f,
                d * 0.54f, 0.49f, 0.37f, 0.29f);
        } else if (b.roofStyle == 3) {
            // Asymmetric mono-pitch roof makes this house visibly different.
            drawBuildingPart(b, 0f, h + 0.22f, 0f, w + 0.38f, 0.20f,
                d + 0.34f, 0f, -9.0f, 0.31f, 0.38f, 0.30f);
            drawBuildingBox(b, -w * 0.38f, h + 0.40f, 0f, 0.14f, 0.25f,
                d + 0.36f, 0.36f, 0.42f, 0.33f);
        } else {
            // Flat roof with a parapet and visible roof edge.
            drawBuildingBox(b, 0f, h + 0.12f, 0f, w + 0.38f, 0.24f,
                d + 0.38f, 0.35f, 0.38f, 0.39f);
            drawBuildingBox(b, 0f, h + 0.28f, 0f, w + 0.12f, 0.10f,
                d + 0.12f, 0.48f, 0.47f, 0.42f);
            drawBuildingBox(b, 0f, h + 0.42f, -d * 0.18f, w * 0.48f,
                0.18f, d * 0.30f, 0.42f, 0.42f, 0.39f);
        }

        // Front entrance: a recessed dark door, stone frame, transom and handle.
        float doorHeight = Math.min(1.88f, h * 0.67f);
        float doorWidth = Math.min(0.86f, w * 0.24f);
        float front = -d * 0.5f - 0.055f;
        drawBuildingBox(b, 0f, doorHeight * 0.5f, front,
            doorWidth + 0.18f, doorHeight + 0.12f, 0.10f,
            0.86f, 0.78f, 0.63f);
        drawBuildingBox(b, 0f, doorHeight * 0.5f, front - 0.065f,
            doorWidth, doorHeight, 0.045f, 0.22f, 0.15f, 0.11f);
        drawBuildingBox(b, 0f, doorHeight + 0.12f, front - 0.02f,
            doorWidth + 0.24f, 0.12f, 0.16f, 0.91f, 0.82f, 0.68f);
        drawBuildingBox(b, doorWidth * 0.31f, 0.91f, front - 0.095f,
            0.055f, 0.08f, 0.035f, 0.91f, 0.70f, 0.30f);

        // Windows on all four facades; frames, glazing, mullions and sills are separate solids.
        float windowY = h > 3.65f ? 2.35f : Math.min(1.95f, h * 0.63f);
        float windowWidth = Math.min(0.76f, w * 0.22f);
        drawBuildingWindowFront(b, -w * 0.27f, windowY, -1f, windowWidth);
        drawBuildingWindowFront(b,  w * 0.27f, windowY, -1f, windowWidth);
        drawBuildingWindowFront(b, -w * 0.27f, windowY,  1f, windowWidth);
        drawBuildingWindowFront(b,  w * 0.27f, windowY,  1f, windowWidth);
        drawBuildingWindowSide(b, -1f, -d * 0.25f, windowY, windowWidth);
        drawBuildingWindowSide(b, -1f,  d * 0.25f, windowY, windowWidth);
        drawBuildingWindowSide(b,  1f, -d * 0.25f, windowY, windowWidth);
        drawBuildingWindowSide(b,  1f,  d * 0.25f, windowY, windowWidth);

        if (h > 3.65f) {
            float upperY = h - 0.82f;
            drawBuildingWindowFront(b, -w * 0.25f, upperY, -1f, windowWidth * 0.88f);
            drawBuildingWindowFront(b,  w * 0.25f, upperY, -1f, windowWidth * 0.88f);
            drawBuildingWindowSide(b, 1f, 0f, upperY, windowWidth * 0.88f);
        }

        if (b.roofStyle == 2) {
            // Shallow canopy and two supports create a porch/storefront silhouette.
            drawBuildingBox(b, 0f, 2.15f, front - 0.30f, w * 0.74f, 0.12f,
                0.65f, 0.30f, 0.34f, 0.35f);
            drawBuildingBox(b, -w * 0.34f, 1.08f, front - 0.30f,
                0.09f, 2.05f, 0.09f, 0.80f, 0.72f, 0.61f);
            drawBuildingBox(b,  w * 0.34f, 1.08f, front - 0.30f,
                0.09f, 2.05f, 0.09f, 0.80f, 0.72f, 0.61f);
            // Contrasting fascia and inset stripe make this facade read as a shopfront.
            drawBuildingBox(b, 0f, 2.48f, front - 0.34f,
                w * 0.58f, 0.40f, 0.14f, 0.12f, 0.29f, 0.34f);
            drawBuildingBox(b, 0f, 2.48f, front - 0.425f,
                w * 0.42f, 0.075f, 0.035f, 0.93f, 0.69f, 0.30f);
        }

        drawingBuilding = false;
    }

    private void drawBuildingBox(BuildingSpec b, float lx, float ly, float lz,
                                 float sx, float sy, float sz,
                                 float r, float g, float blue) {
        drawBuildingPart(b, lx, ly, lz, sx, sy, sz, 0f, 0f, r, g, blue);
    }

    private void drawBuildingPart(BuildingSpec b, float lx, float ly, float lz,
                                  float sx, float sy, float sz,
                                  float rotateY, float tiltZ,
                                  float r, float g, float blue) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, b.x, 0f, b.z);
        Matrix.rotateM(model, 0, b.rotationDegrees, 0f, 1f, 0f);
        Matrix.translateM(model, 0, lx, ly, lz);
        if (rotateY != 0f) Matrix.rotateM(model, 0, rotateY, 0f, 1f, 0f);
        if (tiltZ != 0f) Matrix.rotateM(model, 0, tiltZ, 0f, 0f, 1f);
        Matrix.scaleM(model, 0, sx, sy, sz);
        draw(r, g, blue);
    }

    private void drawBuildingWindowFront(BuildingSpec b, float lx, float y,
                                         float face, float width) {
        float z = face * (b.depth * 0.5f + 0.045f);
        float glassZ = face * (b.depth * 0.5f + 0.105f);
        drawBuildingBox(b, lx, y, z, width + 0.14f, 0.98f, 0.09f,
            0.91f, 0.83f, 0.67f);
        drawBuildingBox(b, lx, y, glassZ, width, 0.80f, 0.035f,
            0.20f, 0.43f, 0.52f);
        drawBuildingBox(b, lx, y, glassZ + face * 0.025f, 0.045f, 0.80f,
            0.025f, 0.88f, 0.83f, 0.70f);
        drawBuildingBox(b, lx, y, glassZ + face * 0.025f, width, 0.045f,
            0.025f, 0.88f, 0.83f, 0.70f);
        drawBuildingBox(b, lx, y - 0.51f, glassZ, width + 0.20f, 0.09f,
            0.15f, 0.78f, 0.72f, 0.60f);
    }

    private void drawBuildingWindowSide(BuildingSpec b, float side, float lz,
                                        float y, float width) {
        float xFace = side * (b.width * 0.5f + 0.045f);
        float xGlass = side * (b.width * 0.5f + 0.105f);
        float rotateY = -side * 90f;
        drawBuildingPart(b, xFace, y, lz, 0.09f, 0.98f, width + 0.14f,
            rotateY, 0f, 0.91f, 0.83f, 0.67f);
        drawBuildingPart(b, xGlass, y, lz, 0.035f, 0.80f, width,
            rotateY, 0f, 0.20f, 0.43f, 0.52f);
        drawBuildingPart(b, xGlass + side * 0.025f, y, lz, 0.025f, 0.80f,
            0.045f, rotateY, 0f, 0.88f, 0.83f, 0.70f);
        drawBuildingPart(b, xGlass + side * 0.025f, y, lz, 0.025f, 0.045f,
            width, rotateY, 0f, 0.88f, 0.83f, 0.70f);
        drawBuildingPart(b, xFace, y - 0.51f, lz, 0.15f, 0.09f,
            width + 0.20f, rotateY, 0f, 0.78f, 0.72f, 0.60f);
    }

    private void drawStreetLamps() {
        drawStreetLamp(LAMP0_X, LAMP0_Z);
        drawStreetLamp(LAMP1_X, LAMP1_Z);
    }

    private void drawStreetLamp(float x, float z) {
        drawingBuilding = true;
        // Anchored plinth, faceted metal post, curved-looking arm and lantern cage.
        drawBox(x, 0.15f, z, 0.34f, 0.30f, 0.34f, 0.16f, 0.19f, 0.21f);
        drawBox(x, 1.62f, z, 0.12f, 2.92f, 0.12f, 0.19f, 0.22f, 0.23f);
        drawBox(x, 2.98f, z, 0.19f, 0.14f, 0.19f, 0.28f, 0.31f, 0.31f);
        drawRotBox(x + 0.34f, 3.02f, z, 0.78f, 0.10f, 0.12f,
            0f, 0.20f, 0.23f, 0.24f);
        drawBox(x + 0.72f, 2.93f, z, 0.46f, 0.30f, 0.40f,
            0.20f, 0.25f, 0.27f);
        drawBox(x + 0.72f, 2.91f, z - 0.205f, 0.30f, 0.20f, 0.025f,
            0.91f, 0.72f, 0.43f);
        drawBox(x + 0.72f, 2.91f, z + 0.205f, 0.30f, 0.20f, 0.025f,
            0.91f, 0.72f, 0.43f);
        drawBox(x + 0.72f, 2.91f, z, 0.30f, 0.20f, 0.30f,
            0.98f, 0.78f, 0.48f);
        drawingEmissive = true;
        drawBox(x + 0.72f, 2.76f, z, 0.20f, 0.08f, 0.20f,
            1.0f, 0.77f, 0.42f);
        drawingEmissive = false;
        drawBox(x + 0.72f, 3.13f, z, 0.56f, 0.10f, 0.50f,
            0.15f, 0.18f, 0.20f);
        drawBox(x + 0.72f, 3.22f, z, 0.17f, 0.08f, 0.17f,
            0.31f, 0.34f, 0.34f);
        drawBox(x + 0.72f, 2.73f, z, 0.40f, 0.06f, 0.42f,
            0.14f, 0.17f, 0.18f);
        drawingBuilding = false;
    }

    private void drawStreetFurniture() {
        drawingBuilding = true;

        // Two seating pockets, with simple metal supports and warm timber slats.
        drawBench(-5.4f, STREET_SIDEWALK_Z);
        drawBench(5.4f, STREET_SIDEWALK_Z);

        // Raised flower beds add colour and break up the long pavement edge.
        drawFlowerPlanter(-10.3f, STREET_SIDEWALK_Z);
        drawFlowerPlanter(10.3f, STREET_SIDEWALK_Z);

        // Public bins sit beside the benches rather than in the walking line.
        drawTrashBin(-7.6f, STREET_SIDEWALK_Z - 0.15f);
        drawTrashBin(7.6f, STREET_SIDEWALK_Z - 0.15f);

        // Freestanding wayfinding boards and a smaller marker create a readable street edge.
        drawStreetSign(15.5f, STREET_SIDEWALK_Z);
        drawStreetSign(-15.5f, STREET_SIDEWALK_Z);

        drawingBuilding = false;
    }

    private void drawBench(float x, float z) {
        // Seat and backrest are timber; the two dark blocks form the metal frame.
        drawBox(x, 0.57f, z, 1.72f, 0.15f, 0.48f, 0.48f, 0.29f, 0.17f);
        drawBox(x, 0.96f, z + 0.19f, 1.72f, 0.68f, 0.13f, 0.43f, 0.25f, 0.15f);
        drawBox(x - 0.62f, 0.31f, z, 0.13f, 0.52f, 0.15f, 0.17f, 0.20f, 0.21f);
        drawBox(x + 0.62f, 0.31f, z, 0.13f, 0.52f, 0.15f, 0.17f, 0.20f, 0.21f);
    }

    private void drawFlowerPlanter(float x, float z) {
        drawBox(x, 0.34f, z, 1.55f, 0.58f, 1.02f, 0.47f, 0.48f, 0.44f);
        drawBox(x, 0.66f, z, 1.34f, 0.08f, 0.82f, 0.24f, 0.20f, 0.14f);
        drawBox(x - 0.32f, 0.84f, z, 0.62f, 0.32f, 0.62f, 0.16f, 0.43f, 0.20f);
        drawBox(x + 0.34f, 0.85f, z + 0.05f, 0.58f, 0.34f, 0.60f, 0.20f, 0.50f, 0.23f);
        drawBox(x, 0.91f, z - 0.27f, 0.18f, 0.17f, 0.18f, 0.83f, 0.29f, 0.35f);
    }

    private void drawTrashBin(float x, float z) {
        drawBox(x, 0.43f, z, 0.43f, 0.76f, 0.43f, 0.20f, 0.27f, 0.27f);
        drawBox(x, 0.84f, z, 0.52f, 0.11f, 0.52f, 0.13f, 0.18f, 0.19f);
        drawBox(x, 0.53f, z - 0.22f, 0.27f, 0.10f, 0.035f, 0.08f, 0.11f, 0.11f);
    }

    private void drawStreetSign(float x, float z) {
        drawBox(x, 1.08f, z, 0.09f, 2.12f, 0.09f, 0.19f, 0.22f, 0.22f);
        drawBox(x, 2.00f, z, 1.48f, 0.72f, 0.16f, 0.12f, 0.27f, 0.31f);
        drawBox(x, 2.00f, z - 0.095f, 1.25f, 0.48f, 0.035f, 0.86f, 0.78f, 0.60f);
        drawBox(x - 0.35f, 2.00f, z - 0.12f, 0.17f, 0.18f, 0.025f, 0.19f, 0.49f, 0.43f);
        drawBox(x + 0.16f, 2.00f, z - 0.12f, 0.38f, 0.07f, 0.025f, 0.72f, 0.33f, 0.20f);
    }

    private void updateExploredMemory() {
        // Remember the forward 180-degree view cone. Scan 16 rows per frame
        // to spread line-of-sight work over time and avoid CPU spikes.
        float fx = (float)Math.sin(heading);
        float fz = (float)Math.cos(heading);
        float half = MEMORY_WORLD_SIZE * 0.5f;
        for (int row = 0; row < 16; row++) {
            int iz = memoryScanRow;
            float wz = -half + (iz + 0.5f) * MEMORY_WORLD_SIZE / MEMORY_SIZE;
            for (int ix = 0; ix < MEMORY_SIZE; ix++) {
                int index = iz * MEMORY_SIZE + ix;
                if (explored[index] != 0) continue;
                float wx = -half + (ix + 0.5f) * MEMORY_WORLD_SIZE / MEMORY_SIZE;
                float dx = wx - x;
                float dz = wz - z;
                float dist2 = dx * dx + dz * dz;
                if (dist2 > 34.0f * 34.0f) continue;
                float facing = (dx * fx + dz * fz) / (float)Math.sqrt(Math.max(dist2, 0.0001f));
                if (facing < 0.10f) continue;
                if (blockedByBuilding(x, z, wx, wz) || blockedByTree(x, z, wx, wz)) continue;
                explored[index] = (byte)255;
            }
            memoryScanRow = (memoryScanRow + 1) % MEMORY_SIZE;
        }
        memoryBuffer.clear();
        memoryBuffer.put(explored).position(0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memoryTexture);
        GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, MEMORY_SIZE, MEMORY_SIZE,
            GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, memoryBuffer);
    }

    private boolean blockedByTree(float ox, float oz, float tx, float tz) {
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float treeX = i * 4.8f;
            if (segmentHitsBox(ox, 1.45f, oz, tx, 1.0f, tz,
                treeX - 0.78f, 0.0f, 4.92f, treeX + 0.78f, 3.35f, 6.48f)) return true;
        }
        return false;
    }

    private boolean blockedByBuilding(float ox, float oz, float tx, float tz) {
        for (BuildingSpec b : BUILDINGS) {
            if (segmentHitsBuilding(ox, oz, tx, tz, b)) return true;
        }
        return false;
    }

    private boolean segmentHitsBuilding(float ox, float oz, float tx, float tz,
                                        BuildingSpec b) {
        float angle = (float)Math.toRadians(b.rotationDegrees);
        float c = (float)Math.cos(angle);
        float sn = (float)Math.sin(angle);
        float odx = ox - b.x;
        float odz = oz - b.z;
        float tdx = tx - b.x;
        float tdz = tz - b.z;
        float localOx = c * odx + sn * odz;
        float localOz = -sn * odx + c * odz;
        float localTx = c * tdx + sn * tdz;
        float localTz = -sn * tdx + c * tdz;
        return segmentHitsBox(localOx, 1.45f, localOz, localTx, 1.0f, localTz,
            -b.width * 0.5f - 0.12f, 0f, -b.depth * 0.5f - 0.12f,
             b.width * 0.5f + 0.12f, b.height + 0.8f, b.depth * 0.5f + 0.12f);
    }

    private boolean segmentHitsBox(float ox, float oy, float oz, float tx, float ty, float tz,
                                   float minX, float minY, float minZ, float maxX, float maxY, float maxZ) {
        float dx = tx - ox, dy = ty - oy, dz = tz - oz;
        float near = 0f, far = 1f;
        if (Math.abs(dx) < 0.0001f) {
            if (ox < minX || ox > maxX) return false;
        } else {
            float a = (minX - ox) / dx, b = (maxX - ox) / dx;
            if (a > b) { float q = a; a = b; b = q; }
            near = Math.max(near, a); far = Math.min(far, b);
            if (near > far) return false;
        }
        if (Math.abs(dy) < 0.0001f) {
            if (oy < minY || oy > maxY) return false;
        } else {
            float a = (minY - oy) / dy, b = (maxY - oy) / dy;
            if (a > b) { float q = a; a = b; b = q; }
            near = Math.max(near, a); far = Math.min(far, b);
            if (near > far) return false;
        }
        if (Math.abs(dz) < 0.0001f) {
            if (oz < minZ || oz > maxZ) return false;
        } else {
            float a = (minZ - oz) / dz, b = (maxZ - oz) / dz;
            if (a > b) { float q = a; a = b; b = q; }
            near = Math.max(near, a); far = Math.min(far, b);
            if (near > far) return false;
        }
        return far > 0f && near < 0.995f;
    }

    private void drawCharacter() {
        drawingPlayer = true;
        float gait = move == 0 ? 0f : (float)Math.sin(walk);
        float bob = move == 0 ? 0f : (1f - (float)Math.cos(2f * walk)) * 0.025f;
        float legPitch = 19f * gait;
        float armPitch = 14f * gait;

        // Every body part is placed in the character's local coordinate system.
        // The complete rig rotates together, so the stride follows the heading at every camera angle.
        drawCharacterPart(0f, 0.94f + bob, 0f, 0.48f, 0.72f, 0.30f,
            heading, 0f, 0.18f, 0.39f, 0.78f);
        drawCharacterPart(0f, 1.55f + bob, 0f, 0.43f, 0.43f, 0.43f,
            heading, 0f, 0.91f, 0.72f, 0.52f);

        // Opposite leg phases and opposite arm phases produce a stable natural gait.
        drawCharacterPart(-0.14f, 0.36f + bob, 0.055f * gait,
            0.16f, 0.55f, 0.18f, heading, legPitch, 0.16f, 0.20f, 0.28f);
        drawCharacterPart(0.14f, 0.36f + bob, -0.055f * gait,
            0.16f, 0.55f, 0.18f, heading, -legPitch, 0.16f, 0.20f, 0.28f);
        drawCharacterPart(-0.34f, 0.95f + bob, -0.035f * gait,
            0.15f, 0.63f, 0.16f, heading, -armPitch, 0.84f, 0.61f, 0.43f);
        drawCharacterPart(0.34f, 0.95f + bob, 0.035f * gait,
            0.15f, 0.63f, 0.16f, heading, armPitch, 0.84f, 0.61f, 0.43f);
        drawingPlayer = false;
    }

    private void drawCharacterPart(float localX, float py, float localZ,
                                   float sx, float sy, float sz,
                                   float yaw, float pitchDegrees,
                                   float r, float g, float b) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, 0f, z);
        Matrix.rotateM(model, 0, (float)Math.toDegrees(yaw), 0f, 1f, 0f);
        Matrix.translateM(model, 0, localX, py, localZ);
        if (pitchDegrees != 0f) Matrix.rotateM(model, 0, pitchDegrees, 1f, 0f, 0f);
        Matrix.scaleM(model, 0, sx, sy, sz);
        draw(r, g, b);
    }

    private void drawBox(float px, float py, float pz, float sx, float sy, float sz,
                         float r, float g, float b) {
        // View-cone, building occlusion and soft tree shadows are evaluated
        // per fragment in the shader to avoid hard object-sized dark patches.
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

    private void draw(float r, float g, float b) { draw(r, g, b, 1f); }

    private void draw(float r, float g, float b, float alpha) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        if (Matrix.invertM(inverseModel, 0, model, 0)) {
            Matrix.transposeM(normalMatrix, 0, inverseModel, 0);
        } else {
            Matrix.setIdentityM(normalMatrix, 0);
        }
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(modelLoc, 1, false, model, 0);
        GLES20.glUniformMatrix4fv(normalMatrixLoc, 1, false, normalMatrix, 0);
        GLES20.glUniform3f(eyeLoc, x, 1.45f, z);
        GLES20.glUniform2f(forwardLoc, (float)Math.sin(heading), (float)Math.cos(heading));
        GLES20.glUniform3f(buildingMinLoc, -BUILDING_HALF, 0f, -BUILDING_HALF);
        GLES20.glUniform3f(buildingMaxLoc, BUILDING_HALF, 4.5f, BUILDING_HALF);
        GLES20.glUniform4f(colorLoc, r, g, b, alpha);
        float angle = (float)Math.toRadians(sunAngle);
        GLES20.glUniform3f(sunDirectionLoc,
            (float)Math.cos(angle) * 0.68f, 0.72f, (float)Math.sin(angle) * 0.68f);
        GLES20.glUniform1i(memoryLoc, 0);
        GLES20.glUniform1f(playerLoc, drawingPlayer ? 1f : 0f);
        GLES20.glUniform1f(buildingLoc, drawingBuilding ? 1f : 0f);
        GLES20.glUniform1f(shadowLoc, drawingShadow ? 1f : 0f);
        GLES20.glUniform1f(shadowPolygonLoc, 0f);
        GLES20.glUniform4f(lamp0Loc, LAMP0_X + 0.72f, 2.91f, LAMP0_Z, 2.35f);
        GLES20.glUniform4f(lamp1Loc, LAMP1_X + 0.72f, 2.91f, LAMP1_Z, 2.10f);
        GLES20.glUniform3f(lampColorLoc, 1.0f, 0.70f, 0.42f);
        GLES20.glUniform1f(emissiveLoc, drawingEmissive ? 1f : 0f);
        GLES20.glUniform2f(shadowCenterLoc, shadowCenterX, shadowCenterZ);
        GLES20.glUniform2f(shadowAxisLoc, shadowAxisX, shadowAxisZ);
        GLES20.glUniform2f(shadowRadiiLoc, Math.max(shadowRadiusX, 0.001f), Math.max(shadowRadiusZ, 0.001f));
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, memoryTexture);
        GLES20.glEnableVertexAttribArray(posLoc);
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, cube);
        GLES20.glEnableVertexAttribArray(normalLoc);
        GLES20.glVertexAttribPointer(normalLoc, 3, GLES20.GL_FLOAT, false, 0, cubeNormals);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, CUBE.length / 3);
        GLES20.glDisableVertexAttribArray(posLoc);
        GLES20.glDisableVertexAttribArray(normalLoc);
    }

    void setSunAngle(float degrees) { sunAngle = degrees; }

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
