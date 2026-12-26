package dev.voidaperture;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;

import static dev.voidaperture.VoidAperture.*;
import static net.minecraft.commands.Commands.*;

final class Controls {
    static final String[] LABELS = {"未配对", "发送中", "接收中", "已暂停", "连接失效", "对端未加载", "对端满仓"};
    static final String[] TEXTURES = {"idle", "linked", "linked", "paused", "broken", "paused", "paused"};

    static int state(ServerLevel l, ApertureManager data, Anchor a) {
        if (a.broken || !data.live(a)) return 4;
        if (a.worm()) return Wormholes.state(l,a);
        if (a.peer == null) return 0;
        if (a.paused) return 3;
        Anchor b = data.peer(a);
        if (b == null) return 4;
        if (!b.wall.loaded(l)) return 5;
        if (a.mode.freight() && a.source && !a.buffer.isEmpty()) {
            for (int i = 0; i < 9; i++) {
                ItemStack src = a.buffer.getItem(i);
                if (!src.isEmpty() && b.buffer.canAddItem(src)) return 1;
            }
            return 6;
        }
        return a.source ? 1 : 2;
    }

    static void register(LiteralArgumentBuilder<CommandSourceStack> va) {
        for (String op : List.of("open", "link", "pause", "resume", "unlink", "status", "mode"))
            va.then(literal(op).executes(c -> {
                var p = c.getSource().getPlayerOrException();
                var data = ApertureManager.get(p.serverLevel());
                return execute(p, data.at(Surface.aim(p)), op);
            }));
        va.then(literal("recover")
                .executes(c -> recover(c.getSource().getPlayerOrException(), null))
                .then(argument("id", UuidArgument.uuid()).executes(c ->
                        recover(c.getSource().getPlayerOrException(), UuidArgument.getUuid(c, "id")))));
        va.then(literal("cancel").executes(c -> {
            var p = c.getSource().getPlayerOrException();
            var data = ApertureManager.get(p.serverLevel());
            data.samples.remove(p.getUUID());
            if (!data.locked()) data.network.cancel(p);
            FactoryLink.drafts.remove(p);data.selected.remove(p.getUUID());
            return note(p, "已取消选点");
        }));
    }
    private static int note(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
        return 1;
    }

    static boolean bucket(ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.BUCKET) || stack.is(net.minecraft.world.item.Items.WATER_BUCKET)
                || stack.is(net.minecraft.world.item.Items.LAVA_BUCKET);
    }
    static void use(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND || !(e.getEntity() instanceof ServerPlayer p)
                || e.getUseBlock() == Event.Result.DENY || e.getUseItem() == Event.Result.DENY || p.isSpectator()) return;
        ItemStack hand = p.getMainHandItem();
        ServerLevel level = p.serverLevel();
        Surface s = new Surface(e.getPos(), e.getHitVec().getDirection());
        var data = ApertureManager.get(level);
        Anchor a = data.at(s);
        if((hand.is(R2.item("signal"))||hand.is(R2.item("startup")))&&s.equals(Surface.aim(p))&&
            (hand.is(R2.item("startup"))||hand.hasTag()&&hand.getTag().contains("Source")?R2Orbit.use(p,s.pos(),hand):FactoryBeacon.use(p,s,hand))){
            e.setCanceled(true);e.setCancellationResult(InteractionResult.CONSUME);return;
        }
        if((hand.is(R2.item("latitude"))||hand.is(R2.item("tab"))||hand.is(PORTABLE.get()))&&s.equals(Surface.aim(p))&&R2.interact(p,s,a,data,hand)){
            e.setCanceled(true);e.setCancellationResult(InteractionResult.CONSUME);return;
        }
        var portable=Anchor.portableMode(hand);
        boolean smith = hand.is(CRYSTAL.get()) && level.getBlockState(s.pos()).is(Blocks.SMITHING_TABLE);
        boolean bucket = a != null && a.worm() && bucket(hand);
        boolean vial = hand.is(WORM_VIAL.get()) && a != null && a.worm();
        boolean portBucket = bucket(hand) && data.relay.station(s.pos()) != null && data.relay.station(s.pos()).index(s.pos())>=0;
        if (!smith && !vial && !portBucket && !bucket && !hand.is(WORM_UPGRADE.get()) && !hand.is(WORM_PORTABLE.get())
                && portable==null && !hand.is(KEY.get()) &&
                !(hand.isEmpty() && !p.isShiftKeyDown() && a != null && !a.natural())) return;
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.CONSUME);
        if (!s.equals(Surface.aim(p))) { Gate.note(p, "请对准可触及的完整表面"); return; }
        if (data.locked()) { Gate.note(p, "锚点数据已锁定，请检查存档"); return; }
        if (smith) {
            p.openMenu(new SimpleMenuProvider((id, inv, player) -> new CrystalMenu(id, inv,
                    ContainerLevelAccess.create(level, s.pos())), Component.literal("晶 · 箱子 · 稳定碎片")));
        } else if (hand.is(WORM_UPGRADE.get())) {
            Wormholes.upgrade(p,a);
        } else if (vial) {
            if (p.isShiftKeyDown()) data.network.vial(p,a);
            else execute(p,a,"open");
        } else if (portBucket) {
            boolean ok=level.getBlockEntity(s.pos()) instanceof WarehousePort port && port.relay.bucket(p,s.face());
            Gate.note(p,ok?"侧口已整桶转移 1,000 mB":"仅已授权流体外侧口可按方向整桶操作，请检查容量");
        } else if (bucket) {
            if (p.isShiftKeyDown()) Wormholes.action(p, a, hand.is(net.minecraft.world.item.Items.BUCKET) ? 7 : 6);
            else execute(p,a,"open");
        } else if (portable!=null || hand.is(WORM_PORTABLE.get())) {
            if (!p.mayBuild() || !s.mountable(level,portable!=null) || a != null) {
                Gate.note(p, "不可布置：面已占用、非完整方块或没有权限");
                return;
            }
            var state=level.getBlockState(s.pos());
            if(state.is(Blocks.CHEST)&&state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE)
                    !=net.minecraft.world.level.block.state.properties.ChestType.SINGLE){
                Gate.note(p,"请使用普通单箱或木桶");return;
            }
            if (OrbitMachine.claimed(level,s.pos())) {
                Gate.note(p, "不可布置：穹轨折向阵已认领该格");
                return;
            }
            WormTier portableTier = WormTier.BASIC;
            if (hand.is(WORM_PORTABLE.get()) && hand.hasTag()) {
                var tag = hand.getTag();
                if (tag.contains("WormSlots")) {
                    int slots = tag.getInt("WormSlots");
                    if (tag.getAllKeys().size() != 1 || slots != WormTier.COLLECTOR.slots && slots != WormTier.WIDE.slots
                            || !tag.contains("WormSlots", net.minecraft.nbt.Tag.TAG_INT)) {
                        Gate.note(p,"虫洞升级记录无效"); return;
                    }
                    portableTier = WormTier.of(slots);
                } else if (tag.getBoolean("Expanded")) portableTier = WormTier.EXPANDED;
            }
            Anchor created = Anchor.create(level, s, p.getUUID(), Rules.Roll.RANDOM);
            if(portable!=null)created.mode=portable;
            data.add(created);
            if (hand.is(WORM_PORTABLE.get()))
                Wormholes.create(level, data, created, portableTier);
            if (!p.isCreative()) hand.shrink(1);
            LOG.info("attach id={} owner={} dim={} {}", created.id, created.owner, level.dimension().location(), s);
            Gate.note(p, "已挂锚 · 空手右击管理 · 先配发送端，再配接收端");
        } else execute(p, a, hand.is(KEY.get()) ? "remove" : "open");
    }

    private static boolean banksAllowed(ServerPlayer p,Anchor... ends){
        for(var end:ends){
            var bank=FoldEnergy.routeBank(p.serverLevel(),end);
            if(bank!=null&&!p.serverLevel().mayInteract(p,bank.getBlockPos()))return false;
        }
        return true;
    }
    static int execute(ServerPlayer p, Anchor a, String op) {
        return execute(p,a,op,null);
    }
    static int execute(ServerPlayer p, Anchor a, String op,SupplyMode requested) {
        var level = p.serverLevel();
        var data = ApertureManager.get(level);
        if (data.locked()) return note(p, "锚点数据已锁定，请检查存档");
        if (p.isSpectator() || !p.isAlive() || !p.mayBuild() || a == null || a.natural() || !data.ready(level, a) || !level.mayInteract(p, a.wall.pos())) return note(p, "请对准有效锚点");
        if (a.worm()) return op.equals("mode")?note(p,"升级虫洞使用独立的物品和流体通道"):Wormholes.execute(p, a, op);
        if(a.channel!=0&&!op.equals("open")&&!op.equals("status"))return note(p,"请在工业连接栏暂停或解绑");
        Anchor b = data.peer(a);
        switch (op) {
            case "open" -> {
                p.openMenu(new SimpleMenuProvider((id, inv, player) -> new AnchorMenu(id, inv, level, a),
                        a.portableItem().getHoverName()));
                return 1;
            }
            case "status" -> {
                return note(p, a.mode.label+" · "+LABELS[state(level, data, a)] + " · " + level.dimension().location() + " " + a.wall +
                        " · " + a.id + " v" + a.revision + " · " + Freight.quantity(a.buffer) + " 件 · 连接 " + a.link +
                        (b == null ? "" : " 对端 " + b.id + " loaded=" + b.wall.loaded(level)));
            }
            case "link" -> {
                if (a.peer != null) return note(p, "已有连接，先暂停并解链");
                UUID first = data.selected.remove(p.getUUID());
                if (first == null) {
                    data.selected.put(p.getUUID(), a.id);
                    return note(p, "已选发送端，前往接收端再点配对。/va cancel 取消");
                }
                Anchor source = data.find(first);
                if (!data.ready(level, source) || source == a || source.channel!=0 || source.worm() || source.peer != null || !level.mayInteract(p, source.wall.pos()) || source.wall.pos().distSqr(a.wall.pos()) > Rules.RANGE * Rules.RANGE)
                    return note(p, "配对失败：同维 256 格内、两端需加载、不同且空闲");
                if(!a.mode.compatible(source.mode)){
                    data.selected.put(p.getUUID(),first);
                    return note(p,"只能同类配对，请选择另一个"+source.portableItem().getHoverName().getString());
                }
                var status=MachineLink.status(level,data,source,a,a.mode);
                if(status.blocksSelection()||a.mode==SupplyMode.POWER&&!banksAllowed(p,source,a)){
                    data.selected.put(p.getUUID(),first);
                    return note(p,status.blocksSelection()?status.text:"无法操作挂洞背面的储能设备");
                }
                data.connect(source,a);
                return note(p,a.portableItem().getHoverName().getString()+"已接通 · 此处接收 · "+status.text);
            }
            case "mode" -> {
                if(!p.mayBuild()||b==null||!data.ready(level,b)||!level.mayInteract(p,b.wall.pos()))
                    return note(p,"请先配对，确保两端已加载且有操作权限");
                var from=a.source?a:b;
                var to=a.source?b:a;
                var mode=requested==null?a.mode.toggle():requested;
                if(!a.mode.freight()||!a.mode.compatible(mode))return note(p,"洞的类型固定，只有物品洞可切换快运");
                var status=MachineLink.status(level,data,from,to,mode);
                if(status.blocksSelection())return note(p,status.text);
                if(mode==SupplyMode.EXPRESS&&!banksAllowed(p,from))return note(p,"无法操作挂洞背面的储能设备");
                if(mode==a.mode)return note(p,"当前模式为"+mode.label);
                MachineLink.configure(data,from,to,mode);
                return note(p,"两端已切换为"+mode.label+"模式");
            }
            case "pause", "resume" -> {
                boolean pause = op.equals("pause");
                if (!pause && b == null) return note(p, "请先配对");
                a.paused = pause;
                if (b != null) b.paused = pause;
                data.changed(a, b);
                return note(p, pause ? "已暂停" : "已启用，远端卸载时自动等待");
            }
            case "unlink" -> {
                if (!a.paused || b == null || !b.paused) return note(p, "需要已暂停的有效连接");
                data.disconnect(a, false);
                return note(p, "已解除连接，两端存货保留");
            }
            case "remove" -> {
                if (!p.mayBuild() || !a.paused || !a.buffer.isEmpty()) return note(p, "需拥有建造权限，先暂停并清空本端");
                if (!p.isCreative() && p.getInventory().getFreeSlot() < 0) return note(p, "背包至少留 1 格");
                if (b != null) data.disconnect(a, false);
                data.detach(a);
                if (!p.isCreative()) p.getInventory().add(a.portableItem());
                return note(p, "空锚已拆除");
            }
            default -> { return 0; }
        }
    }

    private static int recover(ServerPlayer p, UUID id) {
        if (p.isSpectator() || !p.isAlive()) return 0;
        var data = ApertureManager.get(p.serverLevel());
        if (data.locked()) return note(p, "锚点数据已锁定，请检查存档");
        if (id == null) {
            int count = 0;
            for (Anchor a : data.recovery.values()) {
                note(p, "/va recover " + a.id + " · " + Freight.quantity(a.buffer) + " 件" +
                        (a.worm() ? " / " + a.tank.amount() + " mB" : ""));
                count++;
            }
            return note(p, "当前维度有 " + count + " 笔待领取");
        }
        Anchor a = data.recovery.get(id);
        if (a == null || p.isSpectator() || !p.isAlive() || !p.mayBuild()) return note(p, "无可领取记录");
        if (a.worm()) return data.network.recover(p, data, a);
        var inventory = p.getInventory();
        int spare = 0, need = 0;
        for (ItemStack item : inventory.items) if (item.isEmpty()) spare++;
        for (int i = 0; i < 9; i++) if (!a.buffer.getItem(i).isEmpty()) need++;
        if (spare < need) return note(p, "请先在背包留出 " + need + " 个空格");
        data.recovery.remove(id);
        data.setDirty();
        for (int i = 0; i < 9; i++) if (!a.buffer.getItem(i).isEmpty())
            inventory.setItem(inventory.getFreeSlot(), a.buffer.removeItemNoUpdate(i));
        inventory.setChanged();
        LOG.info("recovery claimed job={} owner={}", id, a.owner);
        return note(p, "冻结库存已取回");
    }
}
