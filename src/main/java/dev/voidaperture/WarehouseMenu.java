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

/** The controller is a monitor, not another inventory. Only the rear anchor owns the nine slots. */
final class WarehouseMenu extends AbstractContainerMenu {
    static final int FORMED = 1, BOUND = 2, AUTO = 4, SOURCE = 8, PAUSED = 16, PAIRED = 32, ANCHOR = 64;
    private static final int KNOWN = 128;
    private static final int STATUS = 0, USED = 1, COUNT = 2, LAST = 3, X = 4, Y = 6, Z = 8, FACING = 10, FLAGS = 11;
    private static final String[] LABELS = {
        "待成型", "缺件", "区块未加载", "格位冲突", "待挂锚", "请检查锚点", "请先配对", "待绑定",
        "未授权自动化", "已暂停", "对端未运行", "收货格已满", "接单中 · 发送", "接单中 · 接收", "存档锁定", "线路已变更"
    };

    private final SimpleContainerData fields = new SimpleContainerData(20);
    private final ServerLevel level;
    private final ServerPlayer viewer;
    private final Warehouse.Session session;
    private long nextSync;

    WarehouseMenu(int id, Inventory inv) {
        this(id, inv, null, null);
    }

    WarehouseMenu(int id, Inventory inv, ServerLevel level, BlockPos controller) {
        super(VoidAperture.WAREHOUSE_MENU.get(), id);
        this.level = level;
        viewer = inv.player instanceof ServerPlayer sp ? sp : null;
        session = viewer != null && controller != null && viewer.level() == level
                ? Warehouse.open(viewer, controller) : null;
        addDataSlots(fields);
        refresh();
    }

    static String label(int status) {
        return status >= 0 && status < LABELS.length ? LABELS[status] : "同步中";
    }

    // The menu wire format uses signed 16-bit values. Never truncate distant or negative targets.
    private void writePos(int key, int n) {
        fields.set(key, (short) n);
        fields.set(key + 1, (short) (n >>> 16));
    }

    private int readPos(int key) {
        return fields.get(key + 1) << 16 | (fields.get(key) & 0xffff);
    }

    private void refresh() {
        if (level == null) return;
        nextSync = level.getGameTime() + 5;
        Warehouse.View v = viewer != null && stillValid(viewer) ? session.view(viewer) : null;
        if (v == null) {
            for (int i = 0; i < fields.getCount(); i++) fields.set(i, 0);
            return;
        }
        fields.set(STATUS, v.status());
        fields.set(USED, v.slotsUsed());
        fields.set(COUNT, v.count());
        fields.set(LAST, v.last());
        writePos(X, v.x());
        writePos(Y, v.y());
        writePos(Z, v.z());
        fields.set(FACING, v.facing());
        fields.set(FLAGS, (v.flags() & 127) | KNOWN);
        BuildPrinter.View printer=session.printer(viewer);
        fields.set(12,printer.status().ordinal());
        fields.set(13,printer.missing());
        fields.set(14,printer.matched());
        fields.set(15,printer.placed());
        fields.set(16,printer.preview()?1:0);
        fields.set(17,printer.framesHeld()); fields.set(18,printer.portsHeld());
        fields.set(19,printer.missingFrames());
    }

    BuildPrinter.Status printStatus() {
        int value=fields.get(12);
        return value>=0 && value<BuildPrinter.Status.values().length ? BuildPrinter.Status.values()[value] : BuildPrinter.Status.OFF;
    }
    boolean previewShown() {return fields.get(16)==1;}
    int printerMatched(){return fields.get(14);}
    int printerMissing(){return fields.get(13);}
    int framesMissing(){return fields.get(19);}
    int portsMissing(){return Math.max(0,printerMissing()-framesMissing());}
    int framesHeld(){return fields.get(17);}
    int portsHeld(){return fields.get(18);}
    boolean has(int mask) { return (fields.get(FLAGS) & mask) == mask; }
    boolean synced() { return has(KNOWN); }
    int status() { return synced() ? fields.get(STATUS) : -1; }
    int facing() { return fields.get(FACING); }
    int used() { return fields.get(USED); }
    int count() { return fields.get(COUNT); }
    int last() { return fields.get(LAST); }
    String coordinates() { return readPos(X) + ", " + readPos(Y) + ", " + readPos(Z); }

    // UI hints only. The server rechecks session, ownership, current revision and the live structure.
    static final int FORM_BIND=8;
    boolean suggests(int action) {
        if (!synced() || status() == 14) return false;
        boolean ready = has(FORMED | ANCHOR | PAIRED);
        if(action==FORM_BIND)return status()==0&&has(ANCHOR|PAIRED)&&!has(BOUND);
        if (action >= 5) return switch (action) {
            case 5 -> printStatus()!=BuildPrinter.Status.OFF;
            case 6 -> printStatus()==BuildPrinter.Status.READY || printStatus()==BuildPrinter.Status.PAUSED || printStatus()==BuildPrinter.Status.RUNNING;
            case 7 -> printStatus()!=BuildPrinter.Status.OFF && printStatus()!=BuildPrinter.Status.FROZEN;
            default -> false;
        };
        return switch (action) {
            case 0 -> true;
            case 1 -> ready && !has(BOUND);
            case 2 -> has(AUTO) || (ready && has(BOUND) && status() != 15);
            case 3 -> ready && has(BOUND) && status() != 15;
            case 4 -> has(BOUND);
            default -> false;
        };
    }

    @Override public boolean stillValid(Player player) {
        if (level == null) return player.level().isClientSide;
        return player == viewer && player.level() == level && session != null && session.valid(viewer);
    }

    @Override public void broadcastChanges() {
        if (level != null && level.getGameTime() >= nextSync) refresh();
        super.broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int action) {
        if(session==null||!stillValid(player)||player.containerMenu!=this||!getCarried().isEmpty())return false;
        if(action==LayerBlueprintMenu.OPEN)return LayerBlueprintMenu.open(viewer,()->session.blueprint());
        if(action<0||action>FORM_BIND)return false;
        boolean accepted = action==FORM_BIND ? suggests(action)&&session.action(viewer,action) : action < 5 ? session.action(viewer, action) : session.printButton(viewer,action);
        refresh();
        super.broadcastChanges();
        return accepted;
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        // No slot or carried-stack operations on a monitor.
    }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
