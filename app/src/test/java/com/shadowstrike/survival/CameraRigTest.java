package com.shadowstrike.survival;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CameraRigTest {
    private static World worldWithoutBuildings() {
        World world = new World(0);
        world.buildings.clear();
        return world;
    }

    private static World worldWithBuilding() {
        World world = worldWithoutBuildings();
        world.buildings.add(new World.Building(0, 0, 4, 4, 10, "test"));
        return world;
    }

    @Test public void clearThirdPersonBoomKeepsRequestedFraming() {
        World world = worldWithoutBuildings();
        Vec3 focus = new Vec3(0, world.heightAt(0, 0) + 1.25f, 0);
        CameraRig.Pose pose = CameraRig.resolve(world, focus, new Vec3(0, 0, 1), 4.8f, false);
        assertEquals(4.8f, pose.boomLength, .35f);
        assertEquals(focus.x, pose.target.x, .001f);
        assertEquals(focus.y, pose.target.y, .001f);
        assertEquals(focus.z, pose.target.z, .001f);
        assertTrue(pose.eye.z < focus.z);
    }

    @Test public void buildingShortensBoomInsteadOfPuttingCameraInsideWall() {
        World world = worldWithBuilding();
        World.Building building = world.buildings.get(0);
        float base = world.heightAt(building.x, building.z);
        float front = building.z - building.depth * .5f;
        Vec3 focus = new Vec3(building.x, base + 1.25f, front - 1f);
        CameraRig.Pose pose = CameraRig.resolve(world, focus, new Vec3(0, 0, -1), 8f, false);
        assertTrue(pose.boomLength < 8f);
        assertTrue(pose.eye.z < front);
        assertFalse(building.contains(pose.eye.x, pose.eye.z, 0f));
    }

    @Test public void nearWallFallbackDoesNotCrossTheWall() {
        World world = worldWithBuilding();
        World.Building building = world.buildings.get(0);
        float base = world.heightAt(building.x, building.z);
        float front = building.z - building.depth * .5f;
        Vec3 focus = new Vec3(building.x, base + 1.25f, front - .05f);
        CameraRig.Pose pose = CameraRig.resolve(world, focus, new Vec3(0, 0, -1), 8f, false);
        assertEquals(0f, pose.boomLength, .001f);
        assertFalse(building.contains(pose.eye.x, pose.eye.z, 0f));
        assertEquals(focus.z - 1f, pose.target.z, .001f);
    }

    @Test public void cameraNeverDropsBelowTerrain() {
        World world = worldWithoutBuildings();
        Vec3 focus = new Vec3(0, world.heightAt(0, 0) + 1.25f, 0);
        CameraRig.Pose pose = CameraRig.resolve(world, focus, new Vec3(0, 1, 0), 4.8f, false);
        assertTrue(pose.eye.y >= world.heightAt(pose.eye.x, pose.eye.z)
                + CameraRig.GROUND_CLEARANCE - .001f);
    }

    @Test public void firstPersonHasNoBoomAndLooksAlongAimDirection() {
        World world = worldWithoutBuildings();
        Vec3 focus = new Vec3(0, world.heightAt(0, 0) + 1.25f, 0);
        CameraRig.Pose pose = CameraRig.resolve(world, focus, new Vec3(0, 0, 1), 20f, true);
        assertEquals(0f, pose.boomLength, .001f);
        assertEquals(focus.x, pose.eye.x, .001f);
        assertEquals(focus.y + .30f, pose.eye.y, .001f);
        assertEquals(focus.z + 1f, pose.target.z, .001f);
    }

    @Test public void vehicleBoomUsesSameCollisionResolution() {
        World world = worldWithoutBuildings();
        Vec3 focus = new Vec3(0, world.heightAt(0, 0) + 1.25f, 0);
        CameraRig.Pose pose = CameraRig.resolve(world, focus, new Vec3(0, 0, 1), 8.5f, false);
        assertTrue(pose.boomLength > 0f);
        assertTrue(pose.boomLength <= 8.5f + .35f);
    }
}
