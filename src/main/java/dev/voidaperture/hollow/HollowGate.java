package dev.voidaperture.hollow;

import com.mojang.logging.LogUtils;
import dev.voidaperture.VoidAperture;
import dev.voidaperture.R2;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server integration only. No debug entry point, GUI or player command. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class HollowGate {
    private HollowGate() {}
    public static final ResourceKey<Level> KEY=ResourceKey.create(Registries.DIMENSION,HollowContent.id("hollow"));
    private static final TagKey<Item> EXCLUSIVE=TagKey.create(Registries.ITEM,HollowContent.id("exploration_exclusive"));
    public enum Use { TERMINAL_PROJECTOR, ORBIT_HEART }
    public enum Result {
        ARMED, ENTERED, RETURNED, FALLBACK, DENIED, UNAVAILABLE, BLOCKED, CANCELLED, FULL, VISITED, FOUND, SHORTCUT;
        String key(){return "hollow.void_aperture."+name().toLowerCase(Locale.ROOT);}
    }

    /** Resolve live identity, change of control, form, mode, and ACL without
     *  loading adjacent chunks. A detached implementation must deny. */
    @FunctionalInterface public interface Authority {
        boolean permits(ServerLevel source, UUID machine, BlockPos mouth, UUID player, boolean returning);
    }
    private static volatile Authority controller=(w,id,pos,player,back)->false;
    public static void bindController(Authority a){controller=java.util.Objects.requireNonNull(a);}

    public static boolean isExclusive(ItemStack s){
        return !s.isEmpty()&&(s.is(HollowContent.MATTER.get())||s.is(EXCLUSIVE));
    }
    public static boolean permitsMachine(Level level,BlockPos pos) {
        // Initial safe policy: no machine relay in the exploration dimension.
        return level.dimension()!=KEY;
    }
    public static boolean qualified(ServerLevel level,UUID owner){return HollowLedger.get(level).qualified(owner);}

    public static boolean hasReturnRecord(ServerPlayer player) {
        var level = player.serverLevel();
        return level.dimension().equals(KEY) && HollowLedger.get(level).origins.containsKey(player.getUUID());
    }

    public static BlockPos returnMonument() {
        return ShardGenerator.EXIT;
    }
    public static ItemStack scan(ServerLevel level,UUID owner,BlockPos pos){
        return level.dimension()==KEY?HollowLedger.get(level).scan(owner,pos):ItemStack.EMPTY;
    }
    public static boolean isAuthentic(ServerLevel level,ItemStack s){return HollowLedger.get(level).authentic(s);}
    /** Commit only with an already-validated output and the real source stack; not a preview or copy. */
    public static boolean consume(ServerLevel level,ItemStack s,UUID order,Use purpose){
        return HollowLedger.get(level).spend(s,order,purpose);
    }

    private static boolean eligible(ServerPlayer p) {
        return p!=null && p.serverLevel().getServer().isSameThread() && p.isAlive() && !p.isRemoved()
            && p.connection!=null && !p.isSpectator() && !(p instanceof FakePlayer);
    }
    private static boolean traveller(ServerPlayer p){return eligible(p)&&!p.isPassenger()&&!p.isVehicle()&&!p.isSleeping();}
    private static boolean authorized(ServerLevel l,UUID id,BlockPos m,UUID p,boolean back){
        return id!=null&&l.isInWorldBounds(m)&&l.getWorldBorder().isWithinBounds(m)&&l.isLoaded(m)
                &&controller.permits(l,id,m,p,back);
    }
    private static boolean touching(ServerPlayer p,BlockPos m){
        return p.getBoundingBox().intersects(new AABB(m));
    }
    /** Invoked by the authorized machine only after the player explicitly agreed.
     *  A one-use token is issued outside the 1-block trigger. No costs or tickets. */
    public static Result confirm(ServerPlayer p,UUID machine,BlockPos mouth,BlockPos home) {
        return Result.DENIED;
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p)HollowLedger.get(p.serverLevel()).pending.remove(p.getUUID());
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){
        if(e.getEntity() instanceof ServerPlayer p)HollowLedger.get(p.serverLevel()).pending.remove(p.getUUID());
    }
    @SubscribeEvent public static void step(TickEvent.PlayerTickEvent e) {
        if(e.phase==TickEvent.Phase.END && e.player instanceof ServerPlayer p){
            Result r=tryCross(p);
            if(r!=null)p.displayClientMessage(Component.translatable(r.key()),true);
        }
    }
    /** No ticket or still approaching: no result/message. Public so a bound
     *  controller can invoke it directly on a player collision, not on packets. */
    public static Result tryCross(ServerPlayer p){
        ServerLevel source=p.serverLevel();
        var ledger=HollowLedger.get(source);
        UUID id=p.getUUID();
        var t=ledger.pending.get(id);
        if(t==null)return null;
        if(!traveller(p)||t.level()!=source.dimension()||source.getGameTime()>=t.expires()
                ||!t.mouth().closerToCenterThan(p.position(),12)){
            ledger.pending.remove(id);return Result.CANCELLED;
        }
        if(!touching(p,t.mouth()))return null;
        ledger.pending.remove(id);
        if(!ledger.writable()||!authorized(source,t.gateId(),t.mouth(),id,false))return Result.DENIED;
        ServerLevel dest=source.getServer().getLevel(KEY);
        if(dest==null||!(dest.getChunkSource().getGenerator() instanceof ShardGenerator))return Result.UNAVAILABLE;
        // Finite landing search (single chunk); never carve, overwrite, or force-load.
        BlockPos landing=landing(dest);
        if(landing==null||!source.isLoaded(t.home())||!safe(source,t.home()))return Result.BLOCKED;
        if(!authorized(source,t.gateId(),t.mouth(),id,false))return Result.DENIED;
        var old=ledger.origins.put(id,new HollowLedger.Origin(t.level(),t.gateId(),t.mouth(),t.home()));
        ledger.setDirty();
        if(!travel(p,dest,landing,180)){
            if(old==null)ledger.origins.remove(id);else ledger.origins.put(id,old);
            ledger.setDirty();return Result.CANCELLED;
        }
        return Result.ENTERED;
    }
    private static boolean travel(ServerPlayer p,ServerLevel dest,BlockPos feet,float yaw) {
        p.teleportTo(dest,feet.getX()+.5,feet.getY(),feet.getZ()+.5,yaw,0f);
        if(p.serverLevel()!=dest)return false; // Forge travel hook veto
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance=0;
        return true;
    }
    private static boolean prepare(ServerLevel dest,BlockPos p){
        if(!dest.isInWorldBounds(p)||!dest.getWorldBorder().isWithinBounds(p))return false;
        try {return dest.getChunkAt(p)!=null;}
        catch(RuntimeException e){
            LogUtils.getLogger().warn("Hollow transit: destination unavailable at {}",p,e);
            return false;
        }
    }
    private static boolean safe(ServerLevel d,BlockPos p){
        if(!d.isInWorldBounds(p.below())||!d.isInWorldBounds(p.above())||!d.getWorldBorder().isWithinBounds(p)
                ||!d.isLoaded(p)||!d.isEmptyBlock(p)||!d.isEmptyBlock(p.above()))return false;
        var floor=d.getBlockState(p.below());
        return floor.isCollisionShapeFullBlock(d,p.below())&&floor.getFluidState().isEmpty()
            && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS)
            && !floor.is(Blocks.CAMPFIRE) && !floor.is(Blocks.SOUL_CAMPFIRE)
            && !floor.is(Blocks.POWDER_SNOW) && !floor.is(Blocks.END_PORTAL);
    }
    private static BlockPos landing(ServerLevel d){
        var p=ShardGenerator.LAND;
        if(!prepare(d,p)||!d.getBlockState(ShardGenerator.EXIT).is(HollowContent.EXIT.get()))return null;
        for(int r=0;r<=3;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)
            if(Math.max(Math.abs(x),Math.abs(z))==r&&safe(d,p.offset(x,0,z)))return p.offset(x,0,z);
        return null;
    }
    private static BlockPos fallback(ServerLevel d){
        var p=d.getSharedSpawnPos();
        // A bounded search, no block replacement or persistent forced tickets.
        for(int r=0;r<=8;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            BlockPos q=p.offset(x,0,z);
            if(!prepare(d,q))continue;
            if(safe(d,q))return q;
            var surface=d.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q);
            if(safe(d,surface))return surface;
        }
        return null;
    }
    private static boolean atSite(ServerPlayer p,BlockPos pos,boolean exit) {
        if(!eligible(p)||p.serverLevel().dimension()!=KEY||!pos.closerToCenterThan(p.getEyePosition(),5))return false;
        var w=p.serverLevel();
        if(!w.isLoaded(pos)||!w.getWorldBorder().isWithinBounds(pos)
                ||!w.getBlockState(pos).is(exit?HollowContent.EXIT.get():HollowContent.RELIC.get()))return false;
        var hit=w.clip(new ClipContext(p.getEyePosition(),Vec3.atCenterOf(pos),
            ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(pos);
    }
    // Forge normally bypasses block use while sneaking with an item in either hand.
    @SubscribeEvent public static void useFirst(PlayerInteractEvent.RightClickBlock e){
        if(e.getLevel().dimension()==KEY&&ShardGenerator.FIRST.equals(e.getPos())
                &&e.getEntity().isShiftKeyDown()&&e.getUseBlock()!=Event.Result.DENY
                &&e.getLevel().getBlockState(e.getPos()).is(HollowContent.RELIC.get()))
            e.setUseBlock(Event.Result.ALLOW);
    }
    public static Result discover(ServerPlayer p,BlockPos pos) {
        if(!atSite(p,pos,false))return Result.DENIED;
        ServerLevel w=p.serverLevel();
        if(!(w.getChunkSource().getGenerator() instanceof ShardGenerator)
           ||!ShardGenerator.validSite(pos,w.getChunkSource().randomState()))return Result.DENIED;
        var ledger=HollowLedger.get(w);
        if(!ledger.origins.containsKey(p.getUUID()))return Result.DENIED;
        boolean first=ledger.basin()&&ShardGenerator.FIRST.equals(pos);
        if(first&&p.isShiftKeyDown()&&ledger.claimed(p.getUUID(),pos)){
            if(!traveller(p))return Result.DENIED;
            var land=landing(w);
            if(land==null)return Result.BLOCKED;
            return travel(p,w,land,180)?Result.SHORTCUT:Result.CANCELLED;
        }
        Result r=ledger.award(p,pos);
        if(first&&r==Result.FOUND)p.sendSystemMessage(Component.literal(
            "断环盆地 · 已永久解锁个人捷径。潜行右击这座遗失碑，免费回到盆地入口。新生成区从碑东岔口沿青线登船，沿金线北上前往天衡遗城。"));
        if(r==Result.FOUND)p.getInventory().placeItemBackInInventory(new ItemStack(R2.BROKEN.get()));
        if(r==Result.FOUND&&w.random.nextFloat()<.7f)p.getInventory().placeItemBackInInventory(new ItemStack(w.random.nextBoolean()?net.minecraft.world.item.Items.DIAMOND:R2.item("raw_refraction"),2));
        return r;
    }
    /** In-dimension only. Do not erase the overworld return address or exposure clock. */
    public static String eyeReturn(ServerPlayer p){
        var w=p.serverLevel();
        if(!traveller(p)||w.dimension()!=KEY||!p.isShiftKeyDown()||!dev.voidaperture.EyeCore.sanctuary(p)
            ||!HollowLedger.get(w).origins.containsKey(p.getUUID()))return "未找到有效的空腔往返记录";
        var dest=landing(w);
        if(dest==null)return "盆地入口受阻，未传送";
        return travel(p,w,dest,180)?"已回到盆地入口 · 右击身后的暗淡碑返程":"折跃取消";
    }
    public static String navigate(ServerPlayer p){
        var w=p.serverLevel();
        if(!traveller(p)||w.dimension()!=KEY||!p.isShiftKeyDown()||!p.isHolding(R2.item("guide"))
                ||!HollowLedger.get(w).origins.containsKey(p.getUUID()))return "请从寻光台进入折光空腔后使用";
        if(!dev.voidaperture.Restoration.canNavigate(p))return "请进入已修复导航阵列的 32 格范围";
        var dest=landing(w);
        if(dest==null)return "盆地入口受阻，未传送";
        if(!travel(p,w,dest,180))return "折跃取消";
        p.getCooldowns().addCooldown(R2.item("guide"),60);
        return "已回到盆地入口 · 右击身后的暗淡碑返程";
    }
    private static final UUID SEEKER=new UUID(0,2);
    public static String enter(ServerPlayer p,BlockPos pos){
        ServerLevel w=p.serverLevel();
        if(!traveller(p)||w.dimension()!=Level.OVERWORLD||!pos.closerToCenterThan(p.position(),6)||!R2.active(w,pos))return "仅能从主世界寻光台进入";
        var d=w.getServer().getLevel(KEY);
        var ledger=HollowLedger.get(w);
        if(d==null||!ledger.writable())return "折光空腔未就绪";
        var land=landing(d);
        if(land==null)return "空腔入口落点受阻";
        BlockPos back=p.blockPosition();
        if(!safe(w,back)){
            back=pos.above();
            if(!safe(w,back))return "请在安全地面上使用";
        }
        var old=ledger.origins.put(p.getUUID(),new HollowLedger.Origin(w.dimension(),SEEKER,pos.immutable(),back));
        ledger.setDirty();
        if(travel(p,d,land,180)){
            // Remember the new landing in case players later replace its floor.
            if(d.getBlockState(ShardGenerator.LAND.below()).is(Blocks.POLISHED_DEEPSLATE)
                    &&d.getBlockState(ShardGenerator.LAND.below(2)).is(Blocks.CYAN_TERRACOTTA))ledger.markBasin();
            return ledger.basin()?"断环盆地 · 沿东侧金线寻碑，沿西侧紫线找物资舱，身后暗淡碑可返程"
                                 :"折光空腔 · 右击身后的暗淡碑返程";
        }
        if(old==null)ledger.origins.remove(p.getUUID());else ledger.origins.put(p.getUUID(),old);
        return "传送取消";
    }
    public static boolean broken(ServerPlayer p,BlockPos pos){
        if(!traveller(p)||p.level().dimension()!=KEY||!p.level().getBlockState(pos).is(R2.BROKEN.get()))return false;
        Result r=returnHome(p);return r==Result.RETURNED||r==Result.FALLBACK;
    }
    public static Result leave(ServerPlayer p,BlockPos pos){
        if(!traveller(p)||!ShardGenerator.EXIT.equals(pos)||!atSite(p,pos,true))return Result.DENIED;
        return returnHome(p);
    }
    private static Result returnHome(ServerPlayer p){
        ServerLevel here=p.serverLevel();
        var ledger=HollowLedger.get(here);
        var from=ledger.origins.get(p.getUUID());
        var dest=from==null?null:here.getServer().getLevel(from.level());
        boolean original=dest!=null&&prepare(dest,from.mouth())
                &&SEEKER.equals(from.gateId())&&R2.active(dest,from.mouth())
                &&prepare(dest,from.home())&&safe(dest,from.home());
        if(!original)dest=here.getServer().overworld();
        var arrival=original?from.home():fallback(dest);
        if(arrival==null)return Result.BLOCKED;
        if(!travel(p,dest,arrival,p.getYRot()))return Result.CANCELLED;
        if(from!=null){ledger.origins.remove(p.getUUID());ledger.setDirty();}
        return original?Result.RETURNED:Result.FALLBACK;
    }
}
