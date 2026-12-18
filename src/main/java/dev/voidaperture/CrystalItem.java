package dev.voidaperture;

import java.util.List;
import java.util.Map;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VoidAperture.ID)
public final class CrystalItem extends Item {
    private static final String USES = "ApertureUses";
    CrystalItem() { super(new Item.Properties().stacksTo(1)); }

    static int used(ItemStack stack) { return stack.hasTag() ? stack.getTag().getInt(USES) : 0; }
    static int quota(ItemStack stack) {
        var ench = EnchantmentHelper.getEnchantments(stack);
        if (stack.hasTag() && stack.getTag().contains("Enchantments") &&
                (!stack.getTag().contains("Enchantments", Tag.TAG_LIST) ||
                stack.getEnchantmentTags().size() != ench.size())) return 0;
        if (!ench.keySet().stream().allMatch(e -> e == Enchantments.UNBREAKING)) return 0;
        return Rules.quota(ench.getOrDefault(Enchantments.UNBREAKING, 0));
    }
    static boolean valid(ItemStack stack) {
        return stack.is(VoidAperture.CRYSTAL.get()) && stack.getCount() == 1
                && (!stack.hasTag() || !stack.getTag().contains(USES) || stack.getTag().contains(USES, Tag.TAG_INT))
                && used(stack) >= 0 && used(stack) < quota(stack);
    }
    static ItemStack charge(ItemStack stack) {
        if (!valid(stack)) throw new IllegalStateException("Invalid crystal");
        int next = used(stack) + 1;
        if (next >= quota(stack)) return ItemStack.EMPTY;
        ItemStack result = stack.copy();
        result.getOrCreateTag().putInt(USES, next);
        return result;
    }
    @Override public boolean isEnchantable(ItemStack stack) { return valid(stack) && !stack.isEnchanted(); }
    @Override public int getEnchantmentValue() { return 12; }
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment e) {
        return e == Enchantments.UNBREAKING;
    }
    @Override public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return validBook(book);
    }
    static boolean validBook(ItemStack book) {
        if (!book.is(Items.ENCHANTED_BOOK)) return false;
        var ench = EnchantmentHelper.getEnchantments(book);
        int level = ench.getOrDefault(Enchantments.UNBREAKING, 0);
        return EnchantedBookItem.getEnchantments(book).size() == 1 && ench.size() == 1 && level >= 1 && level <= 3;
    }
    @SubscribeEvent public static void anvil(AnvilUpdateEvent e) {
        var left = e.getLeft();
        var right = e.getRight();
        if (right.is(VoidAperture.CRYSTAL.get())) { reject(e); return; }
        if (!left.is(VoidAperture.CRYSTAL.get())) return;
        // Vanilla handles a plain rename by copying the original stack, including our usage counter.
        if (valid(left) && right.isEmpty()) return;
        if (!valid(left) || !validBook(right)) { reject(e); return; }
        int prior = EnchantmentHelper.getEnchantments(left).getOrDefault(Enchantments.UNBREAKING, 0);
        int add = EnchantmentHelper.getEnchantments(right).get(Enchantments.UNBREAKING);
        int level = prior == add ? prior + 1 : add;
        if (level <= prior || level > 3) { reject(e); return; }
        ItemStack out = left.copy();
        EnchantmentHelper.setEnchantments(Map.of(Enchantments.UNBREAKING, level), out);
        e.setOutput(out);
        e.setCost(2 * level);
        e.setMaterialCost(1);
    }
    private static void reject(AnvilUpdateEvent e) {
        // Forge 47.4.28 returns early on cancellation WITHOUT invalidating a previous preview.
        if (e.getPlayer().containerMenu instanceof AnvilMenu menu &&
                menu.getSlot(0).getItem() == e.getLeft() && menu.getSlot(1).getItem() == e.getRight()) {
            menu.getSlot(2).set(ItemStack.EMPTY);
            menu.setMaximumCost(0);
        }
        e.setCanceled(true);
    }
    @SubscribeEvent public static void grind(GrindstoneEvent.OnPlaceItem e) {
        if (e.getTopItem().is(VoidAperture.CRYSTAL.get()) || e.getBottomItem().is(VoidAperture.CRYSTAL.get()))
            e.setCanceled(true);
    }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("已用 " + used(stack) + " / " + quota(stack) + " · 仅耐久 I–III"));
        tooltip.add(Component.literal("手持右击锻造台：晶 + 无自定义数据的普通空箱 + 稳定碎片"));
    }
}
