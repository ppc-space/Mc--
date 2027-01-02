package dev.voidaperture;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static net.minecraft.commands.Commands.literal;

@Mod.EventBusSubscriber(modid = VoidAperture.ID)
public final class Events {
    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        var va = literal("va");
        var sample = literal("sample").requires(s -> s.hasPermission(2))
                .executes(c -> Gate.sample(c.getSource().getPlayerOrException(), Rules.Roll.RANDOM));
        for (Rules.Roll roll : Rules.Roll.values())
            sample.then(literal(roll.name().toLowerCase(java.util.Locale.ROOT))
                    .executes(c -> Gate.sample(c.getSource().getPlayerOrException(), roll)));
        va.then(sample);
        Controls.register(va);
        FoldWorldProfile.commands(va);
        e.getDispatcher().register(va);
    }
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void rightClick(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) {
        if(e.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND&&e.getEntity().isShiftKeyDown()
                &&e.getItemStack().is(Items.REDSTONE)&&e.getLevel().getBlockEntity(e.getPos()) instanceof WarehousePort port){
            if(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p)port.configure(p);
            e.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(e.getLevel().isClientSide));
            e.setCanceled(true);
            return;
        }
        Controls.use(e);
    }
    // A delayed item-use packet must never empty a bucket into the world after a menu open.
    @SubscribeEvent public static void bucketFallback(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem e) {
        if (e.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND ||
                !(e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) || !Controls.bucket(e.getItemStack())) return;
        var face=Surface.aim(p);
        if (face==null) return;
        var data=ApertureManager.get(p.serverLevel());
        Anchor a=data.at(face); var s=data.relay.station(face.pos());
        if (a != null && a.worm() || s!=null && s.index(face.pos())>=0) {
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.CONSUME);
        }
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent e) {
        var stack = e.getItemStack();
        if (stack.getItem() instanceof BlockItem item) {
            var purpose = BlockGuide.purpose(item.getBlock());
            if (purpose != null) {
                var lines = e.getToolTip();
                lines.add(Math.min(1, lines.size()), purpose.copy().withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
        if(stack.is(R2.item("startup")))e.getToolTip().add(Component.literal("依次绑定货栈、高贵电池，再右击完整穹轨 · 64000 LE"));
        if(stack.is(R2.item("signal")))e.getToolTip().add(Component.literal(stack.hasTag()&&stack.getTag().contains("Source")?"已绑定旧版电池，可启动穹轨":"绑定折距货栈，首格放加工核心，其余格按图备料"));
        if(stack.is(R2.item("latitude")))e.getToolTip().add(Component.literal("未配对的空经洞会消耗纬图和经洞，掉落星图"));
        if(stack.is(VoidAperture.PORTABLE.get()))e.getToolTip().add(Component.literal("隙铁块顶面会消耗经洞取得笔记 · 锻造与星图共需三枚虚拟稳定碎片"));
        if(stack.is(R2.item("abyss"))){
            e.getToolTip().add(Component.literal("§c第二格放下界之星，预览确认后才吸收"));
            e.getToolTip().add(Component.literal("§c每秒吸收周围 5×5 区块内部分低级机器的原料与能量"));
        }
        if(stack.is(VoidAperture.PORTABLE.get())){
            e.getToolTip().add(Component.literal("§b未配对时持纬图右击转化 · 可传输折光能"));
            e.getToolTip().add(Component.literal("§b挂洞面出料或副产 → 进料，配对后自动传物"));
            e.getToolTip().add(Component.literal("§b发电机供能面 → 折跃站核心，普通配对即可充能"));
            e.getToolTip().add(Component.literal("§b单箱或木桶 → 折跃站核心，自动补齐当前工单"));
        }
        var mode=Anchor.portableMode(stack);
        if(mode!=null){
            e.getToolTip().add(Component.literal(switch(mode){
                case BUFFER,EXPRESS->"九格仓互传 · 普通每秒 8 件，可切换耗能快运";
                case POWER->"传输折跃能 · 发电机或储能设备 → 储能设备或加工机";
                case FEED->"按订单自动补料 · 发送仓、单箱、木桶或机器输出 → 加工机";
            }));
            e.getToolTip().add(Component.literal("同类洞配对 · 空手右击先发后收 · 同维 256 格"));
        }
        if(stack.is(WarehouseBlocks.PORT.get().asItem()))
            e.getToolTip().add(Component.literal("主手持红石粉，潜行右击出货口切换自动弹出"));
        if (stack.is(VoidAperture.WORM_VIAL.get())) {
            var sample=WormVial.inspect(stack,VoidAperture.WORM_VIAL.get());
            e.getToolTip().add(Component.literal(sample==null ?
                    "潜行右击虫洞收取全部余量，或用来领取恢复记录" :
                    (sample.fluid()==net.minecraft.world.level.material.Fluids.WATER?"水 ":"熔岩 ") +
                    sample.amount()+" mB · 限原主潜行右击本机虫洞兑回"));
        }
        if (e.getEntity() != null && e.getEntity().containerMenu instanceof CrystalMenu &&
                (stack.is(Items.TRAPPED_CHEST) || stack.is(Items.CHEST) && !CrystalMenu.chest(stack)))
            e.getToolTip().add(Component.translatable("hint.void_aperture.plain_chest"));
    }
    @SubscribeEvent public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase == TickEvent.Phase.END) Wormholes.tick(e.getServer());
    }
    @SubscribeEvent public static void levelTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level)) return;
        Workshop.finishTick(level);
        City79.tick(level);
        for(var p:level.players())R2Player.tick(p);
        ApertureManager manager = ApertureManager.get(level);
        if (level.dimension() == Level.OVERWORLD) {
            manager.natural.tick(level, manager);
            for (var p : level.players()) manager.gate.tick(p, manager);
        }
        if (level.getGameTime() % 15 == 0)
            for (var p : level.players()) GogglesItem.inspect(p, manager);
        if (level.getGameTime() % 20 == 0) manager.eachLoaded(level, a -> Freight.tick(level, manager, a));
        if (level.getGameTime() % 5 == 0) manager.visuals.sync(level, manager);
    }
    @SubscribeEvent public static void notify(BlockEvent.NeighborNotifyEvent e) {
        if (e.getLevel() instanceof ServerLevel l && l.getServer().isSameThread())
            ApertureManager.get(l).checkAt(l, e.getPos());
    }
    @SubscribeEvent public static void load(ChunkEvent.Load e) { chunk(e, true); }
    @SubscribeEvent public static void unload(ChunkEvent.Unload e) { chunk(e, false); }
    private static void chunk(ChunkEvent e, boolean loaded) {
        if (e.getLevel() instanceof ServerLevel l && l.getServer().isSameThread()) {
            var data = ApertureManager.get(l);
            long key = e.getChunk().getPos().toLong();
            data.chunk(key, loaded);
            if (l.dimension() == Level.OVERWORLD)
                data.natural.chunk(l, data, key, loaded, e instanceof ChunkEvent.Load c && c.isNewChunk());
        }
    }
}
