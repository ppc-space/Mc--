package dev.voidaperture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class AnchorMenu extends AbstractContainerMenu {
    private final ServerLevel level;
    private final Anchor anchor;
    private final long revision;
    private final DataSlot state = DataSlot.standalone();
    private final DataSlot actions = DataSlot.standalone();
    AnchorMenu(int id, Inventory inv) { this(id, inv, null, null); }
    AnchorMenu(int id, Inventory inv, ServerLevel level, Anchor anchor) {
        super(VoidAperture.BUFFER.get(), id);
        this.level = level;
        this.anchor = anchor;
        this.revision = anchor == null ? -1 : anchor.revision;
        SimpleContainer buffer = anchor == null ? new SimpleContainer(9) : anchor.buffer;
        for (int x = 0; x < 9; x++) addSlot(new Slot(buffer, x, 8 + x * 18, 41) {
            @Override public boolean mayPlace(ItemStack stack) { return MachineBoundary.mayHaul(stack); }
        });
        for (int y = 0; y < 3; y++) for (int x = 0; x < 9; x++)
            addSlot(new Slot(inv, 9 + y * 9 + x, 8 + x * 18, 73 + 18 * y));
        for (int x = 0; x < 9; x++) addSlot(new Slot(inv, x, 8 + x * 18, 131));
        addDataSlot(state);
        addDataSlot(actions);
        refresh();
    }

    int state() { return state.get(); }
    boolean synced() { return (actions.get() & 1) != 0; }
    boolean paused() { return (actions.get() & 2) != 0; }
    boolean linked() { return (actions.get() & 4) != 0; }
    private void refresh() {
        if (level == null) return;
        var data = ApertureManager.get(level);
        state.set(Controls.state(level, data, anchor));
        actions.set(1 | (anchor.paused ? 2 : 0) | (data.peer(anchor) != null ? 4 : 0));
    }
    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }
    @Override public boolean stillValid(Player p) {
        if (level == null) return true;
        return p.level() == level && p.isAlive() && !p.isSpectator() && anchor.owner.equals(p.getUUID())
                && revision == anchor.revision && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(anchor.wall.pos())) <= 36
                && level.mayInteract(p, anchor.wall.pos()) && ApertureManager.get(level).ready(level, anchor);
    }
    @Override public boolean clickMenuButton(Player p, int id) {
        if (id < 0 || id > 2 || !(p instanceof ServerPlayer sp) || !stillValid(p)) return false;
        String name = id == 0 ? "link" : id == 1 ? (anchor.paused ? "resume" : "pause") : "unlink";
        sp.closeContainer();
        Controls.execute(sp, anchor, name);
        return true;
    }
    @Override public void clicked(int slot, int button, ClickType type, Player p) {
        if (stillValid(p)) super.clicked(slot, button, type, p);
    }
    @Override public ItemStack quickMoveStack(Player p, int index) {
        if (!stillValid(p) || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = getSlot(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), original = stack.copy();
        if (index >= 9 && !MachineBoundary.mayHaul(stack)) return ItemStack.EMPTY;
        boolean moved = index < 9 ? moveItemStackTo(stack, 9, 45, true) : moveItemStackTo(stack, 0, 9, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(p, stack);
        return original;
    }
}
