package dev.voidaperture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Local stock only; cross-dimensional state is a bounded, read-only snapshot. */
final class WormMenu extends AbstractContainerMenu {
    static final int SYNC = 1, EXPANDED = 2, CONNECTED = 4, INTENT = 8, READY = 16,
            ITEM_OUT = 32, FLUID_OUT = 64, ITEM_STOP = 128, FLUID_STOP = 256, FIRST = 512, MAY_BULK = 1024, TIER_ENABLED = 2048, SECOND = 4096;
    static final int LINK = 0, ITEM_PAUSE = 1, FLUID_PAUSE = 2, ITEM_FLIP = 3, FLUID_FLIP = 4,
            UNLINK = 5, FILL_TANK = 6, DRAIN_TANK = 7, EXPAND = 8,
            PAGE_LEFT = 9, PAGE_RIGHT = 10, BULK_MODE = 11, BULK_COMMIT = 12, TIER_UP = 13;
    static final int SLOT_SELECT = 32;
    private static final int FLAGS = 0, AMOUNT = 1, FLUID_LOW = 2, FLUID_HIGH = 3, LAST_ITEMS = 4, LAST_FLUID = 5;
    static final int PAGE_SLOTS = 18, STORE_SLOTS = WormTier.MAX_SLOTS;
    private static final int CAP = 6, RATE = 7, PAGE = 8, SELECTING = 9, CHOICE = 10;
    static final int TANK_CAPACITY = 4000, BUCKET = 1000, ITEM_BATCH = 8;
    static final int STORE_X = 11, STORE_Y = 52, INV_Y = 111, HOTBAR_Y = 169;
    private final SimpleContainerData fields = new SimpleContainerData(13);
    private final ServerLevel level;
    private final ServerPlayer viewer;
    private final Anchor anchor;
    private final long revision;
    private final int capacity;
    private long nextSync;
    private final ItemStack[] chosen = new ItemStack[WormIntake.PLAYER_SLOTS];
    private int page;
    private boolean selecting;

    WormMenu(int id, Inventory inv) {
        this(id, inv, null, null);
    }

    WormMenu(int id, Inventory inv, ServerLevel level, Anchor anchor) {
        super(VoidAperture.WORM_MENU.get(), id);
        this.level = level;
        viewer = inv.player instanceof ServerPlayer sp ? sp : null;
        this.anchor = anchor;
        this.revision = anchor == null ? -1 : anchor.revision;
        capacity = anchor == null ? STORE_SLOTS : anchor.buffer.getContainerSize();
        var live = anchor == null ? new SimpleContainer(STORE_SLOTS) : anchor.buffer;
        var disabled = new SimpleContainer(STORE_SLOTS);
        for (int i = 0; i < STORE_SLOTS; i++) {
            final int slotIndex = i;
            addSlot(new Slot(i < capacity ? live : disabled, i, STORE_X + i % 9 * 18, STORE_Y + (i % PAGE_SLOTS / 9) * 18) {
                @Override public boolean isActive() { return available(slotIndex); }
                @Override public boolean mayPickup(Player player) { return available(slotIndex) && WormMenu.this.stillValid(player); }
                @Override public boolean mayPlace(ItemStack stack) { return available(slotIndex) && MachineBoundary.mayHaul(stack); }
            });
        }
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++)
            addSlot(new Slot(inv, 9 + y * 9 + x, STORE_X + x * 18, INV_Y + y * 18));
        for (int x = 0; x < 9; x++)
            addSlot(new Slot(inv, x, STORE_X + x * 18, HOTBAR_Y));
        addDataSlots(fields);
        refresh();
    }

    boolean has(int mask) { return (fields.get(FLAGS) & mask) == mask; }
    boolean available(int i) {
        return i >= 0 && i < visibleSize() && i / PAGE_SLOTS == page();
    }
    int visibleSize() { return level == null ? Math.max(9,Math.min(STORE_SLOTS,fields.get(CAP))) : capacity; }
    int rate() { return fields.get(RATE); }
    int page() { return level == null ? fields.get(PAGE) : page; }
    int pages() { return (visibleSize()+PAGE_SLOTS-1)/PAGE_SLOTS; }
    boolean selecting() { return level == null ? fields.get(SELECTING) != 0 : selecting; }
    int inventoryIndex(int slot) {
        int i = slot-STORE_SLOTS;
        return i < 0 || i >= WormIntake.PLAYER_SLOTS ? -1 : i < 27 ? i+9 : i-27;
    }
    boolean selected(int i) {
        return i >= 0 && i < WormIntake.PLAYER_SLOTS && (fields.get(CHOICE+i/12)&1<<(i%12))!=0;
    }
    private void syncSelection() {
        fields.set(PAGE,page);
        fields.set(SELECTING,selecting?1:0);
        int[] packed = new int[3];
        for (int i=0;i<chosen.length;i++) if (chosen[i]!=null) packed[i/12] |= 1<<(i%12);
        for (int i=0;i<packed.length;i++) fields.set(CHOICE+i,packed[i]);
    }
    int amount() { return fields.get(AMOUNT); }
    int fluidId() { return (fields.get(FLUID_HIGH) << 16) | (fields.get(FLUID_LOW) & 0xffff); }
    int lastItems() { return fields.get(LAST_ITEMS); }
    int lastFluid() { return fields.get(LAST_FLUID); }
    boolean bothStopped() { return !has(CONNECTED) || has(ITEM_STOP | FLUID_STOP); }

    int occupied() {
        int n = 0;
        for (int i = 0; i < visibleSize(); i++) if (getSlot(i).hasItem()) n++;
        return n;
    }

    private void refresh() {
        if (level == null || viewer == null || !stillValid(viewer)) return;
        nextSync = level.getGameTime() + 5;
        var v = Wormholes.view(level, anchor,viewer.getUUID());
        boolean bulk = Wormholes.bulkAllowed(viewer,level,anchor,revision);
        if (!bulk && selecting) { selecting=false; java.util.Arrays.fill(chosen,null); }
        fields.set(FLAGS, v.flags() | (bulk?MAY_BULK:0)
                | (WormTier.EXPERIMENTAL?TIER_ENABLED:0));
        fields.set(AMOUNT, v.amount());
        fields.set(FLUID_LOW, (short) v.fluidId());
        fields.set(FLUID_HIGH, (short) (v.fluidId() >>> 16));
        fields.set(LAST_ITEMS, v.lastItems());
        fields.set(LAST_FLUID, v.lastFluid());
        fields.set(CAP,v.capacity());
        fields.set(RATE,v.effectiveLimit());
        syncSelection();
    }

    /** Client affordances only. Authorization, role, inventory, and settlement remain server-side. */
    boolean suggests(int action, ItemStack hand) {
        if (!has(SYNC) || !getCarried().isEmpty()) return false;
        if (selecting() && action != BULK_MODE && action != BULK_COMMIT) return false;
        boolean filled = hand.getCount() == 1 && !hand.hasTag() && (hand.is(Items.WATER_BUCKET) || hand.is(Items.LAVA_BUCKET));
        boolean bucket = hand.getCount() == 1 && !hand.hasTag() && hand.is(Items.BUCKET);
        return switch (action) {
            case LINK -> !has(CONNECTED) && !has(INTENT);
            case ITEM_PAUSE, FLUID_PAUSE -> has(CONNECTED);
            case ITEM_FLIP -> has(CONNECTED | ITEM_STOP);
            case FLUID_FLIP -> has(CONNECTED | FLUID_STOP);
            case UNLINK -> has(INTENT) || (has(CONNECTED) && bothStopped());
            case FILL_TANK -> filled && amount() <= TANK_CAPACITY - BUCKET;
            case DRAIN_TANK -> bucket && amount() >= BUCKET;
            case EXPAND -> !has(EXPANDED) && bothStopped() && occupied() == 0 && amount() == 0;
            case PAGE_LEFT -> page()>0;
            case PAGE_RIGHT -> page()+1<pages();
            case BULK_MODE -> has(MAY_BULK);
            case BULK_COMMIT -> has(MAY_BULK) && selecting() && (fields.get(CHOICE)|fields.get(CHOICE+1)|fields.get(CHOICE+2)) != 0;
            case TIER_UP -> has(TIER_ENABLED) && bothStopped() && (visibleSize()==18 || visibleSize()==27);
            default -> false;
        };
    }

    @Override public boolean stillValid(Player p) {
        if (level == null) return p.level().isClientSide;
        return anchor != null && p == viewer && viewer != null && Wormholes.valid(viewer, level, anchor, revision);
    }

    @Override public void broadcastChanges() {
        if (level != null) {
            if (viewer == null || !stillValid(viewer)) return;
            if (level.getGameTime() >= nextSync) refresh();
        }
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player p, int action) {
        if (!(p instanceof ServerPlayer sp) || sp.containerMenu != this
                || !stillValid(sp) || !getCarried().isEmpty()) return false;
        if (action >= SLOT_SELECT && action < SLOT_SELECT+WormIntake.PLAYER_SLOTS) {
            if (!selecting || !Wormholes.bulkAllowed(sp,level,anchor,revision)) return false;
            int i = action-SLOT_SELECT;
            if (chosen[i]!=null) chosen[i]=null;
            else {
                var stack = sp.getInventory().getItem(i);
                if (!MachineBoundary.mayHaul(stack)) return false;
                chosen[i]=stack.copy();
            }
            syncSelection();
            return true;
        }
        if (action < LINK || action > TIER_UP || action > EXPAND && !suggests(action,sp.getMainHandItem())
                || action <= EXPAND && selecting) return false;
        if (action == PAGE_LEFT || action == PAGE_RIGHT) {
            page += action == PAGE_LEFT ? -1 : 1;
            syncSelection();
            return true;
        }
        if (action == BULK_MODE || action == BULK_COMMIT) {
            if (!Wormholes.bulkAllowed(sp,level,anchor,revision)) return false;
            if (action == BULK_COMMIT) {
                var moved = WormIntake.deposit(sp.getInventory(),anchor.buffer,chosen);
                Wormholes.note(sp,"本端入仓 "+moved.accepted()+" 件 / 所选 "+moved.offered()
                        +" 件；未收 "+moved.declined()+" 件仍在背包。入仓不等于送达。");
                selecting=false;
            } else selecting=!selecting;
            java.util.Arrays.fill(chosen,null);
            syncSelection();
            return true;
        }
        sp.closeContainer();
        if (action == TIER_UP) Wormholes.promote(sp,anchor,WormTier.of(capacity));
        else Wormholes.action(sp, anchor, action);
        return true;
    }

    @Override public boolean canDragTo(Slot slot) {
        return !selecting() && (slot.index >= STORE_SLOTS || available(slot.index));
    }

    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !selecting() && (slot.index >= STORE_SLOTS || available(slot.index));
    }

    @Override public void clicked(int index, int button, ClickType type, Player p) {
        if (!selecting() && stillValid(p) && (index < 0 || index >= STORE_SLOTS || available(index))) super.clicked(index, button, type, p);
    }

    @Override public ItemStack quickMoveStack(Player p, int index) {
        if (selecting() || !stillValid(p) || index < 0 || index >= slots.size() || (index < STORE_SLOTS && !available(index))) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(p)) return ItemStack.EMPTY;
        var stack = slot.getItem();
        if (index >= STORE_SLOTS && !MachineBoundary.mayHaul(stack)) return ItemStack.EMPTY;
        var before = stack.copy();
        boolean moved = index < STORE_SLOTS
                ? moveItemStackTo(stack, STORE_SLOTS, slots.size(), true)
                : moveItemStackTo(stack, page()*PAGE_SLOTS, Math.min((page()+1)*PAGE_SLOTS,visibleSize()), false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        if (before.getCount() == stack.getCount()) return ItemStack.EMPTY;
        slot.onTake(p, stack);
        return before;
    }
}
