package com.oliver.oikos.client;

import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.core.Direction;

/** Furniture meshes predate per-quad render properties. Keep the finish
 * independent of UV projection and allow the active renderer to own the mesh. */
record SurfaceMaterial(ChunkSectionLayer layer, boolean emissive, boolean flat, TriState ao) {
    static Finder finder() { return new Finder(); }

    static final class Finder {
        private ChunkSectionLayer layer;
        private boolean emissive, flat;
        private TriState ao = TriState.DEFAULT;
        Finder blendMode(ChunkSectionLayer layer) { this.layer = layer; return this; }
        Finder emissive(boolean value) { emissive = value; return this; }
        Finder disableDiffuse(boolean value) { flat = value; return this; }
        Finder ambientOcclusion(TriState value) { ao = value; return this; }
        SurfaceMaterial find() { return new SurfaceMaterial(layer, emissive, flat, ao); }
    }

    QuadEmitter apply(QuadEmitter out) {
        if (layer != null) out.renderLayer(layer);
        if (flat) out.diffuseShade(false);
        return out.emissive(emissive).ambientOcclusion(ao);
    }

    QuadEmitter load(QuadEmitter out, GeometryQuad quad, Direction cull) {
        return apply(quad.load(out, cull));
    }

    static Mesh finish(MutableMesh builder) {
        Mesh mesh = builder.immutableCopy();
        builder.clear();
        return mesh;
    }
}
