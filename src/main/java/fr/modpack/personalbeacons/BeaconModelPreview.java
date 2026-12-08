package fr.modpack.personalbeacons;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

final class BeaconModelPreview implements AutoCloseable {
    private static final float DEFAULT_YAW = 35;
    private static final float DEFAULT_PITCH = 27;
    private static final float PREVIEW_EXPOSURE = 1.65F;
    float yaw;
    float pitch;
    float zoom;
    float panX;
    float panY;
    private StructurePlans.Plan framedPlan;
    private Projection frame;
    private PreviewBuffers renderBuffers;

    BeaconModelPreview() {
        reset();
    }

    void reset() {
        yaw = DEFAULT_YAW;
        pitch = DEFAULT_PITCH;
        zoom = 1;
        panX = 0;
        panY = 0;
    }

    void draw(GuiGraphics graphics, StructurePlans.Plan plan, BeaconMenuPackets.View view, int left, int top,
              int width, int height, boolean showHighlight) {
        var renderer = Minecraft.getInstance().getBlockRenderer();
        var pose = graphics.pose();
        if (renderBuffers == null) {
            renderBuffers = new PreviewBuffers();
        }
        var buffers = renderBuffers;
        if (framedPlan != plan) {
            framedPlan = plan;
            frame = Projection.of(plan);
        }
        float scale = Math.min((width - 10F) / frame.width, (height - 8F) / frame.height) * zoom;
        graphics.flush();
        graphics.enableScissor(left, top, left + width, top + height);
        float[] originalTint = RenderSystem.getShaderColor().clone();
        pose.pushPose();
        Lighting.setupFor3DItems();
        try {
            clearPreviewDepth();
            RenderSystem.setShaderColor(PREVIEW_EXPOSURE, PREVIEW_EXPOSURE, PREVIEW_EXPOSURE, 1.0F);
            pose.translate(left + width / 2.0F + panX - frame.centerX * scale,
                top + height / 2.0F + panY + frame.centerY * scale, 190);
            // The GUI flips its vertical axis. Keep the model's depth axis to preserve front-face winding.
            pose.scale(scale, -scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(pitch));
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.translate(-0.5F, plan.tier / 2.0F, -0.5F);
            renderer.renderSingleBlock(Block.stateById(view.controllerState()), pose, buffers,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            for (int i = 0; i < plan.cells.size(); i++) {
                var cell = view.cells().get(i);
                var offset = plan.cells.get(i).offset;
                if (cell.stateId() < 0) {
                    continue;
                }
                var state = Block.stateById(cell.stateId());
                if (state.isAir()) {
                    continue;
                }
                pose.pushPose();
                pose.translate(offset.getX(), offset.getY(), offset.getZ());
                renderer.renderSingleBlock(state, pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
            // GuiGraphics.flush disables depth testing. Submit meshes directly so near blocks occlude far blocks.
            buffers.finishBlocks();
            RenderSystem.setShaderColor(originalTint[0], originalTint[1], originalTint[2], originalTint[3]);
            var lines = buffers.getBuffer(RenderType.lines());
            for (int i = 0; i < plan.cells.size(); i++) {
                var cell = view.cells().get(i);
                BlockPos offset = plan.cells.get(i).offset;
                if (showHighlight && view.highlighted() == i) {
                    outline(pose, lines, offset, 0.03D, 0.51F, 0.98F, 0.71F, 1.0F);
                } else if (cell.stateId() < 0 || Block.stateById(cell.stateId()).isAir()) {
                    outline(pose, lines, offset, 0.0D, 0.46F, 0.76F, 0.70F, 0.48F);
                }
            }
            buffers.finishOutlines();
        } finally {
            pose.popPose();
            RenderSystem.setShaderColor(originalTint[0], originalTint[1], originalTint[2], originalTint[3]);
            clearPreviewDepth();
            Lighting.setupFor3DItems();
            graphics.disableScissor();
        }
    }

    private static void clearPreviewDepth() {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    @Override
    public void close() {
        if (renderBuffers != null) {
            renderBuffers.close();
            renderBuffers = null;
        }
    }

    private static final class PreviewBuffers implements MultiBufferSource, AutoCloseable {
        private final ByteBufferBuilder cutout = new ByteBufferBuilder(128 * 1024);
        private final ByteBufferBuilder translucent = new ByteBufferBuilder(32 * 1024);
        private final ByteBufferBuilder shared = new ByteBufferBuilder(16 * 1024);
        private final BufferSource source;

        PreviewBuffers() {
            var layers = new LinkedHashMap<RenderType, ByteBufferBuilder>();
            layers.put(Sheets.cutoutBlockSheet(), cutout);
            layers.put(Sheets.translucentCullBlockSheet(), translucent);
            source = MultiBufferSource.immediateWithBuffers(layers, shared);
        }

        @Override
        public VertexConsumer getBuffer(RenderType layer) {
            // The GUI is rendered in the main target, even with Fabulous graphics enabled.
            return source.getBuffer(layer == Sheets.translucentItemSheet() ? Sheets.translucentCullBlockSheet() : layer);
        }

        void finishBlocks() {
            RenderSystem.enableDepthTest();
            source.endBatch(Sheets.cutoutBlockSheet());
            source.endBatch();
        }

        void finishOutlines() {
            source.endBatch();
        }

        @Override
        public void close() {
            cutout.close();
            translucent.close();
            shared.close();
        }
    }

    private static void outline(PoseStack pose, VertexConsumer lines,
                                BlockPos pos, double margin, float red, float green, float blue, float alpha) {
        LevelRenderer.renderLineBox(pose, lines, pos.getX() - margin, pos.getY() - margin, pos.getZ() - margin,
            pos.getX() + 1 + margin, pos.getY() + 1 + margin, pos.getZ() + 1 + margin, red, green, blue, alpha);
    }

    private record Projection(float width, float height, float centerX, float centerY) {
        static Projection of(StructurePlans.Plan plan) {
            var rotation = new Matrix3f().rotationX((float) Math.toRadians(DEFAULT_PITCH))
                .rotateY((float) Math.toRadians(DEFAULT_YAW));
            var point = new Vector3f();
            float left = Float.POSITIVE_INFINITY;
            float right = Float.NEGATIVE_INFINITY;
            float top = Float.POSITIVE_INFINITY;
            float bottom = Float.NEGATIVE_INFINITY;
            for (int i = -1; i < plan.cells.size(); i++) {
                BlockPos pos = i == -1 ? BlockPos.ZERO : plan.cells.get(i).offset;
                for (int corner = 0; corner < 8; corner++) {
                    rotation.transform(point.set(pos.getX() - 0.5F + (corner & 1),
                        pos.getY() + plan.tier / 2.0F + ((corner >> 1) & 1),
                        pos.getZ() - 0.5F + ((corner >> 2) & 1)));
                    left = Math.min(left, point.x);
                    right = Math.max(right, point.x);
                    top = Math.min(top, point.y);
                    bottom = Math.max(bottom, point.y);
                }
            }
            return new Projection(right - left, bottom - top, (left + right) / 2, (top + bottom) / 2);
        }
    }
}
