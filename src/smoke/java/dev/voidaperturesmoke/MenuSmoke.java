package dev.voidaperturesmoke;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Opt-in black-box tests. Does not link against any internal game mod class. */
@Mod("va_smoke")
public class MenuSmoke {
    public MenuSmoke() {
        if (Boolean.getBoolean("va.disposableMenuSmoke")) MinecraftForge.EVENT_BUS.addListener(this::started);
    }
    private static Item item(String path) {
        Item result = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("void_aperture", path));
        if (result == null || result == Items.AIR) throw new AssertionError("Missing item " + path);
        return result;
    }
    private int count;
    private void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        count++;
    }
    private void started(ServerStartedEvent e) {
        var level = e.getServer().overworld();
        var pos = level.getSharedSpawnPos().above(16);
        if (!level.isEmptyBlock(pos)) {
            LogUtils.getLogger().error("VA-SMOKE FAIL: need an empty test position {}", pos);
            return;
        }
        try {
            var p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "VA_MenuSmoke"));
            p.setGameMode(GameType.SURVIVAL);
            p.moveTo(pos.getX() + .5, pos.getY() - 1, pos.getZ() - 2.5, 0, 0);
            level.setBlockAndUpdate(pos, Blocks.SMITHING_TABLE.defaultBlockState());
            for (int i = 0; i < 4; i++) smith(level, pos, p, i);
            anvil(p);
            if (!Boolean.getBoolean("va.baseline")) recipes(level, pos, p);
            LogUtils.getLogger().info("VA-SMOKE PASS {} checks", count);
        } catch (Throwable t) {
            LogUtils.getLogger().error("VA-SMOKE FAIL after " + count + " checks", t);
        } finally {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }
    private AbstractContainerMenu open(FakePlayer p, BlockPos pos, ItemStack crystal) {
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, crystal);
        var hit = (BlockHitResult) p.pick(4.5, 1, false);
        check(pos.equals(hit.getBlockPos()), "test bench in view");
        var click = new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, pos, hit);
        MinecraftForge.EVENT_BUS.post(click);
        var m = p.containerMenu;
        check(click.isCanceled() && m instanceof SmithingMenu && m.getType() != MenuType.SMITHING, "crystal right click");
        m.clicked(31, 0, ClickType.QUICK_MOVE, p);
        check(m.getSlot(0).getItem().is(item("crystal")), "shift crystal");
        return m;
    }
    private void smith(ServerLevel level, BlockPos pos, FakePlayer p, int tier) {
        int n = (tier + 1) * 6;
        var shard = item("stable_shard");
        var portable = item("portable_aperture");
        ItemStack crystal = new ItemStack(item("crystal"));
        if (tier > 0) crystal.enchant(Enchantments.UNBREAKING, tier);
        var m = open(p, pos, crystal);
        ItemStack cargo = new ItemStack(Items.CHEST);
        cargo.getOrCreateTag().put("BlockEntityTag", new CompoundTag());
        check(!m.getSlot(1).mayPlace(cargo), "block entity data forbidden");
        check(!m.getSlot(1).mayPlace(new ItemStack(Items.CHEST).setHoverName(Component.literal("No"))), "name forbidden");
        check(!m.getSlot(1).mayPlace(new ItemStack(Items.TRAPPED_CHEST)), "unsupported chest");
        check(m.getSlot(1).mayPlace(new ItemStack(Items.CHEST)), "regular chest");
        m.getSlot(1).set(new ItemStack(Items.CHEST, n + 1));
        m.getSlot(2).set(new ItemStack(shard, n + 1));
        check(m.getSlot(3).getItem().is(portable) && !m.getSlot(0).getItem().getOrCreateTag().contains("ApertureUses"), "preview");
        p.closeContainer();
        var inv = p.getInventory();
        check(inv.countItem(item("crystal")) == 1 && inv.countItem(shard) == n + 1 &&
              inv.countItem(Items.CHEST) == n + 1 && inv.countItem(portable) == 0, "cancel, no charge");
        var returned = inv.items.stream().filter(s -> s.is(item("crystal"))).findFirst().orElseThrow();
        check(!returned.getOrCreateTag().contains("ApertureUses"), "returned uses");
        m = open(p, pos, returned);
        m.getSlot(1).set(new ItemStack(Items.CHEST, n + 1));
        m.getSlot(2).set(new ItemStack(shard, n + 1));
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE, 64));
        m.clicked(3, 0, ClickType.QUICK_MOVE, p);
        check(m.getSlot(1).getItem().getCount() == n + 1 && m.getSlot(2).getItem().getCount() == n + 1
                && !m.getSlot(0).getItem().getOrCreateTag().contains("ApertureUses"), "full inventory");
        inv.clearContent();
        m.clicked(3, 0, ClickType.PICKUP, p);
        check(m.getCarried().is(portable) && m.getCarried().getCount() == 1
              && m.getSlot(0).getItem().getOrCreateTag().getInt("ApertureUses") == 1
              && m.getSlot(1).getItem().getCount() == n && m.getSlot(2).getItem().getCount() == n, "single take");
        m.clicked(31, 0, ClickType.PICKUP, p);
        m.clicked(3, 0, ClickType.QUICK_MOVE, p);
        m.clicked(3, 0, ClickType.QUICK_MOVE, p);
        check(!m.getSlot(0).hasItem() && !m.getSlot(3).hasItem() && inv.countItem(portable) == n
                && m.getSlot(1).getItem().getCount() == 1 && m.getSlot(2).getItem().getCount() == 1, "batch end " + tier);
        LogUtils.getLogger().info("VA-SMOKE tier={} cancel/full=0 single=1 batch={} total={} crystal gone, 1 chest + 1 shard remain",
                tier, n - 1, inv.countItem(portable));
        p.closeContainer();
    }
    private void anvil(FakePlayer p) {
        var original = new ItemStack(item("crystal"));
        original.getOrCreateTag().putInt("ApertureUses", 5);
        var m = new AnvilMenu(100, p.getInventory());
        p.containerMenu = m;
        m.getSlot(0).set(original);
        m.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.UNBREAKING, 2)));
        var upgraded = m.getSlot(2).getItem();
        check(upgraded.is(item("crystal")) && upgraded.getTag().getInt("ApertureUses") == 5
                && upgraded.getEnchantmentLevel(Enchantments.UNBREAKING) == 2, "upgrade");
        m.getSlot(1).set(ItemStack.EMPTY);
        check(!m.getSlot(2).hasItem(), "withdraw book must invalidate old output");
        m.setItemName("Named Crystal");
        check(m.getSlot(2).getItem().hasCustomHoverName() &&
                m.getSlot(2).getItem().getTag().getInt("ApertureUses") == 5, "rename preserves uses");
        m.getSlot(1).set(new ItemStack(item("crystal")));
        check(!m.getSlot(2).hasItem(), "no merge");
        m.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.MENDING, 1)));
        check(!m.getSlot(2).hasItem(), "no mending");
        GrindstoneMenu grind = new GrindstoneMenu(101, p.getInventory());
        grind.getSlot(0).set(upgraded);
        check(!grind.getSlot(2).hasItem(), "no grind");
        p.containerMenu = p.inventoryMenu;
        LogUtils.getLogger().info("VA-SMOKE anvil and grindstone checks passed");
    }
    private void recipes(ServerLevel l, BlockPos pos, FakePlayer p) {
        var shard = item("stable_shard");
        craft(l, pos, p, item("crystal"), Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, shard);
        craft(l, pos, p, item("anchor_key"), Items.REDSTONE, Items.IRON_INGOT, Items.SHEARS, Items.IRON_INGOT);
        var goggles = craft(l, pos, p, item("goggles"),
                shard, Items.NETHERITE_INGOT, shard, Items.GLASS_PANE, Items.SLIME_BALL, Items.GLASS_PANE, shard, Items.DIAMOND, shard);
        check(goggles.getItem() instanceof ArmorItem a && a.getEquipmentSlot() == EquipmentSlot.HEAD
                && a.getToughness() == 2.5f && a.getDefense() == 3 && goggles.getMaxDamage() == 420, "goggles armor");
        LogUtils.getLogger().info("VA-SMOKE crafting results and actual armor 3/2.5/420 passed");
    }
    private ItemStack craft(ServerLevel l, BlockPos pos, FakePlayer p, Item result, Item... inputs) {
        l.setBlockAndUpdate(pos, Blocks.CRAFTING_TABLE.defaultBlockState());
        var m = new CraftingMenu(102, p.getInventory(), ContainerLevelAccess.create(l, pos));
        p.containerMenu = m;
        for (int i = 0; i < inputs.length; i++) m.getSlot(i + 1).set(new ItemStack(inputs[i]));
        check(m.getSlot(0).getItem().is(result), "recipe preview " + result);
        m.clicked(0, 0, ClickType.PICKUP, p);
        check(m.getCarried().is(result) && m.getCarried().getCount() == 1, "recipe pickup");
        for (int i = 0; i < 10; i++) check(!m.getSlot(i).hasItem(), "recipe paid");
        p.containerMenu = p.inventoryMenu;
        return m.getCarried();
    }
}
