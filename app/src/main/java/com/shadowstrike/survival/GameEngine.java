package com.shadowstrike.survival;

import java.util.ArrayList;
import java.util.Random;

/**
 * Offline, deterministic match simulation. It has no Android or network dependency;
 * the OpenGL renderer and Android controls are presentation layers over this class.
 */
public final class GameEngine {
    public enum Screen { LOBBY, MATCH, RESULT }
    public enum EnemyState { PATROL, SEARCH, ATTACK, COVER, LOOT, DEAD }

    public static final int AI_COUNT = 30;
    public static final int CHARACTER_COUNT = 12;
    public static final int WEAPON_COUNT = 15;
    public static final int VEHICLE_COUNT = 6;

    public static final class Input {
        public volatile float moveX, moveY, throttle, brake, steer;
        public volatile boolean fire, aim;
    }

    public static final class WeaponState {
        public int weaponIndex;
        public int magazine;
        public int reserve;
        WeaponState(int weaponIndex) {
            this.weaponIndex = weaponIndex;
            this.magazine = GameData.WEAPONS[weaponIndex].magazine;
            this.reserve = GameData.WEAPONS[weaponIndex].reserve;
        }
    }

    public static final class Player {
        public final Vec3 position = new Vec3();
        public float yaw, pitch = -.08f, verticalVelocity, health = 100f, maxHealth = 100f;
        public boolean grounded = true, crouched, inVehicle, dead, triggerHeld;
        public float moveSpeed, shootingTimer, reloadTimer, fireCooldown, recoil, animationTimer;
        public int grenades = 3;
        public Vehicle vehicle;
        public final ArrayList<WeaponState> weapons = new ArrayList<>();
        public int currentWeapon;
        public String animation = "idle";
    }

    public static final class Enemy {
        public final Vec3 position = new Vec3();
        public float yaw, health, fireCooldown, reloadTimer, thinkTimer, alert, searchTimer, deathTimer;
        public int weaponIndex, difficulty, magazine, reserve;
        public boolean alive = true;
        public EnemyState state = EnemyState.PATROL;
        public Vec3 moveTarget, lastKnown, coverTarget;
        public Pickup lootTarget;
        public Enemy targetEnemy;
        public boolean targetPlayer;
        public float patrolAngle;
    }

    public static final class Vehicle {
        public final Vec3 position = new Vec3();
        public float heading, speed, health;
        public boolean occupied;
        public final int typeIndex;
        Vehicle(int typeIndex) { this.typeIndex = typeIndex; }
        public GameData.VehicleSpec spec() { return GameData.VEHICLES[typeIndex]; }
    }

    public static final class Pickup {
        public final Vec3 position = new Vec3();
        public int kind; // 0 weapon, 1 ammo, 2 health, 3 grenade
        public int weaponIndex, amount;
        public boolean active = true;
        public float bob;
    }

    public static final class Grenade {
        public final Vec3 position = new Vec3(), velocity = new Vec3();
        public float fuse = 2.4f;
        public boolean exploded;
    }

    public static final class Effect {
        public final Vec3 a = new Vec3(), b = new Vec3();
        public float ttl, maxTtl;
        public int kind; // 0 tracer, 1 muzzle, 2 impact, 3 explosion
        public int color = 0xffffff;
        Effect(Vec3 a, Vec3 b, float ttl, int kind, int color) {
            this.a.set(a); this.b.set(b); this.ttl = ttl; this.maxTtl = ttl; this.kind = kind; this.color = color;
        }
    }

    public final Input input = new Input();
    public Screen screen = Screen.LOBBY;
    public int selectedCharacter, selectedOutfit, selectedWeapon, selectedSkin, selectedMap, selectedMode;
    public int graphicsQuality = 1; // 0 low, 1 medium, 2 high
    public int soundVolume = 65, sensitivity = 50, hudOpacity = 90;
    public boolean compactHud;
    public float lobbyRotation, lobbyTime, worldTime, matchTime, stormRadius = 1200f;
    public boolean paused;
    public boolean resultWin;
    public String resultMessage = "";
    public String lastRegion = "Blackwater Basin";
    public int kills, soundEvent;
    public String soundName = "lobby";

    public Player player = new Player();
    public World world;
    public final ArrayList<Enemy> enemies = new ArrayList<>();
    public final ArrayList<Vehicle> vehicles = new ArrayList<>();
    public final ArrayList<Pickup> pickups = new ArrayList<>();
    public final ArrayList<Grenade> grenades = new ArrayList<>();
    public final ArrayList<Effect> effects = new ArrayList<>();
    private final Random random = new Random(0x5eed1234);
    private float stormTick;

    public GameEngine() {
        world = new World(selectedMap);
        createLobbyPickups();
    }

    private void createLobbyPickups() {
        // The lobby preview uses the same original models as the match.
        pickups.clear();
    }

    public void selectCharacter(int direction) {
        selectedCharacter = positiveModulo(selectedCharacter + direction, CHARACTER_COUNT);
    }
    public void selectCharacterDirect(int index) { selectedCharacter = positiveModulo(index, CHARACTER_COUNT); }
    public void selectOutfit(int direction) { selectedOutfit = positiveModulo(selectedOutfit + direction, GameData.OUTFITS.length); }
    public void selectSkin(int direction) { selectedSkin = positiveModulo(selectedSkin + direction, GameData.WEAPON_SKINS.length); }
    public void selectWeaponDirect(int index) { selectedWeapon = positiveModulo(index, WEAPON_COUNT); }
    public void selectMap(int direction) {
        selectedMap = positiveModulo(selectedMap + direction, GameData.MAPS.length);
        world = new World(selectedMap);
    }
    public void selectMode(int direction) { selectedMode = positiveModulo(selectedMode + direction, GameData.MODES.length); }
    public void rotateLobby(float amount) { lobbyRotation += amount; }
    public void setGraphicsQuality(int quality) { graphicsQuality = Math.max(0, Math.min(2, quality)); }
    public void cycleGraphics() { setGraphicsQuality((graphicsQuality + 1) % 3); }
    public void setSoundVolume(int volume) { soundVolume = Math.max(0, Math.min(100, volume)); }
    public void setSensitivity(int value) { sensitivity = Math.max(10, Math.min(100, value)); }
    public void setHudOpacity(int value) { hudOpacity = Math.max(20, Math.min(100, value)); }
    public void toggleHudLayout() { compactHud = !compactHud; }

    public void look(float dx, float dy) {
        if (screen == Screen.LOBBY) {
            lobbyRotation += dx * .008f;
            return;
        }
        if (screen != Screen.MATCH || paused) return;
        float scale = .0015f + sensitivity * .000025f;
        if (player.inVehicle && player.vehicle != null) {
            player.vehicle.heading += dx * scale * .7f;
            player.pitch = clamp(player.pitch - dy * scale * .45f, -1.1f, 1.1f);
        } else {
            player.yaw += dx * scale;
            player.pitch = clamp(player.pitch - dy * scale, -1.15f, 1.15f);
        }
    }

    public void setMoveInput(float x, float y) {
        input.moveX = clamp(x, -1f, 1f);
        input.moveY = clamp(y, -1f, 1f);
    }
    public void setFireHeld(boolean held) { input.fire = held; }
    public void setAimHeld(boolean held) { input.aim = held; }
    public void setThrottle(float value) { input.throttle = clamp(value, 0f, 1f); }
    public void setBrake(float value) { input.brake = clamp(value, 0f, 1f); }
    public void setSteer(float value) { input.steer = clamp(value, -1f, 1f); }
    public void clearDriveInput() { input.throttle = 0; input.brake = 0; input.steer = 0; }

    public void jump() {
        if (screen != Screen.MATCH || player.dead) return;
        if (player.inVehicle) return;
        if (player.grounded) {
            player.verticalVelocity = 6.8f;
            player.grounded = false;
            player.animation = "jump";
            emitSound("jump");
        }
    }
    public void toggleCrouch() {
        if (screen == Screen.MATCH && !player.inVehicle && !player.dead) player.crouched = !player.crouched;
    }
    public void reload() {
        if (screen != Screen.MATCH || player.dead || player.reloadTimer > 0) return;
        WeaponState state = currentWeaponState();
        if (state == null) return;
        GameData.Weapon weapon = GameData.WEAPONS[state.weaponIndex];
        if (state.magazine < weapon.magazine && state.reserve > 0) {
            player.reloadTimer = weapon.reloadTime;
            player.animation = "reload";
            emitSound("reload");
        }
    }
    public void switchWeapon() {
        if (screen != Screen.MATCH || player.weapons.size() < 2 || player.reloadTimer > 0) return;
        player.currentWeapon = (player.currentWeapon + 1) % player.weapons.size();
        player.fireCooldown = Math.max(player.fireCooldown, .25f);
        player.reloadTimer = 0;
        emitSound("switch");
    }
    public void selectLoadoutWeapon(int index) { selectWeaponDirect(index); }

    public void startMatch() {
        random.setSeed(0x5eed1234L + selectedMap * 977 + selectedMode * 31);
        world = new World(selectedMap);
        screen = Screen.MATCH;
        paused = false;
        resultWin = false;
        resultMessage = "";
        matchTime = 0;
        worldTime = selectedMode == 2 ? 150f : 20f;
        stormRadius = 1200f;
        stormTick = 0;
        kills = 0;
        effects.clear();
        grenades.clear();
        enemies.clear();
        vehicles.clear();
        pickups.clear();
        player = new Player();
        Vec3 spawn = world.randomOpenPoint(random);
        player.position.set(spawn);
        player.yaw = random.nextFloat() * (float) Math.PI * 2f;
        player.pitch = -.08f;
        player.weapons.add(new WeaponState(selectedWeapon));
        if (selectedWeapon != 4) player.weapons.add(new WeaponState(4));
        player.currentWeapon = 0;
        lastRegion = world.regionAt(spawn.x, spawn.z);

        for (int i = 0; i < AI_COUNT; i++) enemies.add(createEnemy(i, spawn));
        createVehicles(spawn);
        createPickups();
        // A nearby vehicle and a weapon cache make the first minute immediately playable.
        addPickup(1, spawn.x + 3f, spawn.z + 2f, 0, 60);
        addPickup(2, spawn.x - 3f, spawn.z + 2f, 0, 35);
        addPickup(0, spawn.x + 5f, spawn.z - 2f, (selectedWeapon + 1) % WEAPON_COUNT, 1);
        emitSound("matchStart");
    }

    private Enemy createEnemy(int index, Vec3 playerSpawn) {
        Enemy enemy = new Enemy();
        Vec3 point;
        if (index < 8) {
            // A few nearby contacts make AI-vs-AI and AI-vs-player action immediate.
            float angle = index * 2.399f;
            float distance = 75f + (index % 4) * 32f;
            point = new Vec3(playerSpawn.x + (float) Math.cos(angle) * distance, 0,
                    playerSpawn.z + (float) Math.sin(angle) * distance);
            if (world.collides(point.x, point.z, 2f) || world.isWater(point.x, point.z)) point = world.randomOpenPoint(random);
        } else point = world.randomOpenPoint(random);
        point.y = world.heightAt(point.x, point.z);
        enemy.position.set(point);
        enemy.yaw = random.nextFloat() * (float) Math.PI * 2f;
        enemy.difficulty = index % 3; // recruit, veteran, elite
        float health = enemy.difficulty == 0 ? 75f : enemy.difficulty == 1 ? 105f : 140f;
        enemy.health = health;
        enemy.weaponIndex = (index * 7 + selectedMap * 3) % WEAPON_COUNT;
        enemy.magazine = GameData.WEAPONS[enemy.weaponIndex].magazine;
        enemy.reserve = GameData.WEAPONS[enemy.weaponIndex].reserve;
        enemy.thinkTimer = random.nextFloat() * .2f;
        enemy.patrolAngle = random.nextFloat() * (float) Math.PI * 2f;
        enemy.moveTarget = world.randomOpenPoint(random);
        enemy.lastKnown = point.copy();
        return enemy;
    }

    private void createVehicles(Vec3 spawn) {
        for (int i = 0; i < VEHICLE_COUNT; i++) {
            Vehicle vehicle = new Vehicle(i);
            Vec3 point;
            if (i == 0) {
                point = new Vec3(spawn.x + 7f, 0, spawn.z + 4f);
                if (world.collides(point.x, point.z, 2.5f)) point = world.randomOpenPoint(random);
            } else point = world.randomOpenPoint(random);
            point.y = world.heightAt(point.x, point.z);
            vehicle.position.set(point);
            vehicle.heading = random.nextFloat() * (float) Math.PI * 2f;
            vehicle.health = vehicle.spec().health;
            vehicles.add(vehicle);
        }
    }

    private void createPickups() {
        for (int i = 0; i < 72; i++) {
            Vec3 point = world.randomOpenPoint(random);
            int kind = i % 4;
            addPickup(kind, point.x, point.z, i % WEAPON_COUNT, kind == 2 ? 30 : 45);
        }
        // Guaranteed loot at each major landmark.
        float[][] landmarks = {{-690, -520}, {690, -690}, {820, 690}, {-900, 790}, {170, -930}, {250, 930}};
        for (int i = 0; i < landmarks.length; i++) {
            addPickup(i % 4, landmarks[i][0] + 12f, landmarks[i][1] + 12f, (i * 3) % WEAPON_COUNT, 60);
        }
    }

    private void addPickup(int kind, float x, float z, int weaponIndex, int amount) {
        Pickup pickup = new Pickup();
        pickup.kind = kind;
        pickup.weaponIndex = positiveModulo(weaponIndex, WEAPON_COUNT);
        pickup.amount = amount;
        pickup.position.set(x, world.heightAt(x, z) + .45f, z);
        pickups.add(pickup);
    }

    public void returnToLobby() {
        screen = Screen.LOBBY;
        paused = false;
        player = new Player();
        enemies.clear();
        vehicles.clear();
        grenades.clear();
        effects.clear();
        pickups.clear();
        world = new World(selectedMap);
        input.fire = false;
        input.aim = false;
        player.triggerHeld = false;
        clearDriveInput();
        setMoveInput(0, 0);
        emitSound("lobby");
    }

    public void update(float dt) {
        dt = clamp(dt, 0f, .05f);
        if (screen == Screen.LOBBY) {
            lobbyTime += dt;
            return;
        }
        if (screen != Screen.MATCH || paused) return;
        matchTime += dt;
        worldTime = (worldTime + dt) % 240f;
        updatePlayer(dt);
        updateEnemies(dt);
        updateVehicles(dt);
        updatePickups();
        updateGrenades(dt);
        updateEffects(dt);
        updateStorm(dt);
        if (screen == Screen.MATCH && aliveEnemies() == 0) finishMatch(true);
    }

    private void updatePlayer(float dt) {
        if (player.dead) return;
        player.animationTimer = Math.max(0f, player.animationTimer - dt);
        String transitionAnimation = player.animation;
        player.fireCooldown = Math.max(0f, player.fireCooldown - dt);
        player.shootingTimer = Math.max(0f, player.shootingTimer - dt);
        player.recoil = Math.max(0f, player.recoil - dt * 2.5f);
        if (player.reloadTimer > 0) {
            player.reloadTimer -= dt;
            if (player.reloadTimer <= 0) finishReload();
        }
        if (player.inVehicle && player.vehicle != null) {
            Vehicle vehicle = player.vehicle;
            player.position.set(vehicle.position);
            player.yaw = vehicle.heading;
            if (player.animationTimer <= 0f) player.animation = Math.abs(vehicle.speed) > 1f ? "running" : "idle";
            updateTrigger();
            return;
        }

        float x = input.moveX, y = input.moveY;
        float magnitude = (float) Math.sqrt(x * x + y * y);
        if (magnitude > 1f) { x /= magnitude; y /= magnitude; magnitude = 1f; }
        float forwardX = (float) Math.sin(player.yaw), forwardZ = (float) Math.cos(player.yaw);
        float rightX = (float) Math.cos(player.yaw), rightZ = -(float) Math.sin(player.yaw);
        float dx = rightX * x + forwardX * y;
        float dz = rightZ * x + forwardZ * y;
        float speed = player.crouched ? 2.8f : magnitude > .82f ? 8.2f : 5.4f;
        if (world.isWater(player.position.x, player.position.z)) speed *= .62f;
        player.moveSpeed = magnitude * speed;
        if (magnitude > .05f) {
            float step = speed * dt;
            float nx = player.position.x + dx * step;
            float nz = player.position.z + dz * step;
            if (!world.collides(nx, player.position.z, .65f)) player.position.x = nx;
            if (!world.collides(player.position.x, nz, .65f)) player.position.z = nz;
            player.animation = player.crouched ? "crouch" : magnitude > .82f ? "run" : "walk";
        } else if (!player.crouched) player.animation = player.shootingTimer > 0 ? "shoot" : "idle";
        if (player.crouched) player.animation = "crouch";

        float ground = world.heightAt(player.position.x, player.position.z);
        if (!player.grounded || player.position.y > ground + .05f) {
            player.verticalVelocity -= 18f * dt;
            player.position.y += player.verticalVelocity * dt;
            if (player.position.y <= ground) {
                player.position.y = ground;
                player.verticalVelocity = 0;
                player.grounded = true;
            }
        } else {
            player.position.y = ground;
            player.grounded = true;
        }
        if (player.animationTimer > 0f && transitionAnimation.startsWith("vehicle")) {
            player.animation = transitionAnimation;
        } else if (!player.grounded) player.animation = "jump";
        else if (player.animationTimer <= 0f && !player.crouched && magnitude <= .05f && player.shootingTimer <= 0f) {
            player.animation = "idle";
        }
        updateTrigger();
        lastRegion = world.regionAt(player.position.x, player.position.z);
    }

    private void updateTrigger() {
        boolean held = input.fire;
        GameData.Weapon weapon = currentWeaponSpec();
        if (held && (weapon == null || weapon.automatic || !player.triggerHeld)) shoot();
        player.triggerHeld = held;
    }

    private void finishReload() {
        WeaponState state = currentWeaponState();
        if (state == null) return;
        GameData.Weapon weapon = GameData.WEAPONS[state.weaponIndex];
        int needed = weapon.magazine - state.magazine;
        int loaded = Math.min(needed, state.reserve);
        state.magazine += loaded;
        state.reserve -= loaded;
        player.reloadTimer = 0;
        player.animation = "idle";
    }

    public WeaponState currentWeaponState() {
        if (player.weapons.isEmpty()) return null;
        player.currentWeapon = positiveModulo(player.currentWeapon, player.weapons.size());
        return player.weapons.get(player.currentWeapon);
    }
    public GameData.Weapon currentWeaponSpec() {
        WeaponState state = currentWeaponState();
        return state == null ? null : GameData.WEAPONS[state.weaponIndex];
    }

    public void shoot() {
        if (screen != Screen.MATCH || player.dead || paused) return;
        WeaponState state = currentWeaponState();
        if (state == null || player.fireCooldown > 0 || player.reloadTimer > 0) return;
        GameData.Weapon weapon = GameData.WEAPONS[state.weaponIndex];
        if (state.magazine <= 0) {
            reload();
            return;
        }
        state.magazine--;
        player.fireCooldown = 60f / weapon.rpm;
        player.shootingTimer = .12f;
        player.animation = "shoot";
        player.recoil = Math.min(1f, player.recoil + weapon.recoil * 8f);
        player.pitch = clamp(player.pitch + weapon.recoil * .22f, -1.15f, 1.15f);
        Vec3 origin = playerEye();
        Vec3 baseDirection = directionFromAngles(player.yaw, player.pitch);
        for (int pellet = 0; pellet < Math.max(1, weapon.pellets); pellet++) {
            Vec3 direction = baseDirection.copy();
            float spread = weapon.spread * (input.aim ? .42f : 1f);
            direction.x += (random.nextFloat() - .5f) * spread * 2f;
            direction.y += (random.nextFloat() - .5f) * spread * 2f;
            direction.z += (random.nextFloat() - .5f) * spread * 2f;
            direction.normalize();
            fireRay(origin, direction, weapon, true);
        }
        Vec3 muzzle = Vec3.add(origin, Vec3.scale(baseDirection, .7f));
        effects.add(new Effect(muzzle, muzzle, .07f, 1, weapon.color));
        emitSound("shot_" + state.weaponIndex);
        if (state.magazine == 0 && state.reserve > 0) reload();
    }

    private Vec3 playerEye() {
        return new Vec3(player.position.x, player.position.y + (player.crouched ? 1.05f : 1.58f), player.position.z);
    }

    public static Vec3 directionFromAngles(float yaw, float pitch) {
        float cosPitch = (float) Math.cos(pitch);
        return new Vec3((float) Math.sin(yaw) * cosPitch, (float) Math.sin(pitch), (float) Math.cos(yaw) * cosPitch);
    }

    private void fireRay(Vec3 origin, Vec3 direction, GameData.Weapon weapon, boolean byPlayer) {
        float bestDistance = Math.min(weapon.range, world.raycastDistance(origin, direction, weapon.range));
        Enemy bestEnemy = null;
        boolean headshot = false;
        for (Enemy enemy : enemies) {
            if (!enemy.alive) continue;
            Vec3 bodyCenter = new Vec3(enemy.position.x, enemy.position.y + 1.0f, enemy.position.z);
            Vec3 headCenter = new Vec3(enemy.position.x, enemy.position.y + 1.73f, enemy.position.z);
            float bodyT = raySphere(origin, direction, bodyCenter, .62f);
            float headT = raySphere(origin, direction, headCenter, .29f);
            float t = headT > 0 ? headT : bodyT;
            if (headT > 0 && bodyT > 0) t = Math.min(headT, bodyT);
            if (t > 0 && t < bestDistance) {
                bestDistance = t;
                bestEnemy = enemy;
                headshot = headT > 0 && (bodyT <= 0 || headT <= bodyT);
            }
        }
        Vec3 end = Vec3.add(origin, Vec3.scale(direction, bestDistance));
        if (bestEnemy != null) {
            float damage = weapon.damage * (headshot ? (selectedMode == 2 ? 3.2f : 2.25f) : 1f);
            damageEnemy(bestEnemy, damage, byPlayer);
            effects.add(new Effect(end, end, .22f, 2, headshot ? 0xffd36a : 0xff7040));
        } else {
            end.y = Math.max(end.y, world.heightAt(end.x, end.z) + .05f);
        }
        effects.add(new Effect(origin, end, .075f, 0, byPlayer ? 0xffe6a0 : 0xff7050));
    }

    private static float raySphere(Vec3 origin, Vec3 direction, Vec3 center, float radius) {
        float ox = origin.x - center.x, oy = origin.y - center.y, oz = origin.z - center.z;
        float b = ox * direction.x + oy * direction.y + oz * direction.z;
        float c = ox * ox + oy * oy + oz * oz - radius * radius;
        float discriminant = b * b - c;
        if (discriminant < 0) return -1f;
        float root = (float) Math.sqrt(discriminant);
        float t = -b - root;
        if (t < 0) t = -b + root;
        return t >= 0 ? t : -1f;
    }

    private void damageEnemy(Enemy enemy, float damage, boolean byPlayer) {
        if (!enemy.alive) return;
        enemy.health -= damage;
        enemy.alert = 5f;
        if (enemy.health <= 0) {
            enemy.health = 0;
            enemy.alive = false;
            enemy.deathTimer = 1.4f;
            enemy.state = EnemyState.DEAD;
            if (byPlayer) {
                kills++;
                addPickup(random.nextInt(4) == 0 ? 0 : 1, enemy.position.x, enemy.position.z,
                        enemy.weaponIndex, 45);
            }
            emitSound("hit");
        }
    }

    private void damagePlayer(float damage) {
        if (player.dead || screen != Screen.MATCH) return;
        player.health = Math.max(0f, player.health - damage);
        emitSound("hurt");
        if (player.health <= 0) {
            player.dead = true;
            player.animation = "death";
            finishMatch(false);
        }
    }

    private void updateEnemies(float dt) {
        for (Enemy enemy : enemies) {
            if (!enemy.alive) { enemy.deathTimer = Math.max(0f, enemy.deathTimer - dt); continue; }
            enemy.fireCooldown = Math.max(0f, enemy.fireCooldown - dt);
            enemy.alert = Math.max(0f, enemy.alert - dt);
            enemy.thinkTimer -= dt;
            if (enemy.reloadTimer > 0) {
                enemy.reloadTimer -= dt;
                if (enemy.reloadTimer <= 0) {
                    GameData.Weapon weapon = GameData.WEAPONS[enemy.weaponIndex];
                    int loaded = Math.min(weapon.magazine - enemy.magazine, enemy.reserve);
                    enemy.magazine += loaded;
                    enemy.reserve -= loaded;
                }
            }
            if (enemy.thinkTimer <= 0) {
                thinkEnemy(enemy);
                enemy.thinkTimer = .12f + random.nextFloat() * .12f;
            }
            moveEnemy(enemy, dt);
            if (enemy.state == EnemyState.ATTACK) tryEnemyShoot(enemy);
            if (enemy.lootTarget != null && enemy.lootTarget.active
                    && Vec3.distance2D(enemy.position, enemy.lootTarget.position) < 2.2f) {
                collectForEnemy(enemy, enemy.lootTarget);
                enemy.lootTarget = null;
            }
        }
    }

    private void thinkEnemy(Enemy enemy) {
        Enemy bestEnemy = null;
        boolean bestPlayer = false;
        float bestDistance = Float.MAX_VALUE;
        float detection = 105f + enemy.difficulty * 35f;
        float playerDistance = Vec3.distance2D(enemy.position, player.position);
        if (!player.dead && playerDistance < detection && world.lineOfSight(enemy.position, playerEye())) {
            bestPlayer = true;
            bestDistance = playerDistance;
        }
        for (Enemy other : enemies) {
            if (other == enemy || !other.alive) continue;
            float distance = Vec3.distance2D(enemy.position, other.position);
            if (distance < detection && distance < bestDistance
                    && world.lineOfSight(enemy.position, new Vec3(other.position.x, other.position.y + 1.2f, other.position.z))) {
                bestEnemy = other;
                bestPlayer = false;
                bestDistance = distance;
            }
        }
        enemy.targetEnemy = bestEnemy;
        enemy.targetPlayer = bestPlayer;
        if (bestPlayer || bestEnemy != null) {
            enemy.state = EnemyState.ATTACK;
            enemy.lastKnown.set(bestPlayer ? player.position : bestEnemy.position);
            enemy.alert = 4f;
            return;
        }
        if (enemy.health < 35f || enemy.alert > 0f) {
            enemy.state = EnemyState.COVER;
            enemy.coverTarget = world.nearestCover(enemy.position);
            enemy.moveTarget = enemy.coverTarget;
            return;
        }
        Pickup nearest = null;
        float nearestDistance = 42f;
        for (Pickup pickup : pickups) {
            if (!pickup.active) continue;
            float distance = Vec3.distance2D(enemy.position, pickup.position);
            if (distance < nearestDistance) { nearest = pickup; nearestDistance = distance; }
        }
        if (nearest != null) {
            enemy.lootTarget = nearest;
            enemy.state = EnemyState.LOOT;
            enemy.moveTarget = nearest.position;
            return;
        }
        if (enemy.alert > 0f && enemy.lastKnown != null) {
            enemy.state = EnemyState.SEARCH;
            enemy.moveTarget = enemy.lastKnown;
            enemy.searchTimer -= .2f;
            if (Vec3.distance2D(enemy.position, enemy.lastKnown) < 4f) enemy.alert = 0;
        } else {
            enemy.state = EnemyState.PATROL;
            if (enemy.moveTarget == null || Vec3.distance2D(enemy.position, enemy.moveTarget) < 5f) {
                enemy.patrolAngle += (random.nextFloat() - .5f) * 2.5f;
                enemy.moveTarget = new Vec3(
                        clamp(enemy.position.x + (float) Math.cos(enemy.patrolAngle) * 90f, -1400, 1400), 0,
                        clamp(enemy.position.z + (float) Math.sin(enemy.patrolAngle) * 90f, -1400, 1400));
                enemy.moveTarget.y = world.heightAt(enemy.moveTarget.x, enemy.moveTarget.z);
            }
        }
    }

    private void moveEnemy(Enemy enemy, float dt) {
        Vec3 target = enemy.moveTarget;
        if (enemy.state == EnemyState.ATTACK) {
            Vec3 targetPosition = enemy.targetPlayer ? player.position : enemy.targetEnemy == null ? null : enemy.targetEnemy.position;
            if (targetPosition != null) {
                float distance = Vec3.distance2D(enemy.position, targetPosition);
                float desired = GameData.WEAPONS[enemy.weaponIndex].category.contains("Sniper") ? 75f : 28f;
                if (distance > desired + 8f) target = targetPosition;
                else if (distance < desired - 10f) {
                    target = new Vec3(enemy.position.x - (targetPosition.x - enemy.position.x),
                            enemy.position.y, enemy.position.z - (targetPosition.z - enemy.position.z));
                } else {
                    enemy.yaw = (float) Math.atan2(targetPosition.x - enemy.position.x, targetPosition.z - enemy.position.z);
                    return;
                }
            }
        }
        if (target == null) return;
        float dx = target.x - enemy.position.x, dz = target.z - enemy.position.z;
        float distance = (float) Math.sqrt(dx * dx + dz * dz);
        if (distance < .5f) return;
        float speed = enemy.state == EnemyState.ATTACK ? 4.2f + enemy.difficulty : enemy.state == EnemyState.COVER ? 5.5f : 2.7f;
        float step = Math.min(distance, speed * dt);
        float nx = enemy.position.x + dx / distance * step;
        float nz = enemy.position.z + dz / distance * step;
        if (!world.collides(nx, enemy.position.z, .55f)) enemy.position.x = nx;
        else enemy.patrolAngle += 1.7f;
        if (!world.collides(enemy.position.x, nz, .55f)) enemy.position.z = nz;
        else enemy.patrolAngle -= 1.7f;
        enemy.position.y = world.heightAt(enemy.position.x, enemy.position.z);
        enemy.yaw = (float) Math.atan2(dx, dz);
    }

    private void tryEnemyShoot(Enemy enemy) {
        if (enemy.fireCooldown > 0 || enemy.reloadTimer > 0) return;
        Vec3 targetPosition = enemy.targetPlayer ? playerEye() :
                enemy.targetEnemy == null ? null : new Vec3(enemy.targetEnemy.position.x, enemy.targetEnemy.position.y + 1.1f, enemy.targetEnemy.position.z);
        if (targetPosition == null) return;
        float distance = Vec3.distance(enemy.position, targetPosition);
        GameData.Weapon weapon = GameData.WEAPONS[enemy.weaponIndex];
        if (distance > weapon.range || !world.lineOfSight(enemy.position, targetPosition)) return;
        if (enemy.magazine <= 0) {
            if (enemy.reserve > 0) enemy.reloadTimer = weapon.reloadTime;
            else {
                enemy.weaponIndex = (enemy.weaponIndex + 1) % WEAPON_COUNT;
                enemy.magazine = GameData.WEAPONS[enemy.weaponIndex].magazine;
                enemy.reserve = GameData.WEAPONS[enemy.weaponIndex].reserve;
            }
            enemy.fireCooldown = .5f;
            return;
        }
        enemy.magazine--;
        enemy.fireCooldown = 60f / weapon.rpm * (1.25f + random.nextFloat() * 1.5f);
        float accuracy = .48f + enemy.difficulty * .16f - Math.min(.25f, distance / 900f);
        boolean hit = random.nextFloat() < accuracy;
        Vec3 origin = new Vec3(enemy.position.x, enemy.position.y + 1.45f, enemy.position.z);
        Vec3 end = targetPosition.copy();
        if (!hit) {
            end.x += (random.nextFloat() - .5f) * 5f;
            end.y += (random.nextFloat() - .5f) * 3f;
            end.z += (random.nextFloat() - .5f) * 5f;
        }
        effects.add(new Effect(origin, end, .08f, 0, 0xff6040));
        if (hit) {
            float damage = weapon.damage * (.45f + random.nextFloat() * .35f);
            if (enemy.targetPlayer) damagePlayer(damage);
            else if (enemy.targetEnemy != null && enemy.targetEnemy.alive) damageEnemy(enemy.targetEnemy, damage, false);
        }
        emitSound("enemyShot");
    }

    private void collectForEnemy(Enemy enemy, Pickup pickup) {
        if (!pickup.active) return;
        pickup.active = false;
        if (pickup.kind == 0) {
            enemy.weaponIndex = pickup.weaponIndex;
            enemy.magazine = GameData.WEAPONS[enemy.weaponIndex].magazine;
            enemy.reserve += GameData.WEAPONS[enemy.weaponIndex].reserve / 2;
        } else if (pickup.kind == 1) {
            enemy.reserve += pickup.amount;
        } else if (pickup.kind == 2) {
            enemy.health = Math.min(140f, enemy.health + pickup.amount);
        } else enemy.alert = 5f;
    }

    private void updateVehicles(float dt) {
        for (Vehicle vehicle : vehicles) {
            if (!vehicle.occupied || player.vehicle != vehicle || player.dead) continue;
            GameData.VehicleSpec spec = vehicle.spec();
            float throttle = input.throttle, brake = input.brake, steer = input.steer;
            vehicle.speed += throttle * spec.acceleration * dt;
            vehicle.speed -= brake * spec.acceleration * 1.8f * dt;
            vehicle.speed *= Math.max(0f, 1f - .32f * dt);
            vehicle.speed = clamp(vehicle.speed, -spec.maxSpeed * .35f, spec.maxSpeed);
            if (Math.abs(vehicle.speed) < .03f && throttle == 0f && brake == 0f) vehicle.speed = 0;
            float steeringAuthority = clamp(Math.abs(vehicle.speed) / 5f, 0f, 1f);
            vehicle.heading += steer * spec.handling * dt * steeringAuthority * (vehicle.speed < 0 ? -1f : 1f);
            float nx = vehicle.position.x + (float) Math.sin(vehicle.heading) * vehicle.speed * dt;
            float nz = vehicle.position.z + (float) Math.cos(vehicle.heading) * vehicle.speed * dt;
            if (world.collides(nx, nz, 2.2f)) {
                float impact = Math.abs(vehicle.speed);
                vehicle.health = Math.max(0f, vehicle.health - impact * .8f);
                vehicle.speed *= -.22f;
                effects.add(new Effect(vehicle.position, vehicle.position, .25f, 2, 0xffa040));
                if (vehicle.health <= 0) {
                    exitVehicle();
                    continue;
                }
            } else {
                vehicle.position.x = nx;
                vehicle.position.z = nz;
            }
            vehicle.position.y = world.heightAt(vehicle.position.x, vehicle.position.z);
            player.position.set(vehicle.position);
            player.yaw = vehicle.heading;
            if (input.fire) shoot();
        }
    }

    public void enterExitVehicle() {
        if (screen != Screen.MATCH || player.dead) return;
        if (player.inVehicle && player.vehicle != null) {
            exitVehicle();
            return;
        }
        Vehicle nearest = null;
        float best = 6f;
        for (Vehicle vehicle : vehicles) {
            float distance = Vec3.distance2D(player.position, vehicle.position);
            if (!vehicle.occupied && distance < best) { nearest = vehicle; best = distance; }
        }
        if (nearest != null) {
            player.inVehicle = true;
            player.vehicle = nearest;
            nearest.occupied = true;
            player.position.set(nearest.position);
            player.crouched = false;
            player.animation = "vehicleEnter";
            player.animationTimer = .55f;
            emitSound("vehicle");
        } else emitSound("empty");
    }

    private void exitVehicle() {
        if (player.vehicle == null) { player.inVehicle = false; return; }
        Vehicle vehicle = player.vehicle;
        vehicle.occupied = false;
        float sideX = (float) Math.cos(vehicle.heading) * 3.2f;
        float sideZ = -(float) Math.sin(vehicle.heading) * 3.2f;
        float x = vehicle.position.x + sideX, z = vehicle.position.z + sideZ;
        if (world.collides(x, z, .7f)) { x = vehicle.position.x - sideX; z = vehicle.position.z - sideZ; }
        player.position.set(x, world.heightAt(x, z), z);
        player.inVehicle = false;
        player.vehicle = null;
        player.animation = "vehicleExit";
        player.animationTimer = .55f;
        clearDriveInput();
        emitSound("vehicle");
    }

    private void updatePickups() {
        if (player.dead || player.inVehicle) return;
        for (Pickup pickup : pickups) {
            if (!pickup.active || Vec3.distance2D(player.position, pickup.position) > 2.4f) continue;
            pickup.active = false;
            if (pickup.kind == 0) {
                WeaponState existing = findWeapon(pickup.weaponIndex);
                if (existing == null) {
                    player.weapons.add(new WeaponState(pickup.weaponIndex));
                    player.currentWeapon = player.weapons.size() - 1;
                } else existing.reserve += pickup.amount;
            } else if (pickup.kind == 1) {
                WeaponState state = currentWeaponState();
                if (state != null) state.reserve += pickup.amount;
            } else if (pickup.kind == 2) {
                player.health = Math.min(player.maxHealth, player.health + pickup.amount);
            } else player.grenades = Math.min(6, player.grenades + 1);
            emitSound("pickup");
        }
    }

    private WeaponState findWeapon(int index) {
        for (WeaponState state : player.weapons) if (state.weaponIndex == index) return state;
        return null;
    }

    public void throwGrenade() {
        if (screen != Screen.MATCH || player.dead || player.grenades <= 0) return;
        player.grenades--;
        Grenade grenade = new Grenade();
        grenade.position.set(playerEye());
        Vec3 direction = directionFromAngles(player.yaw, player.pitch);
        grenade.velocity.set(direction.x * 17f, direction.y * 17f + 5.5f, direction.z * 17f);
        grenades.add(grenade);
        emitSound("grenade");
    }

    private void updateGrenades(float dt) {
        for (Grenade grenade : grenades) {
            if (grenade.exploded) continue;
            grenade.fuse -= dt;
            grenade.velocity.y -= 15f * dt;
            grenade.position.x += grenade.velocity.x * dt;
            grenade.position.y += grenade.velocity.y * dt;
            grenade.position.z += grenade.velocity.z * dt;
            float ground = world.heightAt(grenade.position.x, grenade.position.z) + .18f;
            if (grenade.position.y < ground) {
                grenade.position.y = ground;
                grenade.velocity.y = Math.abs(grenade.velocity.y) * .38f;
                grenade.velocity.x *= .72f;
                grenade.velocity.z *= .72f;
            }
            if (grenade.fuse <= 0) {
                grenade.exploded = true;
                effects.add(new Effect(grenade.position, grenade.position, .65f, 3, 0xff8030));
                for (Enemy enemy : enemies) {
                    if (!enemy.alive) continue;
                    float distance = Vec3.distance(enemy.position, grenade.position);
                    if (distance < 13f) damageEnemy(enemy, (1f - distance / 13f) * 125f, true);
                }
                float playerDistance = Vec3.distance(player.position, grenade.position);
                if (playerDistance < 10f) damagePlayer((1f - playerDistance / 10f) * 45f);
                emitSound("explosion");
            }
        }
        for (int i = grenades.size() - 1; i >= 0; i--) if (grenades.get(i).exploded) grenades.remove(i);
    }

    private void updateEffects(float dt) {
        for (int i = effects.size() - 1; i >= 0; i--) {
            Effect effect = effects.get(i);
            effect.ttl -= dt;
            if (effect.ttl <= 0) effects.remove(i);
        }
        if (effects.size() > 180) effects.subList(0, effects.size() - 180).clear();
    }

    private void updateStorm(float dt) {
        if (selectedMode != 1 && matchTime < 180f) return;
        stormRadius = Math.max(90f, 1200f - matchTime * 3.2f);
        stormTick -= dt;
        if (stormTick > 0) return;
        stormTick = 1f;
        if (Vec3.distance2D(player.position, new Vec3()) > stormRadius) damagePlayer(4f);
        for (Enemy enemy : enemies) {
            if (enemy.alive && Vec3.distance2D(enemy.position, new Vec3()) > stormRadius) damageEnemy(enemy, 4f, false);
        }
    }

    private void finishMatch(boolean win) {
        if (screen == Screen.RESULT) return;
        screen = Screen.RESULT;
        resultWin = win;
        resultMessage = win ? "SURVIVOR — all 30 opponents eliminated" : "ELIMINATED — return, rearm and try again";
        input.fire = false;
        input.aim = false;
        player.triggerHeld = false;
        clearDriveInput();
        setMoveInput(0, 0);
        emitSound(win ? "victory" : "defeat");
    }

    public int aliveEnemies() {
        int count = 0;
        for (Enemy enemy : enemies) if (enemy.alive) count++;
        return count;
    }

    public float dayFactor() {
        // 0 = night, 1 = full day; a complete cycle lasts four minutes.
        return clamp(.5f + .5f * (float) Math.sin((worldTime / 240f) * (float) Math.PI * 2f - .8f), 0f, 1f);
    }
    public float rainAmount() {
        float cycle = (worldTime + selectedMap * 37f) % 240f;
        return cycle > 145f && cycle < 190f ? .75f : cycle >= 190f && cycle < 210f ? .25f : 0f;
    }
    public float fogDensity() {
        float base = graphicsQuality == 0 ? .0018f : graphicsQuality == 1 ? .0010f : .00055f;
        return base + rainAmount() * .0012f + (1f - dayFactor()) * .00035f;
    }
    public boolean isNight() { return dayFactor() < .28f; }

    public synchronized void emitSound(String name) {
        soundName = name;
        soundEvent++;
    }
    public synchronized String consumeSound() {
        String name = soundName;
        soundName = "";
        return name;
    }

    private static float clamp(float value, float min, float max) { return Math.max(min, Math.min(max, value)); }
    private static int positiveModulo(int value, int modulus) { return ((value % modulus) + modulus) % modulus; }
}
