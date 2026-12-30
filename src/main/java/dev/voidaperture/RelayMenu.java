package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** The relay edits routing only. No duplicate item slots or fluid tanks. */
final class RelayMenu extends AbstractContainerMenu {
    static final int FORMED = 1, BOUND = 2, AUTO = 4, PAIRED = 8, REMOTE_LOADED = 16, OWNER_ANCHOR = 32,
            ITEM_STOP = 64, FLUID_STOP = 128, REMOTE_RELAY = 256, FILTER_LEFT = 512, FILTER_RIGHT = 1024,
            PUSH_LEFT = 2048, PUSH_RIGHT = 4096;
    static final int OFF = 0, ITEMS_IN = 1, ITEMS_OUT = 2, FLUID_IN = 3, FLUID_OUT = 4;
    static final int CHECK = 0, BIND = 1, AUTHORIZE = 2, CYCLE_LEFT = 3, CYCLE_RIGHT = 4,
            UNBIND = 5, SET_LEFT = 6, SET_RIGHT = 7, ACTIVE_LEFT = 8, ACTIVE_RIGHT = 9;

    private final PrinterPanelData printer = new PrinterPanelData();
    PrinterPanelData printer(){return printer;}
    private static final int STATUS = 0, FLAGS = 1, LEFT = 2, RIGHT = 3, COUNT = 4, AMOUNT = 5,
            X = 6, Y = 8, Z = 10, FACING = 12, LAST_ITEMS = 13, LAST_FLUID = 14, FREE = 15, SYNC = 8192;
    private final SimpleContainerData fields = new SimpleContainerData(16);
    private final ServerLevel level;
    private final ServerPlayer viewer;
    private final Relay.Session session;
    private long nextRefresh;

    RelayMenu(int id, Inventory inv) { this(id, inv, null, null); }

    RelayMenu(int id, Inventory inv, ServerLevel level, BlockPos controller) {
        super(VoidAperture.RELAY_MENU.get(), id);
        this.level = level;
        viewer = inv.player instanceof ServerPlayer sp ? sp : null;
        session = viewer != null && viewer.level() == level && controller != null ? Relay.open(viewer, controller) : null;
        addDataSlots(fields);
        addDataSlots(printer.values);
        refresh();
    }

    private void putInt(int at, int value) {
        fields.set(at, (short) value);
        fields.set(at + 1, (short) (value >>> 16));
    }
    private int getInt(int at) {
        return (fields.get(at + 1) << 16) | (fields.get(at) & 0xffff);
    }

    private void refresh() {
        if (level == null || viewer == null || !stillValid(viewer)) return;
        nextRefresh = level.getGameTime() + 5;
        Relay.View v = session.view(viewer);
        if (v == null) {
            for (int i = 0; i < fields.getCount(); i++) fields.set(i, 0);
            return;
        }
        printer.refresh(session.printerPlan(), viewer);
        fields.set(STATUS, v.status());
        fields.set(LEFT, v.left());
        fields.set(RIGHT, v.right());
        fields.set(COUNT, v.count());
        fields.set(AMOUNT, v.amount());
        putInt(X, v.x());
        putInt(Y, v.y());
        putInt(Z, v.z());
        fields.set(FACING, v.facing());
        fields.set(LAST_ITEMS, v.lastItems());
        fields.set(LAST_FLUID, v.lastFluid());
        fields.set(FREE, v.free());
        fields.set(FLAGS, SYNC | (v.flags() & (SYNC - 1)));
    }

    boolean has(int flags) { return (fields.get(FLAGS) & flags) == flags; }
    boolean synced() { return has(SYNC); }
    int status() { return synced() ? fields.get(STATUS) : -1; }
    int role(boolean right) { return fields.get(right ? RIGHT : LEFT); }
    int count() { return fields.get(COUNT); }
    int amount() { return fields.get(AMOUNT); }
    int lastItems() { return fields.get(LAST_ITEMS); }
    int lastFluid() { return fields.get(LAST_FLUID); }
    int free() { return fields.get(FREE); }
    int facing() { return fields.get(FACING); }
    String coordinates() { return getInt(X) + ", " + getInt(Y) + ", " + getInt(Z); }

    private boolean bufferEmpty(int role) {
        return switch (role) {
            case ITEMS_IN, ITEMS_OUT -> count() == 0;
            case FLUID_IN, FLUID_OUT -> amount() == 0;
            default -> true;
        };
    }

    static final int FORM_BIND=13;
    boolean suggests(int action) {
        if (!synced() || status() == 14 || !getCarried().isEmpty()) return false;
        boolean bound = has(FORMED | BOUND | PAIRED | OWNER_ANCHOR);
        boolean canConfigure = bound && !has(AUTO);
        return switch (action) {
            case FORM_BIND -> status()==0&&has(PAIRED|OWNER_ANCHOR)&&!has(BOUND);
            case CHECK -> true;
            case BIND -> has(FORMED | PAIRED | OWNER_ANCHOR) && !has(BOUND);
            case AUTHORIZE -> has(AUTO) || bound;
            case CYCLE_LEFT -> canConfigure && bufferEmpty(role(false));
            case CYCLE_RIGHT -> canConfigure && bufferEmpty(role(true));
            case UNBIND -> has(BOUND);
            case SET_LEFT -> canConfigure && (role(false) != OFF || has(FILTER_LEFT));
            case SET_RIGHT -> canConfigure && (role(true) != OFF || has(FILTER_RIGHT));
            case ACTIVE_LEFT -> canConfigure && role(false) == ITEMS_OUT;
            case ACTIVE_RIGHT -> canConfigure && role(true) == ITEMS_OUT;
            default -> false;
        };
    }

    @Override public boolean stillValid(Player p) {
        if (level == null) return p.level().isClientSide;
        return p == viewer && viewer != null && p.level() == level && session != null && session.valid(viewer);
    }

    @Override public void broadcastChanges() {
        if (level != null) {
            if (viewer == null || !stillValid(viewer)) return;
            if (level.getGameTime() >= nextRefresh) refresh();
        }
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player p, int action) {
        if(viewer==null||viewer.containerMenu!=this||!getCarried().isEmpty()||!stillValid(p))return false;
        if(action==LayerBlueprintMenu.OPEN)return LayerBlueprintMenu.open(viewer,()->session.printerPlan());
        if(action<CHECK||action>FORM_BIND)return false;
        boolean ok = action==FORM_BIND ? suggests(action)&&session.action(viewer,action) : action >= PrinterPanelData.PREVIEW ? printer.click(session.printerPlan(), viewer, action)
                : session.action(viewer, action);
        refresh();
        super.broadcastChanges();
        return ok;
    }

    @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
    @Override public void clicked(int slot, int button, ClickType type, Player p) {
        // The only inputs are validated configuration buttons. Changing the off-hand occurs outside this menu.
    }
}
