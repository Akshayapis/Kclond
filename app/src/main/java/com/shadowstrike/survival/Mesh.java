package com.shadowstrike.survival;

import android.opengl.GLES30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;

/** Interleaved position/normal/color mesh with an OpenGL ES 3.0 VAO. */
public final class Mesh {
    private final FloatBuffer vertices;
    private final IntBuffer indices;
    private final int vertexCount;
    private int vao, vbo, ebo;

    public Mesh(ArrayList<Float> vertexData, ArrayList<Integer> indexData) {
        vertexCount = vertexData.size() / 9;
        vertices = ByteBuffer.allocateDirect(vertexData.size() * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        for (float value : vertexData) vertices.put(value);
        vertices.flip();
        indices = ByteBuffer.allocateDirect(indexData.size() * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
        for (int value : indexData) indices.put(value);
        indices.flip();
    }

    public int indexCount() { return indices.capacity(); }
    public int vertexCount() { return vertexCount; }

    public void resetGpu() { vao = 0; vbo = 0; ebo = 0; }

    public void ensureUploaded() {
        if (vao != 0) return;
        int[] handle = new int[1];
        GLES30.glGenVertexArrays(1, handle, 0);
        vao = handle[0];
        GLES30.glBindVertexArray(vao);
        GLES30.glGenBuffers(1, handle, 0);
        vbo = handle[0];
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.capacity() * 4, vertices, GLES30.GL_STATIC_DRAW);
        GLES30.glGenBuffers(1, handle, 0);
        ebo = handle[0];
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo);
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.capacity() * 4, indices, GLES30.GL_STATIC_DRAW);
        int stride = 9 * 4;
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 3, GLES30.GL_FLOAT, false, stride, 6 * 4);
        GLES30.glBindVertexArray(0);
    }

    public void draw() {
        ensureUploaded();
        GLES30.glBindVertexArray(vao);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount(), GLES30.GL_UNSIGNED_INT, 0);
        GLES30.glBindVertexArray(0);
    }
}
