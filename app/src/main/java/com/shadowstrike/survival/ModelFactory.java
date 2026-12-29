package com.shadowstrike.survival;

/** Original procedural models. No downloaded models, textures, or reference assets. */
public final class ModelFactory {
    public final Mesh torso, head, upperArm, lowerArm, hand, upperLeg, lowerLeg, boot;
    public final Mesh[] hair = new Mesh[5];
    public final Mesh[] weapons = new Mesh[GameEngine.WEAPON_COUNT];
    public final Mesh[] vehicles = new Mesh[GameEngine.VEHICLE_COUNT];
    public final Mesh wheel, pickup, grenade, sky, foliage, trunk;

    public ModelFactory() {
        torso = buildTorso();
        head = buildHead();
        upperArm = limb(.105f, .48f);
        lowerArm = limb(.09f, .43f);
        MeshBuilder handBuilder = new MeshBuilder();
        handBuilder.sphere(0, 0, 0, .115f, .13f, .10f, 10, 6, 0xffffff);
        hand = handBuilder.build();
        upperLeg = limb(.14f, .56f);
        lowerLeg = limb(.115f, .52f);
        MeshBuilder bootBuilder = new MeshBuilder();
        bootBuilder.box(0, -.04f, .07f, .25f, .18f, .40f, 0xdddddd);
        bootBuilder.box(0, .07f, -.03f, .27f, .12f, .25f, 0xaaaaaa);
        boot = bootBuilder.build();
        buildHair();
        for (int i = 0; i < weapons.length; i++) weapons[i] = buildWeapon(i);
        for (int i = 0; i < vehicles.length; i++) vehicles[i] = buildVehicle(i);
        MeshBuilder wheelBuilder = new MeshBuilder();
        cylinderZ(wheelBuilder, 0, 0, 0, .46f, .28f, 16, 0x333333, true);
        cylinderZ(wheelBuilder, 0, 0, 0, .25f, .30f, 12, 0x999999, true);
        wheel = wheelBuilder.build();
        MeshBuilder pickupBuilder = new MeshBuilder();
        pickupBuilder.sphere(0, 0, 0, .32f, .32f, .32f, 8, 4, 0xffffff);
        pickupBuilder.cylinder(0, -.38f, 0, .40f, .08f, 12, 0x777777);
        pickup = pickupBuilder.build();
        MeshBuilder grenadeBuilder = new MeshBuilder();
        grenadeBuilder.sphere(0, 0, 0, .18f, .22f, .18f, 12, 8, 0x556644);
        grenadeBuilder.cylinder(0, .25f, 0, .08f, .12f, 8, 0x999999);
        grenadeBuilder.box(.10f, .26f, 0, .16f, .05f, .05f, 0xdddddd);
        grenade = grenadeBuilder.build();
        MeshBuilder skyBuilder = new MeshBuilder();
        skyBuilder.sphere(0, 0, 0, 1f, 24, 12, 0xffffff);
        sky = skyBuilder.build();
        MeshBuilder foliageBuilder = new MeshBuilder();
        foliageBuilder.cone(0, .8f, 0, 1.25f, 2.6f, 9, 0xffffff);
        foliageBuilder.cone(0, 1.9f, 0, .90f, 2.0f, 9, 0xdddddd);
        foliage = foliageBuilder.build();
        MeshBuilder trunkBuilder = new MeshBuilder();
        trunkBuilder.cylinder(0, 1.0f, 0, .20f, .28f, 2.0f, 8, 0xffffff);
        trunk = trunkBuilder.build();
    }

    private static Mesh limb(float radius, float length) {
        MeshBuilder builder = new MeshBuilder();
        builder.cylinder(0, 0, 0, radius * .88f, radius, length, 10, 0xffffff);
        builder.sphere(0, length * .5f, 0, radius, radius, radius, 10, 5, 0xeeeeee);
        builder.sphere(0, -length * .5f, 0, radius * .88f, radius * .88f, radius * .88f, 10, 5, 0xeeeeee);
        return builder.build();
    }

    private static Mesh buildTorso() {
        MeshBuilder b = new MeshBuilder();
        b.cylinder(0, 0, 0, .29f, .36f, .68f, 12, 0xffffff);
        b.box(0, .04f, .19f, .48f, .43f, .12f, 0xbbbbbb);
        b.box(-.14f, -.10f, .27f, .15f, .16f, .08f, 0x888888);
        b.box(.14f, -.10f, .27f, .15f, .16f, .08f, 0x888888);
        b.box(0, -.34f, 0, .58f, .10f, .34f, 0x777777);
        b.sphere(-.36f, .23f, 0, .16f, .14f, .18f, 10, 6, 0xeeeeee);
        b.sphere(.36f, .23f, 0, .16f, .14f, .18f, 10, 6, 0xeeeeee);
        return b.build();
    }

    private static Mesh buildHead() {
        MeshBuilder b = new MeshBuilder();
        b.sphere(0, 0, 0, .22f, .26f, .22f, 16, 10, 0xffffff);
        b.sphere(0, -.02f, .215f, .055f, .07f, .07f, 8, 5, 0xeeeeee);
        b.sphere(-.215f, 0, 0, .045f, .07f, .04f, 8, 5, 0xeeeeee);
        b.sphere(.215f, 0, 0, .045f, .07f, .04f, 8, 5, 0xeeeeee);
        return b.build();
    }

    private void buildHair() {
        MeshBuilder shortHair = new MeshBuilder();
        shortHair.sphere(0, .12f, -.025f, .235f, .16f, .23f, 14, 7, 0xffffff);
        hair[0] = shortHair.build();
        MeshBuilder longHair = new MeshBuilder();
        longHair.sphere(0, .10f, -.04f, .24f, .19f, .24f, 14, 7, 0xffffff);
        longHair.box(0, -.25f, -.19f, .35f, .62f, .12f, 0xdddddd);
        hair[1] = longHair.build();
        MeshBuilder mohawk = new MeshBuilder();
        mohawk.box(0, .28f, 0, .10f, .28f, .40f, 0xffffff);
        mohawk.sphere(0, .10f, -.02f, .23f, .12f, .22f, 12, 6, 0xdddddd);
        hair[2] = mohawk.build();
        MeshBuilder bun = new MeshBuilder();
        bun.sphere(0, .12f, -.03f, .23f, .15f, .23f, 12, 6, 0xffffff);
        bun.sphere(0, .16f, -.25f, .14f, .14f, .14f, 10, 6, 0xffffff);
        hair[3] = bun.build();
        MeshBuilder ponytail = new MeshBuilder();
        ponytail.sphere(0, .12f, -.03f, .23f, .15f, .23f, 12, 6, 0xffffff);
        ponytail.cylinder(0, -.20f, -.27f, .09f, .08f, .52f, 8, 0xffffff);
        hair[4] = ponytail.build();
    }

    private static Mesh buildWeapon(int index) {
        GameData.Weapon spec = GameData.WEAPONS[index];
        String category = spec.category;
        boolean sniper = category.contains("Sniper");
        boolean shotgun = category.contains("Shotgun");
        boolean pistol = category.equals("Pistol") || category.equals("Machine pistol");
        boolean lmg = category.equals("Machine gun");
        float length = pistol ? .48f : sniper ? 1.35f : shotgun ? 1.05f : lmg ? 1.18f : .92f;
        float receiverLength = pistol ? .30f : .52f;
        MeshBuilder b = new MeshBuilder();
        int base = spec.color;
        b.box(0, 0, 0, pistol ? .13f : .17f, pistol ? .16f : .20f, receiverLength, base);
        b.box(0, .11f, -.02f, pistol ? .10f : .13f, .06f, receiverLength * .75f, lighten(base, 35));
        addCylinderZ(b, 0, .035f, receiverLength * .5f + length * .28f, sniper ? .035f : .045f,
                length * (pistol ? .35f : .62f), 10, darken(base, 35));
        if (!pistol) {
            b.box(0, -.01f, -receiverLength * .5f - .20f, .15f, .18f, .40f, darken(base, 20));
            b.box(0, -.20f, -.04f, .12f, .32f, .15f, 0x353535);
            b.box(0, -.23f, .16f, .15f, .34f, .20f, darken(base, 45));
        } else {
            b.box(0, -.17f, -.03f, .11f, .29f, .14f, 0x353535);
        }
        if (shotgun) {
            addCylinderZ(b, 0, -.07f, receiverLength * .5f + length * .25f, .055f, length * .55f, 10, 0x444444);
            b.box(0, -.10f, .28f, .18f, .13f, .30f, 0x6b4b32);
        }
        if (sniper || lmg || index % 3 == 0) {
            addCylinderZ(b, 0, .22f, .02f, .07f, .38f, 12, 0x252525);
            b.box(0, .22f, -.20f, .10f, .10f, .08f, 0x111111);
            b.box(0, .22f, .23f, .10f, .10f, .08f, 0x111111);
        }
        if (lmg) {
            b.box(.16f, -.20f, .05f, .20f, .35f, .30f, 0x444444);
            addCylinderZ(b, 0, .035f, receiverLength * .5f + length * .34f, .065f, length * .35f, 10, 0x222222);
        }
        b.box(0, .02f, receiverLength * .5f + length * .57f, .07f, .07f, .10f, 0x222222);
        return b.build();
    }

    private static Mesh buildVehicle(int index) {
        GameData.VehicleSpec spec = GameData.VEHICLES[index];
        String type = spec.type;
        boolean motorcycle = type.equals("Motorcycle");
        boolean sports = type.equals("Sports car");
        boolean pickup = type.equals("Pickup truck");
        float width = motorcycle ? .55f : sports ? 1.95f : 1.85f;
        float length = motorcycle ? 2.0f : sports ? 4.1f : pickup ? 4.5f : 4.0f;
        float bodyY = motorcycle ? .65f : sports ? .52f : .72f;
        int color = spec.color;
        MeshBuilder b = new MeshBuilder();
        if (motorcycle) {
            b.box(0, bodyY, 0, .38f, .32f, 1.45f, color);
            b.box(0, bodyY + .35f, -.15f, .42f, .30f, .65f, darken(color, 30));
            b.box(0, bodyY + .52f, .35f, .48f, .10f, .35f, 0x222222);
            addCylinderZ(b, 0, bodyY + .25f, .95f, .08f, .65f, 8, 0x999999);
        } else {
            b.box(0, bodyY, 0, width, sports ? .42f : .62f, length, color);
            b.box(0, bodyY + (sports ? .30f : .52f), -.35f, width * .78f, sports ? .38f : .68f,
                    sports ? 1.65f : 1.85f, darken(color, 25));
            b.box(0, bodyY + (sports ? .50f : .88f), -.38f, width * .70f, .10f,
                    sports ? 1.35f : 1.55f, 0x252c35);
            b.box(0, bodyY + .05f, length * .5f + .08f, width * .92f, .18f, .18f, 0x333333);
            b.box(0, bodyY + .05f, -length * .5f - .08f, width * .92f, .18f, .18f, 0x333333);
            if (pickup) {
                b.box(0, bodyY + .40f, -length * .32f, width * .85f, .52f, 1.25f, darken(color, 40));
                b.box(0, bodyY + .18f, -length * .32f, width * .70f, .10f, 1.05f, 0x222222);
            }
            if (type.equals("Jeep") || type.equals("Off-road vehicle")) {
                b.box(0, bodyY + .40f, length * .28f, width * .88f, .18f, .65f, darken(color, 15));
                b.box(-width * .52f, bodyY + .25f, 0, .12f, .30f, length * .85f, 0x333333);
                b.box(width * .52f, bodyY + .25f, 0, .12f, .30f, length * .85f, 0x333333);
            }
            b.sphere(-width * .32f, bodyY + .12f, length * .5f + .02f, .13f, .10f, .08f, 8, 5, 0xffe6a0);
            b.sphere(width * .32f, bodyY + .12f, length * .5f + .02f, .13f, .10f, .08f, 8, 5, 0xffe6a0);
        }
        return b.build();
    }

    private static void addCylinderZ(MeshBuilder builder, float x, float y, float z, float radius,
                                     float length, int segments, int color) {
        cylinderZ(builder, x, y, z, radius, length, segments, color, false);
    }

    private static void cylinderZ(MeshBuilder builder, float x, float y, float z, float radius,
                                  float length, int segments, int color, boolean alongX) {
        MeshBuilder part = new MeshBuilder();
        part.cylinder(0, 0, 0, radius, length, segments, color);
        Mat4 rotation = alongX ? Mat4.rotationZ((float) Math.PI * .5f) : Mat4.rotationX((float) Math.PI * .5f);
        builder.append(part, Mat4.multiply(Mat4.translation(x, y, z), rotation));
    }

    private static int lighten(int color, int amount) {
        int r = Math.min(255, ((color >> 16) & 255) + amount);
        int g = Math.min(255, ((color >> 8) & 255) + amount);
        int b = Math.min(255, (color & 255) + amount);
        return GameData.rgb(r, g, b);
    }
    private static int darken(int color, int amount) {
        int r = Math.max(0, ((color >> 16) & 255) - amount);
        int g = Math.max(0, ((color >> 8) & 255) - amount);
        int b = Math.max(0, (color & 255) - amount);
        return GameData.rgb(r, g, b);
    }
}
