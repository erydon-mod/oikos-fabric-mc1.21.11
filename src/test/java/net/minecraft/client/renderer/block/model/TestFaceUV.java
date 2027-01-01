package net.minecraft.client.renderer.block.model;

import net.minecraft.core.Direction;

/** Access the same package-private UV projection that vanilla uses for implicit faces. */
public final class TestFaceUV {
    private TestFaceUV() {}

    public static BlockElementFace.UVs defaultUV(BlockElement element, Direction side) {
        return FaceBakery.defaultFaceUV(element.from(), element.to(), side);
    }
}
