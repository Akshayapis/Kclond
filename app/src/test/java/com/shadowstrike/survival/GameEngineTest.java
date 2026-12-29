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
        assertEquals(30, engine.aliveEnemies());
    }

    @Test public void everyWeaponFiresAndConsumesAmmo() {
        for (int i = 0; i < GameData.WEAPONS.length; i++) {
            GameEngine engine = new GameEngine();
            engine.selectedWeapon = i;
            engine.startMatch();
            GameEngine.Enemy target = engine.enemies.get(0);
            target.position.set(engine.player.position.x, engine.player.position.y, engine.player.position.z + 1f);
            target.health = 10000f;
            engine.player.yaw = 0;
            engine.player.pitch = 0;
            engine.player.fireCooldown = 0;
            GameEngine.WeaponState state = engine.currentWeaponState();
            int magazine = state.magazine;
            engine.shoot();
            assertEquals("weapon " + i + " ammo", magazine - 1, state.magazine);
            assertTrue("weapon " + i + " hit", target.health < 10000f);
            assertFalse("weapon " + i + " effects", engine.effects.isEmpty());
        }
    }

    @Test public void reloadCompletesAndTransfersReserveAmmo() {
        GameEngine engine = new GameEngine();
        engine.startMatch();
        quietEnemies(engine);
        engine.pickups.clear();
        GameEngine.WeaponState state = engine.currentWeaponState();
        GameData.Weapon weapon = GameData.WEAPONS[state.weaponIndex];
        state.magazine = 0;
        state.reserve = 20;
        engine.player.reloadTimer = 0;
        engine.reload();
        assertTrue(engine.player.reloadTimer > 0);
        for (int i = 0; i < 60; i++) engine.update(.05f);
        int expectedLoaded = Math.min(weapon.magazine, 20);
        assertEquals(expectedLoaded, state.magazine);
        assertEquals(20 - expectedLoaded, state.reserve);
        assertEquals(0f, engine.player.reloadTimer, .001f);
    }

    @Test public void everyVehicleAcceleratesAndCanBeExited() {
        for (int i = 0; i < GameData.VEHICLES.length; i++) {
            GameEngine engine = new GameEngine();
            engine.startMatch();
            quietEnemies(engine);
            GameEngine.Vehicle vehicle = engine.vehicles.get(i);
            engine.player.position.set(vehicle.position.x + 2f, vehicle.position.y, vehicle.position.z);
            vehicle.occupied = false;
            engine.enterExitVehicle();
            assertTrue("vehicle " + i + " enter", engine.player.inVehicle);
            engine.setThrottle(1);
            float oldX = vehicle.position.x, oldZ = vehicle.position.z;
            engine.update(.05f);
            assertTrue("vehicle " + i + " drive", vehicle.speed != 0f
                    || oldX != vehicle.position.x || oldZ != vehicle.position.z);
            engine.enterExitVehicle();
            assertFalse("vehicle " + i + " exit", engine.player.inVehicle);
        }
    }

    @Test public void pickupsGrenadesAndAiFireAreSimulated() {
        GameEngine engine = new GameEngine();
        engine.startMatch();
        quietEnemies(engine);
        GameEngine.Pickup pickup = engine.pickups.get(0);
        pickup.kind = 0;
        pickup.weaponIndex = 14;
        pickup.position.set(engine.player.position);
        engine.update(.016f);
        assertTrue(ownsWeapon(engine, 14));

        engine.pickups.clear();
        engine.player.health = 10000f;
        engine.throwGrenade();
        assertEquals(1, engine.grenades.size());
        assertEquals(2, engine.player.grenades);
        for (int i = 0; i < 55; i++) engine.update(.05f);
        assertTrue(engine.grenades.isEmpty());

        GameEngine.Enemy shooter = engine.enemies.get(0);
        GameEngine.Enemy target = engine.enemies.get(1);
        shooter.position.set(engine.player.position);
        target.position.set(shooter.position.x, shooter.position.y, shooter.position.z + 1f);
        shooter.state = GameEngine.EnemyState.ATTACK;
        shooter.targetEnemy = target;
        shooter.targetPlayer = false;
        shooter.thinkTimer = 999f;
        shooter.fireCooldown = 0;
        shooter.magazine = 30;
        int effects = engine.effects.size();
        engine.update(.05f);
        assertTrue(engine.effects.size() > effects);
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

    @Test public void semiAutomaticWeaponRequiresTriggerRelease() {
        GameEngine engine = new GameEngine();
        engine.selectedWeapon = 4;
        engine.startMatch();
        quietEnemies(engine);
        engine.pickups.clear();
        GameEngine.WeaponState state = engine.currentWeaponState();
        int initial = state.magazine;
        engine.input.fire = true;
        engine.update(.016f);
        assertEquals(initial - 1, state.magazine);
        engine.player.fireCooldown = 0;
        engine.update(.016f);
        assertEquals("held semi-auto trigger must not repeat", initial - 1, state.magazine);
        engine.input.fire = false;
        engine.player.fireCooldown = 0;
        engine.update(.016f);
        engine.input.fire = true;
        engine.player.fireCooldown = 0;
        engine.update(.016f);
        assertEquals(initial - 2, state.magazine);
    }

    @Test public void bulletsCollideWithWorldGeometry() {
        World world = new World(0);
        World.Building building = world.buildings.get(0);
        float startZ = building.z - building.depth * .5f - 2f;
        Vec3 origin = new Vec3(building.x, world.heightAt(building.x, building.z) + 1f, startZ);
        float hit = world.raycastDistance(origin, new Vec3(0, 0, 1), building.depth + 12f);
        assertTrue(hit > 0f);
        assertTrue(hit < building.depth + 12f);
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

    private static boolean ownsWeapon(GameEngine engine, int index) {
        for (GameEngine.WeaponState state : engine.player.weapons) if (state.weaponIndex == index) return true;
        return false;
    }

    private static void quietEnemies(GameEngine engine) {
        for (GameEngine.Enemy enemy : engine.enemies) {
            enemy.thinkTimer = 999f;
            enemy.fireCooldown = 999f;
            enemy.state = GameEngine.EnemyState.PATROL;
            enemy.position.set(1300f + enemy.difficulty, engine.world.heightAt(1300f, 1300f), 1300f);
        }
    }
}
