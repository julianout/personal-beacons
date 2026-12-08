package fr.modpack.personalbeacons;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.StreamServerDataProvider;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class BeaconJadePlugin implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(EffectsProvider.INSTANCE, BeaconTile.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(EffectsProvider.INSTANCE, ControllerBlock.class);
    }

    private enum EffectsProvider implements IBlockComponentProvider, StreamServerDataProvider<BlockAccessor, List<Component>> {
        INSTANCE;

        private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
            PersonalBeacons.ID, "beacon_status");
        private static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> CODEC =
            ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(3));

        @Override
        public ResourceLocation getUid() {
            return ID;
        }

        @Override
        public List<Component> streamData(BlockAccessor accessor) {
            return accessor.getBlockEntity() instanceof BeaconTile beacon ? List.of(beacon.jadeEffects()) : List.of();
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, List<Component>> streamCodec() {
            return CODEC;
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            decodeFromData(accessor).ifPresent(lines -> {
                if (!lines.isEmpty()) {
                    // Older servers also send the status and energy before the effects line.
                    tooltip.add(lines.getLast());
                }
            });
        }
    }
}
