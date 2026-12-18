package dev.voidaperture;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

/** Side-only view of an existing anchor, deliberately not an IItemHandlerModifiable or an inventory. */
final class WarehousePort extends BlockEntity {
    private final Map<Direction, LazyOptional<IItemHandler>> exposed = new EnumMap<>(Direction.class);
    final SingularityPort singularity = new SingularityPort(this);
    final RelayIO relay = new RelayIO(this);
    private Warehouse.Station bound;
    private long epoch;
    WarehousePort(BlockPos pos, BlockState state) { super(WarehouseBlocks.PORT_TYPE.get(), pos, state); }

    @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability != ForgeCapabilities.ITEM_HANDLER && capability != ForgeCapabilities.FLUID_HANDLER)
            return super.getCapability(capability, side);
        if (side == null || !(level instanceof ServerLevel world) || !world.getServer().isSameThread() || isRemoved())
            return LazyOptional.empty();
        var data = ApertureManager.get(world);
        if(Singularity.claimed(world,worldPosition)) return singularity.capability(capability,side);
        if (data.relay.station(worldPosition) != null) return relay.capability(capability,side);
        if (capability != ForgeCapabilities.ITEM_HANDLER) return LazyOptional.empty();
        var network = data.warehouse;
        var station = network.station(worldPosition);
        if (station == null || network.access(world, this, station, station.revision, side) == null)
            return LazyOptional.empty();
        if (bound != station) {
            retire();
            bound = station;
            station.ports.add(this);
        }
        return exposed.computeIfAbsent(side, key -> {
            var view = new View(world, network, station, station.revision, epoch, key, station.input.equals(worldPosition));
            return LazyOptional.of(() -> view);
        }).cast();
    }
    void forget(Warehouse.Station station) {
        if (bound == station) retire();
    }
    private void retire() {
        epoch++;
        if (bound != null) bound.ports.remove(this);
        bound = null;
        var old = java.util.List.copyOf(exposed.values());
        exposed.clear();
        old.forEach(LazyOptional::invalidate);
    }
    @Override public void invalidateCaps() {
        super.invalidateCaps();
        relay.invalidate();
        singularity.invalidate();
        retire();
    }

    private final class View implements IItemHandler {
        private final ServerLevel world;
        private final Warehouse registry;
        private final Warehouse.Station station;
        private final Direction side;
        private final boolean input;
        private final long revision, generation;
        View(ServerLevel world, Warehouse registry, Warehouse.Station station, long revision, long generation, Direction side, boolean input) {
            this.world = world; this.registry = registry; this.station = station;
            this.revision = revision; this.generation = generation; this.side = side; this.input = input;
        }
        private Anchor access(int slot) {
            if (slot < 0 || slot >= 9 || epoch != generation || level != world || bound != station) return null;
            return registry.access(world, WarehousePort.this, station, revision, side);
        }
        @Override public int getSlots() { return 9; }
        @Override public int getSlotLimit(int slot) { return slot >= 0 && slot < 9 ? 64 : 0; }
        @Override public ItemStack getStackInSlot(int slot) {
            Anchor a = access(slot);
            return a == null ? ItemStack.EMPTY : a.buffer.getItem(slot).copy();
        }
        @Override public boolean isItemValid(int slot, ItemStack item) {
            return input && MachineBoundary.mayHaul(item) && access(slot) != null;
        }
        @Override public ItemStack insertItem(int slot, ItemStack item, boolean simulate) {
            if (!input || !MachineBoundary.mayHaul(item)) return item;
            var a = access(slot);
            if (a == null) return item;
            var other = ApertureManager.get(world).peer(a);
            if (other == null || !other.buffer.canAddItem(item)) return item;
            ItemStack current = a.buffer.getItem(slot);
            if (!current.isEmpty() && !ItemStack.isSameItemSameTags(item, current)) return item;
            int count = Math.min(item.getCount(), Math.min(item.getMaxStackSize(), getSlotLimit(slot)) - current.getCount());
            if (count <= 0) return item;
            if (!simulate) a.buffer.setItem(slot, item.copyWithCount(current.getCount() + count));
            return count == item.getCount() ? ItemStack.EMPTY : item.copyWithCount(item.getCount() - count);
        }
        @Override public ItemStack extractItem(int slot, int count, boolean simulate) {
            if (input || count <= 0) return ItemStack.EMPTY;
            var a = access(slot);
            if (a == null) return ItemStack.EMPTY;
            var current = a.buffer.getItem(slot);
            if (!MachineBoundary.mayHaul(current)) return ItemStack.EMPTY;
            return simulate ? current.copyWithCount(Math.min(current.getCount(),count)) : a.buffer.removeItem(slot,count);
        }
    }
}
