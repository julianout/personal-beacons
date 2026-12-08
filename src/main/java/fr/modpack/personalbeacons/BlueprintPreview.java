package fr.modpack.personalbeacons;

import io.netty.handler.codec.DecoderException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class BlueprintPreview {
    private static final int MAX_COMPONENTS = 276;
    private static final int MAX_RADIUS = 7;
    private static final int COMPONENT_BYTES = 4;

    private BlueprintPreview() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(BlueprintPreview::registerPayload);
    }

    private static void registerPayload(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(PreviewPayload.TYPE, PreviewPayload.STREAM_CODEC,
                (packet, context) -> context.enqueueWork(() -> BlueprintPreviewClient.receive(packet)));
    }

    public static void send(ServerPlayer player, BlockPos controller, Map<BlockPos, Mark> absoluteCoordinates) {
        if (absoluteCoordinates.size() > MAX_COMPONENTS) {
            throw new IllegalArgumentException("Invalid number of blueprint components");
        }
        Map<BlockPos, Mark> components = new LinkedHashMap<>();
        for (Map.Entry<BlockPos, Mark> entry : absoluteCoordinates.entrySet()) {
            BlockPos offset = entry.getKey().subtract(controller);
            if (!validOffset(offset) || entry.getValue() == null) {
                throw new IllegalArgumentException("Invalid blueprint component at " + entry.getKey());
            }
            components.put(offset, entry.getValue());
        }
        PacketDistributor.sendToPlayer(player,
                new PreviewPayload(player.level().dimension().location(), controller.immutable(), components));
    }

    private static boolean validOffset(BlockPos offset) {
        return Math.abs(offset.getX()) <= MAX_RADIUS && Math.abs(offset.getZ()) <= MAX_RADIUS
                && offset.getY() >= -MAX_RADIUS && offset.getY() <= 0 && !offset.equals(BlockPos.ZERO);
    }

    public enum Mark {
        MISSING, CORRECT, OBSTACLE, REPLACE
    }

    record PreviewPayload(ResourceLocation dimension, BlockPos controller, Map<BlockPos, Mark> components)
            implements CustomPacketPayload {
        static final Type<PreviewPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath("personalbeacons", "blueprint_preview"));
        static final StreamCodec<FriendlyByteBuf, PreviewPayload> STREAM_CODEC =
                StreamCodec.ofMember(PreviewPayload::write, PreviewPayload::read);

        @Override
        public Type<PreviewPayload> type() {
            return TYPE;
        }

        private void write(FriendlyByteBuf out) {
            out.writeResourceLocation(dimension);
            out.writeBlockPos(controller);
            out.writeVarInt(components.size());
            for (Map.Entry<BlockPos, Mark> entry : components.entrySet()) {
                BlockPos offset = entry.getKey();
                out.writeByte(offset.getX());
                out.writeByte(offset.getY());
                out.writeByte(offset.getZ());
                out.writeByte(entry.getValue().ordinal());
            }
        }

        private static PreviewPayload read(FriendlyByteBuf in) {
            ResourceLocation dimension = in.readResourceLocation();
            BlockPos controller = in.readBlockPos();
            int count = in.readVarInt();
            if (count < 0 || count > MAX_COMPONENTS || in.readableBytes() != COMPONENT_BYTES * count) {
                throw new DecoderException("Invalid blueprint component count");
            }
            Map<BlockPos, Mark> components = new LinkedHashMap<>();
            Mark[] marks = Mark.values();
            for (int i = 0; i < count; i++) {
                BlockPos offset = new BlockPos(in.readByte(), in.readByte(), in.readByte());
                int mark = in.readUnsignedByte();
                if (!validOffset(offset) || mark >= marks.length || components.put(offset, marks[mark]) != null) {
                    throw new DecoderException("Invalid blueprint component");
                }
            }
            return new PreviewPayload(dimension, controller, components);
        }
    }
}
