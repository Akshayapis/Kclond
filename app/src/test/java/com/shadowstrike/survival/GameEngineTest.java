package com.shadowstrike.survival;

import org.junit.Test;

import static org.junit.Assert.*;

public class GameEngineTest {
    @Test public void originalContentCountsAreComplete() {
        assertEquals(12, GameData.CHARACTERS.length);
        assertEquals(15, GameData.WEAPONS.length);
        assertEquals(6, GameData.VEHICLES.length);
        assertEquals(30, GameEngine.AI_COUNT);
        for (GameData.Weapon weapon : GameData.WEAPONS) {
            assertTrue(weapon.magazine > 0);
            assertTrue(weapon.rpm > 0);
            assertTrue(weapon.range > 0);
        }
    }

    @Test public void worldIsDeterministicAndThreeKilometersWide() {
        World first = new World(0), second = new World(0);
        assertEquals(World.SIZE, 3000f, .001f);
        assertEquals(first.heightAt(123f, -456f), second.heightAt(123f, -456f), .001f);
        assertEquals(first.buildings.size(), second.buildings.size());
        assertTrue(first.trees.size() > 100);
        assertTrue(first.collides(World.HALF + 1, 0, 1));
    }

    @Test public void matchStartsWithThirtyOpponentsAndSixVehicles() {
        GameEngine engine = new GameEngine();
        engine.startMatch();
        assertEquals(GameEngine.Screen.MATCH, engine.screen);
        assertEquals(30, engine.enemies.size());
        assertEquals(6, engine.vehicles.size());
        assertEquals(2, engine.player.weapons.size());
        assertTrue(engine.pickups.size() >= 70);
        assertTrue(engine.aliveEnemies() == 30);
    }

    @Test public void shootingConsumesAmmoAndDamagesTarget() {
        GameEngine engine = new GameEngine();
        engine.startMatch();
        GameEngine.Enemy target = engine.enemies.get(0);
        target.position.set(engine.player.position.x, engine.player.position.y, engine.player.position.z + 10f);
        target.health = 1000f;
        engine.player.yaw = 0;
        engine.player.pitch = 0;
        engine.player.fireCooldown = 0;
        GameEngine.WeaponState state = engine.currentWeaponState();
        int magazine = state.magazine;
        engine.shoot();
        assertEquals(magazine - 1, state.magazine);
        assertTrue(target.health < 1000f);
        assertFalse(engine.effects.isEmpty());
    }

    @Test public void reloadStartsAndVehicleCanBeDrivenAndExited() {
        GameEngine engine = new GameEngine();
        engine.startMatch();
        GameEngine.WeaponState state = engine.currentWeaponState();
        state.magazine = 0;
        state.reserve = 20;
        engine.player.reloadTimer = 0;
        engine.reload();
        assertTrue(engine.player.reloadTimer > 0);

        GameEngine.Vehicle vehicle = engine.vehicles.get(0);
        vehicle.position.set(engine.player.position.x + 2, engine.player.position.y, engine.player.position.z);
        vehicle.occupied = false;
        engine.enterExitVehicle();
        assertTrue(engine.player.inVehicle);
        engine.setThrottle(1);
        float oldX = vehicle.position.x, oldZ = vehicle.position.z;
        engine.update(.05f);
        assertTrue(vehicle.speed != 0 || oldX != vehicle.position.x || oldZ != vehicle.position.z);
        engine.enterExitVehicle();
        assertFalse(engine.player.inVehicle);
    }

    @Test public void winAndReturnToLobbyAreRealStateTransitions() {
        GameEngine engine = new GameEngine();
        engine.startMatch();
        for (GameEngine.Enemy enemy : engine.enemies) enemy.alive = false;
        engine.update(.016f);
        assertEquals(GameEngine.Screen.RESULT, engine.screen);
        assertTrue(engine.resultWin);
        engine.returnToLobby();
        assertEquals(GameEngine.Screen.LOBBY, engine.screen);
        assertEquals(0, engine.enemies.size());
    }

    @Test public void matrixTransformUsesOpenGLConventions() {
        Vec3 transformed = Mat4.transformPoint(Mat4.translation(2, 3, 4), 1, 1, 1);
        assertEquals(3, transformed.x, .001);
        assertEquals(4, transformed.y, .001);
        assertEquals(5, transformed.z, .001);
        Vec3 rotated = Mat4.transformPoint(Mat4.rotationY((float) Math.PI / 2), 0, 0, 1);
        assertEquals(1, rotated.x, .001);
        assertEquals(0, rotated.z, .001);
    }
}
