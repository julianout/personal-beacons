package fr.modpack.personalbeacons;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(PersonalBeacons.ID)
public final class PersonalBeacons {
    public static final String ID = "personalbeacons";

    public PersonalBeacons(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, BeaconConfig.SPEC);
        modBus.addListener(BeaconConfig::onReload);
        StructurePlans.load();
        ModContent.register(modBus);
        BlueprintPreview.register(modBus);
        modBus.addListener(ThrustPayload::register);
        modBus.addListener(BeaconMenuPackets::register);
        BeaconEffects.register(NeoForge.EVENT_BUS);
        BeaconActions.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(TerminalItem::registerCommands);
        NeoForge.EVENT_BUS.addListener(AssemblerItem::onLeftClick);
        NeoForge.EVENT_BUS.addListener(BeaconClaims::onPlayerBreak);
        NeoForge.EVENT_BUS.addListener(BeaconConfig::onTagsUpdated);
        NeoForge.EVENT_BUS.addListener(ModifierPresentation::addTooltip);
    }
}
