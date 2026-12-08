package fr.modpack.personalbeacons;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

final class StructurePlans {
    private static final String RESOURCE = "/assets/personalbeacons/blueprints/structures.json";
    private static final Plan[] PLANS = new Plan[6];

    private StructurePlans() {}

    static void load() {
        InputStream resource = StructurePlans.class.getResourceAsStream(RESOURCE);
        if (resource == null) {
            throw new IllegalStateException("Missing beacon blueprints: " + RESOURCE);
        }
        try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            Source source = new Gson().fromJson(reader, Source.class);
            if (source == null || source.version != 1 || source.tiers == null || source.tiers.size() != PLANS.length) {
                throw new IllegalArgumentException("Expected six blueprints in format version 1");
            }
            for (SourceTier raw : source.tiers) {
                if (raw.tier < 1 || raw.tier > PLANS.length || raw.minimumFrameTier != raw.tier
                    || PLANS[raw.tier - 1] != null || !BlockPos.ZERO.equals(position(raw.controllerOffset))) {
                    throw new IllegalArgumentException("Invalid controller definition for tier " + raw.tier);
                }
                Plan plan = new Plan(raw);
                PLANS[plan.tier - 1] = plan;
            }
        } catch (Exception error) {
            throw new IllegalStateException("Could not load beacon blueprints", error);
        }
    }

    static Plan get(int tier) {
        return PLANS[tier - 1];
    }

    private static BlockPos position(int[] offset) {
        if (offset == null || offset.length != 3) {
            throw new IllegalArgumentException("A blueprint offset must have x, y and z");
        }
        return new BlockPos(offset[0], offset[1], offset[2]);
    }

    enum Role {
        @SerializedName("frame") FRAME,
        @SerializedName("panel") PANEL,
        @SerializedName("modifier") MODIFIER;

        String translationKey() {
            return "personalbeacons.role." + name().toLowerCase(java.util.Locale.ROOT);
        }

        PartBlock defaultBlock(int tier) {
            switch (this) {
                case FRAME:
                    return ModContent.FRAMES.get(tier - 1).get();
                case PANEL:
                    return ModContent.PANEL.get();
                case MODIFIER:
                    return ModContent.MODIFIERS.get(Modifier.NEUTRAL).get();
                default:
                    throw new AssertionError(this);
            }
        }

        boolean accepts(BlockState state, int tier) {
            return switch (this) {
                case FRAME -> BeaconComponents.isFrame(state, tier);
                case PANEL -> BeaconComponents.isPanel(state);
                case MODIFIER -> BeaconComponents.modifier(state) != null;
            };
        }
    }

    static final class Cell {
        final BlockPos offset;
        final Role role;

        Cell(BlockPos offset, Role role) {
            this.offset = offset;
            this.role = role;
        }
    }

    static final class Plan {
        final int tier;
        final List<Cell> cells;
        final Map<Role, Integer> counts;
        private final BlockPos min;
        private final BlockPos max;

        Plan(SourceTier raw) {
            tier = raw.tier;
            if (raw.bounds == null || raw.blocks == null || raw.counts == null) {
                throw new IllegalArgumentException("Incomplete blueprint " + tier);
            }
            min = position(raw.bounds.min);
            max = position(raw.bounds.max);
            if (!position(raw.size).equals(new BlockPos(max.getX() - min.getX() + 1,
                max.getY() - min.getY() + 1, max.getZ() - min.getZ() + 1))) {
                throw new IllegalArgumentException("Invalid blueprint bounds for tier " + tier);
            }
            List<Cell> required = new ArrayList<>();
            Set<BlockPos> unique = new HashSet<>();
            Map<Role, Integer> actualCounts = new EnumMap<>(Role.class);
            for (SourceCell rawCell : raw.blocks) {
                BlockPos offset = position(rawCell.offset);
                if (rawCell.role == null || offset.equals(BlockPos.ZERO) || !unique.add(offset)
                    || offset.getX() < min.getX() || offset.getX() > max.getX()
                    || offset.getY() < min.getY() || offset.getY() > max.getY()
                    || offset.getZ() < min.getZ() || offset.getZ() > max.getZ()) {
                    throw new IllegalArgumentException("Invalid blueprint cell at " + offset + " in tier " + tier);
                }
                required.add(new Cell(offset, rawCell.role));
                actualCounts.merge(rawCell.role, 1, Integer::sum);
            }
            if (actualCounts.size() != Role.values().length || !actualCounts.equals(raw.counts)) {
                throw new IllegalArgumentException("Inconsistent blueprint counts for tier " + tier);
            }
            cells = Collections.unmodifiableList(required);
            counts = Collections.unmodifiableMap(actualCounts);
        }

        boolean isWithinBuildHeight(ServerLevel level, BlockPos controller) {
            return controller.getY() + min.getY() >= level.getMinBuildHeight()
                && controller.getY() + max.getY() < level.getMaxBuildHeight();
        }

        boolean areChunksLoaded(ServerLevel level, BlockPos controller) {
            BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
            int maxChunkX = (controller.getX() + max.getX()) >> 4;
            int maxChunkZ = (controller.getZ() + max.getZ()) >> 4;
            for (int x = (controller.getX() + min.getX()) >> 4; x <= maxChunkX; x++) {
                for (int z = (controller.getZ() + min.getZ()) >> 4; z <= maxChunkZ; z++) {
                    if (!level.hasChunkAt(probe.set(x << 4, controller.getY(), z << 4))) {
                        return false;
                    }
                }
            }
            return true;
        }
    }

    private static final class Source {
        @SerializedName("format_version") int version;
        List<SourceTier> tiers;
    }

    private static final class SourceTier {
        int tier;
        @SerializedName("minimum_frame_tier") int minimumFrameTier;
        @SerializedName("controller_offset") int[] controllerOffset;
        @SerializedName("bounding_box") Bounds bounds;
        @SerializedName("size_x_y_z") int[] size;
        @SerializedName("required_counts_without_controller") Map<Role, Integer> counts;
        @SerializedName("required_blocks") List<SourceCell> blocks;
    }

    private static final class Bounds {
        int[] min;
        int[] max;
    }

    private static final class SourceCell {
        int[] offset;
        Role role;
    }
}
