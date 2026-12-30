package com.shadowstrike.survival;

import android.content.res.AssetManager;
import android.opengl.GLES30;
import android.util.Log;
import android.opengl.GLSurfaceView;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Custom OpenGL ES 3.0 renderer: chunked world, articulated models and effects. */
public final class GameRenderer implements GLSurfaceView.Renderer {
    private static final String MAIN_VERTEX =
            "#version 300 es\n" +
            "layout(location=0) in vec3 aPosition;\n" +
            "layout(location=1) in vec3 aNormal;\n" +
            "layout(location=2) in vec3 aColor;\n" +
            "layout(location=3) in vec2 aUv;\n" +
            "uniform mat4 uProjection;\n uniform mat4 uView;\n uniform mat4 uModel;\n" +
            "out vec3 vNormal;\n out vec3 vColor;\n out vec3 vWorld;\n out vec2 vUv;\n" +
            "void main(){\n vec4 world=uModel*vec4(aPosition,1.0);\n vWorld=world.xyz;\n" +
            "vNormal=mat3(uModel)*aNormal; vColor=aColor; vUv=aUv;\n" +
            "gl_Position=uProjection*uView*world;\n}\n";
    private static final String MAIN_FRAGMENT =
            "#version 300 es\nprecision mediump float;\n" +
            "in vec3 vNormal;\n in vec3 vColor;\n in vec3 vWorld;\n in vec2 vUv;\n" +
            "uniform vec3 uCamera;\n uniform vec3 uLightDir;\n uniform vec3 uFogColor;\n" +
            "uniform vec3 uTint;\n uniform float uFogDensity;\n uniform float uAlpha;\n" +
            "uniform float uEmission;\n uniform float uUseShadow;\n uniform float uTime;\n" +
            "uniform sampler2D uShadowMap;\n uniform sampler2D uBaseTexture;\n uniform mat4 uLightVP;\n" +
            "uniform float uUseTexture;\n uniform float uAlphaMode;\n uniform float uAlphaCutoff;\n out vec4 outColor;\n" +
            "void main(){\n vec3 n=normalize(vNormal);\n float diffuse=max(dot(n,normalize(uLightDir)),0.0);\n" +
            "float shadow=1.0;\n vec4 sc=uLightVP*vec4(vWorld,1.0);\n vec3 sp=sc.xyz/sc.w;\n sp=sp*0.5+0.5;\n" +
            "if(uUseShadow>0.5 && sp.z<1.0 && sp.x>0.0 && sp.x<1.0 && sp.y>0.0 && sp.y<1.0){\n" +
            " float bias=0.0025; float sum=0.0;\n" +
            " for(int i=0;i<4;i++){ vec2 off=vec2(float(i%2),float(i/2))*0.0015;\n" +
            "  float depth=texture(uShadowMap,sp.xy+off).r; sum+=((sp.z-bias)>depth)?0.22:1.0; }\n" +
            " shadow=sum*0.25; }\n" +
            // Mesh uploads bottom-up RGBA rows. KCM V is 1-glTF V, so direct
            // sampling preserves the source glTF image orientation.
            "vec4 texel=vec4(1.0); if(uUseTexture>0.5) texel=texture(uBaseTexture,vUv);\n" +
            "float alpha=uAlpha*texel.a; if(uAlphaMode>0.5 && uAlphaMode<1.5 && alpha<uAlphaCutoff) discard;\n" +
            "vec3 base=vColor*uTint*texel.rgb; vec3 color=base*(0.30+0.70*diffuse*shadow)+base*uEmission;\n" +
            "float dist=distance(vWorld,uCamera); float fog=1.0-exp(-dist*uFogDensity);\n" +
            "color=mix(color,uFogColor,clamp(fog,0.0,0.88)); outColor=vec4(color,alpha);\n}\n";
    private static final String SHADOW_VERTEX =
            "#version 300 es\nlayout(location=0) in vec3 aPosition;\n" +
            "uniform mat4 uLightVP; uniform mat4 uModel;\n" +
            "void main(){gl_Position=uLightVP*uModel*vec4(aPosition,1.0);}\n";
    private static final String SHADOW_FRAGMENT = "#version 300 es\nprecision mediump float;\nvoid main(){}\n";
    private static final String SKY_VERTEX =
            "#version 300 es\nlayout(location=0) in vec3 aPosition;\n" +
            "uniform mat4 uProjection; uniform mat4 uView; uniform mat4 uModel;\n out vec3 vDirection;\n" +
            "void main(){vDirection=aPosition; gl_Position=uProjection*uView*uModel*vec4(aPosition,1.0);}\n";
    private static final String SKY_FRAGMENT =
            "#version 300 es\nprecision mediump float;\n in vec3 vDirection;\n" +
            "uniform float uDay; uniform float uTime; out vec4 outColor;\n" +
            "float hash(vec3 p){return fract(sin(dot(p,vec3(12.9898,78.233,37.719)))*43758.5453);}\n" +
            "void main(){vec3 d=normalize(vDirection); float h=clamp(d.y*0.5+0.5,0.0,1.0);\n" +
            "vec3 night=mix(vec3(0.015,0.025,0.07),vec3(0.08,0.10,0.20),h);\n" +
            "vec3 day=mix(vec3(0.55,0.72,0.88),vec3(0.12,0.36,0.72),h);\n" +
            "vec3 color=mix(night,day,uDay); float star=step(0.997,hash(floor(d*180.0)))*(1.0-uDay);\n" +
            "color+=vec3(star); outColor=vec4(color,1.0);}\n";
    private static final String LINE_VERTEX =
            "#version 300 es\nlayout(location=0) in vec3 aPosition;\n" +
            "uniform mat4 uProjection; uniform mat4 uView;\n" +
            "void main(){gl_Position=uProjection*uView*vec4(aPosition,1.0);}\n";
    private static final String LINE_FRAGMENT =
            "#version 300 es\nprecision mediump float;\n uniform vec3 uColor; uniform float uAlpha;\n out vec4 outColor;\n" +
            "void main(){outColor=vec4(uColor,uAlpha);}\n";

    private final GameEngine engine;
    private final ModelFactory models;
    private final AssetModelLoader assetLoader;
    private final AssetModelLoader.Model[] realisticTrees = new AssetModelLoader.Model[4];
    private final AssetModelLoader.Model[] realisticVehicles = new AssetModelLoader.Model[GameEngine.VEHICLE_COUNT];
    private Mesh proceduralHeroTree;
    private Mesh proceduralHeroTreeFar;
    private final ArrayList<Mesh> allMeshes = new ArrayList<>();
    private final ArrayList<Chunk> chunks = new ArrayList<>();
    private World chunkWorld;
    private Mesh platform;
    private int mainProgram, shadowProgram, skyProgram, lineProgram;
    private MainUniforms mainUniforms;
    private int shadowFbo, shadowTexture, shadowSize;
    private boolean shadowSupported;
    private int width = 1, height = 1;
    private long lastFrame;
    private float frameDt = .016f;
    private FloatBuffer lineBuffer;
    private final float[] rainDrops = new float[220 * 4];
    private final Random rainRandom = new Random(0x5a17);

    private static final class Chunk {
        float centerX, centerZ;
        Mesh near, far, water;
    }

    private static final class MainUniforms {
        int projection, view, model, camera, lightDir, fogColor, tint, fogDensity, alpha, emission;
        int useShadow, time, shadowMap, lightVP, baseTexture, useTexture, alphaMode, alphaCutoff;
        MainUniforms(int program) {
            projection = GLES30.glGetUniformLocation(program, "uProjection");
            view = GLES30.glGetUniformLocation(program, "uView");
            model = GLES30.glGetUniformLocation(program, "uModel");
            camera = GLES30.glGetUniformLocation(program, "uCamera");
            lightDir = GLES30.glGetUniformLocation(program, "uLightDir");
            fogColor = GLES30.glGetUniformLocation(program, "uFogColor");
            tint = GLES30.glGetUniformLocation(program, "uTint");
            fogDensity = GLES30.glGetUniformLocation(program, "uFogDensity");
            alpha = GLES30.glGetUniformLocation(program, "uAlpha");
            emission = GLES30.glGetUniformLocation(program, "uEmission");
            useShadow = GLES30.glGetUniformLocation(program, "uUseShadow");
            time = GLES30.glGetUniformLocation(program, "uTime");
            shadowMap = GLES30.glGetUniformLocation(program, "uShadowMap");
            lightVP = GLES30.glGetUniformLocation(program, "uLightVP");
            baseTexture = GLES30.glGetUniformLocation(program, "uBaseTexture");
            useTexture = GLES30.glGetUniformLocation(program, "uUseTexture");
            alphaMode = GLES30.glGetUniformLocation(program, "uAlphaMode");
            alphaCutoff = GLES30.glGetUniformLocation(program, "uAlphaCutoff");
        }
    }

    public GameRenderer(GameEngine engine) { this(engine, null); }

    public GameRenderer(GameEngine engine, AssetManager assets) {
        this.engine = engine;
        this.models = new ModelFactory();
        this.assetLoader = assets == null ? null : new AssetModelLoader(assets);
        loadRealisticAssets();
        registerModels();
        MeshBuilder heroTreeBuilder = new MeshBuilder();
        heroTreeBuilder.cylinder(0, 1, 0, .18f, .24f, 2f, 7, 0x594636);
        heroTreeBuilder.cone(0, 2.5f, 0, 1.35f, 2.8f, 9, 0x285b3c);
        heroTreeBuilder.cone(0, 3.8f, 0, .95f, 2.1f, 9, 0x347148);
        proceduralHeroTree = heroTreeBuilder.build();
        register(proceduralHeroTree);
        MeshBuilder farHeroTreeBuilder = new MeshBuilder();
        farHeroTreeBuilder.cylinder(0, 1, 0, .18f, .24f, 2f, 7, 0x594636);
        farHeroTreeBuilder.cone(0, 2.8f, 0, 1.25f, 3.4f, 6, 0x285b3c);
        proceduralHeroTreeFar = farHeroTreeBuilder.build();
        register(proceduralHeroTreeFar);
        MeshBuilder platformBuilder = new MeshBuilder();
        platformBuilder.cylinder(0, -.18f, 0, 2.5f, .30f, 32, 0x28323c);
        platformBuilder.cylinder(0, -.02f, 0, 2.1f, .05f, 32, 0x46545a);
        platform = platformBuilder.build();
        register(platform);
        lineBuffer = ByteBuffer.allocateDirect(6 * 700 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for (int i = 0; i < rainDrops.length; i += 4) {
            rainDrops[i] = rainRandom.nextFloat() * 80f - 40f;
            rainDrops[i + 1] = rainRandom.nextFloat() * 35f;
            rainDrops[i + 2] = rainRandom.nextFloat() * 80f - 40f;
            rainDrops[i + 3] = 12f + rainRandom.nextFloat() * 15f;
        }
    }

    private void loadRealisticAssets() {
        if (assetLoader == null) return;
        String[] treeNames = {"tree_broadleaf", "tree_island", "tree_island_02", "tree_quiver"};
        for (int i = 0; i < treeNames.length; i++) {
            realisticTrees[i] = loadAsset(treeNames[i]);
            registerAssetModel(realisticTrees[i]);
        }
        // Keep this order aligned with GameData.VEHICLES. Only reviewed assets
        // are packaged; every other slot uses the original procedural model.
        String[] vehicleNames = {"vehicle_sport", "vehicle_suv", "vehicle_van",
                "vehicle_pickup", "vehicle_motorcycle", "vehicle_offroad"};
        for (int i = 0; i < vehicleNames.length; i++) {
            realisticVehicles[i] = loadAsset(vehicleNames[i]);
            registerAssetModel(realisticVehicles[i]);
        }
    }

    private AssetModelLoader.Model loadAsset(String name) {
        try {
            // Optional models are absent from a shipping build until their
            // provenance is reviewed; absence is a normal fallback, not an error.
            if (!assetLoader.hasModel(name)) return null;
            return assetLoader.load(name);
        } catch (IOException | RuntimeException error) {
            Log.w("ShadowStrike", "Using procedural fallback for " + name, error);
            return null;
        }
    }

    private void registerAssetModel(AssetModelLoader.Model model) {
        if (model == null) return;
        for (Mesh mesh : model.parts) register(mesh);
    }

    private void registerModels() {
        register(models.torso); register(models.head); register(models.upperArm); register(models.lowerArm);
        register(models.hand); register(models.upperLeg); register(models.lowerLeg); register(models.boot);
        for (Mesh mesh : models.hair) register(mesh);
        for (Mesh mesh : models.weapons) register(mesh);
        for (Mesh mesh : models.vehicles) register(mesh);
        register(models.wheel); register(models.pickup); register(models.grenade); register(models.sky);
        register(models.foliage); register(models.trunk);
    }

    private void register(Mesh mesh) { allMeshes.add(mesh); }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        for (Mesh mesh : allMeshes) mesh.resetGpu();
        mainProgram = createProgram(MAIN_VERTEX, MAIN_FRAGMENT);
        shadowProgram = createProgram(SHADOW_VERTEX, SHADOW_FRAGMENT);
        skyProgram = createProgram(SKY_VERTEX, SKY_FRAGMENT);
        lineProgram = createProgram(LINE_VERTEX, LINE_FRAGMENT);
        mainUniforms = new MainUniforms(mainProgram);
        shadowSupported = false;
        shadowSize = 0;
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthFunc(GLES30.GL_LEQUAL);
        GLES30.glDisable(GLES30.GL_CULL_FACE);
        GLES30.glClearColor(.025f, .035f, .055f, 1f);
        ensureWorldChunks();
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        GLES30.glViewport(0, 0, this.width, this.height);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (mainProgram == 0) return;
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? .016f : Math.min(.05f, (now - lastFrame) / 1000000000f);
        lastFrame = now;
        frameDt = dt;
        engine.update(dt);
        ensureWorldChunks();
        if (engine.screen == GameEngine.Screen.LOBBY) drawLobby();
        else drawMatch();
    }

    private void ensureWorldChunks() {
        if (chunkWorld == engine.world) return;
        chunkWorld = engine.world;
        chunks.clear();
        int parts = 4;
        float chunkSize = World.SIZE / parts;
        for (int x = 0; x < parts; x++) {
            for (int z = 0; z < parts; z++) {
                Chunk chunk = new Chunk();
                chunk.centerX = -World.HALF + (x + .5f) * chunkSize;
                chunk.centerZ = -World.HALF + (z + .5f) * chunkSize;
                chunk.near = buildChunk(x, z, chunkSize, true);
                chunk.far = buildChunk(x, z, chunkSize, false);
                chunk.water = buildWater(x, z, chunkSize);
                register(chunk.near); register(chunk.far);
                if (chunk.water != null) register(chunk.water);
                chunks.add(chunk);
            }
        }
    }

    private Mesh buildChunk(int chunkX, int chunkZ, float chunkSize, boolean detailed) {
        MeshBuilder b = new MeshBuilder();
        float minX = -World.HALF + chunkX * chunkSize;
        float minZ = -World.HALF + chunkZ * chunkSize;
        int segments = detailed ? 24 : 12;
        addTerrain(b, minX, minZ, chunkSize, segments, detailed);
        if (detailed) {
            addRoads(b, minX, minZ, chunkSize);
            addBuildings(b, minX, minZ, chunkSize, true);
            addTrees(b, minX, minZ, chunkSize, true);
            addBridges(b, minX, minZ, chunkSize);
            addBoundary(b, minX, minZ, chunkSize);
        } else {
            addBuildings(b, minX, minZ, chunkSize, false);
            addTrees(b, minX, minZ, chunkSize, false);
        }
        return b.build();
    }

    private void addTerrain(MeshBuilder b, float minX, float minZ, float size, int segments, boolean detailed) {
        World world = engine.world;
        int start = b.vertexCount();
        float step = size / segments;
        for (int z = 0; z <= segments; z++) {
            for (int x = 0; x <= segments; x++) {
                float px = minX + x * step, pz = minZ + z * step;
                float y = world.heightAt(px, pz);
                float dx = world.heightAt(px + 1f, pz) - world.heightAt(px - 1f, pz);
                float dz = world.heightAt(px, pz + 1f) - world.heightAt(px, pz - 1f);
                Vec3 normal = Vec3.normalize(new Vec3(-dx, 2f, -dz));
                int color = terrainColor(world, px, pz, y, detailed);
                float[] c = MeshBuilder.color(color);
                b.vertex(px, y, pz, normal.x, normal.y, normal.z, c[0], c[1], c[2]);
            }
        }
        for (int z = 0; z < segments; z++) {
            for (int x = 0; x < segments; x++) {
                int a = start + z * (segments + 1) + x;
                int bb = a + 1, c = a + segments + 1, d = c + 1;
                b.triangle(a, c, bb); b.triangle(bb, c, d);
            }
        }
    }

    private int terrainColor(World world, float x, float z, float y, boolean detailed) {
        float variation = (float) Math.sin(x * .17f + z * .13f) * 10f;
        if (world.isWater(x, z)) return GameData.rgb(35, 75, 70);
        if (world.nearRoad(x, z, 10f)) return GameData.rgb(70, 72, 70);
        if (y > 45f) return GameData.rgb(115 + (int) variation, 120, 125);
        if (y > 15f) return GameData.rgb(75, 90 + (int) variation, 70);
        return GameData.rgb(50 + (int) variation, 90, 60);
    }

    private void addRoads(MeshBuilder b, float minX, float minZ, float size) {
        for (World.Road road : engine.world.roads) {
            float dx = road.x2 - road.x1, dz = road.z2 - road.z1;
            float length = (float) Math.sqrt(dx * dx + dz * dz);
            int steps = Math.max(1, (int) (length / 20f));
            float angle = (float) Math.atan2(dx, dz);
            for (int i = 0; i < steps; i++) {
                float t = (i + .5f) / steps;
                float x = road.x1 + dx * t, z = road.z1 + dz * t;
                if (x < minX - 15 || x > minX + size + 15 || z < minZ - 15 || z > minZ + size + 15) continue;
                MeshBuilder part = new MeshBuilder();
                part.box(0, 0, 0, road.width, .12f, length / steps + 1f, 0x555b60);
                Mat4 transform = Mat4.multiply(Mat4.translation(x, engine.world.heightAt(x, z) + .10f, z), Mat4.rotationY(angle));
                b.append(part, transform);
            }
        }
    }

    private void addBuildings(MeshBuilder b, float minX, float minZ, float size, boolean detailed) {
        for (World.Building building : engine.world.buildings) {
            if (building.x < minX - building.width || building.x > minX + size + building.width
                    || building.z < minZ - building.depth || building.z > minZ + size + building.depth) continue;
            float base = engine.world.heightAt(building.x, building.z);
            int color = buildingColor(building.kind);
            if (building.kind.equals("watchtower")) {
                for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2)
                    b.cylinder(building.x + x * building.width * .32f, base + building.height * .5f,
                            building.z + z * building.depth * .32f, .35f, building.height, 6, 0x555049);
                b.box(building.x, base + building.height, building.z, building.width, .6f, building.depth, color);
                b.box(building.x, base + building.height + 2.2f, building.z, building.width * .8f, .25f,
                        building.depth * .8f, 0x333b40);
                continue;
            }
            if (building.kind.equals("runway")) {
                b.box(building.x, base + .08f, building.z, building.width, .16f, building.depth, 0x454b50);
                continue;
            }
            b.box(building.x, base + building.height * .5f, building.z, building.width, building.height, building.depth, color);
            b.box(building.x, base + building.height + .25f, building.z, building.width + .8f, .5f,
                    building.depth + .8f, darken(color, 25));
            b.box(building.x, base + 1.25f, building.z + building.depth * .5f + .03f, 2.2f, 2.5f, .12f, 0x252b30);
            if (detailed) {
                int rows = Math.max(1, (int) (building.height / 7f));
                int columns = Math.max(1, (int) (building.width / 8f));
                for (int row = 0; row < rows; row++) for (int column = 0; column < columns; column++) {
                    float wx = building.x - building.width * .35f + column * (building.width * .7f / Math.max(1, columns - 1));
                    float wy = base + 3.5f + row * 6f;
                    if (wy > base + building.height - 1f) continue;
                    b.box(wx, wy, building.z + building.depth * .5f + .06f, 1.5f, 1.1f, .10f, 0x8bb7c4);
                    b.box(wx, wy, building.z - building.depth * .5f - .06f, 1.5f, 1.1f, .10f, 0x6d96a5);
                }
            }
        }
    }

    private static int buildingColor(String kind) {
        if (kind.equals("military") || kind.equals("hangar")) return 0x596457;
        if (kind.equals("factory") || kind.equals("warehouse")) return 0x6b6258;
        if (kind.equals("village") || kind.equals("abandoned")) return 0x8a7965;
        if (kind.equals("airport")) return 0x73808a;
        return 0x68727a;
    }

    private void addTrees(MeshBuilder b, float minX, float minZ, float size, boolean detailed) {
        for (int treeIndex = 0; treeIndex < engine.world.trees.size(); treeIndex++) {
            if (isHeroTreeSlot(treeIndex)) continue;
            Vec3 tree = engine.world.trees.get(treeIndex);
            if (tree.x < minX || tree.x > minX + size || tree.z < minZ || tree.z > minZ + size) continue;
            float ground = tree.y;
            float scale = .75f + (float) (Math.sin(tree.x * 3.1f + tree.z) * .5 + .5) * .65f;
            b.cylinder(tree.x, ground + scale, tree.z, .18f * scale, .24f * scale, 2f * scale, 7, 0x594636);
            if (detailed) {
                b.cone(tree.x, ground + 2.5f * scale, tree.z, 1.35f * scale, 2.8f * scale, 9, 0x285b3c);
                b.cone(tree.x, ground + 3.8f * scale, tree.z, .95f * scale, 2.1f * scale, 9, 0x347148);
            } else b.cone(tree.x, ground + 2.8f * scale, tree.z, 1.25f * scale, 3.4f * scale, 6, 0x285b3c);
        }
    }

    private void addBridges(MeshBuilder b, float minX, float minZ, float size) {
        for (float z : World.BRIDGE_Z) {
            float x = World.riverCenter(z, engine.world.mapIndex);
            if (x < minX - 90 || x > minX + size + 90 || z < minZ - 30 || z > minZ + size + 30) continue;
            float y = engine.world.heightAt(x, z);
            b.box(x, y - .15f, z, 175f, .55f, 34f, 0x62696b);
            for (int side = -1; side <= 1; side += 2) {
                b.box(x, y + .75f, z + side * 16f, 175f, .18f, .35f, 0x92999a);
                for (int p = -3; p <= 3; p++) b.cylinder(x + p * 25f, y - 2f, z + side * 14f, .35f, 4f, 6, 0x444b4d);
            }
        }
    }

    private void addBoundary(MeshBuilder b, float minX, float minZ, float size) {
        if (minX <= -World.HALF + .1f) b.box(minX + 1f, 3f, minZ + size * .5f, 2f, 6f, size, 0x3c4549);
        if (minZ <= -World.HALF + .1f) b.box(minX + size * .5f, 3f, minZ + 1f, size, 6f, 2f, 0x3c4549);
    }

    private Mesh buildWater(int chunkX, int chunkZ, float chunkSize) {
        MeshBuilder b = new MeshBuilder();
        float minX = -World.HALF + chunkX * chunkSize, minZ = -World.HALF + chunkZ * chunkSize;
        int segments = 16;
        boolean intersects = false;
        for (int i = 0; i <= segments; i++) {
            float z = minZ + chunkSize * i / segments;
            float center = World.riverCenter(z, engine.world.mapIndex);
            if (center + 34f >= minX && center - 34f <= minX + chunkSize) { intersects = true; break; }
        }
        if (!intersects) return null;
        int start = b.vertexCount();
        for (int i = 0; i <= segments; i++) {
            float z = minZ + chunkSize * i / segments;
            float center = World.riverCenter(z, engine.world.mapIndex);
            float y = engine.world.heightAt(center, z) + .45f;
            for (int side = 0; side < 2; side++) {
                float x = center + (side == 0 ? -34f : 34f);
                b.vertex(x, y, z, 0, 1, 0, .12f, .38f, .52f);
            }
        }
        for (int i = 0; i < segments; i++) {
            int a = start + i * 2;
            b.triangle(a, a + 2, a + 1); b.triangle(a + 1, a + 2, a + 3);
        }
        return b.build();
    }

    private void drawLobby() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, width, height);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        float aspect = (float) width / height;
        float[] projection = Mat4.perspective((float) Math.toRadians(42f), aspect, .1f, 100f).m;
        float[] view = Mat4.lookAt(new Vec3(3.4f, 2.3f, 5.8f), new Vec3(0, 1.1f, 0), new Vec3(0, 1, 0)).m;
        GLES30.glUseProgram(mainProgram);
        setMainFrameUniforms(projection, view, new Vec3(3.4f, 2.3f, 5.8f), new Vec3(.4f, .8f, .3f), 0f, false);
        drawMesh(platform, Mat4.translation(0, 0, 0), 0xffffff, 0f, 1f);
        drawHumanoid(new Vec3(0, 0, 0), engine.lobbyRotation, engine.selectedCharacter, engine.selectedOutfit,
                "idle", engine.lobbyTime, engine.selectedWeapon, 1.12f, true);
        Mat4 preview = Mat4.multiply(Mat4.translation(1.75f, 1.35f, .2f),
                Mat4.multiply(Mat4.rotationY((float) Math.sin(engine.lobbyTime * .45f) * .6f + .4f),
                        Mat4.scaling(1.25f, 1.25f, 1.25f)));
        drawMesh(models.weapons[engine.selectedWeapon], preview, skinTint(engine.selectedSkin), .12f, 1f);
    }

    private void drawMatch() {
        ensureShadowTarget();
        Vec3 focus = new Vec3(engine.player.position.x, engine.player.position.y + 1.25f, engine.player.position.z);
        float yaw = engine.player.inVehicle && engine.player.vehicle != null ? engine.player.vehicle.heading : engine.player.yaw;
        float pitch = engine.player.pitch;
        Vec3 direction = GameEngine.directionFromAngles(yaw, pitch);
        boolean firstPerson = engine.input.aim && !engine.player.inVehicle;
        float distance = engine.player.inVehicle ? 8.5f : firstPerson ? 0f : engine.input.aim ? 2.2f : 4.8f;
        CameraRig.Pose camera = CameraRig.resolve(engine.world, focus, direction, distance, firstPerson);
        Vec3 eye = camera.eye;
        Vec3 center = camera.target;
        float fov = firstPerson ? 42f / Math.max(1f, engine.currentWeaponSpec() == null ? 1f : engine.currentWeaponSpec().scope * .55f) : 55f;
        float[] projection = Mat4.perspective((float) Math.toRadians(fov), (float) width / height, .08f, 2600f).m;
        float[] view = Mat4.lookAt(eye, center, new Vec3(0, 1, 0)).m;
        currentProjection = projection;
        currentView = view;

        Vec3 sun = Vec3.normalize(new Vec3(.45f, .35f + engine.dayFactor() * .65f, .25f));
        float[] lightVP = makeLightVP(focus, sun);
        if (engine.graphicsQuality > 0 && shadowSupported) renderShadowMap(focus, sun, lightVP);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, width, height);
        float day = engine.dayFactor();
        GLES30.glClearColor(.02f + day * .08f, .03f + day * .10f, .06f + day * .15f, 1f);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        drawSky(eye, projection, view, day);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
        GLES30.glUseProgram(mainProgram);
        Vec3 fogColor = new Vec3(.10f + day * .30f, .13f + day * .34f, .17f + day * .38f);
        setMainFrameUniforms(projection, view, eye, sun, engine.fogDensity(), engine.graphicsQuality > 0 && shadowSupported);
        GLES30.glUniform3f(mainUniforms.fogColor, fogColor.x, fogColor.y, fogColor.z);
        GLES30.glUniform1f(mainUniforms.time, engine.worldTime);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTexture);
        GLES30.glUniform1i(mainUniforms.shadowMap, 0);
        GLES30.glUniformMatrix4fv(mainUniforms.lightVP, 1, false, lightVP, 0);

        drawWorldChunks(eye);
        drawPickups();
        drawVehicles();
        drawHeroTrees(eye);
        drawEnemies();
        if (!firstPerson || engine.player.inVehicle) {
            int character = engine.selectedCharacter;
            drawHumanoid(engine.player.position, engine.player.yaw, character, engine.selectedOutfit,
                    engine.player.animation, engine.matchTime, currentWeaponIndex(), engine.player.inVehicle ? .78f : 1f, true);
        }
        drawGrenades();
        drawEffects();
        drawRain(eye, projection, view, dtForWeather());
    }

    private static boolean isHeroTreeSlot(int index) { return index % 17 == 0; }

    /** Draw detailed trees close to the player; every other hero slot keeps a procedural LOD. */
    private void drawHeroTrees(Vec3 eye) {
        if (eye == null) return;
        int detailedLimit = engine.graphicsQuality == 0 ? 0 : engine.graphicsQuality == 1 ? 12 : 24;
        float detailedDistance = engine.graphicsQuality == 2 ? 140f : 90f;
        int detailedDrawn = 0;
        for (int i = 0; i < engine.world.trees.size(); i++) {
            if (!isHeroTreeSlot(i)) continue;
            Vec3 tree = engine.world.trees.get(i);
            float distance = Vec3.distance2D(eye, tree);
            float scale = .75f + (float) (Math.sin(tree.x * 3.1f + tree.z) * .5 + .5) * .65f;
            float rotation = (float) (Math.sin(tree.x * .17f + tree.z * .13f) * Math.PI);
            Mat4 root = Mat4.multiply(Mat4.translation(tree.x, tree.y, tree.z),
                    Mat4.rotationY(rotation));
            root = Mat4.multiply(root, Mat4.scaling(scale, scale, scale));
            AssetModelLoader.Model model = null;
            if (distance < detailedDistance && detailedDrawn < detailedLimit) {
                // Try the deterministic slot first, then another loaded variant.
                for (int offset = 0; offset < realisticTrees.length; offset++) {
                    AssetModelLoader.Model candidate = realisticTrees[(i + offset) % realisticTrees.length];
                    if (candidate != null) { model = candidate; break; }
                }
            }
            if (model != null) {
                for (Mesh part : model.parts) drawMesh(part, root, 0xffffff, 0f, 1f);
                detailedDrawn++;
            } else {
                // Baked near and far chunks both skip hero slots. Never leave a hole,
                // including when a chunk is drawn beyond the detailed-tree distance.
                drawMesh(distance < 180f && engine.graphicsQuality > 0
                        ? proceduralHeroTree : proceduralHeroTreeFar, root, 0xffffff, 0f, 1f);
            }
        }
    }

    private float dtForWeather() { return frameDt; }

    private float[] makeLightVP(Vec3 focus, Vec3 sun) {
        Vec3 eye = Vec3.add(focus, Vec3.scale(sun, 150f));
        float[] lightView = Mat4.lookAt(eye, focus, new Vec3(0, 1, 0)).m;
        float[] lightProjection = Mat4.ortho(-130f, 130f, -130f, 130f, 1f, 320f).m;
        Mat4 result = new Mat4();
        Mat4.multiplyInto(lightProjection, lightView, result.m);
        return result.m;
    }

    private void setMainFrameUniforms(float[] projection, float[] view, Vec3 camera, Vec3 light, float fog, boolean shadow) {
        GLES30.glUniformMatrix4fv(mainUniforms.projection, 1, false, projection, 0);
        GLES30.glUniformMatrix4fv(mainUniforms.view, 1, false, view, 0);
        GLES30.glUniform3f(mainUniforms.camera, camera.x, camera.y, camera.z);
        GLES30.glUniform3f(mainUniforms.lightDir, light.x, light.y, light.z);
        GLES30.glUniform1f(mainUniforms.fogDensity, fog);
        GLES30.glUniform1f(mainUniforms.useShadow, shadow ? 1f : 0f);
        GLES30.glUniform1f(mainUniforms.alpha, 1f);
        GLES30.glUniform1f(mainUniforms.emission, 0f);
        GLES30.glUniform3f(mainUniforms.tint, 1f, 1f, 1f);
        GLES30.glUniform1f(mainUniforms.useTexture, 0f);
        GLES30.glUniform1f(mainUniforms.alphaMode, 0f);
        GLES30.glUniform1f(mainUniforms.alphaCutoff, .5f);
        GLES30.glUniform1i(mainUniforms.baseTexture, 1);
    }

    private void drawWorldChunks(Vec3 eye) {
        float drawDistance = engine.graphicsQuality == 0 ? 600f : engine.graphicsQuality == 1 ? 1150f : 2200f;
        for (Chunk chunk : chunks) {
            float distance = Vec3.distance2D(eye, new Vec3(chunk.centerX, 0, chunk.centerZ));
            if (distance > drawDistance + 500f) continue;
            boolean near = engine.graphicsQuality > 0 && (engine.graphicsQuality == 2 || distance < 720f);
            drawMesh(near ? chunk.near : chunk.far, new Mat4(), 0xffffff, 0f, 1f);
            if (chunk.water != null && distance < drawDistance) {
                GLES30.glEnable(GLES30.GL_BLEND);
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
                GLES30.glDepthMask(false);
                drawMesh(chunk.water, new Mat4(), 0x6ab7d0, .05f, .62f);
                GLES30.glDepthMask(true);
                GLES30.glDisable(GLES30.GL_BLEND);
            }
        }
    }

    private void drawSky(Vec3 eye, float[] projection, float[] view, float day) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(false);
        GLES30.glUseProgram(skyProgram);
        int p = GLES30.glGetUniformLocation(skyProgram, "uProjection");
        int v = GLES30.glGetUniformLocation(skyProgram, "uView");
        int m = GLES30.glGetUniformLocation(skyProgram, "uModel");
        int d = GLES30.glGetUniformLocation(skyProgram, "uDay");
        GLES30.glUniformMatrix4fv(p, 1, false, projection, 0);
        GLES30.glUniformMatrix4fv(v, 1, false, view, 0);
        Mat4 model = Mat4.multiply(Mat4.translation(eye.x, eye.y, eye.z), Mat4.scaling(2200f, 2200f, 2200f));
        GLES30.glUniformMatrix4fv(m, 1, false, model.m, 0);
        GLES30.glUniform1f(d, day);
        models.sky.draw();
        GLES30.glDepthMask(true);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }

    private int currentWeaponIndex() {
        GameEngine.WeaponState state = engine.currentWeaponState();
        return state == null ? 0 : state.weaponIndex;
    }

    private void drawHumanoid(Vec3 position, float yaw, int characterIndex, int outfit, String animation,
                              float phase, int weaponIndex, float scale, boolean showWeapon) {
        GameData.CharacterSpec spec = GameData.CHARACTERS[positiveModulo(characterIndex, GameData.CHARACTERS.length)];
        Mat4 root = Mat4.multiply(Mat4.translation(position.x, position.y, position.z),
                Mat4.multiply(Mat4.rotationY(yaw), Mat4.scaling(scale, scale, scale)));
        float walk = animation.equals("walk") || animation.equals("run") ? (float) Math.sin(phase * (animation.equals("run") ? 13f : 8f)) : 0f;
        float crouch = animation.equals("crouch") ? -.28f : 0f;
        float death = animation.equals("death") ? 1.45f : 0f;
        if (death > 0f) root = Mat4.multiply(root, Mat4.rotationZ(death));
        root = Mat4.multiply(root, Mat4.translation(0, crouch, 0));
        int uniform = outfitColor(spec.uniform, outfit);
        int accent = spec.accent;
        float armSwing = walk * .65f;
        float shoot = animation.equals("shoot") ? 1.05f : 0f;
        float reload = animation.equals("reload") ? (float) Math.sin(phase * 8f) * .35f : 0f;
        part(models.torso, root, 0, 1.15f, 0, 0, 0, 0, 1, 1, 1, uniform, 0f);
        part(models.head, root, 0, 1.78f, 0, 0, 0, 0, 1, 1, 1, spec.skin, 0f);
        part(models.hair[spec.hairStyle % models.hair.length], root, 0, 1.82f, 0, 0, 0, 0, 1, 1, 1, spec.hair, 0f);
        part(models.upperArm, root, -.40f, 1.28f, 0, shoot + armSwing + reload, 0, -.12f, 1, 1, 1, uniform, 0f);
        part(models.upperArm, root, .40f, 1.28f, 0, shoot - armSwing - reload, 0, .12f, 1, 1, 1, uniform, 0f);
        part(models.lowerArm, root, -.40f, .88f, shoot * .25f, shoot + armSwing + reload, 0, 0, 1, 1, 1, spec.skin, 0f);
        part(models.lowerArm, root, .40f, .88f, shoot * .25f, shoot - armSwing - reload, 0, 0, 1, 1, 1, spec.skin, 0f);
        part(models.hand, root, -.40f, .62f, shoot * .45f, 0, 0, 0, 1, 1, 1, spec.skin, 0f);
        part(models.hand, root, .40f, .62f, shoot * .45f, 0, 0, 0, 1, 1, 1, spec.skin, 0f);
        part(models.upperLeg, root, -.17f, .58f, 0, -walk * .65f, 0, 0, 1, 1, 1, darken(uniform, 25), 0f);
        part(models.upperLeg, root, .17f, .58f, 0, walk * .65f, 0, 0, 1, 1, 1, darken(uniform, 25), 0f);
        part(models.lowerLeg, root, -.17f, .16f, walk * .25f, walk * .45f, 0, 0, 1, 1, 1, darken(uniform, 40), 0f);
        part(models.lowerLeg, root, .17f, .16f, -walk * .25f, -walk * .45f, 0, 0, 1, 1, 1, darken(uniform, 40), 0f);
        part(models.boot, root, -.17f, .02f, .08f + walk * .2f, 0, 0, 0, 1, 1, 1, 0x292d31, 0f);
        part(models.boot, root, .17f, .02f, .08f - walk * .2f, 0, 0, 0, 1, 1, 1, 0x292d31, 0f);
        part(models.torso, root, 0, 1.15f, .22f, 0, 0, 0, .78f, .55f, .18f, accent, .03f);
        if (showWeapon && !animation.equals("death")) {
            Mat4 weaponRoot = Mat4.multiply(root, Mat4.translation(.30f, 1.12f + crouch * .2f, .48f + shoot * .25f));
            weaponRoot = Mat4.multiply(weaponRoot, Mat4.rotationX(-.10f + reload));
            drawMesh(models.weapons[positiveModulo(weaponIndex, models.weapons.length)], weaponRoot,
                    characterIndex == engine.selectedCharacter ? skinTint(engine.selectedSkin) : 0xffffff, .04f, 1f);
        }
    }

    private void part(Mesh mesh, Mat4 root, float x, float y, float z, float rx, float ry, float rz,
                      float sx, float sy, float sz, int color, float emission) {
        Mat4 local = Mat4.translation(x, y, z);
        local = Mat4.multiply(local, Mat4.rotationY(ry));
        local = Mat4.multiply(local, Mat4.rotationX(rx));
        local = Mat4.multiply(local, Mat4.rotationZ(rz));
        local = Mat4.multiply(local, Mat4.scaling(sx, sy, sz));
        drawMesh(mesh, Mat4.multiply(root, local), color, emission, 1f);
    }

    private void drawVehicles() {
        for (GameEngine.Vehicle vehicle : engine.vehicles) {
            float distance = Vec3.distance2D(engine.player.position, vehicle.position);
            if (distance > 320f) continue;
            Mat4 root = Mat4.multiply(Mat4.translation(vehicle.position.x, vehicle.position.y, vehicle.position.z),
                    Mat4.rotationY(vehicle.heading));
            int typeIndex = vehicle.typeIndex;
            GameData.VehicleSpec spec = vehicle.spec();
            AssetModelLoader.Model asset = typeIndex >= 0 && typeIndex < realisticVehicles.length
                    ? realisticVehicles[typeIndex] : null;
            if (asset != null) {
                // The exported model already contains its body and wheels.
                for (Mesh part : asset.parts) drawMesh(part, root, 0xffffff, 0f, 1f);
                continue;
            }
            drawMesh(models.vehicles[typeIndex], root, 0xffffff, 0f, 1f);
            boolean motorcycle = spec.type.equals("Motorcycle");
            float length = motorcycle ? 1.5f : spec.type.equals("Sports car") ? 1.35f : 1.45f;
            float width = motorcycle ? 0f : spec.type.equals("Sports car") ? .88f : .83f;
            float wheelAngle = vehicle.speed * engine.matchTime * 2f;
            if (motorcycle) {
                drawWheel(root, 0, spec.wheelRadius, length, wheelAngle, spec.wheelRadius);
                drawWheel(root, 0, spec.wheelRadius, -length, wheelAngle, spec.wheelRadius);
            } else {
                for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2)
                    drawWheel(root, x * width, spec.wheelRadius, z * length, wheelAngle, spec.wheelRadius);
            }
        }
    }

    private void drawWheel(Mat4 root, float x, float y, float z, float angle, float radius) {
        Mat4 local = Mat4.multiply(Mat4.translation(x, y, z), Mat4.rotationX(angle));
        local = Mat4.multiply(local, Mat4.scaling(radius / .46f, radius / .46f, radius / .46f));
        drawMesh(models.wheel, Mat4.multiply(root, local), 0xffffff, 0f, 1f);
    }

    private void drawEnemies() {
        for (GameEngine.Enemy enemy : engine.enemies) {
            if ((!enemy.alive && enemy.deathTimer <= 0f) || Vec3.distance2D(engine.player.position, enemy.position) > 300f) continue;
            int character = (enemy.weaponIndex + enemy.difficulty * 3) % GameData.CHARACTERS.length;
            String animation = !enemy.alive ? "death" : enemy.state == GameEngine.EnemyState.ATTACK ? "shoot" : enemy.state == GameEngine.EnemyState.PATROL ? "walk" : "idle";
            drawHumanoid(enemy.position, enemy.yaw, character, enemy.difficulty + 1, animation,
                    engine.matchTime + enemy.position.x * .01f, enemy.weaponIndex, 1f, true);
        }
    }

    private void drawPickups() {
        for (GameEngine.Pickup pickup : engine.pickups) {
            if (!pickup.active || Vec3.distance2D(engine.player.position, pickup.position) > 150f) continue;
            float bob = (float) Math.sin(engine.matchTime * 3f + pickup.position.x) * .15f;
            Mat4 model = Mat4.multiply(Mat4.translation(pickup.position.x, pickup.position.y + bob, pickup.position.z),
                    Mat4.scaling(.75f, .75f, .75f));
            int color = pickup.kind == 0 ? 0xffc857 : pickup.kind == 1 ? 0x79bfff : pickup.kind == 2 ? 0x71e6a1 : 0xc39bff;
            drawMesh(models.pickup, model, color, .45f, .9f);
        }
    }

    private void drawGrenades() {
        for (GameEngine.Grenade grenade : engine.grenades) {
            drawMesh(models.grenade, Mat4.translation(grenade.position.x, grenade.position.y, grenade.position.z), 0xffffff, .05f, 1f);
        }
    }

    private void drawEffects() {
        lineBuffer.clear();
        int lines = 0;
        for (GameEngine.Effect effect : engine.effects) {
            float alpha = Math.max(0f, effect.ttl / effect.maxTtl);
            if (effect.kind == 0) {
                if (lines < 650) {
                    lineBuffer.put(effect.a.x).put(effect.a.y).put(effect.a.z);
                    lineBuffer.put(effect.b.x).put(effect.b.y).put(effect.b.z);
                    lines++;
                }
            } else {
                float scale = effect.kind == 3 ? (1f - alpha) * 8f + .5f : effect.kind == 1 ? .28f : .16f;
                Mat4 model = Mat4.multiply(Mat4.translation(effect.a.x, effect.a.y, effect.a.z), Mat4.scaling(scale, scale, scale));
                drawMesh(models.pickup, model, effect.color, 1.2f, alpha);
            }
        }
        if (lines > 0) drawLineBuffer(lines, 0xffe0a0, .75f);
    }

    private void drawRain(Vec3 eye, float[] projection, float[] view, float dt) {
        float amount = engine.rainAmount();
        if (amount <= 0f) return;
        lineBuffer.clear();
        int lines = 0;
        for (int i = 0; i < rainDrops.length; i += 4) {
            rainDrops[i + 1] -= rainDrops[i + 3] * dt;
            if (rainDrops[i + 1] < -8f) rainDrops[i + 1] = 30f + rainRandom.nextFloat() * 10f;
            float x = eye.x + rainDrops[i], y = eye.y + rainDrops[i + 1], z = eye.z + rainDrops[i + 2];
            if (lines < 650) {
                lineBuffer.put(x).put(y).put(z).put(x - .15f).put(y + 1.1f).put(z + .08f);
                lines++;
            }
        }
        if (lines > 0) drawLineBuffer(lines, 0x9bc9e8, .25f * amount);
    }

    private void drawLineBuffer(int lines, int color, float alpha) {
        lineBuffer.flip();
        GLES30.glUseProgram(lineProgram);
        int p = GLES30.glGetUniformLocation(lineProgram, "uProjection");
        int v = GLES30.glGetUniformLocation(lineProgram, "uView");
        // The current view/projection are installed by drawMatch before effects.
        // Recompute them from the active camera uniforms is not possible, so use
        // the matrices saved by drawLineBatch below.
        GLES30.glUniformMatrix4fv(p, 1, false, currentProjection, 0);
        GLES30.glUniformMatrix4fv(v, 1, false, currentView, 0);
        GLES30.glUniform3f(GLES30.glGetUniformLocation(lineProgram, "uColor"),
                ((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f);
        GLES30.glUniform1f(GLES30.glGetUniformLocation(lineProgram, "uAlpha"), alpha);
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        int[] handle = new int[1];
        GLES30.glGenBuffers(1, handle, 0);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, handle[0]);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, lineBuffer.remaining() * 4, lineBuffer, GLES30.GL_STREAM_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0);
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, lines * 2);
        GLES30.glDeleteBuffers(1, handle, 0);
        GLES30.glDisable(GLES30.GL_BLEND);
        lineBuffer.clear();
    }

    // Saved for the line shader; assigned at the start of every match frame.
    private float[] currentProjection = Mat4.perspective(.8f, 1f, .1f, 100f).m;
    private float[] currentView = new Mat4().m;

    private void drawMesh(Mesh mesh, Mat4 model, int color, float emission, float alpha) {
        float[] c = MeshBuilder.color(color);
        mesh.ensureUploaded();
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
        int texture = mesh.getTexture();
        boolean textured = texture != 0;
        GLES30.glUseProgram(mainProgram);
        GLES30.glUniformMatrix4fv(mainUniforms.model, 1, false, model.m, 0);
        GLES30.glUniform3f(mainUniforms.tint, c[0], c[1], c[2]);
        GLES30.glUniform1f(mainUniforms.emission, emission);
        GLES30.glUniform1f(mainUniforms.alpha, alpha);
        GLES30.glUniform1f(mainUniforms.useTexture, textured ? 1f : 0f);
        GLES30.glUniform1f(mainUniforms.alphaMode, mesh.getAlphaMode());
        GLES30.glUniform1f(mainUniforms.alphaCutoff, mesh.getAlphaCutoff());
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture);
        GLES30.glUniform1i(mainUniforms.baseTexture, 1);
        boolean blended = alpha < 1f || mesh.getAlphaMode() == Mesh.ALPHA_BLEND;
        if (blended) {
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
            GLES30.glDepthMask(false);
        }
        mesh.draw();
        if (blended) {
            GLES30.glDepthMask(true);
            GLES30.glDisable(GLES30.GL_BLEND);
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
    }

    private void renderShadowMap(Vec3 focus, Vec3 sun, float[] lightVP) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo);
        GLES30.glViewport(0, 0, shadowSize, shadowSize);
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        GLES30.glUseProgram(shadowProgram);
        int light = GLES30.glGetUniformLocation(shadowProgram, "uLightVP");
        int model = GLES30.glGetUniformLocation(shadowProgram, "uModel");
        GLES30.glUniformMatrix4fv(light, 1, false, lightVP, 0);
        for (Chunk chunk : chunks) {
            if (Vec3.distance2D(focus, new Vec3(chunk.centerX, 0, chunk.centerZ)) > 260f) continue;
            GLES30.glUniformMatrix4fv(model, 1, false, new Mat4().m, 0);
            chunk.near.draw();
        }
        for (GameEngine.Enemy enemy : engine.enemies) {
            if (!enemy.alive || Vec3.distance2D(focus, enemy.position) > 130f) continue;
            Mat4 root = Mat4.translation(enemy.position.x, enemy.position.y, enemy.position.z);
            GLES30.glUniformMatrix4fv(model, 1, false, root.m, 0);
            models.torso.draw();
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
    }

    private void ensureShadowTarget() {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        int desired = engine.graphicsQuality == 2 ? 1024 : engine.graphicsQuality == 1 ? 512 : 0;
        if (desired == 0) { shadowSupported = false; return; }
        if (shadowSupported && desired == shadowSize) return;
        if (shadowFbo != 0) GLES30.glDeleteFramebuffers(1, new int[]{shadowFbo}, 0);
        if (shadowTexture != 0) GLES30.glDeleteTextures(1, new int[]{shadowTexture}, 0);
        shadowFbo = 0; shadowTexture = 0; shadowSupported = false;
        int[] handle = new int[1];
        GLES30.glGenFramebuffers(1, handle, 0); shadowFbo = handle[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo);
        GLES30.glGenTextures(1, handle, 0); shadowTexture = handle[0];
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTexture);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, desired, desired, 0,
                GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTexture, 0);
        GLES30.glDrawBuffers(1, new int[]{GLES30.GL_NONE}, 0);
        GLES30.glReadBuffer(GLES30.GL_NONE);
        shadowSupported = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE;
        shadowSize = desired;
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
    }

    private static int createProgram(String vertexSource, String fragmentSource) {
        int vertex = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource);
        int fragment = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource);
        int program = GLES30.glCreateProgram();
        GLES30.glAttachShader(program, vertex);
        GLES30.glAttachShader(program, fragment);
        GLES30.glLinkProgram(program);
        int[] status = new int[1];
        GLES30.glGetProgramiv(program, GLES30.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) throw new RuntimeException("Shader link failed: " + GLES30.glGetProgramInfoLog(program));
        GLES30.glDeleteShader(vertex); GLES30.glDeleteShader(fragment);
        return program;
    }

    private static int compileShader(int type, String source) {
        int shader = GLES30.glCreateShader(type);
        GLES30.glShaderSource(shader, source);
        GLES30.glCompileShader(shader);
        int[] status = new int[1];
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) throw new RuntimeException("Shader compilation failed: " + GLES30.glGetShaderInfoLog(shader));
        return shader;
    }

    private static int outfitColor(int base, int outfit) {
        int[] colors = {0x46604a, 0x6b5b43, 0x52677a, 0x553e68};
        int blend = colors[positiveModulo(outfit - 1, colors.length)];
        if (outfit <= 0) return base;
        int r = ((((base >> 16) & 255) + ((blend >> 16) & 255)) / 2);
        int g = ((((base >> 8) & 255) + ((blend >> 8) & 255)) / 2);
        int b = (((base & 255) + (blend & 255)) / 2);
        return GameData.rgb(r, g, b);
    }
    private static int skinTint(int skin) {
        switch (positiveModulo(skin, 4)) {
            case 1: return 0xe0c39a;
            case 2: return 0x8ea9c7;
            case 3: return 0x74e1dc;
            default: return 0xffffff;
        }
    }
    private static int darken(int color, int amount) {
        return GameData.rgb(Math.max(0, ((color >> 16) & 255) - amount),
                Math.max(0, ((color >> 8) & 255) - amount), Math.max(0, (color & 255) - amount));
    }
    private static int positiveModulo(int value, int modulus) { return ((value % modulus) + modulus) % modulus; }
}
