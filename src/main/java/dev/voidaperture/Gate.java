package dev.voidaperture;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static dev.voidaperture.VoidAperture.*;

final class Gate {
    private record Trace(Vec3 last, long tick, long cooldown, Surface exit) {}
    private final Map<ServerPlayer, Trace> traces = new WeakHashMap<>();
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.FEET, EquipmentSlot.LEGS,
            EquipmentSlot.CHEST, EquipmentSlot.HEAD};

    static void note(ServerPlayer p, String message) {
        p.displayClientMessage(Component.literal(message), true);
    }

    static int sample(ServerPlayer p, Rules.Roll roll) {
        ServerLevel l = p.serverLevel();
        Surface s = Surface.aim(p);
        if (l.dimension() != Level.OVERWORLD || s == null || s.face().getAxis().isVertical()) {
            note(p, "主世界：对准两格高实墙下半格的侧面");
            return 0;
        }
        var data = ApertureManager.get(l);
        if (data.locked()) { note(p, "锚点数据已锁定，请检查存档"); return 0; }
        if (!usable(l, data, s)) {
            note(p, "入口需要空闲的两格立面，前方两格应有安全地面和净空");
            return 0;
        }
        Surface first = data.samples.remove(p.getUUID());
        if (first == null) {
            data.samples.put(p.getUUID(), s);
            note(p, "已选 A，瞄准另一面墙后重复命令（第二次决定掉落模式）");
            return 1;
        }
        if (first.pos().distSqr(s.pos()) < 16 || !usable(l, data, first)) {
            note(p, "A 失效、已卸载或间距不足 4 格，请重选");
            return 0;
        }
        Anchor a = Anchor.create(l, first, null, roll), b = Anchor.create(l, s, null, roll);
        data.add(a);
        data.add(b);
        data.connect(a, b);
        note(p, "入口已配对 · " + roll + " · 走向墙面触发");
        return 1;
    }
    static boolean usable(ServerLevel level, ApertureManager data, Surface wall) {
        return data.at(wall) == null && data.at(wall.upper()) == null &&
                wall.complete(level) && wall.upper().complete(level) && safe(level, wall);
    }

    static boolean safe(ServerLevel level, Surface s) {
        for (int distance = 1; distance <= 2; distance++) {
            BlockPos feet = s.pos().relative(s.face(), distance);
            if (!new Surface(feet, s.face()).loaded(level) || !level.getWorldBorder().isWithinBounds(feet)
                    || level.isOutsideBuildHeight(feet.above()) || level.isOutsideBuildHeight(feet.below())) return false;
            var floor = level.getBlockState(feet.below());
            if (!floor.isFaceSturdy(level, feet.below(), Direction.UP) || !floor.getFluidState().isEmpty() ||
                    floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE) ||
                    floor.is(Blocks.SOUL_CAMPFIRE) || !level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above()))
                return false;
        }
        return true;
    }

    /** A missing wall no longer stops a sprint at 0.3. Test the segment at the trigger plane. */
    static boolean crossed(Surface s, Vec3 last, Vec3 now) {
        Vec3 forward = Vec3.atLowerCornerOf(s.face().getNormal());
        Vec3 center = Vec3.atBottomCenterOf(s.pos()).add(forward.scale(0.5));
        double from = last.subtract(center).dot(forward), to = now.subtract(center).dot(forward);
        if (from <= 0.42 || to > 0.42) return false;
        Vec3 v = last.lerp(now, (from - 0.42) / (from - to)).subtract(center);
        return Math.abs(v.y) < 0.55 && Math.abs(v.x * forward.z - v.z * forward.x) < 0.49;
    }

    void tick(ServerPlayer p, ApertureManager data) {
        var l = p.serverLevel();
        long time = l.getGameTime();
        Trace prev = traces.get(p);
        Vec3 now = p.position();
        if (prev == null || time != prev.tick + 1 || !p.isAlive() || p.isSpectator() || p.isPassenger() || p.isVehicle()) {
            traces.put(p, new Trace(now, time, 0, null));
            return;
        }
        Surface exit = prev.exit;
        if (exit != null && now.distanceToSqr(Vec3.atBottomCenterOf(exit.pos().relative(exit.face()))) > 1.21)
            exit = null;
        Trace next = new Trace(now, time, prev.cooldown, exit);
        traces.put(p, next);
        if (now.equals(prev.last) || now.distanceToSqr(prev.last) > 4 || time < prev.cooldown) return;
        data.near(p.blockPosition(), 1, a -> {
            if (traces.get(p) != next || !a.natural() || a.wall.equals(next.exit) ||
                    !crossed(a.wall, prev.last, now) || !data.ready(l, a) || !l.mayInteract(p, a.wall.pos())) return;
            Anchor b = data.peer(a);
            if (b == null) return;
            if (armored(p)) {
                // Vanilla spawn protection and border checks do not acquire chunk tickets.
                if (!p.mayBuild() || !l.mayInteract(p, a.wall.pos().above()) ||
                        !l.mayInteract(p, b.wall.pos()) || !l.mayInteract(p, b.wall.pos().above())) {
                    note(p, "有一端受保护，不能崩解"); return;
                }
                if (b.wall.loaded(l) && !data.ready(l, b)) { note(p, "另一端暂不可用"); return; }
                if (data.consume(a)) {
                    traces.put(p, new Trace(now, time, time + Rules.COOLDOWN, null));
                    collapse(l, p, a);
                }
                return;
            }
            if (!data.ready(l, b)) { note(p, "出口未加载或已失效"); return; }
            if (!safe(l, b.wall)) { note(p, "出口落点不安全"); return; }
            if (!l.mayInteract(p, b.wall.pos())) { note(p, "出口受保护"); return; }
            Vec3 to = Vec3.atBottomCenterOf(b.wall.pos().relative(b.wall.face(), 2));
            AABB bounds = p.getBoundingBox().move(to.subtract(now));
            if (!l.getEntities(p, bounds, e -> e.isAlive() && e.isPickable()).isEmpty()) {
                note(p, "出口被占用");
                return;
            }
            p.teleportTo(l, to.x, to.y, to.z, b.wall.face().toYRot(), 0);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            traces.put(p, new Trace(to, time, time + Rules.COOLDOWN, b.wall));
            note(p, "已通过 · 先往前走一步，2 秒后可返回");
            LOG.info("transit {} {} -> {} tick={}", a.link, a.id, b.id, time);
        });
    }

    static boolean armored(ServerPlayer p) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = p.getItemBySlot(slot);
            if (!(stack.getItem() instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot ||
                    !Rules.qualifies(slot.getIndex(), armor.getDefense(), armor.getToughness())) return false;
        }
        return true;
    }

    static void collapse(ServerLevel level, ServerPlayer player, Anchor a) {
        int stable = Rules.shards(a.roll, level.random.nextInt(100), level.random.nextInt(6));
        Vec3 pos = Vec3.atBottomCenterOf(a.wall.pos().relative(a.wall.face())).add(0, 0.4, 0);
        for (EquipmentSlot slot : SLOTS) {
            ItemStack gear = player.getItemBySlot(slot);
            int damage = gear.getDamageValue() + Rules.WEAR;
            if (damage >= gear.getMaxDamage()) {
                player.broadcastBreakEvent(slot);
                player.setItemSlot(slot, ItemStack.EMPTY);
            } else gear.setDamageValue(damage);
        }
        player.setHealth(player.getHealth() - Rules.HEALTH);
        if (player.getHealth() <= 0) player.die(level.damageSources().magic());
        // A rejected spawn is not a reason to replay the job. Only rejected
        // shares enter the surviving player's private one-shot recovery ledger.
        Anchor rejected = Anchor.failedDrops(a, player.getUUID());
        if (stable > 0) drop(level, pos, STABLE.get(), stable, rejected);
        drop(level, pos, ASSIMILATED.get(), 2, rejected);
        if (!rejected.buffer.isEmpty()) {
            ApertureManager data = ApertureManager.get(level);
            data.recovery.put(rejected.id, rejected);
            data.setDirty();
            player.sendSystemMessage(Component.literal("部分掉落被拒绝，请领取：/va recover " + rejected.id));
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, pos.x, pos.y, pos.z, 30, 0.25, 0.45, 0.25, 0.05);
        level.playSound(null, a.wall.pos(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.BLOCKS, 1f, 0.6f);
        note(player, "四件护甲达标：空洞崩解 · 生命 −6 · 各件耐久 −32");
        LOG.info("collapse job={} dim={} at={} A={} B={} stable={} assimilated=2 tick={}", a.link,
                level.dimension().location(), a.wall, a.id, a.peer, stable, level.getGameTime());
    }

    private static void drop(ServerLevel l, Vec3 pos, Item item, int count, Anchor rejected) {
        var drop = new ItemEntity(l, pos.x, pos.y, pos.z, new ItemStack(item, count));
        drop.setDefaultPickUpDelay();
        if (!l.addFreshEntity(drop)) {
            rejected.buffer.addItem(new ItemStack(item, count));
            LOG.warn("Rejected material spawn {} x{} at {}, recovery={}", item, count, pos, rejected.id);
        }
    }
}
