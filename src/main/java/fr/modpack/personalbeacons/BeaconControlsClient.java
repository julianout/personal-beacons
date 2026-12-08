package fr.modpack.personalbeacons;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = PersonalBeacons.ID, value = Dist.CLIENT)
final class BeaconControlsClient {
    private static final KeyMapping THRUST = new KeyMapping("key.personalbeacons.thrust",
        GLFW.GLFW_KEY_UNKNOWN, "key.categories.personalbeacons");

    private BeaconControlsClient() {}

    @SubscribeEvent
    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(THRUST);
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModContent.CONTROLLER_ENTITY.get(), context -> new BeaconBeamRenderer());
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (THRUST.consumeClick() && client.player != null && client.getConnection() != null
            && client.screen == null) {
            PacketDistributor.sendToServer(ThrustPayload.INSTANCE);
        }
    }
}
