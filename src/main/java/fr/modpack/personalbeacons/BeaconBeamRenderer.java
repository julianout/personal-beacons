package fr.modpack.personalbeacons;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class BeaconBeamRenderer implements BlockEntityRenderer<BeaconTile> {
    // Signal colours used by the controller textures.
    private static final int[] TIER_COLORS = {
        0xff149158, 0xff806a9c, 0xff8e3f67, 0xff435b9c, 0xff73d0e7, 0xffa9adae
    };

    @Override
    public void render(BeaconTile beacon, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (beacon.getLevel() == null || beacon.getBlockState().getValue(ControllerBlock.STATUS) != ControllerBlock.Status.ACTIVE) {
            return;
        }
        var addon = beacon.plan().addon;
        int color = addon == null ? TIER_COLORS[beacon.tier() - 1] : 0xFF000000 | addon.beamColor();
        BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1.0F,
            beacon.getLevel().getGameTime(), 1, BeaconRenderer.MAX_RENDER_Y, color, 0.2F, 0.25F);
    }

    @Override
    public boolean shouldRenderOffScreen(BeaconTile beacon) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public boolean shouldRender(BeaconTile beacon, Vec3 camera) {
        return beacon.getBlockState().getValue(ControllerBlock.STATUS) == ControllerBlock.Status.ACTIVE
            && Vec3.atCenterOf(beacon.getBlockPos()).subtract(camera).horizontalDistanceSqr() < getViewDistance() * getViewDistance();
    }

    @Override
    public AABB getRenderBoundingBox(BeaconTile beacon) {
        return new AABB(beacon.getBlockPos()).expandTowards(0, BeaconRenderer.MAX_RENDER_Y, 0);
    }
}
