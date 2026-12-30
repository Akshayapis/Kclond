package com.shadowstrike.survival;

import java.util.ArrayList;
import java.util.Random;

/**
 * Deterministic 3 km x 3 km survival world. The simulation and renderer share this
 * description, so collision, AI navigation and visible terrain agree.
 */
public final class World {
    public static final float SIZE = 3000f;
    public static final float HALF = SIZE * .5f;
    public static final float[] BRIDGE_Z = {-430f, 360f};

    public final int seed;
    public final int mapIndex;
    public final ArrayList<Building> buildings = new ArrayList<>();
    public final ArrayList<Vec3> trees = new ArrayList<>();
    public final ArrayList<Vec3> coverPoints = new ArrayList<>();
    public final ArrayList<Road> roads = new ArrayList<>();

    public World(int mapIndex) {
        this.mapIndex = mapIndex;
        this.seed = 7319 + mapIndex * 101;
        generateLandmarks();
        generateRoads();
        generateTreesAndCover();
    }

    public static final class Building {
        public final float x, z, width, depth, height;
        public final String kind;
        Building(float x, float z, float width, float depth, float height, String kind) {
            this.x = x; this.z = z; this.width = width; this.depth = depth;
            this.height = height; this.kind = kind;
        }
        public boolean contains(float px, float pz, float padding) {
            return Math.abs(px - x) <= width * .5f + padding && Math.abs(pz - z) <= depth * .5f + padding;
        }
        public float baseY() { return heightAtStatic(x, z, 0); }
    }

    public static final class Road {
        public final float x1, z1, x2, z2, width;
        Road(float x1, float z1, float x2, float z2, float width) {
            this.x1 = x1; this.z1 = z1; this.x2 = x2; this.z2 = z2; this.width = width;
        }
    }

    private void generateLandmarks() {
        // City, military base, airport, villages, factories and warehouses are
        // deliberately laid out as original landmarks rather than copied maps.
        addCluster(-690f, -520f, 18, 95f, 75f, "city");
        addCluster(690f, -690f, 10, 48f, 38f, "military");
        addCluster(820f, 690f, 7, 62f, 30f, "airport");
        addCluster(-900f, 790f, 12, 42f, 24f, "village");
        addCluster(170f, -930f, 8, 72f, 42f, "factory");
        addCluster(250f, 930f, 7, 58f, 32f, "warehouse");
        addCluster(-100f, 80f, 5, 38f, 22f, "abandoned");

        buildings.add(new Building(690f, -690f, 150f, 100f, 12f, "hangar"));
        buildings.add(new Building(820f, 690f, 260f, 46f, 9f, "runway"));
        buildings.add(new Building(170f, -930f, 120f, 90f, 28f, "factory"));
        buildings.add(new Building(250f, 930f, 130f, 80f, 18f, "warehouse"));
        buildings.add(new Building(-690f, -520f, 70f, 70f, 58f, "tower"));
        for (int i = 0; i < 12; i++) {
            float angle = i * (float) Math.PI * 2f / 12f;
            buildings.add(new Building((float) Math.cos(angle) * 1120f,
                    (float) Math.sin(angle) * 1120f, 24f, 24f, 15f + (i % 3) * 5f, "watchtower"));
        }
    }

    private void addCluster(float cx, float cz, int count, float spread, float maxHeight, String kind) {
        Random random = new Random(seed + (int) (cx * 13 + cz * 7));
        for (int i = 0; i < count; i++) {
            float x = cx + (random.nextFloat() - .5f) * spread * 2f;
            float z = cz + (random.nextFloat() - .5f) * spread * 2f;
            float w = 18f + random.nextFloat() * (kind.equals("city") ? 38f : 28f);
            float d = 18f + random.nextFloat() * (kind.equals("city") ? 38f : 28f);
            float h = 8f + random.nextFloat() * maxHeight;
            if (kind.equals("village")) h = 5f + random.nextFloat() * 8f;
            if (kind.equals("airport")) h = 5f + random.nextFloat() * 7f;
            buildings.add(new Building(x, z, w, d, h, kind));
        }
    }

    private void generateRoads() {
        roads.add(new Road(-1350f, -520f, 1350f, -520f, 18f));
        roads.add(new Road(-690f, -1350f, -690f, 1350f, 16f));
        roads.add(new Road(690f, -1350f, 690f, 1350f, 18f));
        roads.add(new Road(-1350f, 690f, 1350f, 690f, 16f));
        roads.add(new Road(-1350f, 80f, 1350f, 80f, 12f));
        roads.add(new Road(-1200f, -1200f, 1200f, 1200f, 12f));
        roads.add(new Road(-1200f, 1200f, 1200f, -1200f, 12f));
    }

    private void generateTreesAndCover() {
        Random random = new Random(seed ^ 0x51f15e);
        int attempts = 0;
        while (trees.size() < 520 && attempts++ < 5000) {
            float x = (random.nextFloat() - .5f) * 2860f;
            float z = (random.nextFloat() - .5f) * 2860f;
            if (collides(x, z, 5f) || isWater(x, z) || nearRoad(x, z, 14f)) continue;
            // Forest belts are denser than the city and airport.
            if (Math.abs(x + 690f) < 180f && Math.abs(z + 520f) < 180f) continue;
            trees.add(new Vec3(x, heightAt(x, z), z));
        }
        for (Building building : buildings) {
            coverPoints.add(new Vec3(building.x + building.width * .5f + 3f, 0, building.z));
            coverPoints.add(new Vec3(building.x - building.width * .5f - 3f, 0, building.z));
            coverPoints.add(new Vec3(building.x, 0, building.z + building.depth * .5f + 3f));
            coverPoints.add(new Vec3(building.x, 0, building.z - building.depth * .5f - 3f));
        }
        for (int i = 0; i < 90; i++) {
            float x = (random.nextFloat() - .5f) * 2700f;
            float z = (random.nextFloat() - .5f) * 2700f;
            if (!collides(x, z, 2f)) coverPoints.add(new Vec3(x, heightAt(x, z), z));
        }
    }

    public float heightAt(float x, float z) {
        float height = heightAtStatic(x, z, mapIndex);
        // Bridge decks are part of the traversable terrain, not just decoration.
        return isBridge(x, z) ? height + 4f : height;
    }

    private static float heightAtStatic(float x, float z, int mapIndex) {
        float h = (float) (Math.sin(x * .0061) * 2.8 + Math.cos(z * .0053) * 2.2
                + Math.sin((x + z) * .0027) * 3.5);
        // Two original mountain ridges give the map a readable silhouette.
        float d1 = (float) Math.sqrt((x + 1030) * (x + 1030) + (z - 920) * (z - 920));
        float d2 = (float) Math.sqrt((x - 1110) * (x - 1110) + (z + 1010) * (z + 1010));
        h += Math.max(0f, 1f - d1 / 610f) * (mapIndex == 1 ? 125f : 92f);
        h += Math.max(0f, 1f - d2 / 520f) * 72f;
        if (mapIndex == 2) h += (float) Math.sin(x * .015) * Math.cos(z * .012) * 2f;
        float riverX = riverCenter(z, mapIndex);
        float riverDistance = Math.abs(x - riverX);
        if (riverDistance < 58f) h -= (58f - riverDistance) * .13f;
        return h;
    }

    public static float riverCenter(float z, int mapIndex) {
        return (float) (Math.sin(z * .0032 + mapIndex) * 230f + Math.cos(z * .0011) * 80f);
    }

    public boolean isBridge(float x, float z) {
        float riverX = riverCenter(z, mapIndex);
        if (Math.abs(x - riverX) > 82f) return false;
        for (float bridgeZ : BRIDGE_Z) if (Math.abs(z - bridgeZ) < 19f) return true;
        return false;
    }

    public boolean isWater(float x, float z) {
        return !isBridge(x, z) && Math.abs(x - riverCenter(z, mapIndex)) < 34f;
    }

    public boolean nearRoad(float x, float z, float padding) {
        for (Road road : roads) {
            float dx = road.x2 - road.x1, dz = road.z2 - road.z1;
            float length2 = dx * dx + dz * dz;
            float t = length2 < .01f ? 0f : ((x - road.x1) * dx + (z - road.z1) * dz) / length2;
            t = Math.max(0f, Math.min(1f, t));
            float px = road.x1 + dx * t, pz = road.z1 + dz * t;
            if (Vec3.distance2D(new Vec3(x, 0, z), new Vec3(px, 0, pz)) < road.width * .5f + padding) return true;
        }
        return false;
    }

    public boolean collides(float x, float z, float radius) {
        if (x < -HALF + radius || x > HALF - radius || z < -HALF + radius || z > HALF - radius) return true;
        for (Building building : buildings) {
            if (building.kind.equals("runway")) continue;
            if (building.contains(x, z, radius)) return true;
        }
        return false;
    }

    public boolean lineOfSight(Vec3 from, Vec3 to) {
        float distance = Vec3.distance2D(from, to);
        int steps = Math.max(1, (int) (distance / 9f));
        for (int i = 1; i < steps; i++) {
            float t = (float) i / steps;
            float x = from.x + (to.x - from.x) * t;
            float z = from.z + (to.z - from.z) * t;
            float y = from.y + (to.y - from.y) * t;
            for (Building building : buildings) {
                if (building.kind.equals("runway")) continue;
                if (building.contains(x, z, 0f) && y < heightAt(building.x, building.z) + building.height) return false;
            }
        }
        return true;
    }

    public Vec3 randomOpenPoint(Random random) {
        for (int i = 0; i < 200; i++) {
            float x = (random.nextFloat() - .5f) * 2700f;
            float z = (random.nextFloat() - .5f) * 2700f;
            if (!collides(x, z, 3f) && !isWater(x, z)) return new Vec3(x, heightAt(x, z), z);
        }
        return new Vec3(0, heightAt(0, 0), 0);
    }

    public Vec3 nearestCover(Vec3 from) {
        Vec3 best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Vec3 point : coverPoints) {
            float d = Vec3.distance2D(from, point);
            if (d > 3f && d < bestDistance && !collides(point.x, point.z, 1.5f)) {
                best = point; bestDistance = d;
            }
        }
        return best == null ? new Vec3(from.x + 20f, from.y, from.z + 20f) : best.copy();
    }


    /** Returns the distance to the first solid terrain/building hit along a ray. */
    public float raycastDistance(Vec3 origin, Vec3 direction, float maxDistance) {
        for (float distance = 1f; distance < maxDistance; distance += 2f) {
            float x = origin.x + direction.x * distance;
            float y = origin.y + direction.y * distance;
            float z = origin.z + direction.z * distance;
            if (x < -HALF || x > HALF || z < -HALF || z > HALF || y < heightAt(x, z)) return distance;
            for (Building building : buildings) {
                if (building.kind.equals("runway")) continue;
                if (building.contains(x, z, 0f) && y < heightAt(building.x, building.z) + building.height) return distance;
            }
        }
        return maxDistance;
    }

    public String regionAt(float x, float z) {
        if (Vec3.distance2D(new Vec3(x, 0, z), new Vec3(-690, 0, -520)) < 260) return "Blackwater City";
        if (Vec3.distance2D(new Vec3(x, 0, z), new Vec3(690, 0, -690)) < 240) return "Sentinel Base";
        if (Vec3.distance2D(new Vec3(x, 0, z), new Vec3(820, 0, 690)) < 300) return "Northstar Airport";
        if (Vec3.distance2D(new Vec3(x, 0, z), new Vec3(-900, 0, 790)) < 260) return "Ember Village";
        if (isWater(x, z)) return "Blackwater River";
        return "Frontier Wilds";
    }
}
