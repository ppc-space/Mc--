package dev.voidaperture;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * One bounded, single-fluid wormhole buffer, in millibuckets.
 *
 * <p>Production callers must use the server tick thread for all access, including reads.
 * This primitive performs in-memory transactions only. The caller owns lifetime, validation
 * (owner, endpoint identity, sides, loaded/paused route, limits), persistence and dirty marking.
 * Store both route ends together if they share one durable ledger.
 */
public final class WormTank {
    public static final int CAPACITY = 4_000;
    public static final int BUCKET = 1_000;
    private static final int DATA_VERSION = 1;

    private FluidStack fluid = FluidStack.EMPTY;

    public int amount() {
        return fluid.getAmount();
    }

    /** The returned stack never aliases the tank's mutable contents. */
    public FluidStack contents() {
        return fluid.isEmpty() ? FluidStack.EMPTY : fluid.copy();
    }

    public int fill(FluidStack offered, boolean simulate) {
        if (offered == null || offered.isEmpty()) return 0;
        int accepted = Math.min(offered.getAmount(), roomFor(offered));
        if (!simulate && accepted > 0) {
            fluid = new FluidStack(offered, amount() + accepted);
        }
        return accepted;
    }

    public FluidStack drain(int request, boolean simulate) {
        int taken = Math.min(request, amount());
        if (taken <= 0) return FluidStack.EMPTY;
        FluidStack result = new FluidStack(fluid, taken);
        if (!simulate) fluid = remainingAfter(taken);
        return result;
    }

    /** Drain only if both fluid type and its exact NBT match. */
    public FluidStack drain(FluidStack request, boolean simulate) {
        if (request == null || request.isEmpty() || !fluid.isFluidEqual(request)) return FluidStack.EMPTY;
        return drain(request.getAmount(), simulate);
    }

    /**
     * Calculates a bounded move, then commits both ends using prebuilt stacks.
     * A simulation, self transfer, incompatible fluid or full/unavailable amount mutates neither end.
     */
    public int transferTo(WormTank target, int max, boolean simulate) {
        if (target == null || target == this || max <= 0 || fluid.isEmpty()) return 0;
        int moved = Math.min(max, Math.min(amount(), target.roomFor(fluid)));
        if (moved <= 0 || simulate) return moved;
        FluidStack nextSource = remainingAfter(moved);
        FluidStack nextTarget = new FluidStack(fluid, target.amount() + moved);
        fluid = nextSource;
        target.fluid = nextTarget;
        return moved;
    }

    /**
     * Exchanges exactly one plain, vanilla water/lava bucket with the main-hand slot.
     * Uses the same exchange in creative and survival; no partial buckets, drops or results
     * elsewhere in the inventory. Unknown containers and additional item/fluid state are refused.
     */
    public boolean bucket(ServerPlayer player, boolean intoTank) {
        if (player == null || !player.serverLevel().getServer().isSameThread()) return false;
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        if (slot < 0 || slot >= Inventory.getSelectionSize()) return false;
        ItemStack held = inventory.getItem(slot);
        if (held.getCount() != 1 || held.getTag() != null) return false;

        FluidStack nextTank;
        ItemStack replacement;
        if (intoTank) {
            Fluid source = held.is(Items.WATER_BUCKET) ? Fluids.WATER
                    : held.is(Items.LAVA_BUCKET) ? Fluids.LAVA : Fluids.EMPTY;
            if (source == Fluids.EMPTY) return false;
            FluidStack oneBucket = new FluidStack(source, BUCKET);
            if (fill(oneBucket, true) != BUCKET) return false;
            nextTank = new FluidStack(oneBucket, amount() + BUCKET);
            replacement = new ItemStack(Items.BUCKET);
        } else {
            if (!held.is(Items.BUCKET) || amount() < BUCKET || fluid.hasTag()) return false;
            Fluid source = fluid.getFluid();
            Item filled = source == Fluids.WATER ? Items.WATER_BUCKET
                    : source == Fluids.LAVA ? Items.LAVA_BUCKET : Items.AIR;
            if (filled == Items.AIR) return false;
            nextTank = remainingAfter(BUCKET);
            replacement = new ItemStack(filled);
        }

        // Same slot on the server thread. Both next states were built before either commit;
        // Inventory#setItem is a direct slot replacement, not an item-use or equipment event.
        inventory.setItem(slot, replacement);
        fluid = nextTank;
        inventory.setChanged();
        return true;
    }

    /** Returns new storage NBT without exposing the contained mutable fluid NBT. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Version", DATA_VERSION);
        if (fluid.isEmpty()) tag.putInt("Amount", 0);
        else fluid.copy().writeToNBT(tag);
        return tag;
    }

    /**
     * Parses this buffer's explicit data version. Rejects invalid data rather than replacing it
     * with an empty tank; the ledger can keep the original entry for recovery.
     */
    public static WormTank read(CompoundTag tag) {
        if (tag == null || !tag.contains("Version", Tag.TAG_INT) || tag.getInt("Version") != DATA_VERSION
                || !tag.contains("Amount", Tag.TAG_INT)) {
            throw new IllegalArgumentException("Missing or unsupported worm tank data");
        }
        int amount = tag.getInt("Amount");
        if (amount < 0 || amount > CAPACITY) throw new IllegalArgumentException("Invalid worm tank amount");
        WormTank tank = new WormTank();
        if (amount == 0) {
            if (tag.contains("FluidName") || tag.contains("Tag")) {
                throw new IllegalArgumentException("Empty worm tank must not contain a fluid");
            }
            return tank;
        }
        if (!tag.contains("FluidName", Tag.TAG_STRING) || (tag.contains("Tag") && !tag.contains("Tag", Tag.TAG_COMPOUND))) {
            throw new IllegalArgumentException("Missing or malformed worm tank fluid");
        }
        ResourceLocation key = ResourceLocation.tryParse(tag.getString("FluidName"));
        if (key == null || !ForgeRegistries.FLUIDS.containsKey(key)) {
            throw new IllegalArgumentException("Unknown worm tank fluid");
        }
        Fluid material = ForgeRegistries.FLUIDS.getValue(key);
        if (material == null || material == Fluids.EMPTY) {
            throw new IllegalArgumentException("Nonempty worm tank has no usable fluid");
        }
        CompoundTag data = tag.contains("Tag") ? tag.getCompound("Tag") : null;
        tank.fluid = new FluidStack(material, amount, data);
        return tank;
    }

    private int roomFor(FluidStack offered) {
        return fluid.isEmpty() || fluid.isFluidEqual(offered) ? CAPACITY - amount() : 0;
    }

    private FluidStack remainingAfter(int taken) {
        int remaining = amount() - taken;
        return remaining == 0 ? FluidStack.EMPTY : new FluidStack(fluid, remaining);
    }
}
