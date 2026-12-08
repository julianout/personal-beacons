package fr.modpack.personalbeacons;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

final class BeaconOptions {
    static final int LIST_LIMIT = 32;
    final Set<UUID> guests = new LinkedHashSet<>();
    final Set<BeaconModule> shared = new LinkedHashSet<>();
    final Set<ResourceLocation> magnetItems = new LinkedHashSet<>();
    boolean enabled = true;
    boolean zone;
    boolean magnetEnabled = true;
    int previewTier;
    @Nullable BlockPos anchor;

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Enabled", enabled);
        tag.putBoolean("Zone", zone);
        tag.putBoolean("MagnetEnabled", magnetEnabled);
        tag.putInt("PreviewTier", previewTier);
        ListTag guestList = new ListTag();
        guests.forEach(guest -> guestList.add(NbtUtils.createUUID(guest)));
        tag.put("Guests", guestList);
        ListTag shareList = new ListTag();
        shared.forEach(effect -> shareList.add(StringTag.valueOf(effect.storageKey())));
        tag.put("Shared", shareList);
        ListTag filter = new ListTag();
        magnetItems.forEach(item -> filter.add(StringTag.valueOf(item.toString())));
        tag.put("MagnetItems", filter);
        if (anchor != null) {
            tag.put("Anchor", NbtUtils.writeBlockPos(anchor));
        }
        return tag;
    }

    void load(CompoundTag tag) {
        enabled = !tag.contains("Enabled") || tag.getBoolean("Enabled");
        zone = tag.getBoolean("Zone");
        magnetEnabled = !tag.contains("MagnetEnabled") || tag.getBoolean("MagnetEnabled");
        int savedTier = tag.getInt("PreviewTier");
        previewTier = StructurePlans.find(savedTier) != null ? savedTier : 0;
        guests.clear();
        for (Tag guest : tag.getList("Guests", Tag.TAG_INT_ARRAY)) {
            try {
                if (guests.size() < LIST_LIMIT) {
                    guests.add(NbtUtils.loadUUID(guest));
                }
            } catch (IllegalArgumentException ignored) {
                // Skip malformed entries in older or manually edited block data.
            }
        }
        shared.clear();
        ListTag shareList = tag.getList("Shared", Tag.TAG_STRING);
        for (BeaconModule effect : BeaconApi.modules()) {
            if (effect.isPotion() && shareList.contains(StringTag.valueOf(effect.storageKey()))) {
                shared.add(effect);
            }
        }
        magnetItems.clear();
        for (Tag filter : tag.getList("MagnetItems", Tag.TAG_STRING)) {
            ResourceLocation item = ResourceLocation.tryParse(filter.getAsString());
            if (item != null && magnetItems.size() < LIST_LIMIT) {
                magnetItems.add(item);
            }
        }
        anchor = NbtUtils.readBlockPos(tag, "Anchor").orElse(null);
    }
}
