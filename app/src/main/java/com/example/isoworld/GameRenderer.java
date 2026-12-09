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

    private int program, posLoc, normalLoc, shadowAlphaLoc, colorLoc, mvpLoc, modelLoc, eyeLoc, forwardLoc, buildingMinLoc, buildingMaxLoc, memoryLoc, memoryTexture, sunDirectionLoc, playerLoc, buildingLoc, shadowLoc, shadowPolygonLoc, shadowCenterLoc, shadowAxisLoc, shadowRadiiLoc;
    private int postProgram, sceneFbo, sceneTexture, sceneDepth, surfaceWidth, surfaceHeight;
    private int blurStrengthLoc, fogTimeLoc, viewportLoc, nightFactorLoc;
    private volatile float blurStrength = 1.0f;
    private float fogTime = 0f;
    private float dayPhase = 0.25f;
    private float nightFactor = 0f;
    private float carClock = 0f;
    private FloatBuffer screenQuad;
    private boolean drawingShadow = false;
    private float shadowCenterX, shadowCenterZ, shadowAxisX, shadowAxisZ, shadowRadiusX, shadowRadiusZ;
    private boolean drawingPlayer = false;
    private boolean drawingBuilding = false;
    private volatile float sunAngle = 0f;
    private static final int MEMORY_SIZE = 256;
    private static final float MEMORY_WORLD_SIZE = 96.0f;
    private final byte[] explored = new byte[MEMORY_SIZE * MEMORY_SIZE];
    private ByteBuffer memoryBuffer;
    private final float[] projection = new float[16];
    private final float[] view = new float[16];
    private final float[] model = new float[16];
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
        "uniform mat4 uMVP; uniform mat4 uModel; attribute vec3 aPos; attribute vec3 aNormal; " +
        "attribute float aShadowAlpha; varying float vShadowAlpha; varying vec3 vWorldPos; varying vec3 vNormal; " +
        "void main(){ vec4 world=uModel*vec4(aPos,1.0); vWorldPos=world.xyz; vShadowAlpha=aShadowAlpha; " +
        "vNormal=normalize(mat3(uModel)*aNormal); gl_Position=uMVP*vec4(aPos,1.0); }";
    private static final String POST_VS =
        "attribute vec2 aPosition; varying vec2 vUv; void main(){ vUv=aPosition*0.5+0.5; gl_Position=vec4(aPosition,0.0,1.0); }";
    private static final String POST_FS =
        "precision mediump float; uniform sampler2D uScene; uniform vec2 uTexel; " +
        "uniform float uBlurStrength; varying vec2 vUv; " +
        "void main(){ vec4 c=texture2D(uScene,vUv); " +
        "float distanceFactor=clamp(c.a,0.0,1.0); " +
        "distanceFactor=distanceFactor*distanceFactor*(3.0-2.0*distanceFactor); " +
        "float radius=distanceFactor*uBlurStrength*8.0; " +
        "vec2 d=uTexel*radius; vec3 sum=c.rgb*0.40; " +
        "sum+=texture2D(uScene,vUv+vec2(d.x,0.0)).rgb*0.15; " +
        "sum+=texture2D(uScene,vUv-vec2(d.x,0.0)).rgb*0.15; " +
        "sum+=texture2D(uScene,vUv+vec2(0.0,d.y)).rgb*0.15; " +
        "sum+=texture2D(uScene,vUv-vec2(0.0,d.y)).rgb*0.15; " +
        "gl_FragColor=vec4(mix(c.rgb,sum,distanceFactor*uBlurStrength),1.0); }";
    private static final String FS =
        "precision mediump float; uniform vec4 uColor; " +
        "uniform vec3 uEye; uniform vec2 uForward; uniform vec3 uSunDirection; uniform float uNightFactor; uniform float uPlayer; " +
        "uniform vec3 uBuildingMin; uniform vec3 uBuildingMax; uniform sampler2D uMemory; uniform float uBuilding; " +
        "uniform float uShadow; uniform float uShadowPolygon; uniform vec2 uShadowCenter; uniform vec2 uShadowAxis; uniform vec2 uShadowRadii; uniform float uFogTime; uniform vec2 uViewport; " +
        "varying float vShadowAlpha; varying vec3 vWorldPos; varying vec3 vNormal; " +
        "bool slab(float origin,float dir,float mn,float mx,inout float nearT,inout float farT){ " +
        " if(abs(dir)<0.0001) return origin>=mn && origin<=mx; " +
        " float a=(mn-origin)/dir; float b=(mx-origin)/dir; if(a>b){float q=a;a=b;b=q;} " +
        " nearT=max(nearT,a); farT=min(farT,b); return nearT<=farT; } " +
        "bool rayBox(vec3 origin,vec3 target,vec3 mn,vec3 mx,out float enterT){ " +
        " vec3 d=target-origin; float n=0.0; float f=1.0; " +
        " if(!slab(origin.x,d.x,mn.x,mx.x,n,f)) return false; " +
        " if(!slab(origin.y,d.y,mn.y,mx.y,n,f)) return false; " +
        " if(!slab(origin.z,d.z,mn.z,mx.z,n,f)) return false; " +
        " enterT=n; return f>0.0 && n<=f; } " +
        "bool insideBox(vec3 p,vec3 mn,vec3 mx){ return all(greaterThanEqual(p,mn-vec3(0.012))) && all(lessThanEqual(p,mx+vec3(0.012))); } " +
        "bool rayBlocked(vec3 target,vec3 mn,vec3 mx){ float t=0.0; return rayBox(uEye,target,mn,mx,t) && t<0.965; } " +
        "float buildingOccluded(vec3 p){ " +
        " bool hit=rayBlocked(p,vec3(-2.40,0.0,-2.40),vec3(2.40,4.31,2.40)); " +
        " hit=hit || rayBlocked(p,vec3(-12.00,0.0,-2.00),vec3(-8.00,4.28,2.00)); " +
        " hit=hit || rayBlocked(p,vec3(8.00,0.0,4.00),vec3(12.00,4.28,8.00)); " +
        " hit=hit || rayBlocked(p,vec3(-10.00,0.0,12.00),vec3(-6.00,3.8,16.00)); " +
        " hit=hit || rayBlocked(p,vec3(-32.50,0.0,-12.50),vec3(-27.50,6.0,-7.50)); " +
        " hit=hit || rayBlocked(p,vec3(27.50,0.0,-12.50),vec3(32.50,6.0,-7.50)); " +
        " hit=hit || rayBlocked(p,vec3(-32.50,0.0,7.50),vec3(-27.50,4.6,12.50)); " +
        " hit=hit || rayBlocked(p,vec3(27.50,0.0,7.50),vec3(32.50,6.4,12.50)); " +
        " hit=hit || rayBlocked(p,vec3(-12.50,0.0,-32.50),vec3(-7.50,5.6,-27.50)); " +
        " hit=hit || rayBlocked(p,vec3(7.50,0.0,-32.50),vec3(12.50,4.8,-27.50)); " +
        " hit=hit || rayBlocked(p,vec3(-12.50,0.0,27.50),vec3(-7.50,6.2,32.50)); " +
        " hit=hit || rayBlocked(p,vec3(7.50,0.0,27.50),vec3(12.50,5.0,32.50)); " +
        " return hit?1.0:0.0; } " +
        "float sunlightVisibility(vec3 p){ return 1.0; } " +
        "void main(){ if(uBuilding>0.5 && vNormal.y>0.72 && vWorldPos.y>1.55) discard; " +
        " if(uShadow>0.5){ vec2 d=vWorldPos.xz-uShadowCenter; " +
        " float side=dot(d,vec2(uShadowAxis.y,-uShadowAxis.x))/uShadowRadii.x; " +
        " float along=dot(d,uShadowAxis)/uShadowRadii.y; float radius=length(vec2(side,along)); " +
        " float ellipseAlpha=(1.0-smoothstep(0.36,1.08,radius))*0.19; " +
        " ellipseAlpha*=1.0-0.12*smoothstep(0.25,1.0,abs(along)); " +
        " float alpha=mix(ellipseAlpha,vShadowAlpha*uColor.a,uShadowPolygon); " +
        " vec2 shadowDelta=vWorldPos.xz-uEye.xz; float shadowDist=length(shadowDelta); " +
        " float shadowFacing=dot(shadowDelta/max(shadowDist,0.001),uForward); " +
        " float shadowLive=smoothstep(-0.42,0.42,shadowFacing); " +
        " shadowLive*=1.0-smoothstep(28.0,40.0,shadowDist); " +
        " float shadowOcc=buildingOccluded(vWorldPos); " +
        " shadowLive*=1.0-smoothstep(0.0,1.0,shadowOcc); " +
        " float shadowFog=1.0-shadowLive; " +
        " float shadowCloud=sin(vWorldPos.x*0.19+vWorldPos.z*0.13+uFogTime*0.20); " +
        " shadowFog=clamp(shadowFog*(0.96+0.04*shadowCloud),0.0,1.0); " +
        " vec3 shadowColor=mix(vec3(0.055,0.070,0.060),vec3(0.38,0.45,0.49),shadowFog*0.72); " +
        " alpha*=shadowLive; " +
        " gl_FragColor=vec4(shadowColor,alpha); return; } " +
        " vec2 delta=vWorldPos.xz-uEye.xz; float dist=length(delta); " +
        " float facing=dot(delta/max(dist,0.001),uForward); " +
        " float live=smoothstep(-0.42,0.42,facing); " +
        " live*=1.0-smoothstep(28.0,40.0,dist); " +
        " float visibility=live; " +
        " float occlusion=buildingOccluded(vWorldPos); " +
        " visibility*=1.0-smoothstep(0.0,1.0,occlusion); " +
        " visibility=mix(visibility,1.0,uPlayer); " +
        " vec3 N=normalize(vNormal); float diffuse=max(dot(N,normalize(uSunDirection)),0.0); " +
        " float sunVis=1.0; " +
        " float daylight=clamp((uSunDirection.y-0.12)/0.78,0.0,1.0); " +
        " float lighting=0.10+0.90*diffuse; lighting*=mix(0.24,1.0,daylight); " +
        " vec3 V=normalize(uEye-vWorldPos); float rim=pow(1.0-abs(dot(N,V)),3.0); " +
        " vec3 color=uColor.rgb*lighting; color+=vec3(0.035,0.045,0.055)*rim; " +
        " float cloudA=sin(vWorldPos.x*0.19+vWorldPos.z*0.13+uFogTime*0.20); " +
        " float cloudB=sin(vWorldPos.x*-0.11+vWorldPos.z*0.23-uFogTime*0.14); " +
        " float cloudC=sin(vWorldPos.x*0.075+vWorldPos.z*-0.09+uFogTime*0.09); " +
        " float cloud=clamp(0.5+0.27*cloudA+0.16*cloudB+0.07*cloudC,0.0,1.0); " +
        " float fogAmount=1.0-visibility; vec2 screenUv=gl_FragCoord.xy/max(uViewport,vec2(1.0)); float edgeDistance=min(min(screenUv.x,1.0-screenUv.x),min(screenUv.y,1.0-screenUv.y)); float edgeBand=1.0-smoothstep(0.025,0.22,edgeDistance); float farEdgeFog=edgeBand*smoothstep(18.0,34.0,dist)*(1.0-uPlayer)*0.88; fogAmount=max(fogAmount,farEdgeFog); " +
        " float fogWhiteness=1.0-smoothstep(7.0,34.0,dist); " +
        " vec3 fogBase=mix(vec3(0.34,0.39,0.43),vec3(0.78,0.81,0.83),fogWhiteness); " +
        " float fogNightDim=mix(1.0,0.48,clamp(uNightFactor,0.0,1.0)); " +
        " vec3 fogColor=fogBase*(0.97+0.03*cloud)*fogNightDim; " +
        " color=mix(color,fogColor,clamp(fogAmount,0.0,1.0)); " +
        " float distanceMask=clamp((dist-2.5)/21.5,0.0,1.0); " +
        " gl_FragColor=vec4(color,distanceMask); }";

    @Override public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 0f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_CULL_FACE);

        program = link(VS, FS);
        postProgram = link(POST_VS, POST_FS);
        blurStrengthLoc = GLES20.glGetUniformLocation(postProgram, "uBlurStrength");
        fogTimeLoc = GLES20.glGetUniformLocation(program, "uFogTime");
        nightFactorLoc = GLES20.glGetUniformLocation(program, "uNightFactor");
        viewportLoc = GLES20.glGetUniformLocation(program, "uViewport");
        screenQuad = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        screenQuad.put(new float[]{-1f,-1f, 1f,-1f, -1f,1f, 1f,1f}).position(0);
        posLoc = GLES20.glGetAttribLocation(program, "aPos");
        colorLoc = GLES20.glGetUniformLocation(program, "uColor");
        mvpLoc = GLES20.glGetUniformLocation(program, "uMVP");
        modelLoc = GLES20.glGetUniformLocation(program, "uModel");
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
        dayPhase = ((now / 1.0e9f) % 300.0f) / 300.0f;
        float solar = (float)Math.sin((dayPhase - 0.25f) * 2f * PI);
        float daylight = Math.max(0f, solar);
        daylight = daylight * daylight * (3f - 2f * daylight);
        nightFactor = 1f - daylight;
        sunAngle = dayPhase * 360f;
        carClock += dt;
        if (move != 0) {
            float speed = 3.0f;
            int direction = faceCamera ? -move : move;
            float nextX = x + (float)Math.sin(heading) * speed * dt * direction;
            float nextZ = z + (float)Math.cos(heading) * speed * dt * direction;
            if (!hitsBuilding(nextX, nextZ)) { x = nextX; z = nextZ; }
            walk += dt * 10f;
        } else walk = 0f;

        float distance = 13.0f, elevation = 13.0f;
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
        fogTime = now / 1.0e9f;
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, sceneFbo);
        GLES20.glViewport(0, 0, surfaceWidth, surfaceHeight);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glClearColor(0.72f, 0.82f, 0.88f, 0f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        drawWorld();
        drawTraffic();
        drawSceneShadows();
        drawBuilding();
        drawTestBuildings();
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
        GLES20.glUniform1f(blurStrengthLoc, blurStrength);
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

    private boolean hitsBuilding(float px, float pz) {
        float limit = BUILDING_HALF + PLAYER_CLEARANCE;
        if (Math.abs(px) < limit && Math.abs(pz) < limit) return true;
        if (Math.abs(px + 10.0f) < 2.6f && Math.abs(pz) < 2.6f
            || Math.abs(px - 10.0f) < 2.6f && Math.abs(pz - 6.0f) < 2.6f
            || Math.abs(px + 8.0f) < 2.6f && Math.abs(pz - 14.0f) < 2.6f) return true;
        float[] cityX = {-30f, 30f, -30f, 30f, -10f, 10f, -10f, 10f};
        float[] cityZ = {-10f, -10f, 10f, 10f, -30f, -30f, 30f, 30f};
        for (int i = 0; i < cityX.length; i++) {
            if (Math.abs(px - cityX[i]) < 3.05f && Math.abs(pz - cityZ[i]) < 3.05f) return true;
        }
        return false;
    }

    private void drawWorld() {
        // Small ground tiles allow line-of-sight checks without hiding
        // large visible areas together with a single occluded tile center.
        for (int gx = -12; gx <= 12; gx++) {
            for (int gz = -12; gz <= 12; gz++) {
                drawBox(gx * 4f, -0.28f, gz * 4f, 4f, 0.45f, 4f,
                    0.34f, 0.58f, 0.37f);
            }
        }

        // Build the paved square from small tiles for precise occlusion.
        for (int gx = -6; gx <= 6; gx++) {
            for (int gz = -6; gz <= 6; gz++) {
                drawBox(gx, -0.015f, gz, 1f, 0.08f, 1f, 0.72f, 0.70f, 0.63f);
            }
        }

        // Two crossing asphalt avenues expand the playable city beyond the central square.
        for (int lane = -1; lane <= 1; lane += 2) {
            float road = lane * 20f;
            drawBox(road, -0.025f, 0f, 5.8f, 0.045f, 96f, 0.22f, 0.24f, 0.25f);
            drawBox(0f, -0.024f, road, 96f, 0.045f, 5.8f, 0.22f, 0.24f, 0.25f);
            drawBox(road - 3.25f, 0.005f, 0f, 0.85f, 0.07f, 96f, 0.53f, 0.52f, 0.47f);
            drawBox(road + 3.25f, 0.005f, 0f, 0.85f, 0.07f, 96f, 0.53f, 0.52f, 0.47f);
            drawBox(0f, 0.006f, road - 3.25f, 96f, 0.07f, 0.85f, 0.53f, 0.52f, 0.47f);
            drawBox(0f, 0.006f, road + 3.25f, 96f, 0.07f, 0.85f, 0.53f, 0.52f, 0.47f);
            for (int mark = -22; mark <= 22; mark += 4) {
                drawBox(road, 0.012f, mark * 2f, 0.12f, 0.025f, 1.7f, 0.78f, 0.76f, 0.62f);
                drawBox(mark * 2f, 0.012f, road, 1.7f, 0.025f, 0.12f, 0.78f, 0.76f, 0.62f);
            }
        }

        // Additional city blocks: varied low-rise buildings on both sides of the avenues.
        drawCityBlock(-30f, -10f, 4.8f, 0.62f, 0.49f, 0.39f);
        drawCityBlock(30f, -10f, 5.6f, 0.48f, 0.58f, 0.65f);
        drawCityBlock(-30f, 10f, 4.2f, 0.68f, 0.63f, 0.48f);
        drawCityBlock(30f, 10f, 6.0f, 0.58f, 0.48f, 0.40f);
        drawCityBlock(-10f, -30f, 5.2f, 0.48f, 0.62f, 0.51f);
        drawCityBlock(10f, -30f, 4.4f, 0.65f, 0.54f, 0.42f);
        drawCityBlock(-10f, 30f, 5.8f, 0.46f, 0.55f, 0.67f);
        drawCityBlock(10f, 30f, 4.6f, 0.66f, 0.61f, 0.49f);

        // Street furniture: lamps, benches and planted trees along the sidewalks.
        for (int side = -1; side <= 1; side += 2) {
            for (int p = -2; p <= 2; p++) {
                float along = p * 16f;
                float lx = side * 16.2f;
                float lz = along;
                drawBox(lx, 1.55f, lz, 0.16f, 3.1f, 0.16f, 0.20f, 0.22f, 0.23f);
                drawBox(lx, 3.12f, lz, 0.72f, 0.18f, 0.72f, 0.88f, 0.82f, 0.57f);
                drawBox(lx, 3.12f, lz, 0.42f, 0.10f, 0.42f,
                    0.92f, 0.66f + 0.28f * nightFactor, 0.24f + 0.58f * nightFactor);
                float tx = side * 25f;
                drawBox(tx, 0.8f, lz + 5f, 0.30f, 1.6f, 0.30f, 0.40f, 0.25f, 0.16f);
                drawBox(tx, 2.0f, lz + 5f, 1.55f, 1.8f, 1.55f, 0.16f, 0.43f, 0.20f);
                drawBox(tx + 0.16f, 2.7f, lz + 5f, 1.0f, 1.0f, 1.0f, 0.20f, 0.51f, 0.23f);
                drawBox(side * 13.2f, 0.42f, lz + 1.5f, 1.5f, 0.12f, 0.48f, 0.40f, 0.25f, 0.14f);
                drawBox(side * 13.2f, 0.68f, lz + 1.5f, 1.5f, 0.42f, 0.12f, 0.43f, 0.28f, 0.16f);
            }
        }

        // Existing trees remain around the starting plaza.
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawBox(tx, 0.75f, 5.7f, 0.28f, 1.5f, 0.28f, 0.42f, 0.27f, 0.16f);
            drawBox(tx, 1.85f, 5.7f, 1.45f, 1.65f, 1.45f, 0.17f, 0.48f, 0.22f);
            drawBox(tx + 0.18f, 2.55f, 5.7f, 1.0f, 1.0f, 1.0f, 0.21f, 0.56f, 0.25f);
        }
    }

    private void drawTraffic() {
        // Four cars circulate along both crossing avenues in both directions.
        for (int i = 0; i < 4; i++) {
            float phase = (carClock * (i % 2 == 0 ? 3.2f : -2.8f) + i * 23.5f) % 96f;
            if (phase < 0f) phase += 96f;
            float lane = i % 2 == 0 ? -1.35f : 1.35f;
            drawCar((i < 2 ? -20f : 20f) + lane, phase - 48f, i);
            drawCar(phase - 48f, (i < 2 ? 20f : -20f) + lane, i + 4);
        }
    }

    private void drawCar(float px, float pz, int variant) {
        float[][] paint = {{0.72f,0.16f,0.12f},{0.16f,0.28f,0.66f},{0.78f,0.72f,0.58f},{0.16f,0.18f,0.20f}};
        float[] c = paint[variant % paint.length];
        drawBox(px, 0.34f, pz, 1.45f, 0.48f, 2.65f, c[0], c[1], c[2]);
        drawBox(px, 0.68f, pz - 0.12f, 1.12f, 0.42f, 1.30f, 0.18f, 0.29f, 0.34f);
        drawBox(px - 0.54f, 0.20f, pz - 0.82f, 0.10f, 0.16f, 0.36f, 0.08f, 0.08f, 0.08f);
        drawBox(px + 0.54f, 0.20f, pz - 0.82f, 0.10f, 0.16f, 0.36f, 0.08f, 0.08f, 0.08f);
        drawBox(px - 0.54f, 0.20f, pz + 0.82f, 0.10f, 0.16f, 0.36f, 0.08f, 0.08f, 0.08f);
        drawBox(px + 0.54f, 0.20f, pz + 0.82f, 0.10f, 0.16f, 0.36f, 0.08f, 0.08f, 0.08f);
        float headlight = 0.55f + nightFactor * 0.35f;
        drawBox(px - 0.48f, 0.39f, pz - 1.34f, 0.22f, 0.12f, 0.035f, headlight, headlight, 0.72f);
        drawBox(px + 0.48f, 0.39f, pz - 1.34f, 0.22f, 0.12f, 0.035f, headlight, headlight, 0.72f);
    }

    private void drawCityBlock(float px, float pz, float height, float r, float g, float b) {
        drawBox(px, height * 0.5f, pz, 5.0f, height, 5.0f, r, g, b);
        drawBox(px, height + 0.12f, pz, 5.3f, 0.24f, 5.3f, r * 0.62f, g * 0.62f, b * 0.62f);
        // Recessed-looking facade panels and simple rooftop equipment.
        for (int side = -1; side <= 1; side += 2) {
            drawBox(px + side * 1.25f, 1.45f, pz - 2.53f, 0.82f, 0.92f, 0.08f, 0.25f, 0.48f, 0.55f);
            drawBox(px + side * 1.25f, 1.45f, pz + 2.53f, 0.82f, 0.92f, 0.08f, 0.25f, 0.48f, 0.55f);
            drawBox(px - 2.53f, 1.45f, pz + side * 1.25f, 0.08f, 0.92f, 0.82f, 0.25f, 0.48f, 0.55f);
            drawBox(px + 2.53f, 1.45f, pz + side * 1.25f, 0.08f, 0.92f, 0.82f, 0.25f, 0.48f, 0.55f);
        }
        drawBox(px + 0.8f, height + 0.42f, pz + 0.6f, 0.9f, 0.36f, 0.7f, 0.35f, 0.36f, 0.34f);
    }

    private void drawSceneShadows() {
        float angle = (float)Math.toRadians(sunAngle);
        float dirX = -(float)Math.cos(angle);
        float dirZ = -(float)Math.sin(angle);
        float horizontal = 0.68f;
        float vertical = 0.22f + (1f - nightFactor) * 0.62f;
        drawBuildingShadow(0f, 0f, 2.725f, 2.725f, 4.40f, dirX, dirZ, horizontal, vertical);
        drawBuildingShadow(-10f, 0f, 2.175f, 2.175f, 4.04f, dirX, dirZ, horizontal, vertical);
        drawBuildingShadow(10f, 6f, 2.175f, 2.175f, 4.04f, dirX, dirZ, horizontal, vertical);
        drawBuildingShadow(-8f, 14f, 2.175f, 2.175f, 4.04f, dirX, dirZ, horizontal, vertical);
        float[] cityX = {-30f, 30f, -30f, 30f, -10f, 10f, -10f, 10f};
        float[] cityZ = {-10f, -10f, 10f, 10f, -30f, -30f, 30f, 30f};
        float[] cityH = {4.8f, 5.6f, 4.2f, 6.0f, 5.2f, 4.4f, 5.8f, 4.6f};
        for (int i = 0; i < cityX.length; i++) {
            drawBuildingShadow(cityX[i], cityZ[i], 2.5f, 2.5f, cityH[i],
                dirX, dirZ, horizontal, vertical);
        }
        for (int i = -3; i <= 3; i++) {
            if (i == 0) continue;
            float tx = i * 4.8f;
            drawShadow(tx, 5.7f, 1.55f, 1.55f, 3.35f, dirX, dirZ, horizontal, vertical);
        }
    }

    private void drawBuildingShadow(float cx, float cz, float halfX, float halfZ, float height,
                                    float dirX, float dirZ, float horizontal, float vertical) {
        float len = height * horizontal / Math.max(vertical, 0.01f);
        float mag = (float)Math.sqrt(dirX * dirX + dirZ * dirZ);
        float ox = dirX / Math.max(mag, 0.001f) * len;
        float oz = dirZ / Math.max(mag, 0.001f) * len;
        float[][] p = {
            {cx-halfX,cz-halfZ},{cx+halfX,cz-halfZ},{cx+halfX,cz+halfZ},{cx-halfX,cz+halfZ},
            {cx-halfX+ox,cz-halfZ+oz},{cx+halfX+ox,cz-halfZ+oz},
            {cx+halfX+ox,cz+halfZ+oz},{cx-halfX+ox,cz+halfZ+oz}
        };
        float[][] hull = convexHull(p);
        if (hull.length < 3) return;
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE);
        GLES20.glDepthMask(false);
        drawingShadow = true;
        float shadowStrength = 0.72f + (1f - nightFactor) * 0.55f;
        drawShadowHull(hull, 1.30f, 0.045f * shadowStrength);
        drawShadowHull(hull, 1.20f, 0.065f * shadowStrength);
        drawShadowHull(hull, 1.11f, 0.085f * shadowStrength);
        drawShadowHull(hull, 1.045f, 0.105f * shadowStrength);
        drawShadowHull(hull, 1.0f, 0.125f * shadowStrength);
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
        GLES20.glUniform1f(fogTimeLoc, fogTime);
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

    private void drawTestBuildings() {
        drawTestBuilding(-10.0f, 0.0f, 4.0f, 3.8f, 0.48f, 0.57f, 0.66f);
        drawTestBuilding(10.0f, 6.0f, 4.0f, 3.8f, 0.68f, 0.48f, 0.37f);
        drawTestBuilding(-8.0f, 14.0f, 4.0f, 3.8f, 0.62f, 0.62f, 0.48f);
    }

    private void drawTestBuilding(float px, float pz, float sx, float height, float r, float g, float b) {
        drawBox(px, height * 0.5f, pz, sx, height, sx, r, g, b);
        drawBox(px, height + 0.12f, pz, sx + 0.35f, 0.24f, sx + 0.35f,
            r * 0.62f, g * 0.62f, b * 0.62f);
        drawBox(px, 1.45f, pz - sx * 0.501f, 0.95f, 1.25f, 0.08f, 0.22f, 0.48f, 0.58f);
        drawBox(px - 1.25f, 1.45f, pz - sx * 0.501f, 0.75f, 0.9f, 0.08f, 0.78f, 0.84f, 0.76f);
        drawBox(px + 1.25f, 1.45f, pz - sx * 0.501f, 0.75f, 0.9f, 0.08f, 0.78f, 0.84f, 0.76f);
    }

    private long lastMemoryUpdate = 0L;
    private float lastMemoryX = Float.NaN, lastMemoryZ = Float.NaN, lastMemoryHeading = Float.NaN;

    private void updateExploredMemory() {
        long now = System.nanoTime();
        float movedX = x - lastMemoryX, movedZ = z - lastMemoryZ;
        float turned = Math.abs(wrap(heading - lastMemoryHeading));
        if (lastMemoryUpdate != 0L && now - lastMemoryUpdate < 180_000_000L
                && movedX * movedX + movedZ * movedZ < 0.16f && turned < 0.10f) return;
        lastMemoryUpdate = now;
        lastMemoryX = x; lastMemoryZ = z; lastMemoryHeading = heading;
        // Remember only ground cells inside the forward 180-degree view cone.
        // The mask persists between frames, so previously seen geometry remains
        // as a dim silhouette after it leaves the live visibility cone.
        float fx = (float)Math.sin(heading);
        float fz = (float)Math.cos(heading);
        float half = MEMORY_WORLD_SIZE * 0.5f;
        for (int iz = 0; iz < MEMORY_SIZE; iz++) {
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
        return segmentHitsBox(ox, 1.45f, oz, tx, 1.0f, tz, -BUILDING_HALF, 0f, -BUILDING_HALF, BUILDING_HALF, 4.5f, BUILDING_HALF)
            || segmentHitsBox(ox, 1.45f, oz, tx, 1.0f, tz, -12f, 0f, -2f, -8f, 3.8f, 2f)
            || segmentHitsBox(ox, 1.45f, oz, tx, 1.0f, tz, 8f, 0f, 4f, 12f, 3.8f, 8f)
            || segmentHitsBox(ox, 1.45f, oz, tx, 1.0f, tz, -10f, 0f, 12f, -6f, 3.8f, 16f)
            || cityBlockHits(ox, oz, tx, tz);
    }

    private boolean cityBlockHits(float ox, float oz, float tx, float tz) {
        float[] cityX = {-30f, 30f, -30f, 30f, -10f, 10f, -10f, 10f};
        float[] cityZ = {-10f, -10f, 10f, 10f, -30f, -30f, 30f, 30f};
        for (int i = 0; i < cityX.length; i++) {
            if (segmentHitsBox(ox, 1.45f, oz, tx, 1.0f, tz,
                cityX[i] - 2.5f, 0f, cityZ[i] - 2.5f,
                cityX[i] + 2.5f, 6.5f, cityZ[i] + 2.5f)) return true;
        }
        return false;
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
        drawingPlayer = false;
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
        GLES20.glUseProgram(program);
        GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0);
        GLES20.glUniformMatrix4fv(modelLoc, 1, false, model, 0);
        GLES20.glUniform3f(eyeLoc, x, 1.45f, z);
        GLES20.glUniform2f(forwardLoc, (float)Math.sin(heading), (float)Math.cos(heading));
        GLES20.glUniform3f(buildingMinLoc, -BUILDING_HALF, 0f, -BUILDING_HALF);
        GLES20.glUniform3f(buildingMaxLoc, BUILDING_HALF, 4.5f, BUILDING_HALF);
        GLES20.glUniform4f(colorLoc, r, g, b, alpha);
        float angle = (float)Math.toRadians(sunAngle);
        float daylight = 1f - nightFactor;
        float elevation = 0.12f + daylight * 0.78f;
        GLES20.glUniform3f(sunDirectionLoc,
            (float)Math.cos(angle) * 0.68f, elevation, (float)Math.sin(angle) * 0.68f);
        GLES20.glUniform1f(nightFactorLoc, nightFactor);
        GLES20.glUniform1i(memoryLoc, 0);
        GLES20.glUniform1f(playerLoc, drawingPlayer ? 1f : 0f);
        GLES20.glUniform2f(viewportLoc, surfaceWidth, surfaceHeight);
        GLES20.glUniform1f(buildingLoc, drawingBuilding ? 1f : 0f);
        GLES20.glUniform1f(shadowLoc, drawingShadow ? 1f : 0f);
        GLES20.glUniform1f(shadowPolygonLoc, 0f);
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

    void setBlurStrength(float value) { blurStrength = Math.max(0f, Math.min(1f, value)); }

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
