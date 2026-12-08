package fr.modpack.personalbeacons;

import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class BeaconMenuPackets {
    private BeaconMenuPackets() {}

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("5")
            .playToClient(View.TYPE, View.CODEC, (view, context) -> context.enqueueWork(() -> {
                if (context.player().containerMenu instanceof BeaconMenu menu) {
                    menu.receive(view);
                }
            }))
            .playToServer(Remove.TYPE, Remove.CODEC, (remove, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof BeaconMenu menu
                    && menu.containerId == remove.menuId) {
                    menu.removeModule(player, remove.revision, remove.index, remove.confirmGap);
                }
            }));
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(PersonalBeacons.ID, path));
    }

    record CellView(int stateId, int minimumTier, boolean enabled, boolean reserved) {
        static final CellView UNLOADED = new CellView(-1, 0, false, false);
    }

    record View(int menuId, int revision, int highlighted, int controllerState, List<CellView> cells, int energy,
                int capacity, boolean enabled, boolean canTogglePower, boolean editable, boolean zone,
                int feedbackIndex, ModuleExchange.Result feedback, Set<Integer> installableItems) implements CustomPacketPayload {
        static final Type<View> TYPE = BeaconMenuPackets.type("beacon_view");
        static final StreamCodec<FriendlyByteBuf, View> CODEC = StreamCodec.ofMember(View::write, View::read);

        @Override
        public Type<View> type() {
            return TYPE;
        }

        private void write(FriendlyByteBuf out) {
            out.writeVarInt(menuId);
            out.writeVarInt(revision);
            out.writeVarInt(highlighted);
            out.writeVarInt(controllerState);
            out.writeVarInt(energy);
            out.writeVarInt(capacity);
            out.writeBoolean(enabled);
            out.writeBoolean(canTogglePower);
            out.writeBoolean(editable);
            out.writeBoolean(zone);
            out.writeVarInt(feedbackIndex);
            out.writeEnum(feedback.code());
            out.writeVarInt(feedback.tier());
            out.writeVarInt(cells.size());
            for (CellView cell : cells) {
                out.writeVarInt(cell.stateId);
                out.writeVarInt(cell.minimumTier);
                out.writeBoolean(cell.enabled);
                out.writeBoolean(cell.reserved);
            }
            out.writeCollection(installableItems, FriendlyByteBuf::writeVarInt);
        }

        private static View read(FriendlyByteBuf in) {
            int id = in.readVarInt();
            int revision = in.readVarInt();
            int highlighted = in.readVarInt();
            int controller = in.readVarInt();
            int energy = in.readVarInt();
            int capacity = in.readVarInt();
            boolean enabled = in.readBoolean();
            boolean canTogglePower = in.readBoolean();
            boolean editable = in.readBoolean();
            boolean zone = in.readBoolean();
            int feedbackIndex = in.readVarInt();
            var feedback = new ModuleExchange.Result(in.readEnum(ModuleExchange.Code.class), in.readVarInt());
            int size = in.readVarInt();
            if (size < 0 || size > BeaconApi.MAX_CELLS) {
                throw new DecoderException("Invalid length for beacon structure");
            }
            List<CellView> cells = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                cells.add(new CellView(in.readVarInt(), in.readVarInt(), in.readBoolean(), in.readBoolean()));
            }
            var installableItems = in.readCollection(FriendlyByteBuf.limitValue(HashSet::new, Inventory.INVENTORY_SIZE),
                FriendlyByteBuf::readVarInt);
            return new View(id, revision, highlighted, controller, List.copyOf(cells), energy, capacity, enabled, canTogglePower,
                editable, zone, feedbackIndex, feedback, Set.copyOf(installableItems));
        }
    }

    record Remove(int menuId, int revision, int index, boolean confirmGap) implements CustomPacketPayload {
        static final Type<Remove> TYPE = BeaconMenuPackets.type("beacon_remove");
        static final StreamCodec<FriendlyByteBuf, Remove> CODEC = StreamCodec.ofMember(Remove::write, Remove::read);

        @Override
        public Type<Remove> type() {
            return TYPE;
        }

        private void write(FriendlyByteBuf out) {
            out.writeVarInt(menuId);
            out.writeVarInt(revision);
            out.writeVarInt(index);
            out.writeBoolean(confirmGap);
        }

        private static Remove read(FriendlyByteBuf in) {
            return new Remove(in.readVarInt(), in.readVarInt(), in.readVarInt(), in.readBoolean());
        }
    }
}
