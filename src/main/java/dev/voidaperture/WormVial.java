package dev.voidaperture;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

/**
 * Whole-balance recovery for one owner: a clean vial can move the exact 1..4000 mB native
 * balance from one tank to one hand slot; a sealed vial can return it to a valid local tank.
 * The caller must validate the live/recovery node, dimension, reach as appropriate and its owner,
 * then register/retire the receipt and mark the ledger dirty on a positive result. Only the server
 * logic thread may commit. The caller must supply an unused receipt on claim and the current
 * registered receipt record on deposit. An inspected item alone does not authorize a deposit.
 */
public final class WormVial {
    private static final int VERSION = 1;
    public record Sample(UUID owner, UUID receipt, Fluid fluid, int amount) {}
    private WormVial() {}

    /**
     * Converts the entire remaining supported liquid into one vial. No partial claim, dropping
     * or inventory spillover. Existing sealed, stacked or tagged vials are not empty containers.
     */
    public static int claim(ServerPlayer player, UUID legalOwner, WormTank tank, Item vialItem, UUID newReceipt) {
        if (newReceipt == null || tank == null || vialItem == null || !legal(player, legalOwner)) return 0;
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        if (!validSlot(slot)) return 0;
        ItemStack held = inventory.getItem(slot);
        if (!held.is(vialItem) || held.getCount() != 1 || held.getTag() != null
                || held.serializeNBT().contains("ForgeCaps")) return 0;
        FluidStack preview = tank.drain(WormTank.CAPACITY, true);
        Fluid material = preview.getFluid();
        int amount = preview.getAmount();
        if (amount <= 0 || preview.hasTag() || !supported(material)) return 0;

        // Construct the new container before committing either balance. All state is local,
        // single-threaded and non-callback; Inventory#setItem replaces only this hotbar slot.
        ItemStack sealed = new ItemStack(vialItem);
        CompoundTag data = sealed.getOrCreateTag();
        data.putInt("Version", VERSION);
        data.putUUID("Owner", legalOwner);
        data.putUUID("Receipt", newReceipt);
        data.putString("Fluid", material == Fluids.WATER ? "minecraft:water" : "minecraft:lava");
        data.putInt("Amount", amount);
        tank.drain(amount, false);
        inventory.setItem(slot, sealed);
        inventory.setChanged();
        return amount;
    }

    /**
     * Returns the entire contents to a selected legal tank and replaces the vial with a clean
     * empty vial. Incompatible or insufficient space leaves the sealed contents intact.
     */
    public static int deposit(ServerPlayer player, UUID legalOwner, WormTank tank, Item vialItem, Sample registered) {
        if (registered == null || tank == null || vialItem == null || !legal(player, legalOwner)) return 0;
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        if (!validSlot(slot)) return 0;
        Sample sample = inspect(inventory.getItem(slot), vialItem);
        if (sample == null || !sample.equals(registered) || !legalOwner.equals(sample.owner())) return 0;
        FluidStack offered = new FluidStack(sample.fluid(), sample.amount());
        if (tank.fill(offered, true) != sample.amount()) return 0;

        ItemStack empty = new ItemStack(vialItem);
        tank.fill(offered, false);
        inventory.setItem(slot, empty);
        inventory.setChanged();
        return sample.amount();
    }

    /** Read-only strict decode for display and deposit; null means empty, unsupported or malformed. */
    public static Sample inspect(ItemStack stack, Item vialItem) {
        if (stack == null || vialItem == null || !stack.is(vialItem) || stack.getCount() != 1
                || stack.serializeNBT().contains("ForgeCaps")) return null;
        CompoundTag data = stack.getTag();
        if (data == null || data.getAllKeys().size() != 5
                || !data.contains("Version", Tag.TAG_INT) || data.getInt("Version") != VERSION
                || !data.contains("Owner", Tag.TAG_INT_ARRAY) || data.getIntArray("Owner").length != 4
                || !data.contains("Receipt", Tag.TAG_INT_ARRAY) || data.getIntArray("Receipt").length != 4
                || !data.contains("Fluid", Tag.TAG_STRING) || !data.contains("Amount", Tag.TAG_INT)) return null;
        int amount = data.getInt("Amount");
        if (amount <= 0 || amount > WormTank.CAPACITY) return null;
        Fluid material = switch (data.getString("Fluid")) {
            case "minecraft:water" -> Fluids.WATER;
            case "minecraft:lava" -> Fluids.LAVA;
            default -> Fluids.EMPTY;
        };
        if (!supported(material)) return null;
        return new Sample(data.getUUID("Owner"), data.getUUID("Receipt"), material, amount);
    }

    private static boolean legal(ServerPlayer player, UUID owner) {
        return player != null && owner != null && owner.equals(player.getUUID())
                && player.serverLevel().getServer().isSameThread()
                && player.isAlive() && !player.isSpectator() && player.mayBuild();
    }

    private static boolean validSlot(int slot) { return slot >= 0 && slot < Inventory.getSelectionSize(); }
    private static boolean supported(Fluid fluid) { return fluid == Fluids.WATER || fluid == Fluids.LAVA; }
}
