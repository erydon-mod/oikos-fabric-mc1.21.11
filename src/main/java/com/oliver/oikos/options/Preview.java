package com.oliver.oikos.options;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.renderer.v1.Renderer;
import net.fabricmc.fabric.api.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.renderer.v1.model.FabricBlockStateModel;
import net.fabricmc.fabric.api.client.rendering.v1.SpecialGuiElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.gui.render.state.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Extract the real terrain mesh once per draft or reload. Rotation only changes the submitted pose. */
final class Preview implements AutoCloseable {
    private BlockState state;
    private BlockModelShaper models;
    private Mesh solid, glass;
    private final Vector3f low = new Vector3f(), high = new Vector3f();

    static void register() {
        SpecialGuiElementRegistry.register(context -> new SceneRenderer(context.vertexConsumers()));
    }

    @Override public void close() {
        state = null;
        models = null;
        solid = glass = null;
    }

    private record View(BlockAndTintGetter world, Map<BlockPos,BlockState> pieces) implements BlockAndTintGetter {
        public BlockState getBlockState(BlockPos pos) { return pieces.containsKey(pos) ? pieces.get(pos) : world.getBlockState(pos); }
        public BlockEntity getBlockEntity(BlockPos pos) { return world.getBlockEntity(pos); }
        public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        public int getBlockTint(BlockPos pos, ColorResolver resolver) { return world.getBlockTint(pos, resolver); }
        public float getShade(Direction face, boolean shade) { return world.getShade(face, shade); }
        public LevelLightEngine getLightEngine() { return world.getLightEngine(); }
        public int getHeight() { return world.getHeight(); }
        public int getMinY() { return world.getMinY(); }
    }

    private static <T extends Comparable<T>> BlockState copy(BlockState source, BlockState target, Property<T> p) {
        return target.setValue(p, source.getValue(p));
    }

    // Bound the preview only. The server still edits the whole connected run.
    private Map<BlockPos,BlockState> parts(Minecraft mc, BlockPos pos, BlockState draft) {
        var pieces = new HashMap<BlockPos,BlockState>();
        pieces.put(pos, draft);
        String path = BuiltInRegistries.BLOCK.getKey(draft.getBlock()).getPath();
        boolean sofa = path.endsWith("_sofa");
        boolean window = path.startsWith("window_") || path.contains("_window_") || path.endsWith("_window");
        if ((!sofa && !window) || !draft.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return pieces;
        var original = mc.level.getBlockState(pos);
        if (!draft.is(original.getBlock())) return pieces;
        var front = original.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var side = front.getClockWise();
        var axes = sofa ? java.util.List.of(side, side.getOpposite())
                : java.util.List.of(Direction.UP, Direction.DOWN, side, side.getOpposite());
        var cells = new ArrayList<BlockPos>();
        cells.add(pos);
        for (int i=0; i<cells.size(); i++) {
            for (var d : axes) {
                var at = cells.get(i).relative(d);
                if (pieces.containsKey(at) || !mc.level.hasChunkAt(at)) continue;
                BlockState other = mc.level.getBlockState(at);
                if (!other.is(original.getBlock()) || other.getValue(BlockStateProperties.HORIZONTAL_FACING) != front
                        || sofa && other != original) continue;
                if (cells.size() >= (sofa ? 6 : 12)) continue;
                for (var p : draft.getProperties()) {
                    if (!draft.getValue(p).equals(original.getValue(p))) other = copy(draft,other,p);
                }
                pieces.put(at,other);
                cells.add(at);
            }
        }
        return pieces;
    }

    private void build(Minecraft mc, BlockState draft, BlockPos pos, BlockModelShaper set) {
        state = draft;
        models = set;
        low.set(Float.POSITIVE_INFINITY);
        high.set(Float.NEGATIVE_INFINITY);
        Renderer renderer;
        try {
            renderer = Renderer.get();
            if (renderer == null) {
                solid = glass = null;
                return;
            }
        } catch (UnsupportedOperationException missingRenderer) {
            // Fabric reports a missing renderer here. Leave settings usable
            // with vanilla item rendering, even after a previous mesh preview.
            solid = glass = null;
            return;
        }
        var view = new View(mc.level, parts(mc, pos, draft));
        var opaque = renderer.mutableMesh();
        var transparent = renderer.mutableMesh();
        var solidOut = opaque.emitter();
        var glassOut = transparent.emitter();
        view.pieces.forEach((at, block) -> {
            var source = (FabricBlockStateModel) set.getBlockModel(block);
            solidOut.pushTransform(quad -> {
                int tint = quad.tintIndex() < 0 ? -1
                        : mc.getBlockColors().getColor(block, view, at, quad.tintIndex()) | 0xff000000;
                for (int i = 0; i < 4; i++) {
                    float x = quad.x(i) + (at.getX() - pos.getX());
                    float y = quad.y(i) + (at.getY() - pos.getY());
                    float z = quad.z(i) + (at.getZ() - pos.getZ());
                    quad.pos(i, x, y, z);
                    if (tint != -1) quad.color(i, ARGB.multiply(tint, quad.color(i)));
                    low.x = Math.min(low.x, x);
                    low.y = Math.min(low.y, y);
                    low.z = Math.min(low.z, z);
                    high.x = Math.max(high.x, x);
                    high.y = Math.max(high.y, y);
                    high.z = Math.max(high.z, z);
                }
                if (quad.renderLayer() != ChunkSectionLayer.TRANSLUCENT) return true;
                glassOut.copyFrom(quad);
                glassOut.emit();
                return false;
            });
            try {
                source.emitQuads(solidOut, view, at, block, RandomSource.create(block.getSeed(at)), face -> false);
            } finally {
                solidOut.popTransform();
            }
        });
        solid = opaque.immutableCopy();
        glass = transparent.immutableCopy();
        // Keep a fixed vertical frame so a layer edit is visible even for a single plant.
        if (draft.hasProperty(BlockStateProperties.LAYERS)) {
            var id = BuiltInRegistries.BLOCK.getKey(draft.getBlock());
            if ("botanikos".equals(id.getNamespace())) {
                int layers = draft.getValue(BlockStateProperties.LAYERS);
                if ("mowed_lawn_layer".equals(id.getPath())) high.y = Math.max(high.y, 1f);
                else {
                    low.y -= (layers - 1) / 8f;
                    high.y += (8 - layers) / 8f;
                }
            }
        }
    }

    void draw(GuiGraphics dc, Draft draft, int x, int y, int width, int height, float yaw) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.hasChunkAt(draft.pos) || width <= 10 || height <= 10) return;
        var set = mc.getModelManager().getBlockModelShaper();
        if (draft.state() != state || models != set) build(mc, draft.state(), draft.pos, set);
        if (solid == null || !low.isFinite() || !high.isFinite()) {
            var icon = draft.state().getBlock().asItem().getDefaultInstance();
            if (icon.isEmpty()) return;
            float extent = Math.min(width, height) - 10f;
            dc.pose().pushMatrix();
            try {
                dc.pose().translate(x + (width - extent) / 2f, y + (height - extent) / 2f);
                dc.pose().scale(extent / 16f, extent / 16f);
                dc.renderItem(icon, 0, 0);
            } finally {
                dc.pose().popMatrix();
            }
            return;
        }
        var size = new Vector3f(high).sub(low);
        float radius = Math.max(.25f, (float)Math.hypot(size.x, size.z));
        float scale = Math.min((width - 10) / radius, (height - 10) / (.93f * size.y + .38f * radius));
        dc.guiRenderState.submitPicturesInPictureState(new Scene(x, y, x + width, y + height, scale,
                dc.scissorStack.peek(), new Vector3f(high).add(low).mul(.5f), yaw, solid, glass));
    }

    private record Scene(int x0, int y0, int x1, int y1, float scale, ScreenRectangle scissorArea,
                         Vector3f centre, float yaw, Mesh solid, Mesh glass) implements PictureInPictureRenderState {
        @Override public ScreenRectangle bounds() {
            return PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
        }
    }

    private static final class SceneRenderer extends PictureInPictureRenderer<Scene> {
        SceneRenderer(MultiBufferSource.BufferSource buffers) {
            super(buffers);
        }

        @Override public Class<Scene> getRenderStateClass() { return Scene.class; }
        @Override protected String getTextureLabel() { return Options.ID + " block options"; }
        @Override protected float getTranslateY(int height, int scale) { return height * .5f; }

        @Override protected void renderToTexture(Scene scene, PoseStack pose) {
            Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
            pose.scale(1, -1, -1);
            pose.mulPose(new Quaternionf().rotateX((float)Math.toRadians(22)).rotateY((float)Math.toRadians(scene.yaw)));
            pose.translate(-scene.centre.x, -scene.centre.y, -scene.centre.z);
            drawMesh(scene.solid, pose.last(), Sheets.cutoutBlockSheet());
            drawMesh(scene.glass, pose.last(), Sheets.translucentBlockItemSheet());
        }

        private void drawMesh(Mesh mesh, PoseStack.Pose pose, net.minecraft.client.renderer.rendertype.RenderType layer) {
            if (mesh.size() == 0) return;
            var output = bufferSource.getBuffer(layer);
            mesh.forEach(quad -> {
                var face = quad.faceNormal();
                for (int i = 0; i < 4; i++) {
                    output.addVertex(pose, quad.x(i), quad.y(i), quad.z(i))
                            .setColor(quad.color(i)).setUv(quad.u(i), quad.v(i))
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0x00f000f0);
                    if (quad.hasNormal(i)) output.setNormal(pose, quad.normalX(i), quad.normalY(i), quad.normalZ(i));
                    else output.setNormal(pose, face.x(), face.y(), face.z());
                }
            });
        }
    }
}
