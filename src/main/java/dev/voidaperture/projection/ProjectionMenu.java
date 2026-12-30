package dev.voidaperture.projection;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** A projector snapshot, not a container: blueprint selection never enters a real inventory. */
final class ProjectionMenu extends AbstractContainerMenu {
    static final int CLEAR = 7, PRECHECK = 8, ACTIVATE = 9, EDIT_AGAIN = 10, CLAIM = 11, UNISOLATE = 12, ASSEMBLE = 13, CONDITION = 14, EJECT = 15;
    private static final int FLAGS = 0, MODE = 1, SIZE = 2, LOAD = 3, STREAK = 4, PICK = 5, QTY = 6,
            PACKED_CHUNKS = 7, CHUNK_COUNTS = 8, X_MIN = 17, Z_MIN = 19, Y_MIN = 21, Y_MAX = 23,
            UNSUPPORTED = 25, REVISION = 26, RECOVERY = 28, LOAD_HIGH = 36;
    private static final int SYNC = 1, ISOLATION = 2, RECEIPT = 4, CONDITIONING = 8;
    private final SimpleContainerData fields = new SimpleContainerData(38);
    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer viewer;
    private final UUID observedId;
    private long expectedRevision;
    private long nextRefresh;

    ProjectionMenu(int id, Inventory inv) { this(id, inv, null, null); }

    ProjectionMenu(int id, Inventory inv, ServerLevel level, BlockPos pos) {
        super(ProjectionModule.MENU.get(), id);
        this.level = level;
        this.pos = pos == null ? null : pos.immutable();
        viewer = inv.player instanceof ServerPlayer sp ? sp : null;
        ProjectionPlan plan = viewer != null && pos != null && viewer.level() == level
                ? ProjectionBridge.open(viewer, this.pos) : null;
        observedId = plan == null ? null : plan.id;
        expectedRevision = plan == null ? -1 : plan.revision();
        addDataSlots(fields);
        if (plan != null) refresh(plan);
    }

    /** As with all vanilla menu data, wide numbers are transmitted as two signed shorts. */
    private void wide(int at, int value) {
        fields.set(at, (short) value);
        fields.set(at + 1, (short) (value >>> 16));
    }

    private int wide(int at) {
        return (fields.get(at + 1) << 16) | (fields.get(at) & 0xffff);
    }

    boolean synced() { return (fields.get(FLAGS) & SYNC) != 0; }
    boolean isolated() { return (fields.get(FLAGS) & ISOLATION) != 0; }
    boolean canCondition() { return (fields.get(FLAGS) & CONDITIONING) != 0; }
    boolean receipt() { return (fields.get(FLAGS) & RECEIPT) != 0; }
    int mode() { return fields.get(MODE); }
    int size() { return fields.get(SIZE); }
    int load() { return (fields.get(LOAD_HIGH) << 16) | (fields.get(LOAD) & 0xffff); }
    int streak() { return fields.get(STREAK); }
    int quantity() { return fields.get(QTY); }
    int unsupported() { return fields.get(UNSUPPORTED); }
    ProjectionPlan.Kind selected() {
        int pick = fields.get(PICK) - 1;
        var kinds = ProjectionPlan.Kind.values();
        return pick >= 0 && pick < kinds.length ? kinds[pick] : null;
    }
    boolean loaded(int i) { return (fields.get(PACKED_CHUNKS) & (1 << i)) != 0; }
    int cellCount(int i) { return fields.get(CHUNK_COUNTS + i); }
    int xMin() { return wide(X_MIN); }
    int zMin() { return wide(Z_MIN); }
    int yMin() { return wide(Y_MIN); }
    int yMax() { return wide(Y_MAX); }
    String displayRevision() { return Integer.toUnsignedString(wide(REVISION)); }

    long stock() {
        long n = 0;
        for (var g : ProjectionPlan.Goods.values()) n += wide(RECOVERY + 2 * g.ordinal());
        return n;
    }

    boolean hasUnloadedWork() {
        for (int i = 0; i < 9; i++) if (!loaded(i) && cellCount(i) > 0) return true;
        return false;
    }

    String outputFace(){return new String[]{"关","下","上","北","南","西","东"}[Math.floorMod(fields.get(37),7)];}
    private void refresh(ProjectionPlan plan) {
        fields.set(37,ProjectionData.get(level).direction(plan));
        nextRefresh = level.getGameTime() + 10;
        int minChunkX = Math.floorDiv(plan.origin.x(), 16) - 1;
        int minChunkZ = Math.floorDiv(plan.origin.z(), 16) - 1;
        var counts = new int[9];
        int unsupportedGroups = 0;
        for (var group : plan.groups()) {
            if (!group.kind.runnable()) unsupportedGroups++;
            for (var cell : group.cells) {
                int cx = Math.floorDiv(cell.x(), 16) - minChunkX;
                int cz = Math.floorDiv(cell.z(), 16) - minChunkZ;
                if (cx >= 0 && cx < 3 && cz >= 0 && cz < 3) counts[cx + 3 * cz]++;
            }
        }
        int mask = 0;
        for (int i = 0; i < 9; i++) {
            if (level.getChunkSource().getChunkNow(minChunkX + i % 3, minChunkZ + i / 3) != null) mask |= 1 << i;
            fields.set(CHUNK_COUNTS + i, counts[i]);
        }
        fields.set(PACKED_CHUNKS, mask);
        wide(X_MIN, minChunkX * 16);
        wide(Z_MIN, minChunkZ * 16);
        wide(Y_MIN, plan.low);
        wide(Y_MAX, plan.high - 1);
        wide(REVISION, (int) plan.revision());
        for (var g : ProjectionPlan.Goods.values()) wide(RECOVERY + 2 * g.ordinal(), plan.pending(g));
        fields.set(UNSUPPORTED, unsupportedGroups);
        setPlanStatus(plan);
    }

    private void setPlanStatus(ProjectionPlan plan) {
        // The displayed load is a full integer; other current counters fit a short.
        fields.set(MODE, plan.mode().ordinal());
        fields.set(SIZE, plan.size());
        fields.set(LOAD, (short) plan.load());
        fields.set(LOAD_HIGH, (short) (plan.load() >>> 16));
        fields.set(STREAK, plan.streak());
        var ticket = plan.ticket();
        fields.set(PICK, ticket == null ? 0 : ticket.kind().ordinal() + 1);
        fields.set(QTY, ticket == null ? 0 : ticket.quantity());
        fields.set(FLAGS, SYNC | (plan.isolated() ? ISOLATION : 0) | (plan.receipt() != null ? RECEIPT : 0)
                | (dev.voidaperture.FoldEnergy.processingEnabled(level) || ProjectionData.get(level).conditioning(plan)!=null
                   ? CONDITIONING : 0));
    }

    private ProjectionPlan live(Player p) {
        if (p == null || p != viewer || observedId == null || p.level() != level) return null;
        var plan = ProjectionBridge.open(viewer, pos);
        return plan != null && observedId.equals(plan.id) && expectedRevision == plan.revision() ? plan : null;
    }

    @Override public boolean stillValid(Player p) {
        return level == null ? p.level().isClientSide : live(p) != null;
    }

    @Override public void broadcastChanges() {
        if (level != null) {
            var plan = live(viewer);
            if (plan == null) return;
            if (level.getGameTime() >= nextRefresh) refresh(plan);
        }
        super.broadcastChanges();
    }

    boolean suggests(int action) {
        if (!synced() || !getCarried().isEmpty()) return false;
        boolean editing = mode() == ProjectionPlan.Mode.EDIT.ordinal();
        if (action >= 0 && action < CLEAR) return editing;
        return switch (action) {
            case CLEAR -> editing && selected() != null;
            case PRECHECK -> editing;
            case ACTIVATE -> editing && size() > 0 && unsupported() == 0 && !hasUnloadedWork();
            case EDIT_AGAIN -> mode() == ProjectionPlan.Mode.ACTIVE.ordinal() && !hasUnloadedWork();
            // Pending XP may be nonzero even when the four visible goods counters are zero.
            case CLAIM,EJECT -> true;
            case UNISOLATE -> isolated();
            case ASSEMBLE -> receipt() && stock()==0;
            case CONDITION -> canCondition();
            default -> false;
        };
    }

    @Override public boolean clickMenuButton(Player p, int action) {
        if (action < 0 || action > EJECT || !(p instanceof ServerPlayer sp) || sp.containerMenu != this
                || !getCarried().isEmpty() || live(p) == null) return false;
        if(action==EJECT){
            var plan=live(p);
            ProjectionData.get(level).cycleOutput(plan);
            refresh(plan);super.broadcastChanges();return true;
        }
        if (action == CONDITION) return ConditionerMenu.open(sp, pos, live(p));
        boolean ok = ProjectionBridge.menu(sp, pos, observedId, expectedRevision, action);
        if(sp.containerMenu==this){
            // A placement ticket is used out in the world. Stay here for checks and settlement.
            if(ok&&action<CLEAR&&ProjectionPlan.Kind.values()[action].placeable())sp.closeContainer();
            else {
                var plan=ProjectionBridge.open(sp,pos);
                if(plan==null||!observedId.equals(plan.id)||!ok&&plan.revision()!=expectedRevision){
                    sp.closeContainer();
                    return ok;
                }
                if(ok)expectedRevision=plan.revision();
                refresh(plan);
                super.broadcastChanges();
            }
        }
        return ok;
    }

    @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }
    @Override public void clicked(int slot, int button, ClickType type, Player p) {
        // Clicks are restricted to the server-validated menu buttons; there are no stock slots.
    }
}
