package fr.modpack.balisesperso;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(BalisesPerso.ID)
public final class BalisesPerso {
    public static final String ID = "balisesperso";

    public BalisesPerso(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, BeaconConfig.SPEC);
        StructurePlans.load();
        ModContent.register(modBus);
        BlueprintPreview.register(modBus);
        BeaconEffects.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(AssemblerItem::onLeftClick);
        NeoForge.EVENT_BUS.addListener(BeaconClaims::onPlayerBreak);
    }
}
