package fr.modpack.personalbeacons;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** Register definitions in the addon's mod constructor on both physical sides. */
public final class BeaconApi {
    static final int BUILTIN_TIERS = 6;
    static final int MAX_CELLS = 4096;
    static final int MAX_OFFSET = 31;
    private static final Map<ResourceLocation, ModifierDefinition> ADDON_MODIFIERS = new LinkedHashMap<>();
    private static final Map<Integer, TierDefinition> ADDON_TIERS = new TreeMap<>();
    private static Map<Block, BeaconModule> modifiersByBlock = Map.of();
    private static List<BeaconModule> modules = List.of(Modifier.values());
    private static boolean frozen;

    private BeaconApi() {}

    /** Register a block that applies a registered mob effect. Energy is measured in FE per tick per block. */
    public static synchronized void registerModifier(ModifierDefinition definition) {
        requireOpen();
        Objects.requireNonNull(definition);
        if (ADDON_MODIFIERS.putIfAbsent(definition.id(), definition) != null) {
            throw new IllegalArgumentException("Duplicate beacon modifier " + definition.id());
        }
    }

    /** Register a unique numeric tier above T6. The controller must be registered in the addon's block registry. */
    public static synchronized void registerTier(TierDefinition definition) {
        requireOpen();
        Objects.requireNonNull(definition);
        if (ADDON_TIERS.putIfAbsent(definition.tier(), definition) != null) {
            throw new IllegalArgumentException("Duplicate beacon tier T" + definition.tier());
        }
    }

    private static void requireOpen() {
        if (frozen) {
            throw new IllegalStateException("Register beacon definitions in the mod constructor");
        }
    }

    static synchronized Block[] controllerBlocks() {
        var controllers = new ArrayList<Block>();
        ModContent.CONTROLLERS.forEach(controller -> controllers.add(controller.get()));
        for (TierDefinition tier : ADDON_TIERS.values()) {
            ControllerBlock controller = tier.controller().get();
            if (controller.tier() != tier.tier()) {
                throw new IllegalArgumentException("Controller " + controller + " has the wrong rank for T" + tier.tier());
            }
            if ((tier.cells().stream().anyMatch(cell -> cell.role() == Role.FRAME)
                && !BeaconComponents.usable(tier.frame().get().defaultBlockState()))
                || (tier.cells().stream().anyMatch(cell -> cell.role() == Role.PANEL)
                && !BeaconComponents.usable(tier.panel().get().defaultBlockState()))) {
                throw new IllegalArgumentException("Invalid frame or panel block for T" + tier.tier());
            }
            controllers.add(controller);
        }
        var byBlock = new HashMap<Block, BeaconModule>();
        ModContent.MODIFIERS.forEach((modifier, block) -> byBlock.put(block.get(), modifier));
        for (ModifierDefinition modifier : ADDON_MODIFIERS.values()) {
            Block block = modifier.moduleBlock();
            if (!BeaconComponents.usable(block.defaultBlockState()) || block == ModContent.SHARING_BLOCK.get()
                || byBlock.putIfAbsent(block, modifier) != null) {
                throw new IllegalArgumentException("Invalid or duplicate block for beacon modifier " + modifier.id());
            }
        }
        modifiersByBlock = Map.copyOf(byBlock);
        var definitions = new ArrayList<BeaconModule>(List.of(Modifier.values()));
        definitions.addAll(ADDON_MODIFIERS.values());
        modules = List.copyOf(definitions);
        StructurePlans.loadAddons(tiers());
        frozen = true;
        return controllers.toArray(Block[]::new);
    }

    static List<BeaconModule> modules() { return modules; }
    @Nullable static BeaconModule declaredModifier(Block block) { return modifiersByBlock.get(block); }
    static List<TierDefinition> tiers() { return List.copyOf(ADDON_TIERS.values()); }

    public record ModifierDefinition(ResourceLocation id, Supplier<? extends Block> block,
                                     Supplier<Holder<MobEffect>> effect, int minimumTier, int energyCost,
                                     int nameColor, Component lore) implements BeaconModule {
        public ModifierDefinition {
            Objects.requireNonNull(id);
            Objects.requireNonNull(block);
            Objects.requireNonNull(effect);
            lore = Objects.requireNonNull(lore).copy();
            if (id.getNamespace().equals(PersonalBeacons.ID) || minimumTier < 1 || energyCost < 0
                || (nameColor & 0xFF000000) != 0) {
                throw new IllegalArgumentException("Invalid beacon modifier " + id);
            }
        }

        @Override public Block moduleBlock() { return block.get(); }
        @Override public Holder<MobEffect> potion() { return effect.get(); }
        @Override public Component effectName() { return potion().value().getDisplayName(); }
        @Override public Component lore() { return lore.copy(); }
    }

    public record TierDefinition(int tier, Supplier<? extends ControllerBlock> controller,
                                 Supplier<? extends Block> frame, Supplier<? extends Block> panel,
                                 List<Cell> cells, int beamColor) {
        public TierDefinition {
            Objects.requireNonNull(controller);
            Objects.requireNonNull(frame);
            Objects.requireNonNull(panel);
            cells = List.copyOf(cells);
            if (tier <= BUILTIN_TIERS || cells.isEmpty() || cells.size() > MAX_CELLS
                || (beamColor & 0xFF000000) != 0 || cells.stream().map(Cell::offset).distinct().count() != cells.size()) {
                throw new IllegalArgumentException("Invalid beacon tier T" + tier);
            }
        }
    }

    /** A required part at an offset relative to the controller. */
    public record Cell(BlockPos offset, Role role) {
        public Cell {
            offset = Objects.requireNonNull(offset).immutable();
            Objects.requireNonNull(role);
            if (!validOffset(offset)) {
                throw new IllegalArgumentException("Invalid beacon cell at " + offset);
            }
        }
    }

    static boolean validOffset(BlockPos offset) {
        return offset.getX() >= -MAX_OFFSET && offset.getX() <= MAX_OFFSET
            && offset.getY() >= -MAX_OFFSET && offset.getY() <= MAX_OFFSET
            && offset.getZ() >= -MAX_OFFSET && offset.getZ() <= MAX_OFFSET && !offset.equals(BlockPos.ZERO);
    }

    public enum Role { FRAME, PANEL, MODIFIER }
}
