package com.oliver.oikos;

import net.minecraft.client.renderer.block.model.BlockModelPart;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.ResolvedModel;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.SimpleUnbakedGeometry;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.SpriteGetter;
import net.minecraft.resources.Identifier;
import org.joml.Vector3fc;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** CPU-only baker using the game's cuboid parser, inherited geometry and texture bindings. */
public final class TestModelBaker implements ModelBaker, ModelBaker.PartCache {
    public record Resolved(String debugName, UnbakedModel wrapped, ResolvedModel parent) implements ResolvedModel {
        List<BlockElement> getElements() {
            return ((SimpleUnbakedGeometry) getTopGeometry()).elements();
        }

        List<Identifier> getModelDependencies() {
            var parent = wrapped.parent();
            return parent == null ? List.of() : List.of(parent);
        }

        Material resolveSprite(String key) {
            return getTopTextureSlots().getMaterial(key);
        }
    }

    private final Map<Identifier, Resolved> cache = new HashMap<>();
    private final Function<Material, TextureAtlasSprite> sprites;

    public TestModelBaker(Function<Material, TextureAtlasSprite> sprites) {
        this.sprites = sprites;
    }

    @Override public Resolved getModel(Identifier id) {
        var cached = cache.get(id);
        if (cached != null) return cached;
        String path = "/assets/" + id.getNamespace() + "/models/" + id.getPath() + ".json";
        var stream = TestModelBaker.class.getResourceAsStream(path);
        if (stream == null) throw new AssertionError("Missing " + path);
        try (var input = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var model = BlockModel.fromStream(input);
            var parent = model.parent() == null ? null : getModel(model.parent());
            var resolved = new Resolved(id.toString(), model, parent);
            cache.put(id, resolved);
            return resolved;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override public BlockModelPart missingBlockModelPart() { throw new AssertionError("Unexpected missing model"); }
    @Override public SpriteGetter sprites() {
        return new SpriteGetter() {
            @Override public TextureAtlasSprite get(Material material, ModelDebugName owner) {
                return sprites.apply(material);
            }
            @Override public TextureAtlasSprite reportMissingReference(String key, ModelDebugName owner) {
                throw new AssertionError("Missing " + key + " in " + owner.debugName());
            }
        };
    }
    @Override public ModelBaker.PartCache parts() { return this; }
    @Override public Vector3fc vector(Vector3fc vector) { return vector; }
    @Override public <T> T compute(SharedOperationKey<T> key) { return key.compute(this); }
}
