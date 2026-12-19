package dev.voidaperture;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** No special exemption in Gate: base toughness itself keeps this helmet below the threshold. */
final class GogglesItem extends ArmorItem {
    private enum Lens implements ArmorMaterial {
        INSTANCE;
        @Override public int getDurabilityForType(Type type) { return 420; }
        @Override public int getDefenseForType(Type type) { return 3; }
        @Override public int getEnchantmentValue() { return 10; }
        @Override public SoundEvent getEquipSound() { return SoundEvents.ARMOR_EQUIP_DIAMOND; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
        @Override public String getName() { return VoidAperture.ID + ":goggles"; }
        @Override public float getToughness() { return 2.5f; }
        @Override public float getKnockbackResistance() { return 0; }
    }
    GogglesItem() { super(Lens.INSTANCE, Type.HELMET, new Item.Properties()); }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("hint.void_aperture.goggles"));
    }

    private static Anchor target(ServerPlayer p, ApertureManager data) {
        var level = p.serverLevel();
        var hit = p.pick(Math.min(5, p.getBlockReach()), 1, false);
        var eye = p.getEyePosition();
        class Selection {
            double distance = Double.POSITIVE_INFINITY;
            Anchor best;
            void visit(Anchor a) {
                if (!a.natural() || !a.wall.loaded(level)) return;
                double t = a.wall.naturalHit(eye, hit.getLocation());
                if (t < distance) { distance = t; best = a; }
            }
        }
        if (level.dimension() == Level.OVERWORLD) {
            var selection = new Selection();
            data.near(p.blockPosition(), 1, selection::visit);
            if (selection.best != null) return selection.best;
        }
        if (!(hit instanceof BlockHitResult b) || b.getType() != HitResult.Type.BLOCK
                || !level.mayInteract(p,b.getBlockPos())) return null;
        return data.at(new Surface(b.getBlockPos(), b.getDirection()));
    }

    /** Inspect the nearest visible aperture without loading its destination. */
    static void inspect(ServerPlayer p, ApertureManager data) {
        if (!p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu || data.locked()) return;
        boolean wearing = p.getItemBySlot(EquipmentSlot.HEAD).is(VoidAperture.GOGGLES.get());
        if (!wearing && p.level().dimension() != Level.OVERWORLD) return;
        var l = p.serverLevel();
        Anchor a = target(p,data);
        if (a == null || !data.ready(l, a)) return;
        if (!a.natural()) {
            if (wearing && p.getUUID().equals(a.owner))
                Gate.note(p, "窥 · " + (a.worm()?"虫洞":a.mode.label) + " · " + Controls.LABELS[Controls.state(l, data, a)] + " · 空手右击管理");
            return;
        }
        if (!l.mayInteract(p, a.wall.pos()) || !l.mayInteract(p, a.wall.pos().above())) return;
        Anchor b = data.peer(a);
        if (b == null || b.wall.loaded(l) && !data.ready(l, b)) return;
        if (Gate.armored(p)) {
            boolean allowed = p.mayBuild() && l.mayInteract(p, b.wall.pos()) && l.mayInteract(p, b.wall.pos().above());
            Gate.note(p, allowed ? "崩解：两端永久消失 · 生命 −6 · 每件耐久 −32" : "受保护：不能崩解");
            return;
        }
        String state = !b.wall.loaded(l) ? "出口未加载" :
                !l.mayInteract(p, b.wall.pos()) ? "出口受保护" :
                !Gate.safe(l, b.wall) ? "落点不安全" : "穿过：前往另一端";
        Gate.note(p, wearing ? "窥 · 不会崩解 · " + state : state);
    }
}
