package dev.voidaperture;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Dedicated vanilla-smithing-table interaction. Vanilla's template decrement is unconditional;
 * own the result-take boundary instead of refunding a material after the transaction.
 */
final class CrystalMenu extends SmithingMenu {
    CrystalMenu(int id, Inventory inv) { this(id, inv, ContainerLevelAccess.NULL); }
    CrystalMenu(int id, Inventory inv, ContainerLevelAccess access) { super(id, inv, access); }
    @Override public MenuType<?> getType() { return VoidAperture.SMITHING.get(); }

    static boolean chest(ItemStack item) {
        return item.is(Items.CHEST) && !item.hasTag() && !item.serializeNBT().contains("ForgeCaps");
    }
    private static boolean shard(ItemStack item) { return item.is(VoidAperture.STABLE.get()); }

    @Override protected ItemCombinerMenuSlotDefinition createInputSlotDefinitions() {
        return ItemCombinerMenuSlotDefinition.create()
                .withSlot(0, 8, 48, CrystalItem::valid)
                .withSlot(1, 26, 48, CrystalMenu::chest)
                .withSlot(2, 44, 48, CrystalMenu::shard)
                .withResultSlot(3, 98, 48).build();
    }
    @Override public boolean canMoveIntoInputSlots(ItemStack stack) {
        return CrystalItem.valid(stack) || chest(stack) || shard(stack);
    }
    @Override public int getSlotToQuickMoveTo(ItemStack stack) {
        return CrystalItem.valid(stack) ? 0 : chest(stack) ? 1 : 2;
    }
    private boolean matches() {
        return CrystalItem.valid(inputSlots.getItem(0)) && chest(inputSlots.getItem(1)) && shard(inputSlots.getItem(2));
    }
    @Override public void createResult() {
        resultSlots.setItem(0, matches() ? new ItemStack(VoidAperture.PORTABLE.get()) : ItemStack.EMPTY);
    }
    @Override public boolean stillValid(Player p) {
        return p.isAlive() && !p.isSpectator() && access.evaluate((level, pos) ->
                level == p.level() && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= 25
                && level.mayInteract(p, pos) && isValidBlock(level.getBlockState(pos)), true);
    }
    @Override protected boolean mayPickup(Player player, boolean has) { return has && matches() && stillValid(player); }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index == 3 && !mayPickup(player, getSlot(3).hasItem())) return ItemStack.EMPTY;
        return super.quickMoveStack(player, index);
    }
    @Override protected void onTake(Player p, ItemStack result) {
        // Shift-click has already moved the result, so result.getCount() may be 0 here.
        ItemStack template = inputSlots.getItem(0);
        ItemStack next = CrystalItem.charge(template);
        if (!p.level().isClientSide) VoidAperture.LOG.info("smith used={}/{}", CrystalItem.used(template) + 1, CrystalItem.quota(template));
        inputSlots.removeItem(1, 1);
        inputSlots.removeItem(2, 1);
        inputSlots.setItem(0, next);
        createResult();
        access.execute((level, pos) -> level.levelEvent(1044, pos, 0));
    }
}
