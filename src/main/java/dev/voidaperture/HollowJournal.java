package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import dev.voidaperture.hollow.ShardGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/** Opens a read-only record of the requesting player's existing Hollow ledgers. */
final class HollowJournal extends AbstractContainerMenu {
    static final String NAME = "hollow_journal";
    static final RegistryObject<Item> ITEM = VoidAperture.ITEMS.register(NAME, Recorder::new);
    static final RegistryObject<MenuType<HollowJournal>> TYPE = VoidAperture.MENUS.register(NAME,
            () -> IForgeMenuType.create(HollowJournal::new));

    private final ServerPlayer owner;
    private final ServerLevel openedIn;
    private final InteractionHand hand;
    final Snapshot snapshot;

    static void register() {}

    record Snapshot(ResourceLocation dimension, String region, int archives, boolean foundRelic,
                    int vaultRounds, int outpostRounds, int collections, int sights,
                    boolean hasReturn, BlockPos returnAt) {
        private static Snapshot capture(ServerPlayer player) {
            var level = player.serverLevel();
            boolean hollow = level.dimension().equals(HollowGate.KEY);
            boolean hasReturn = hollow && HollowGate.hasReturnRecord(player);
            return new Snapshot(level.dimension().location(),
                    hollow ? ShardGenerator.region(level, player.blockPosition()) : "",
                    Archive74.recordedMask(player), HollowGate.qualified(level, player.getUUID()),
                    FrontierVault.rounds(player, false), FrontierVault.rounds(player, true),
                    FrontierVault.collections(player), Integer.bitCount(FrontierVault.styles(player)),
                    hasReturn, hasReturn ? HollowGate.returnMonument() : BlockPos.ZERO);
        }

        boolean inHollow() {
            return dimension.equals(HollowGate.KEY.location());
        }

        private void write(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(dimension);
            buffer.writeUtf(region, 128);
            buffer.writeByte(archives);
            buffer.writeBoolean(foundRelic);
            buffer.writeVarInt(vaultRounds);
            buffer.writeVarInt(outpostRounds);
            buffer.writeVarInt(collections);
            buffer.writeByte(sights);
            buffer.writeBoolean(hasReturn);
            if (hasReturn) buffer.writeBlockPos(returnAt);
        }

        private static Snapshot read(FriendlyByteBuf buffer) {
            var dimension = buffer.readResourceLocation();
            var region = buffer.readUtf(128);
            int archives = buffer.readUnsignedByte() & 7;
            boolean foundRelic = buffer.readBoolean();
            int vaultRounds = buffer.readVarInt();
            int outpostRounds = buffer.readVarInt();
            int collections = buffer.readVarInt();
            int sights = buffer.readUnsignedByte();
            boolean hasReturn = buffer.readBoolean();
            return new Snapshot(dimension, region, archives, foundRelic, vaultRounds, outpostRounds,
                    collections, sights, hasReturn, hasReturn ? buffer.readBlockPos() : BlockPos.ZERO);
        }
    }

    private HollowJournal(int id, Inventory inventory, FriendlyByteBuf buffer) {
        this(id, null, InteractionHand.MAIN_HAND, Snapshot.read(buffer));
    }

    private HollowJournal(int id, ServerPlayer owner, InteractionHand hand, Snapshot snapshot) {
        super(TYPE.get(), id);
        this.owner = owner;
        this.openedIn = owner == null ? null : owner.serverLevel();
        this.hand = hand;
        this.snapshot = snapshot;
    }

    @Override
    public boolean stillValid(Player player) {
        return owner == null ? player.level().isClientSide :
                player == owner && owner.isAlive() && owner.serverLevel() == openedIn
                        && owner.getItemInHand(hand).is(ITEM.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private static final class Recorder extends Item {
        private Recorder() {
            super(new Item.Properties().stacksTo(1));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server && player.isAlive() && !(server instanceof FakePlayer)) {
                var snapshot = Snapshot.capture(server);
                NetworkHooks.openScreen(server, new SimpleMenuProvider(
                        (id, inventory, viewer) -> new HollowJournal(id, server, hand, snapshot),
                        getName(stack)), snapshot::write);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("journal.void_aperture.item_hint"));
        }
    }
}

