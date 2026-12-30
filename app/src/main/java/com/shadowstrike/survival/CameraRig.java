package com.shadowstrike.survival;

/**
 * Third-person camera boom resolution. This class deliberately has no Android
 * dependencies so camera collision can be verified by ordinary JVM tests.
 */
public final class CameraRig {
    public static final float GROUND_CLEARANCE = .45f;
    private static final float RAY_STEP = .20f;
    private static final float COLLISION_MARGIN = .30f;
    private static final float CAMERA_RADIUS = .20f;

    private CameraRig() { }

    public static final class Pose {
        public final Vec3 eye;
        public final Vec3 target;
        public final float boomLength;

        Pose(Vec3 eye, Vec3 target, float boomLength) {
            this.eye = eye;
            this.target = target;
            this.boomLength = boomLength;
        }
    }

    /**
     * Resolves a camera looking along {@code direction}. The focus is the
     * character/vehicle focus point, not the player's feet.
     */
    public static Pose resolve(World world, Vec3 focus, Vec3 direction,
                               float requestedDistance, boolean firstPerson) {
        Vec3 forward = Vec3.normalize(direction);
        if (forward.length() < .001f) forward = new Vec3(0, 0, 1);
        if (firstPerson || requestedDistance <= .001f) {
            Vec3 eye = focus.copy();
            eye.y += .30f;
            eye.y = Math.max(eye.y, world.heightAt(eye.x, eye.z) + GROUND_CLEARANCE);
            return new Pose(eye, Vec3.add(eye, forward), 0f);
        }

        // Preserve the established third-person framing: look at the focus,
        // with the camera raised one metre above the uncollided boom.
        Vec3 desired = Vec3.sub(focus, Vec3.scale(forward, requestedDistance));
        desired.y += 1.0f;
        desired.y = Math.max(desired.y,
                world.heightAt(desired.x, desired.z) + GROUND_CLEARANCE);
        Vec3 boom = Vec3.sub(desired, focus);
        float boomLength = boom.length();
        if (boomLength < .001f) return collapsedPose(focus, forward);
        Vec3 boomDirection = Vec3.scale(boom, 1f / boomLength);
        float hit = firstHit(world, focus, boomDirection, boomLength);

        // Never let a minimum boom push the eye past a near collision. If the
        // focus is against a wall, use a forward-looking fallback instead of
        // putting the camera inside the obstacle or making lookAt degenerate.
        float safeLength = hit >= 0f ? Math.max(0f, hit - COLLISION_MARGIN) : boomLength;
        if (safeLength < .001f) return collapsedPose(focus, forward);
        safeLength = Math.min(safeLength, boomLength);
        Vec3 eye = pointOnBoom(focus, boomDirection, safeLength, world);

        // Sampling can miss a thin terrain/building intersection between two
        // steps. Shorten conservatively if the final eye is still blocked.
        for (int attempt = 0; attempt < 8 && isBlocked(world, eye); attempt++) {
            safeLength = Math.max(0f, safeLength - RAY_STEP * 2f);
            if (safeLength < .001f) return collapsedPose(focus, forward);
            eye = pointOnBoom(focus, boomDirection, safeLength, world);
        }
        if (isBlocked(world, eye)) return collapsedPose(focus, forward);
        return new Pose(eye, focus, Vec3.distance(focus, eye));
    }

    private static Vec3 pointOnBoom(Vec3 focus, Vec3 direction, float distance, World world) {
        Vec3 point = Vec3.add(focus, Vec3.scale(direction, distance));
        point.y = Math.max(point.y, world.heightAt(point.x, point.z) + GROUND_CLEARANCE);
        return point;
    }

    private static Pose collapsedPose(Vec3 focus, Vec3 forward) {
        Vec3 eye = focus.copy();
        return new Pose(eye, Vec3.add(eye, forward), 0f);
    }

    private static boolean isBlocked(World world, Vec3 point) {
        if (point.x < -World.HALF || point.x > World.HALF
                || point.z < -World.HALF || point.z > World.HALF) return true;
        if (point.y < world.heightAt(point.x, point.z) + GROUND_CLEARANCE) return true;
        for (World.Building building : world.buildings) {
            if (building.kind.equals("runway")) continue;
            float top = world.heightAt(building.x, building.z) + building.height + .5f;
            if (building.contains(point.x, point.z, CAMERA_RADIUS) && point.y < top) return true;
        }
        return false;
    }

    /** Returns the nearest hit distance, or -1 when the complete boom is clear. */
    private static float firstHit(World world, Vec3 origin, Vec3 direction, float maxDistance) {
        float nearest = -1f;
        for (World.Building building : world.buildings) {
            if (building.kind.equals("runway")) continue;
            float hit = rayBuilding(world, building, origin, direction, maxDistance);
            if (hit >= 0f && (nearest < 0f || hit < nearest)) nearest = hit;
        }
        // Terrain and world-boundary checks are sampled at a smaller step than
        // the old camera code. Include both endpoints exactly.
        for (int step = 0; ; step++) {
            float distance = Math.min(maxDistance, step * RAY_STEP);
            Vec3 point = Vec3.add(origin, Vec3.scale(direction, distance));
            if (isBlocked(world, point)) {
                if (nearest < 0f || distance < nearest) nearest = distance;
                if (distance >= maxDistance) break;
            }
            if (distance >= maxDistance) break;
        }
        return nearest;
    }

    /** Slab intersection with the visible building box, expanded by camera radius. */
    private static float rayBuilding(World world, World.Building building,
                                     Vec3 origin, Vec3 direction, float maxDistance) {
        float base = world.heightAt(building.x, building.z);
        float minX = building.x - building.width * .5f - CAMERA_RADIUS;
        float maxX = building.x + building.width * .5f + CAMERA_RADIUS;
        float minY = base;
        float maxY = base + building.height + .5f;
        float minZ = building.z - building.depth * .5f - CAMERA_RADIUS;
        float maxZ = building.z + building.depth * .5f + CAMERA_RADIUS;
        float near = 0f, far = maxDistance;
        float[] origins = {origin.x, origin.y, origin.z};
        float[] directions = {direction.x, direction.y, direction.z};
        float[] minima = {minX, minY, minZ};
        float[] maxima = {maxX, maxY, maxZ};
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(directions[axis]) < .000001f) {
                if (origins[axis] < minima[axis] || origins[axis] > maxima[axis]) return -1f;
                continue;
            }
            float a = (minima[axis] - origins[axis]) / directions[axis];
            float b = (maxima[axis] - origins[axis]) / directions[axis];
            if (a > b) { float swap = a; a = b; b = swap; }
            near = Math.max(near, a);
            far = Math.min(far, b);
            if (near > far) return -1f;
        }
        return near <= maxDistance ? near : -1f;
    }
}
