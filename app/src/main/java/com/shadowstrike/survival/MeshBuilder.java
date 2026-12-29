package com.shadowstrike.survival;

import java.util.ArrayList;

/** Procedural mesh construction helpers. All geometry is generated locally. */
public final class MeshBuilder {
    private final ArrayList<Float> vertices = new ArrayList<>();
    private final ArrayList<Integer> indices = new ArrayList<>();

    public int vertexCount() { return vertices.size() / 9; }

    public void vertex(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b) {
        vertices.add(x); vertices.add(y); vertices.add(z);
        vertices.add(nx); vertices.add(ny); vertices.add(nz);
        vertices.add(r); vertices.add(g); vertices.add(b);
    }

    public void triangle(int a, int b, int c) { indices.add(a); indices.add(b); indices.add(c); }

    public void box(float cx, float cy, float cz, float sx, float sy, float sz, int color) {
        float[] c = color(color);
        float x0 = cx - sx * .5f, x1 = cx + sx * .5f;
        float y0 = cy - sy * .5f, y1 = cy + sy * .5f;
        float z0 = cz - sz * .5f, z1 = cz + sz * .5f;
        face(new float[]{x0,y0,z1, x1,y0,z1, x1,y1,z1, x0,y1,z1}, new float[]{0,0,1}, c);
        face(new float[]{x1,y0,z0, x0,y0,z0, x0,y1,z0, x1,y1,z0}, new float[]{0,0,-1}, c);
        face(new float[]{x1,y0,z1, x1,y0,z0, x1,y1,z0, x1,y1,z1}, new float[]{1,0,0}, c);
        face(new float[]{x0,y0,z0, x0,y0,z1, x0,y1,z1, x0,y1,z0}, new float[]{-1,0,0}, c);
        face(new float[]{x0,y1,z1, x1,y1,z1, x1,y1,z0, x0,y1,z0}, new float[]{0,1,0}, c);
        face(new float[]{x0,y0,z0, x1,y0,z0, x1,y0,z1, x0,y0,z1}, new float[]{0,-1,0}, c);
    }

    private void face(float[] p, float[] n, float[] c) {
        int start = vertexCount();
        vertex(p[0],p[1],p[2],n[0],n[1],n[2],c[0],c[1],c[2]);
        vertex(p[3],p[4],p[5],n[0],n[1],n[2],c[0],c[1],c[2]);
        vertex(p[6],p[7],p[8],n[0],n[1],n[2],c[0],c[1],c[2]);
        vertex(p[9],p[10],p[11],n[0],n[1],n[2],c[0],c[1],c[2]);
        triangle(start, start + 1, start + 2);
        triangle(start, start + 2, start + 3);
    }

    public void cylinder(float cx, float cy, float cz, float radius, float height, int segments, int color) {
        cylinder(cx, cy, cz, radius, radius, height, segments, color);
    }

    public void cylinder(float cx, float cy, float cz, float radiusBottom, float radiusTop,
                         float height, int segments, int color) {
        float[] c = color(color);
        int start = vertexCount();
        float half = height * .5f;
        for (int i = 0; i <= segments; i++) {
            float angle = (float) (i * Math.PI * 2.0 / segments);
            float x = (float) Math.cos(angle), z = (float) Math.sin(angle);
            vertex(cx + x * radiusBottom, cy - half, cz + z * radiusBottom, x, 0, z, c[0], c[1], c[2]);
            vertex(cx + x * radiusTop, cy + half, cz + z * radiusTop, x, 0, z, c[0], c[1], c[2]);
        }
        for (int i = 0; i < segments; i++) {
            int a = start + i * 2, b = a + 1, d = a + 2, e = a + 3;
            triangle(a, d, b); triangle(b, d, e);
        }
        // Caps use a center vertex and a triangle fan.
        int bottomCenter = vertexCount();
        vertex(cx, cy - half, cz, 0, -1, 0, c[0], c[1], c[2]);
        int topCenter = vertexCount();
        vertex(cx, cy + half, cz, 0, 1, 0, c[0], c[1], c[2]);
        for (int i = 0; i < segments; i++) {
            int a = start + i * 2, b = start + ((i + 1) % segments) * 2;
            triangle(bottomCenter, b, a);
            triangle(topCenter, a + 1, b + 1);
        }
    }

    public void sphere(float cx, float cy, float cz, float radius, int segments, int rings, int color) {
        sphere(cx, cy, cz, radius, radius, radius, segments, rings, color);
    }

    public void sphere(float cx, float cy, float cz, float rx, float ry, float rz,
                       int segments, int rings, int color) {
        float[] c = color(color);
        int start = vertexCount();
        for (int ring = 0; ring <= rings; ring++) {
            float v = (float) ring / rings;
            float phi = (float) (v * Math.PI);
            float y = (float) Math.cos(phi), radial = (float) Math.sin(phi);
            for (int segment = 0; segment <= segments; segment++) {
                float u = (float) segment / segments;
                float theta = (float) (u * Math.PI * 2.0);
                float x = radial * (float) Math.cos(theta), z = radial * (float) Math.sin(theta);
                vertex(cx + x * rx, cy + y * ry, cz + z * rz, x, y, z, c[0], c[1], c[2]);
            }
        }
        for (int ring = 0; ring < rings; ring++) {
            for (int segment = 0; segment < segments; segment++) {
                int a = start + ring * (segments + 1) + segment;
                int b = a + segments + 1;
                triangle(a, b, a + 1); triangle(a + 1, b, b + 1);
            }
        }
    }

    public void cone(float cx, float cy, float cz, float radius, float height, int segments, int color) {
        cylinder(cx, cy, cz, radius, 0.001f, height, segments, color);
    }

    public void append(MeshBuilder other, Mat4 transform) {
        int offset = vertexCount();
        for (int i = 0; i < other.vertices.size(); i += 9) {
            float x = other.vertices.get(i), y = other.vertices.get(i + 1), z = other.vertices.get(i + 2);
            Vec3 p = Mat4.transformPoint(transform, x, y, z);
            Vec3 n = Mat4.transformDirection(transform, other.vertices.get(i + 3), other.vertices.get(i + 4), other.vertices.get(i + 5));
            vertex(p.x, p.y, p.z, n.x, n.y, n.z,
                    other.vertices.get(i + 6), other.vertices.get(i + 7), other.vertices.get(i + 8));
        }
        for (int index : other.indices) indices.add(index + offset);
    }

    public Mesh build() { return new Mesh(vertices, indices); }

    public static float[] color(int rgb) {
        return new float[]{((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f};
    }
}
