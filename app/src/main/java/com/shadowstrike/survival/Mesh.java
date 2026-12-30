package com.shadowstrike.survival;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;

/** Interleaved position/normal/color mesh, with optional UVs and a base-color texture. */
public final class Mesh {
    public static final int ALPHA_OPAQUE = 0;
    public static final int ALPHA_MASK = 1;
    public static final int ALPHA_BLEND = 2;

    private final FloatBuffer vertices;
    private final IntBuffer indices;
    private final int vertexCount;
    private final int floatsPerVertex;
    private final boolean textured;
    private final byte[] textureBytes;
    private final int alphaMode;
    private final float alphaCutoff;
    private final boolean doubleSided;
    private int vao, vbo, ebo, texture;
    private boolean textureFailed;

    public Mesh(ArrayList<Float> vertexData, ArrayList<Integer> indexData) {
        this(toFloatArray(vertexData), toIntArray(indexData), false, null,
                ALPHA_OPAQUE, .5f, false);
    }

    public Mesh(float[] vertexData, int[] indexData, boolean textured, byte[] textureBytes,
                int alphaMode, float alphaCutoff, boolean doubleSided) {
        int stride = textured ? 11 : 9;
        if (vertexData.length % stride != 0 || indexData.length == 0 || indexData.length % 3 != 0) {
            throw new IllegalArgumentException("Invalid mesh vertex or index data");
        }
        this.textured = textured;
        this.floatsPerVertex = stride;
        this.vertexCount = vertexData.length / stride;
        this.textureBytes = textureBytes;
        this.alphaMode = alphaMode;
        this.alphaCutoff = alphaCutoff;
        this.doubleSided = doubleSided;
        vertices = ByteBuffer.allocateDirect(vertexData.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vertices.put(vertexData).flip();
        indices = ByteBuffer.allocateDirect(indexData.length * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        indices.put(indexData).flip();
        for (int index : indexData) {
            if (index < 0 || index >= vertexCount) throw new IllegalArgumentException("Mesh index out of bounds");
        }
    }

    private static float[] toFloatArray(ArrayList<Float> values) {
        float[] result = new float[values.size()];
        for (int i = 0; i < result.length; i++) result[i] = values.get(i);
        return result;
    }

    private static int[] toIntArray(ArrayList<Integer> values) {
        int[] result = new int[values.size()];
        for (int i = 0; i < result.length; i++) result[i] = values.get(i);
        return result;
    }

    public int indexCount() { return indices.capacity(); }
    public int vertexCount() { return vertexCount; }
    public boolean isTextured() { return textured; }
    public boolean hasTexture() { return textured && textureBytes != null && !textureFailed; }
    public int getAlphaMode() { return alphaMode; }
    public float getAlphaCutoff() { return alphaCutoff; }
    public boolean isDoubleSided() { return doubleSided; }

    /** Called on the GL thread when a context is recreated. */
    public void resetGpu() {
        vao = 0;
        vbo = 0;
        ebo = 0;
        texture = 0;
        textureFailed = false;
    }

    private void uploadTexture() {
        if (!hasTexture() || texture != 0) return;
        Bitmap bitmap = BitmapFactory.decodeByteArray(textureBytes, 0, textureBytes.length);
        if (bitmap == null) {
            textureFailed = true;
            return;
        }
        try {
            int width = bitmap.getWidth(), height = bitmap.getHeight();
            if (width <= 0 || height <= 0) {
                textureFailed = true;
                return;
            }
            int[] pixels = new int[width * height];
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height);

            // Bitmap.getPixels returns top row first, while OpenGL texture
            // coordinate zero addresses the first (bottom) row in this buffer.
            // Reverse rows explicitly and write RGBA bytes; this avoids relying
            // on GLUtils' platform-specific bitmap upload convention.
            ByteBuffer data = ByteBuffer.allocateDirect(pixels.length * 4)
                    .order(ByteOrder.nativeOrder());
            for (int y = height - 1; y >= 0; y--) {
                int row = y * width;
                for (int x = 0; x < width; x++) {
                    int pixel = pixels[row + x];
                    data.put((byte) (pixel >>> 16));
                    data.put((byte) (pixel >>> 8));
                    data.put((byte) pixel);
                    data.put((byte) (pixel >>> 24));
                }
            }
            data.flip();

            int[] handle = new int[1];
            GLES30.glGenTextures(1, handle, 0);
            texture = handle[0];
            if (texture == 0) {
                textureFailed = true;
                return;
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture);
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA,
                    width, height, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, data);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
                    GLES30.GL_LINEAR_MIPMAP_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT);
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT);
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        } finally {
            bitmap.recycle();
        }
    }

    /** Uploads mesh buffers. Texture upload is handled separately on texture unit 1. */
    public void ensureUploaded() {
        if (vao != 0) return;
        int[] handle = new int[1];
        GLES30.glGenVertexArrays(1, handle, 0);
        vao = handle[0];
        GLES30.glBindVertexArray(vao);
        vertices.position(0);
        GLES30.glGenBuffers(1, handle, 0);
        vbo = handle[0];
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.capacity() * 4, vertices, GLES30.GL_STATIC_DRAW);
        GLES30.glGenBuffers(1, handle, 0);
        ebo = handle[0];
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo);
        indices.position(0);
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.capacity() * 4, indices, GLES30.GL_STATIC_DRAW);
        int stride = floatsPerVertex * 4;
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4);
        if (textured) {
            GLES30.glEnableVertexAttribArray(3);
            GLES30.glVertexAttribPointer(3, 2, GLES30.GL_FLOAT, false, stride, 9 * 4);
        }
        GLES30.glBindVertexArray(0);
    }

    /** Returns the GL texture, or zero when this mesh has no usable texture. */
    public int getTexture() {
        if (!hasTexture()) return 0;
        if (texture == 0) {
            // Never upload over the shadow map, which the renderer binds to unit 0.
            int[] previous = new int[1];
            GLES30.glGetIntegerv(GLES30.GL_ACTIVE_TEXTURE, previous, 0);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
            try {
                uploadTexture();
            } finally {
                GLES30.glActiveTexture(previous[0]);
            }
        }
        return texture;
    }

    public void draw() {
        ensureUploaded();
        if (hasTexture()) getTexture();
        GLES30.glBindVertexArray(vao);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount(), GLES30.GL_UNSIGNED_INT, 0);
        GLES30.glBindVertexArray(0);
    }
}
