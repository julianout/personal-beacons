package fr.modpack.personalbeacons;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

final class TerminalItem extends Item {
    private static final String COMMAND = "/personalbeacons ";
    private static final int HOLD_TICKS = 40;
    private static final int ANCHOR_RANGE = 16;

    TerminalItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        if (!(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof ControllerBlock)) {
            return InteractionResult.PASS;
        }
        if (context.getPlayer() instanceof ServerPlayer player
            && context.getLevel().getBlockEntity(context.getClickedPos()) instanceof BeaconTile beacon) {
            if (!beacon.isOwner(player) || player.isSpectator()) {
                BeaconActions.fail(player, true, "not_owner");
            } else {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                    tag.putString("Dimension", player.level().dimension().location().toString());
                    tag.put("Controller", NbtUtils.writeBlockPos(beacon.getBlockPos()));
                });
                show(player, beacon);
            }
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            BeaconTile beacon = resolve(serverPlayer, stack);
            if (beacon != null) {
                show(serverPlayer, beacon);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return HOLD_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.SPYGLASS;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            BeaconTile beacon = resolve(player, stack);
            if (beacon != null && beacon.getLevel() instanceof ServerLevel destination) {
                recall(player, beacon, destination);
            }
        }
        return stack;
    }

    static void recall(ServerPlayer player, BeaconTile beacon, ServerLevel destination) {
        BlockPos anchor = beacon.options.anchor;
        if (anchor == null || !safe(destination, anchor, player)) {
            BeaconActions.fail(player, true, "unsafe_anchor");
            return;
        }
        var allowed = BeaconConfig.RECALL_DIMENSIONS.get();
        if ((!BeaconConfig.RECALL_CROSS_DIMENSION.get() && destination != player.serverLevel())
            || (!allowed.isEmpty() && (!allowed.contains(destination.dimension().location().toString())
                || !allowed.contains(player.level().dimension().location().toString())))) {
            BeaconActions.fail(player, true, "dimension");
            return;
        }
        if (BeaconActions.activate(player, beacon, Modifier.EMERGENCY_RECALL, true, () -> {
            Vec3 pos = Vec3.atBottomCenterOf(anchor);
            if (!player.teleportTo(destination, pos.x, pos.y, pos.z, Set.of(), player.getYRot(), player.getXRot())) {
                return false;
            }
            player.stopFallFlying();
            player.resetFallDistance();
            return true;
        })) {
            player.displayClientMessage(Component.translatable("personalbeacons.action.recalled"), true);
        }
    }

    private static boolean safe(ServerLevel level, BlockPos anchor, ServerPlayer player) {
        if (!level.hasChunkAt(anchor) || level.isOutsideBuildHeight(anchor.below())
            || level.isOutsideBuildHeight(anchor.above()) || !level.getWorldBorder().isWithinBounds(anchor)) {
            return false;
        }
        BlockState floor = level.getBlockState(anchor.below());
        return level.getBlockState(anchor).isAir() && level.getBlockState(anchor.above()).isAir()
            && floor.isFaceSturdy(level, anchor.below(), Direction.UP) && floor.getFluidState().isEmpty()
            && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
            && level.noCollision(player, player.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(anchor)));
    }

    @Nullable
    private static BeaconTile resolve(ServerPlayer player, ItemStack stack) {
        if (!stack.is(ModContent.TERMINAL.get()) || player.isSpectator()) {
            BeaconActions.fail(player, true, "hold_terminal");
            return null;
        }
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
        BlockPos pos = NbtUtils.readBlockPos(tag, "Controller").orElse(null);
        if (dimension == null || pos == null) {
            BeaconActions.fail(player, true, "unbound");
            return null;
        }
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, dimension));
        if (level == null || !level.hasChunkAt(pos)) {
            BeaconActions.fail(player, true, "unloaded", dimension.toString(), pos.toShortString());
            return null;
        }
        if (!(level.getBlockEntity(pos) instanceof BeaconTile beacon)) {
            BeaconActions.fail(player, true, "offline");
            return null;
        }
        if (!beacon.isOwner(player)) {
            BeaconActions.fail(player, true, "not_owner");
            return null;
        }
        return beacon;
    }

    private static void show(ServerPlayer player, BeaconTile beacon) {
        beacon.describe(player);
        BeaconOptions options = beacon.options;
        int sharingSlots = beacon.sharingCapacity();
        player.sendSystemMessage(Component.translatable("personalbeacons.terminal.mode",
            Component.translatable(options.zone && sharingSlots > 0 ? "personalbeacons.terminal.zone" : "personalbeacons.terminal.personal"),
            beacon.zoneRadius()).append(" ").append(button("toggle", "zone", false)));
        if (!BeaconConfig.SHARING_ENABLED.get()) {
            player.sendSystemMessage(Component.translatable("personalbeacons.terminal.sharing_disabled"));
        } else if (sharingSlots == 0) {
            player.sendSystemMessage(Component.translatable("personalbeacons.terminal.sharing_missing"));
        } else {
            Object limit = BeaconConfig.SHARING_PLAYERS_PER_BLOCK.get() == 0
                ? Component.translatable("personalbeacons.terminal.sharing_unlimited") : sharingSlots;
            player.sendSystemMessage(Component.translatable("personalbeacons.terminal.sharing_capacity", limit,
                BeaconConfig.SHARING_ENERGY_PER_PLAYER.get()));
        }
        player.sendSystemMessage(Component.translatable("personalbeacons.terminal.magnet",
            Component.translatable(options.magnetEnabled ? "options.on" : "options.off"), options.magnetItems.toString())
            .append(" ").append(button("toggle", "magnet", false)).append(" ")
            .append(button("edit_filter", "filter add ", true)).append(" ")
            .append(button("remove", "filter remove ", true)).append(" ")
            .append(button("clear", "filter clear", false)));
        MutableComponent tiers = Component.translatable("personalbeacons.terminal.preview",
            Math.max(beacon.tier(), options.previewTier));
        for (var plan : StructurePlans.all()) {
            int target = plan.tier;
            if (target < beacon.tier()) {
                continue;
            }
            tiers.append(" ").append(Component.literal("[T" + target + "]").withStyle(style -> style
                .withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, COMMAND + "preview " + target))));
        }
        player.sendSystemMessage(tiers);
        player.sendSystemMessage(Component.translatable("personalbeacons.terminal.anchor",
            options.anchor == null ? Component.translatable("personalbeacons.msg.none") : options.anchor.toShortString())
            .append(" ").append(button("bind_anchor", "anchor", false)));
        if (options.zone) {
            player.sendSystemMessage(Component.translatable("personalbeacons.terminal.guests", options.guests.size())
                .append(" ").append(button("add_guest", "guest add ", true)).append(" ")
                .append(button("remove", "guest remove ", true)));
            MutableComponent effects = Component.translatable("personalbeacons.terminal.shared");
            for (BeaconModule modifier : BeaconApi.modules()) {
                if (modifier.isPotion() && beacon.hasModule(modifier)) {
                    effects.append(" ").append(modifier.effectName().copy()
                        .withStyle(style -> style.withColor(options.shared.contains(modifier) ? ChatFormatting.GREEN : ChatFormatting.GRAY)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, COMMAND + "share " + modifier.storageKey()))));
                }
            }
            player.sendSystemMessage(effects);
        }
    }

    private static MutableComponent button(String key, String command, boolean suggest) {
        ClickEvent.Action action = suggest ? ClickEvent.Action.SUGGEST_COMMAND : ClickEvent.Action.RUN_COMMAND;
        return Component.literal("[").append(Component.translatable("personalbeacons.terminal." + key)).append("]")
            .withStyle(style -> style.withColor(ChatFormatting.AQUA).withClickEvent(new ClickEvent(action, COMMAND + command)));
    }

    static void registerCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("personalbeacons")
            .requires(source -> source.getEntity() instanceof ServerPlayer)
            .then(Commands.literal("zone").executes(context -> update(context.getSource().getPlayerOrException(),
                (player, beacon) -> {
                    if (beacon.getLevel() instanceof ServerLevel level) {
                        beacon.options.zone = !beacon.options.zone;
                        beacon.settingsChanged(level);
                        return true;
                    }
                    return false;
                })))
            .then(Commands.literal("magnet").executes(context -> update(context.getSource().getPlayerOrException(),
                (player, beacon) -> { beacon.options.magnetEnabled = !beacon.options.magnetEnabled; return true; })))
            .then(Commands.literal("preview").then(Commands.argument("tier", IntegerArgumentType.integer(1))
                .suggests((context, builder) -> {
                    for (var plan : StructurePlans.all()) {
                        if (Integer.toString(plan.tier).startsWith(builder.getRemaining())) {
                            builder.suggest(plan.tier);
                        }
                    }
                    return builder.buildFuture();
                })
                .executes(context -> update(context.getSource().getPlayerOrException(), (player, beacon) -> {
                    int tier = IntegerArgumentType.getInteger(context, "tier");
                    if (StructurePlans.find(tier) == null) {
                        player.sendSystemMessage(Component.translatable("personalbeacons.terminal.invalid_tier", tier));
                        return false;
                    }
                    beacon.options.previewTier = Math.max(beacon.tier(), tier);
                    return true;
                }))))
            .then(Commands.literal("anchor").executes(context -> update(context.getSource().getPlayerOrException(), TerminalItem::setAnchor)))
            .then(Commands.literal("share").then(Commands.argument("effect", StringArgumentType.greedyString())
                .suggests((context, builder) -> {
                    for (BeaconModule modifier : BeaconApi.modules()) {
                        if (modifier.isPotion() && modifier.storageKey().startsWith(builder.getRemainingLowerCase())) {
                            builder.suggest(modifier.storageKey());
                        }
                    }
                    return builder.buildFuture();
                }).executes(context -> update(context.getSource().getPlayerOrException(), (player, beacon) ->
                    share(player, beacon, StringArgumentType.getString(context, "effect"))))))
            .then(Commands.literal("guest")
                .then(guestCommand("add", true))
                .then(guestCommand("remove", false)))
            .then(Commands.literal("filter")
                .then(filterCommand("add", true))
                .then(filterCommand("remove", false))
                .then(Commands.literal("clear").executes(context -> update(context.getSource().getPlayerOrException(),
                    (player, beacon) -> { beacon.options.magnetItems.clear(); return true; }))));
        event.getDispatcher().register(root);
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack>
    guestCommand(String name, boolean add) {
        return Commands.literal(name).then(Commands.argument("player", GameProfileArgument.gameProfile())
            .executes(context -> {
                var profiles = GameProfileArgument.getGameProfiles(context, "player");
                return update(context.getSource().getPlayerOrException(), (player, beacon) -> {
                    if (profiles.size() != 1) {
                        return BeaconActions.fail(player, true, "one_guest");
                    }
                    UUID guest = profiles.iterator().next().getId();
                    return changeList(player, beacon.options.guests, guest, add);
                });
            }));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack>
    filterCommand(String name, boolean add) {
        return Commands.literal(name).then(Commands.argument("item", ResourceLocationArgument.id())
            .executes(context -> update(context.getSource().getPlayerOrException(), (player, beacon) -> {
                ResourceLocation item = ResourceLocationArgument.getId(context, "item");
                if (add && !BuiltInRegistries.ITEM.containsKey(item)) {
                    return BeaconActions.fail(player, true, "invalid_item");
                }
                return changeList(player, beacon.options.magnetItems, item, add);
            })));
    }

    private static <T> boolean changeList(ServerPlayer player, Set<T> list, T value, boolean add) {
        if (add && !list.contains(value) && list.size() >= BeaconOptions.LIST_LIMIT) {
            return BeaconActions.fail(player, true, "list_full", BeaconOptions.LIST_LIMIT);
        }
        if (add) {
            list.add(value);
        } else {
            list.remove(value);
        }
        return true;
    }

    private static boolean share(ServerPlayer player, BeaconTile beacon, String effect) {
        for (BeaconModule candidate : BeaconApi.modules()) {
            if (candidate.isPotion() && candidate.storageKey().equals(effect)) {
                if (!beacon.options.shared.remove(candidate)) {
                    beacon.options.shared.add(candidate);
                }
                return true;
            }
        }
        return BeaconActions.fail(player, true, "invalid_effect");
    }

    private static boolean setAnchor(ServerPlayer player, BeaconTile beacon) {
        BlockPos anchor = player.blockPosition();
        if (beacon.getLevel() != player.serverLevel()
            || anchor.distSqr(beacon.getBlockPos()) > ANCHOR_RANGE * ANCHOR_RANGE
            || !safe(player.serverLevel(), anchor, player)) {
            return BeaconActions.fail(player, true, "set_anchor", ANCHOR_RANGE);
        }
        beacon.options.anchor = anchor.immutable();
        return true;
    }

    private static int update(ServerPlayer player, Change change) {
        ItemStack stack = player.getMainHandItem().is(ModContent.TERMINAL.get()) ? player.getMainHandItem() : player.getOffhandItem();
        BeaconTile beacon = resolve(player, stack);
        if (beacon == null || !change.apply(player, beacon)) {
            return 0;
        }
        beacon.setChanged();
        show(player, beacon);
        return 1;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("personalbeacons.terminal.controls"));
        tooltip.add(Component.translatable("personalbeacons.terminal.recall_controls"));
    }

    @FunctionalInterface
    private interface Change {
        boolean apply(ServerPlayer player, BeaconTile beacon);
    }
}
