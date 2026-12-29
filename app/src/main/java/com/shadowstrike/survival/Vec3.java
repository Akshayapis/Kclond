package com.shadowstrike.survival;

/** Small allocation-friendly vector used by the deterministic simulation. */
public final class Vec3 {
    public float x;
    public float y;
    public float z;

    public Vec3() { this(0f, 0f, 0f); }
    public Vec3(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
    public Vec3(Vec3 other) { this(other.x, other.y, other.z); }

    public Vec3 set(float x, float y, float z) { this.x = x; this.y = y; this.z = z; return this; }
    public Vec3 set(Vec3 other) { return set(other.x, other.y, other.z); }
    public Vec3 copy() { return new Vec3(this); }
    public static Vec3 add(Vec3 a, Vec3 b) { return new Vec3(a.x + b.x, a.y + b.y, a.z + b.z); }
    public static Vec3 sub(Vec3 a, Vec3 b) { return new Vec3(a.x - b.x, a.y - b.y, a.z - b.z); }
    public static Vec3 scale(Vec3 a, float s) { return new Vec3(a.x * s, a.y * s, a.z * s); }
    public static float dot(Vec3 a, Vec3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
    public static Vec3 cross(Vec3 a, Vec3 b) {
        return new Vec3(a.y * b.z - a.z * b.y, a.z * b.x - a.x * b.z, a.x * b.y - a.y * b.x);
    }
    public static float length(Vec3 a) { return (float) Math.sqrt(dot(a, a)); }
    public static float distance(Vec3 a, Vec3 b) { return length(sub(a, b)); }
    public static float distance2D(Vec3 a, Vec3 b) {
        float dx = a.x - b.x, dz = a.z - b.z;
        return (float) Math.sqrt(dx * dx + dz * dz);
    }
    public static Vec3 normalize(Vec3 a) {
        float length = length(a);
        return length < 0.0001f ? new Vec3() : scale(a, 1f / length);
    }
    public static Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
    }
    public float length() { return length(this); }
    public void normalize() { Vec3 n = normalize(this); set(n); }
}
