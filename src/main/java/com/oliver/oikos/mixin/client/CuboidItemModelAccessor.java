package com.oliver.oikos.mixin.client;

import net.minecraft.client.color.item.ItemTintSource;
import net.minecraft.client.renderer.item.BlockModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.block.model.BakedQuad;
import java.util.function.Function;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Keep vanilla's display transforms, tints and render layers when supplying procedural geometry. */
@Mixin(BlockModelWrapper.class)
public interface CuboidItemModelAccessor {
    @Accessor("quads") List<BakedQuad> oikos$quads();
    @Accessor("tints") List<ItemTintSource> oikos$tints();
    @Accessor("properties") ModelRenderProperties oikos$properties();
    @Accessor("renderType") Function<?, ?> oikos$renderType();

    @Invoker("<init>")
    static BlockModelWrapper oikos$create(List<ItemTintSource> tints, List<BakedQuad> quads,
                                               ModelRenderProperties properties, Function<?, ?> transformation) {
        throw new AssertionError();
    }
}
