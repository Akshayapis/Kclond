package com.shadowstrike.survival;

/** Original, offline game content. No assets or names are taken from another title. */
public final class GameData {
    private GameData() { }

    public static int rgb(int r, int g, int b) { return (r << 16) | (g << 8) | b; }

    public static final CharacterSpec[] CHARACTERS = {
        new CharacterSpec("Rook", "Male", rgb(190, 139, 105), rgb( 50, 73, 61), rgb(210, 165, 70), rgb(35, 28, 25), 0),
        new CharacterSpec("Vesper", "Female", rgb(226, 177, 141), rgb( 50,  50,  60), rgb( 50, 190, 200), rgb( 50, 30, 28), 1),
        new CharacterSpec("Mako", "Male", rgb(142, 94, 68), rgb( 70,  60,  50), rgb(220, 100,  60), rgb(20, 18, 17), 2),
        new CharacterSpec("Lyra", "Female", rgb(235, 190, 155), rgb( 40,  80,  70), rgb(190, 220, 100), rgb(120,  70,  40), 3),
        new CharacterSpec("Atlas", "Male", rgb(110,  70,  50), rgb( 60,  70,  80), rgb(100, 170, 230), rgb(30, 30, 35), 4),
        new CharacterSpec("Nyx", "Female", rgb(180, 125, 95), rgb( 30,  30,  40), rgb(190, 70, 180), rgb(15, 15, 20), 5),
        new CharacterSpec("Koda", "Male", rgb(210, 160, 120), rgb(90, 110,  60), rgb(230, 180, 60), rgb(70, 45, 25), 6),
        new CharacterSpec("Sable", "Female", rgb(125, 85, 65), rgb( 50,  60,  70), rgb(230, 120, 60), rgb(20, 20, 25), 7),
        new CharacterSpec("Orion", "Male", rgb(235, 195, 165), rgb(100, 120, 140), rgb(80, 200, 220), rgb(190, 170, 120), 8),
        new CharacterSpec("Iris", "Female", rgb(200, 145, 110), rgb( 70,  50,  60), rgb(240, 90, 120), rgb(45, 25, 20), 9),
        new CharacterSpec("Bison", "Male", rgb(150, 100, 75), rgb( 60,  80,  50), rgb(180, 220, 80), rgb(25, 25, 20), 10),
        new CharacterSpec("Echo", "Female", rgb(225, 175, 140), rgb( 40,  60,  80), rgb(120, 160, 255), rgb(30, 40, 60), 11)
    };


    public static final String[] OUTFITS = {"Urban Recon", "Forest Ghost", "Desert Raider", "Arctic Ops", "Neon Strike"};
    public static final String[] WEAPON_SKINS = {"Gunmetal", "Desert Camo", "Midnight", "Arc Reactor"};
    public static final String[] MAPS = {"Blackwater Basin · 3 km", "Iron Ridge · 3 km", "Nightfall City · 3 km"};
    public static final String[] MODES = {"Solo Survival", "Storm Survival", "Precision Hunt"};

    public static final Weapon[] WEAPONS = {
        new Weapon("Vanguard AR", "Assault rifle", 24, 600, 30, 180, 190, .010f, .012f, 1, true, 1.5f, 1.35f, 170, rgb( 70,  80,  90)),
        new Weapon("Nightfall SMG", "SMG", 17, 850, 32, 192, 95, .008f, .018f, 1, true, 1.25f, 1.15f, 210, rgb( 50,  60,  70)),
        new Weapon("Longshot DMR", "Sniper rifle", 68, 75, 10, 60, 320, .018f, .002f, 1, false, 4.0f, 2.1f, 105, rgb( 60,  70,  60)),
        new Weapon("Breach-12", "Shotgun", 13, 75, 8, 48, 55, .035f, .055f, 8, false, 1.1f, 1.8f, 130, rgb(110, 70,  50)),
        new Weapon("Sidearm P9", "Pistol", 22, 300, 15, 90, 70, .012f, .014f, 1, false, 1.2f, 1.0f, 240, rgb( 80,  80,  90)),
        new Weapon("Bastion LMG", "Machine gun", 28, 700, 75, 150, 210, .014f, .020f, 1, true, 1.4f, 2.4f, 120, rgb( 60,  60,  50)),
        new Weapon("Ranger Carbine", "Assault rifle", 21, 720, 25, 150, 170, .009f, .014f, 1, true, 1.5f, 1.25f, 195, rgb( 70,  90,  70)),
        new Weapon("Viper SMG", "SMG", 16, 900, 36, 216, 85, .007f, .020f, 1, true, 1.2f, 1.1f, 230, rgb( 50,  50,  60)),
        new Weapon("Marksman .338", "Sniper rifle", 82, 55, 5, 30, 420, .022f, .001f, 1, false, 5.0f, 2.4f, 90, rgb( 80,  70,  60)),
        new Weapon("Mako Pump", "Shotgun", 15, 65, 6, 36, 60, .040f, .060f, 8, false, 1.1f, 1.9f, 115, rgb(120,  80,  50)),
        new Weapon("P11 Machine Pistol", "Machine pistol", 14, 1000, 24, 144, 65, .009f, .026f, 1, true, 1.1f, .9f, 260, rgb( 70,  60,  80)),
        new Weapon("Sentinel AR", "Assault rifle", 26, 540, 30, 180, 200, .011f, .011f, 1, true, 1.6f, 1.4f, 155, rgb( 60,  80,  90)),
        new Weapon("Wraith Sniper", "Sniper rifle", 75, 60, 8, 48, 360, .020f, .0015f, 1, false, 4.5f, 2.0f, 100, rgb( 40,  50,  60)),
        new Weapon("Titan Auto Shotgun", "Automatic shotgun", 12, 140, 10, 60, 65, .032f, .050f, 7, true, 1.1f, 1.7f, 140, rgb( 90,  60,  50)),
        new Weapon("Kestrel Pistol", "Pistol", 20, 360, 18, 108, 75, .010f, .013f, 1, false, 1.25f, 1.0f, 250, rgb( 80,  90,  100))
    };

    public static final VehicleSpec[] VEHICLES = {
        new VehicleSpec("Comet GT", "Sports car", 42f, 18f, 1.25f, 130, rgb(200,  40,  50), .42f),
        new VehicleSpec("Trailblazer", "Jeep",  30, 12f, 1.45f, 180, rgb( 70,  80,  50), .48f),
        new VehicleSpec("Sentinel 4x4", "Military SUV", 34f, 14f, 1.35f, 240, rgb( 60,  70,  50), .50f),
        new VehicleSpec("Hauler X", "Pickup truck", 36f, 13f, 1.20f, 210, rgb(120,  80,  50), .52f),
        new VehicleSpec("Razor Bike", "Motorcycle", 38f, 20f, 1.70f, 90, rgb( 50,  100,  100), .38f),
        new VehicleSpec("Dune Runner", "Off-road vehicle", 32f, 15f, 1.55f, 200, rgb(180, 140,  60), .54f)
    };

    public static final class CharacterSpec {
        public final String name, gender;
        public final int skin, uniform, accent, hair;
        public final int hairStyle;
        CharacterSpec(String name, String gender, int skin, int uniform, int accent, int hair, int hairStyle) {
            this.name = name; this.gender = gender; this.skin = skin; this.uniform = uniform;
            this.accent = accent; this.hair = hair; this.hairStyle = hairStyle;
        }
    }

    public static final class Weapon {
        public final String name, category;
        public final float damage, rpm, range, recoil, spread, reloadTime;
        public final int magazine, reserve, pellets, soundPitch;
        public final boolean automatic;
        public final float scope;
        public final int color;
        Weapon(String name, String category, float damage, float rpm, int magazine, int reserve, float range,
               float recoil, float spread, int pellets, boolean automatic, float scope, float reloadTime,
               int soundPitch, int color) {
            this.name = name; this.category = category; this.damage = damage; this.rpm = rpm;
            this.magazine = magazine; this.reserve = reserve; this.range = range; this.recoil = recoil;
            this.spread = spread; this.pellets = pellets; this.automatic = automatic; this.scope = scope;
            this.reloadTime = reloadTime; this.soundPitch = soundPitch; this.color = color;
        }
    }

    public static final class VehicleSpec {
        public final String name, type;
        public final float maxSpeed, acceleration, handling, health, wheelRadius;
        public final int color;
        VehicleSpec(String name, String type, float maxSpeed, float acceleration, float handling,
                    float health, int color, float wheelRadius) {
            this.name = name; this.type = type; this.maxSpeed = maxSpeed; this.acceleration = acceleration;
            this.handling = handling; this.health = health; this.color = color; this.wheelRadius = wheelRadius;
        }
    }
}
