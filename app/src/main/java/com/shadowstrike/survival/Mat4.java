package com.shadowstrike.survival;

/** Column-major 4x4 matrices, matching OpenGL's uniform layout. */
public final class Mat4 {
    public final float[] m = new float[16];

    public Mat4() { identity(); }
    public Mat4(Mat4 other) { System.arraycopy(other.m, 0, m, 0, 16); }

    public Mat4 identity() {
        for (int i = 0; i < 16; i++) m[i] = 0;
        m[0] = m[5] = m[10] = m[15] = 1f;
        return this;
    }

    public static Mat4 translation(float x, float y, float z) {
        Mat4 result = new Mat4();
        result.m[12] = x; result.m[13] = y; result.m[14] = z;
        return result;
    }

    public static Mat4 scaling(float x, float y, float z) {
        Mat4 result = new Mat4();
        result.m[0] = x; result.m[5] = y; result.m[10] = z;
        return result;
    }

    public static Mat4 rotationX(float angle) {
        Mat4 result = new Mat4();
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        result.m[5] = c; result.m[6] = s; result.m[9] = -s; result.m[10] = c;
        return result;
    }

    public static Mat4 rotationY(float angle) {
        Mat4 result = new Mat4();
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        result.m[0] = c; result.m[2] = -s; result.m[8] = s; result.m[10] = c;
        return result;
    }

    public static Mat4 rotationZ(float angle) {
        Mat4 result = new Mat4();
        float c = (float) Math.cos(angle), s = (float) Math.sin(angle);
        result.m[0] = c; result.m[1] = s; result.m[4] = -s; result.m[5] = c;
        return result;
    }

    public static Mat4 multiply(Mat4 a, Mat4 b) {
        Mat4 result = new Mat4();
        multiplyInto(a.m, b.m, result.m);
        return result;
    }

    public static void multiplyInto(float[] a, float[] b, float[] out) {
        for (int column = 0; column < 4; column++) {
            for (int row = 0; row < 4; row++) {
                float value = 0f;
                for (int k = 0; k < 4; k++) value += a[k * 4 + row] * b[column * 4 + k];
                out[column * 4 + row] = value;
            }
        }
    }

    public static Mat4 perspective(float fovY, float aspect, float near, float far) {
        Mat4 result = new Mat4();
        for (int i = 0; i < 16; i++) result.m[i] = 0;
        float f = (float) (1.0 / Math.tan(fovY * .5));
        result.m[0] = f / aspect;
        result.m[5] = f;
        result.m[10] = (far + near) / (near - far);
        result.m[11] = -1f;
        result.m[14] = (2f * far * near) / (near - far);
        return result;
    }

    public static Mat4 ortho(float left, float right, float bottom, float top, float near, float far) {
        Mat4 result = new Mat4();
        result.m[0] = 2f / (right - left);
        result.m[5] = 2f / (top - bottom);
        result.m[10] = -2f / (far - near);
        result.m[12] = -(right + left) / (right - left);
        result.m[13] = -(top + bottom) / (top - bottom);
        result.m[14] = -(far + near) / (far - near);
        return result;
    }

    public static Mat4 lookAt(Vec3 eye, Vec3 center, Vec3 up) {
        Vec3 z = Vec3.normalize(Vec3.sub(eye, center));
        Vec3 x = Vec3.normalize(Vec3.cross(up, z));
        if (x.length() < .001f) x = new Vec3(1, 0, 0);
        Vec3 y = Vec3.cross(z, x);
        Mat4 result = new Mat4();
        result.m[0] = x.x; result.m[1] = y.x; result.m[2] = z.x;
        result.m[4] = x.y; result.m[5] = y.y; result.m[6] = z.y;
        result.m[8] = x.z; result.m[9] = y.z; result.m[10] = z.z;
        result.m[12] = -Vec3.dot(x, eye);
        result.m[13] = -Vec3.dot(y, eye);
        result.m[14] = -Vec3.dot(z, eye);
        return result;
    }

    public static Vec3 transformPoint(Mat4 matrix, float x, float y, float z) {
        float[] m = matrix.m;
        return new Vec3(
                m[0] * x + m[4] * y + m[8] * z + m[12],
                m[1] * x + m[5] * y + m[9] * z + m[13],
                m[2] * x + m[6] * y + m[10] * z + m[14]);
    }

    public static Vec3 transformDirection(Mat4 matrix, float x, float y, float z) {
        float[] m = matrix.m;
        Vec3 result = new Vec3(
                m[0] * x + m[4] * y + m[8] * z,
                m[1] * x + m[5] * y + m[9] * z,
                m[2] * x + m[6] * y + m[10] * z);
        result.normalize();
        return result;
    }
}
