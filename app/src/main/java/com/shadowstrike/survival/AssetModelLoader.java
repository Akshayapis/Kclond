package com.shadowstrike.survival;

import android.content.res.AssetManager;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;

/** Reads the compact, statically baked meshes produced by tools/export_models.py. */
public final class AssetModelLoader {
    public static final class Model {
        public final String name;
        public final Mesh[] parts;

        Model(String name, Mesh[] parts) {
            this.name = name;
            this.parts = parts;
        }
    }

    private final AssetManager assets;
    private final HashMap<String, byte[]> textureCache = new HashMap<>();

    public AssetModelLoader(AssetManager assets) { this.assets = assets; }

    /** Returns false for an optional model that is not packaged in this build. */
    public boolean hasModel(String name) throws IOException {
        try (InputStream probe = assets.open("models/" + name + "/model.kcm")) {
            return true;
        } catch (FileNotFoundException missing) {
            return false;
        }
    }

    public Model load(String name) throws IOException {
        String directory = "models/" + name;
        DataInputStream input = new DataInputStream(new BufferedInputStream(
                assets.open(directory + "/model.kcm")));
        try {
            byte[] magic = new byte[4];
            input.readFully(magic);
            if (magic[0] != 'K' || magic[1] != 'C' || magic[2] != 'M' || magic[3] != '1') {
                throw new IOException("Invalid model header: " + name);
            }
            int version = input.readUnsignedShort();
            int partCount = input.readUnsignedShort();
            if (version != 1 || partCount < 1 || partCount > 128) {
                throw new IOException("Unsupported model version or part count: " + name);
            }
            Mesh[] parts = new Mesh[partCount];
            for (int part = 0; part < partCount; part++) {
                String partName = readString(input);
                int vertexCount = input.readInt();
                int indexCount = input.readInt();
                String texturePath = readString(input);
                // The exporter stores the material factor here as well as in the
                // vertices. It is read for format compatibility, not applied twice.
                for (int i = 0; i < 4; i++) input.readFloat();
                int alphaMode = input.readUnsignedByte();
                float alphaCutoff = input.readFloat();
                boolean doubleSided = input.readUnsignedByte() != 0;
                if (vertexCount < 3 || vertexCount > 250000 || indexCount < 3
                        || indexCount > 750000 || indexCount % 3 != 0) {
                    throw new IOException("Invalid mesh counts in " + name + "/" + partName);
                }
                float[] vertices = new float[vertexCount * 11];
                for (int i = 0; i < vertices.length; i++) vertices[i] = input.readFloat();
                int[] indices = new int[indexCount];
                for (int i = 0; i < indices.length; i++) {
                    int index = input.readInt();
                    if (index < 0 || index >= vertexCount) {
                        throw new IOException("Invalid index in " + name + "/" + partName);
                    }
                    indices[i] = index;
                }
                byte[] texture = texturePath.isEmpty() ? null : readTexture(directory + "/" + texturePath);
                parts[part] = new Mesh(vertices, indices, true, texture, alphaMode,
                        alphaCutoff, doubleSided);
            }
            if (input.read() != -1) throw new IOException("Trailing data in model: " + name);
            return new Model(name, parts);
        } finally {
            input.close();
        }
    }

    private String readString(DataInputStream input) throws IOException {
        int length = input.readUnsignedShort();
        if (length > 4096) throw new IOException("Invalid asset string length");
        byte[] bytes = new byte[length];
        input.readFully(bytes);
        return new String(bytes, "UTF-8");
    }

    private byte[] readTexture(String path) throws IOException {
        byte[] cached = textureCache.get(path);
        if (cached != null) return cached;
        InputStream stream = assets.open(path);
        try {
            byte[] data = readAll(stream);
            textureCache.put(path, data);
            return data;
        } finally {
            stream.close();
        }
    }

    private static byte[] readAll(InputStream input) throws IOException {
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toByteArray();
    }
}
