package dev.voidaperture.projection;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import java.util.*;
import static dev.voidaperture.projection.ProjectionPlan.*;
import static dev.voidaperture.projection.ProjectionData.*;

/** Server entry point shared by the menu, interaction callbacks and fixture checks. */
@Mod.EventBusSubscriber(modid=ProjectionModule.NS)
public final class ProjectionBridge {
    private ProjectionBridge(){}
    public static void note(ServerPlayer p,String s){p.sendSystemMessage(Component.literal(s));}
    private static boolean close(ServerPlayer p,BlockPos pos){
        Vec3 eye=p.getEyePosition();
        return dev.voidaperture.MachineBoundary.permits(p.serverLevel(),pos) && !p.isSpectator() && p.isAlive() && p.mayBuild()
                && new AABB(pos).distanceToSqr(eye)<=25 && p.serverLevel().mayInteract(p,pos);
    }
    public static ProjectionPlan open(ServerPlayer p,BlockPos pos){
        var level=p.serverLevel();var data=ProjectionData.get(level);
        var a=data.at(pos);
        return a!=null && p.getUUID().equals(a.owner) && data.online(level,a) && close(p,pos)?a:null;
    }
    private static String text(Result r){
        return switch(r){
            case OK->"完成";
            case DENIED->"没有编辑权限";
            case UNLOADED->"操作区块未加载";
            case SUPPORT->"缺少真实底部支撑";
            case OUTSIDE->"超出领域，已消散此次蓝图";
            case STALE->"布局为空或已改变，请重新打开";
            case CONFLICT->"投影与现场冲突，未提交";
            case OCCUPIED->"此处已有实物、挂锚或投影";
            case BLUEPRINT->"此条目仅为蓝图，不能摆放或加工";
            case UNSUPPORTED->"含未支持固化的床；请先移除整组";
            case LIMIT->"已达本版 4096 格上限";
            case LOCKED->"当前阶段不可操作";
        };
    }
    private static void result(ServerPlayer p,Result r,ProjectionWorld w){
        String at=w.failure==null?"":" · "+pos(w.failure).toShortString();
        note(p,text(r)+at);
    }
    public static boolean menu(ServerPlayer p,BlockPos pos,UUID observedId,long expectedRevision,int action){
        var l=p.serverLevel();var data=ProjectionData.get(l);var plan=open(p,pos);
        if(plan==null || !plan.id.equals(observedId)||plan.revision()!=expectedRevision)return false;
        var owner=p.getUUID();var world=new ProjectionWorld(p,plan);Result r;
        if(action>=0 && action<Kind.values().length){
            if(plan.mode()!=Mode.EDIT)return false;
            Kind kind=Kind.values()[action];
            data.select(plan,kind);data.display(l,plan);
            note(p,kind.label+" ×64 · "+(kind.placeable()?"空手右击表面放置，左键移除整组":"仅蓝图，不能摆放或加工"));
            return true;
        }
        switch(action){
            case 7 -> {data.forget(owner);r=Result.OK;}
            case 8 -> {r=plan.preview(owner,expectedRevision,world);
                if(r==Result.OK)note(p,"当前预检通过 · "+plan.size()+" 格；投放时会重新核验");
                else result(p,r,world);return r==Result.OK;}
            case 9 -> {r=plan.activate(owner,expectedRevision,world);if(r==Result.OK)data.forget(owner);}
            case 10 -> r=plan.edit(owner,expectedRevision,world);
            case 11 -> {return recover(p,plan);}
            case 13 -> {
                if(!dev.voidaperture.Singularity.assemble(p,plan)){
                    note(p,"先领清实物与经验、等待清场。需要本轮回执、6 同化组件、2 哭泣的黑曜石及 1 空格。");
                    return false;
                }
                data.setDirty();data.display(l,plan);
                note(p,"已装配 1 个拟似黑洞控制核心，本轮坍缩已核销。");return true;
            }
            case 12 -> r=plan.isolate(owner,false)?Result.OK:Result.LOCKED;
            default -> {return false;}
        }
        data.setDirty();data.display(l,plan);result(p,r,world);return r==Result.OK;
    }
    /** All controller and image interactions keep the actual inventory on the server. */
    private static Item item(Goods g){
        return switch(g){case IRON->Items.IRON_INGOT;case ORE->Items.RAW_IRON;case COAL->Items.COAL;case STONE->Items.STONE;};
    }
    private static int experience(ServerPlayer p,ProjectionPlan a,Cell c){
        int tenths=a.experience(p.getUUID(),c);
        int n=tenths/10+(tenths%10>0 && p.getRandom().nextInt(10)<tenths%10?1:0);
        if(n>0)p.giveExperiencePoints(n);return n;
    }
    private static boolean recover(ServerPlayer p,ProjectionPlan a){
        var data=ProjectionData.get(p.serverLevel());int free=p.getInventory().getFreeSlot();
        for(Goods t:Goods.values())if(a.pending(t)>0){
            if(free<0){note(p,"请留出一个背包空格");return false;}
            int n=a.claim(p.getUUID(),t,64);
            if(n<=0)return false;
            p.getInventory().setItem(free,new ItemStack(item(t),n));
            data.setDirty();note(p,"已领回 "+n+" 件，继续点击可取下一批");return true;
        }
        int xp=experience(p,a,null);
        data.setDirty();note(p,xp==0?"没有待领实物":"已结算经验 "+xp);return true;
    }
    public static void useImage(ServerPlayer p,BlockPos target){
        var l=p.serverLevel();var data=ProjectionData.get(l);var a=data.claim(target);
        if(a==null || !a.owner.equals(p.getUUID()) || !data.online(l,a)||!close(p,target)
                || !l.mayInteract(p,pos(a.origin)) || !ProjectionRules.isImage(l.getBlockState(target)))return;
        Cell cell=cell(target); Group g=a.at(cell);if(g==null)return;
        if(a.mode()!=Mode.ACTIVE){note(p,g.kind.label+" · 编辑态无实际功能");return;}
        var hand=p.getMainHandItem();
        if(g.kind==Kind.DOOR && hand.isEmpty()){
            var w=new ProjectionWorld(p,a);Result r=a.operateDoor(p.getUUID(),cell,w);
            if(r!=Result.OK)result(p,r,w);else data.setDirty();
            return;
        }
        if(g.kind!=Kind.FURNACE && g.kind!=Kind.BARREL)return;
        boolean furnace=g.kind==Kind.FURNACE,deposit=!hand.isEmpty();
        String[] actions=deposit?new String[]{"存入 1 件","存入手中全部"}:
            furnace?new String[]{"粗铁","煤","铁锭"}:new String[]{"粗铁","煤","铁锭","石头"};
        String state="粗铁 "+g.store.count(Goods.ORE)+"   煤 "+g.store.count(Goods.COAL)+"   铁锭 "+g.store.count(Goods.IRON)
            +(furnace?"\n进度 "+g.store.progress()+"/200 · 余热 "+g.store.heat():"   石头 "+g.store.count(Goods.STONE))
            +"\n"+(deposit?"选择存入数量":"选择要取出的物品");
        dev.voidaperture.DeviceOptions.open(p,target,g.kind.label,Component.literal(state),id->{
            if(data.claim(target)!=a||a.at(cell)!=g||!a.owner.equals(p.getUUID())||!data.online(l,a)||!close(p,target)
                ||!l.mayInteract(p,pos(a.origin))||a.mode()!=Mode.ACTIVE||!ProjectionRules.isImage(l.getBlockState(target)))return;
            var current=p.getMainHandItem();
            if(deposit){
                if(current!=hand||current.hasTag()||!dev.voidaperture.MachineBoundary.mayHaul(current))return;
                for(Goods type:Goods.values())if(current.is(item(type))){
                    int n=a.insert(p.getUUID(),cell,type,id==0?1:current.getCount());
                    if(n>0){current.shrink(n);p.getInventory().setChanged();data.setDirty();note(p,"已存入 "+n+" 件真实物品");return;}
                }
                note(p,"不支持此原料或已满。");return;
            }
            if(!current.isEmpty())return;
            var type=Goods.values()[id];int n=a.take(p.getUUID(),cell,type,64);
            if(n<=0){note(p,"没有此类库存");return;}
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item(type),n));
            if(type==Goods.IRON&&furnace)experience(p,a,cell);
            data.setDirty();note(p,"已取出 "+n+" 件");
        },actions);
    }
    private static boolean target(ServerPlayer p,BlockPos pos,Direction face){
        HitResult hit=p.pick(Math.min(5,p.getBlockReach()),1,false);
        return hit instanceof BlockHitResult b && b.getType()==HitResult.Type.BLOCK && b.getBlockPos().equals(pos) && b.getDirection()==face;
    }
    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void guard(PlayerInteractEvent.RightClickBlock e){
        if(!(e.getEntity() instanceof ServerPlayer p) || e.getUseBlock()==Event.Result.DENY || e.getUseItem()==Event.Result.DENY)return;
        var l=p.serverLevel();var pos=e.getPos();if(!loaded(l,pos))return;
        var s=l.getBlockState(pos);
        if(ProjectionRules.isImage(s) && e.getItemStack().is(ProjectionModule.KIT.get())){e.setCanceled(true);return;}
        if(e.getHand()!=InteractionHand.MAIN_HAND)return;
        if(ProjectionRules.isImage(s) && !e.getItemStack().isEmpty()){
            e.setCanceled(true);e.setCancellationResult(InteractionResult.CONSUME);
            if(target(p,pos,e.getHitVec().getDirection()))useImage(p,pos);
            return;
        }
        if(!e.getItemStack().isEmpty() || s.is(ProjectionModule.MACHINE.get()) || s.is(dev.voidaperture.CriticalRing.CONTROL.get()) || dev.voidaperture.OrbitMachine.controller(s)
                || dev.voidaperture.Singularity.isController(s))return;
        if(dev.voidaperture.MachineBoundary.logisticsClaim(l,pos)
                || dev.voidaperture.MachineBoundary.mounted(l,pos,e.getHitVec().getDirection())
                || dev.voidaperture.OrbitMachine.claimed(l,pos))return;
        var data=ProjectionData.get(l);var a=data.held(p);
        if(a==null || p.isShiftKeyDown())return;
        e.setCanceled(true);e.setCancellationResult(InteractionResult.CONSUME);
        var face=e.getHitVec().getDirection();var dest=pos.relative(face);
        if(!data.online(l,a) || !close(p,pos) || !l.mayInteract(p,pos(a.origin)) || !target(p,pos,face))return;
        var w=new ProjectionWorld(p,a);
        Result r=a.place(p.getUUID(),a.ticket(),cell(dest),Side.valueOf(p.getDirection().name()),w);
        if(r==Result.OK){
            data.reindex(a);data.display(l,a);
            p.displayClientMessage(Component.literal("映像 "+a.size()+" · 负载 "+a.load()+" · 剩余 "+(a.ticket()==null?0:a.ticket().quantity())),true);
        }else result(p,r,w);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void erase(PlayerInteractEvent.LeftClickBlock e){
        if(!(e.getEntity() instanceof ServerPlayer p)||e.getUseBlock()==Event.Result.DENY)return;
        var l=p.serverLevel();BlockPos b=e.getPos();
        if(!loaded(l,b)||!ProjectionRules.isImage(l.getBlockState(b)))return;
        e.setCanceled(true);
        if(e.getAction()!=PlayerInteractEvent.LeftClickBlock.Action.START || !p.getMainHandItem().isEmpty())return;
        var data=ProjectionData.get(l);var a=data.claim(b);
        if(a==null||!data.online(l,a)||!close(p,b)||!l.mayInteract(p,pos(a.origin))||!target(p,b,e.getFace()))return;
        var w=new ProjectionWorld(p,a);
        Result r=a.remove(p.getUUID(),cell(b),w);
        if(r==Result.OK){data.reindex(a);data.display(l,a);}else result(p,r,w);
    }
    @SubscribeEvent public static void breakBlock(BlockEvent.BreakEvent e){
        if(!(e.getLevel() instanceof ServerLevel l))return;
        if(ProjectionRules.isImage(e.getState())){e.setCanceled(true);return;}
        if(!e.getState().is(ProjectionModule.MACHINE.get()))return;
        var a=ProjectionData.get(l).at(e.getPos());
        if(a==null|| !a.owner.equals(e.getPlayer().getUUID()) || !a.removable() || ProjectionData.get(l).conditioning(a)!=null){
            e.setCanceled(true);if(e.getPlayer() instanceof ServerPlayer p)note(p,"仅所有者可拆卸已清空、无待结算记录的仪器");
        }
    }
    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent e){
        if(e.phase==TickEvent.Phase.END && e.level instanceof ServerLevel l)ProjectionData.get(l).tick(l);
    }
    @SubscribeEvent public static void change(PlayerEvent.PlayerChangedDimensionEvent e){
        if(e.getEntity() instanceof ServerPlayer p){
            var old=p.serverLevel().getServer().getLevel(e.getFrom());
            if(old!=null)ProjectionData.get(old).forget(p.getUUID());
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p)ProjectionData.get(p.serverLevel()).forget(p.getUUID());
    }
    @SubscribeEvent public static void clone(PlayerEvent.Clone e){
        if(e.getOriginal() instanceof ServerPlayer p)ProjectionData.get(p.serverLevel()).forget(p.getUUID());
    }
    @SubscribeEvent public static void checkZone(TickEvent.PlayerTickEvent e){
        if(e.phase==TickEvent.Phase.END && e.player instanceof ServerPlayer p)
            ProjectionData.get(p.serverLevel()).held(p);
    }
}
