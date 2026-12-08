package fr.modpack.personalbeacons;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.lwjgl.opengl.GL11;

final class BlueprintPreviewClient {
    private static final BlueprintPreviewClient INSTANCE = new BlueprintPreviewClient();
    private static final long DURATION_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static final RenderType PREVIEW_LINES = PreviewRenderState.create();

    private boolean registered;
    private BlueprintPreview.PreviewPayload preview;
    private ClientLevel level;
    private long expiresAt;

    private BlueprintPreviewClient() {
    }

    static void receive(BlueprintPreview.PreviewPayload packet) {
        INSTANCE.show(Minecraft.getInstance().level, packet);
    }

    private void show(ClientLevel currentLevel, BlueprintPreview.PreviewPayload packet) {
        if (currentLevel == null || !currentLevel.dimension().location().equals(packet.dimension())) {
            return;
        }
        if (!registered) {
            NeoForge.EVENT_BUS.addListener(this::onRenderLevel);
            NeoForge.EVENT_BUS.addListener(this::onLevelUnload);
            registered = true;
        }
        level = currentLevel;
        preview = packet;
        expiresAt = System.nanoTime() + DURATION_NANOS;
    }

    private void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() == level) {
            clear();
        }
    }

    private void onRenderLevel(RenderLevelStageEvent event) {
        if (preview == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        if (client.level != level || System.nanoTime() - expiresAt >= 0) {
            clear();
            return;
        }

        Vec3 camera = event.getCamera().getPosition();
        double originX = preview.controller().getX() - camera.x;
        double originY = preview.controller().getY() - camera.y;
        double originZ = preview.controller().getZ() - camera.z;
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(PREVIEW_LINES);
        for (Map.Entry<BlockPos, BlueprintPreview.Mark> entry : preview.components().entrySet()) {
            BlockPos offset = entry.getKey();
            PreviewStyle.forMark(entry.getValue()).draw(pose, lines,
                    originX + offset.getX(), originY + offset.getY(), originZ + offset.getZ());
        }
        boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        RenderSystem.disableDepthTest();
        try {
            buffers.endBatch(PREVIEW_LINES);
        } finally {
            if (depthWasEnabled) {
                RenderSystem.enableDepthTest();
            }
        }
    }

    private void clear() {
        level = null;
        preview = null;
    }

    private static final class PreviewRenderState extends RenderStateShard {
        private PreviewRenderState(String name, Runnable setup, Runnable clear) {
            super(name, setup, clear);
        }

        private static RenderType create() {
            return RenderType.create("personalbeacons_preview", DefaultVertexFormat.POSITION_COLOR_NORMAL,
                    VertexFormat.Mode.LINES, 16_384, RenderType.CompositeState.builder()
                            .setShaderState(RENDERTYPE_LINES_SHADER)
                            .setLineState(new LineStateShard(OptionalDouble.of(2)))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setDepthTestState(NO_DEPTH_TEST)
                            .setWriteMaskState(COLOR_WRITE)
                            .setCullState(NO_CULL)
                            .createCompositeState(false));
        }
    }

    private enum PreviewStyle {
        MISSING(0.31F, 0.75F, 1.0F, 0.84F, 0.02D),
        CORRECT(0.51F, 0.88F, 0.47F, 0.45F, 0.10D),
        OBSTACLE(1.0F, 0.39F, 0.33F, 0.94F, -0.02D),
        REPLACE(1.0F, 0.68F, 0.20F, 0.94F, -0.02D);

        private final float red;
        private final float green;
        private final float blue;
        private final float alpha;
        private final double inset;

        PreviewStyle(float red, float green, float blue, float alpha, double inset) {
            this.red = red;
            this.green = green;
            this.blue = blue;
            this.alpha = alpha;
            this.inset = inset;
        }

        private static PreviewStyle forMark(BlueprintPreview.Mark mark) {
            return switch (mark) {
                case MISSING -> MISSING;
                case CORRECT -> CORRECT;
                case OBSTACLE -> OBSTACLE;
                case REPLACE -> REPLACE;
            };
        }

        private void draw(PoseStack pose, VertexConsumer lines, double x, double y, double z) {
            double minX = x + inset;
            double minY = y + inset;
            double minZ = z + inset;
            double maxX = x + 1 - inset;
            double maxY = y + 1 - inset;
            double maxZ = z + 1 - inset;
            LevelRenderer.renderLineBox(pose, lines, minX, minY, minZ, maxX, maxY, maxZ, red, green, blue, alpha);
            if (this == OBSTACLE || this == REPLACE) {
                drawCross(pose.last(), lines, (float) minX, (float) maxX, (float) minZ, (float) maxZ, (float) maxY);
                drawCross(pose.last(), lines, (float) minX, (float) maxX, (float) minZ, (float) maxZ, (float) minY);
            }
        }

        private void drawCross(PoseStack.Pose pose, VertexConsumer lines,
                               float minX, float maxX, float minZ, float maxZ, float y) {
            float normal = 0.70710677F;
            vertex(pose, lines, minX, y, minZ, normal, normal);
            vertex(pose, lines, maxX, y, maxZ, normal, normal);
            vertex(pose, lines, maxX, y, minZ, -normal, normal);
            vertex(pose, lines, minX, y, maxZ, -normal, normal);
        }

        private void vertex(PoseStack.Pose pose, VertexConsumer lines,
                            float x, float y, float z, float normalX, float normalZ) {
            lines.addVertex(pose, x, y, z).setColor(red, green, blue, alpha).setNormal(pose, normalX, 0, normalZ);
        }
    }
}
