package fr.modpack.personalbeacons;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

record ThrustPayload() implements CustomPacketPayload {
    static final ThrustPayload INSTANCE = new ThrustPayload();
    private static final Type<ThrustPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath(PersonalBeacons.ID, "elytra_thrust"));

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, StreamCodec.<FriendlyByteBuf, ThrustPayload>unit(INSTANCE),
            (payload, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) {
                    BeaconActions.thrust(player);
                }
            }));
    }

    @Override
    public Type<ThrustPayload> type() {
        return TYPE;
    }
}
