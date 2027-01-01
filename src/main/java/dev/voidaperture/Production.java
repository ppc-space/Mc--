package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.ForgeHooks;
import java.util.*;

final class Production {
    static final net.minecraft.tags.TagKey<Item> EXCLUDED=net.minecraft.tags.ItemTags.create(net.minecraft.resources.ResourceLocation.parse("void_aperture:parallel_excluded"));
    static final int[] SIZE={1,2,6,18},TIME={100,70,60,50};
    static final String[] PORT={"自动","进料","出料","副产","供能","光口","关闭"};
    final R2Device d;
    Production(R2Device d){this.d=d;}
    Direction front=Direction.SOUTH;
    UUID owner;
    int[] ports=new int[6];
    ItemStack rule=ItemStack.EMPTY;
    int batch,red,keep,filter,round;
    private int scanCredit,manufactureCredit;
    boolean paused,continuous,done,legacy,beam=true,scan,donate,absorbing,ignited,protect=true,reserveFuel,force;
    long deliveries,revision;
    String flow="暂无传输";
    long flowTime;
    BlockPos fault;
    final ItemStack[] locks={ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY};
    void save(CompoundTag root){
        CompoundTag t=new CompoundTag();root.put("Factory",t);
        if(!rule.isEmpty())t.put("FilterItem",rule.save(new CompoundTag()));
        if(owner!=null)t.putUUID("Owner",owner);
        t.putInt("Front",front.ordinal());t.putIntArray("Faces",ports);
        t.putInt("Batch",batch);t.putInt("Red",red);t.putInt("Keep",keep);t.putInt("Filter",filter);
        t.putLong("Runs",deliveries);
        if(manufactureCredit!=0)t.putInt("ManufactureCredit",manufactureCredit);
        if(scanCredit!=0)t.putInt("ResonanceCredit",scanCredit);
        t.putBoolean("Pause",paused);t.putBoolean("Repeat",continuous);t.putBoolean("Done",done);
        t.putBoolean("Beam",beam);t.putBoolean("Scan",scan);t.putBoolean("Offer",donate);
        t.putBoolean("Ignited",ignited);t.putBoolean("Protect",protect);t.putBoolean("Reserve",reserveFuel);
        t.putBoolean("Legacy",legacy);t.putBoolean("Absorb",absorbing);
        for(int i=0;i<3;i++)if(!locks[i].isEmpty())t.put("Input"+i,locks[i].save(new CompoundTag()));
    }
    void load(CompoundTag root){
        if(!root.contains("Factory")){continuous=true;return;}
        var t=root.getCompound("Factory");
        rule=ItemStack.of(t.getCompound("FilterItem"));
        owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;
        front=Direction.from3DDataValue(t.getInt("Front"));
        if(!front.getAxis().isHorizontal())front=Direction.SOUTH;
        var a=t.getIntArray("Faces");if(a.length==6)for(int i=0;i<6;i++)ports[i]=Math.floorMod(a[i],7);
        batch=Math.max(0,Math.min(18,t.getInt("Batch")));red=Math.floorMod(t.getInt("Red"),3);
        keep=Math.max(0,Math.min(64,t.getInt("Keep")));filter=Math.floorMod(t.getInt("Filter"),3);
        deliveries=t.getLong("Runs");paused=t.getBoolean("Pause");continuous=t.getBoolean("Repeat");done=t.getBoolean("Done");
        beam=t.getBoolean("Beam");scan=t.getBoolean("Scan");donate=t.getBoolean("Offer");
        manufactureCredit=!scan&&batch>0?Math.max(0,Math.min(9,t.getInt("ManufactureCredit"))):0;
        scanCredit=scan&&batch>0?Math.max(0,Math.min(3,t.getInt("ResonanceCredit"))):0;
        ignited=t.getBoolean("Ignited");protect=t.getBoolean("Protect");reserveFuel=t.getBoolean("Reserve");
        legacy=t.getBoolean("Legacy");absorbing=t.getBoolean("Absorb");
        for(int i=0;i<3;i++)locks[i]=ItemStack.of(t.getCompound("Input"+i));
    }
    boolean allowed(R2Device b){return Objects.equals(owner,b.line.owner);}
    boolean edit(ServerPlayer p){return owner==null||p.getUUID().equals(owner)||p.hasPermissions(2);}
    boolean redstoneOK(ServerLevel w){return red==1||w.hasNeighborSignal(d.getBlockPos())==(red==2);}
    boolean framed(){return !d.id().startsWith("energy")&&!Set.of("harvester","merge","vault","depot","modified_case").contains(d.id());}
    int mode(Direction f){
        int explicit=ports[f.ordinal()];if(explicit!=0)return explicit;
        if(f==Direction.DOWN)return 4;
        if(f==front.getOpposite())return 1;
        if(f==front.getClockWise())return 2;
        if(f==front.getCounterClockWise()&&Set.of("well","spectrum").contains(d.id()))return 5;
        return 0;
    }
    boolean powerFace(Direction side){return mode(side)==4||ports[side.ordinal()]==0&&(!framed()||d.producer()&&side!=Direction.UP);}
    boolean sample(ItemStack v){return !v.hasTag()&&v.getItem() instanceof BlockItem&&v.is(net.minecraftforge.common.Tags.Items.ORES)
        &&!v.is(EXCLUDED);}
    boolean output(int i){return i>=7||i>=5&&d.id().equals("parallel");}
    boolean locked(int i){return d.id().equals("parallel")?i<4&&!d.job.isEmpty():i<3&&!locks[i].isEmpty();}
    boolean accept(int i,ItemStack v){
        return acceptsIngredient(i,v)&&!locked(i);
    }
    boolean acceptsIngredient(int i,ItemStack v){
        if(i<0||i>3||v.isEmpty())return false;
        if(d.id().equals("parallel"))return sample(v);
        if(d.id().equals("abyss")&&i==1)return v.is(Items.NETHER_STAR);
        if(d.producer())return i==0&&!d.id().equals("harvester")&&(d.id().equals("polar")&&v.is(R2.item("freq"))||ForgeHooks.getBurnTime(v,RecipeType.SMELTING)>=200);
        var r=recipe();return r!=null&&i<r.inputs().size()&&v.is(R2.item(r.inputs().get(i)));
    }
    static final R2Device.Work SCAN=new R2Device.Work("raw_refraction",1200,24000,List.of("guidebase"));
    R2Device.Work recipe(){
        if(scan&&d.id().equals("spectrum"))return SCAN;
        return R2Device.WORK.get(d.id().startsWith("energy")&&d.id().endsWith("2")?"basic":d.id());
    }
    private boolean restored(int kind){
        return d.getLevel() instanceof ServerLevel w&&w.dimension()==HollowGate.KEY
            &&Restoration.active(w,d.getBlockPos(),kind);
    }
    private static final Set<String> INDUSTRIAL=Set.of("logic","spectrum","anneal");
    // Ephemeral, per device. Input ports and open menus share the same sample as the job.
    private long nextBaseCheck;
    private int baseLevel;
    private int industrialLevel(){
        if(!(d.getLevel() instanceof ServerLevel w)||w.dimension()!=HollowGate.KEY)return 0;
        long now=w.getGameTime();
        if(now>=nextBaseCheck||now<nextBaseCheck-20){
            baseLevel=Math.max(0,Math.min(7,Base77.level(w,d.getBlockPos())));
            nextBaseCheck=now+20;
        }
        return baseLevel;
    }
    // Factory IO, the machine panel and the server debit all use this same per-tick rate.
    int price(){
        var r=recipe();
        if(r==null)return 0;
        if(d.id().startsWith("energy"))return R2Device.COST[d.tier()];
        if(INDUSTRIAL.contains(d.id())){
            int saving=Industry79.saving(industrialLevel());
            if(d.id().equals("anneal")&&restored(1))saving+=25;
            return r.price()-r.price()*saving/100;
        }
        return r.price();
    }
    private static int manufactureStep(int rank){
        // 6 = linked phase IV; 7 = linked phase V.
        return rank==5||rank==7?2:rank>=3?1:0;
    }
    int estimatedTicks(){
        int left=Math.max(0,duration()-d.progress);
        if(scan&&d.id().equals("spectrum"))return restored(0)?(left*4-scanCredit+4)/5:left;
        if(!INDUSTRIAL.contains(d.id()))return left;
        int step=manufactureStep(industrialLevel());
        return step==0?left:(left*10-manufactureCredit+9+step)/(10+step);
    }
    int count(){return batch>0?batch:legacy||!d.id().startsWith("energy")?1:Math.max(1,Math.min(SIZE[d.tier()],d.getItem(0).getCount()));}
    int duration(){
        var r=recipe();
        if(d.id().equals("parallel"))return 1200;
        if(r==null)return 0;
        if(!d.id().startsWith("energy")||legacy)return r.ticks();
        int n=SIZE[d.tier()];return (TIME[d.tier()]*count()+n-1)/n;
    }
    void clear(){
        Arrays.fill(locks,ItemStack.EMPTY);d.progress=0;scanCredit=0;manufactureCredit=0;batch=0;legacy=false;force=false;d.setChanged();
    }
    void finish(){
        deliveries++;done=!continuous;clear();d.status="本批已完成";
        if(d.getLevel() instanceof ServerLevel w)Journey.deliver(w,d);
    }
    String extra(){return extra(d.id());}
    static String extra(String machine){return switch(machine){case "grow"->"carrier";case "forge"->"base";case "kettle"->"guidebase";default->null;};}
    void process(ServerLevel w){
        var r=recipe();String k=d.id();fault=null;
        if(r==null){d.status="在线";return;}
        if(INDUSTRIAL.contains(k)&&w.dimension()!=HollowGate.KEY){d.status="仅限折光空腔";return;}
        int qty=count();
        for(int i=0;i<r.inputs().size();i++){
            ItemStack v=d.getItem(i);
            if(!v.is(R2.item(r.inputs().get(i)))||v.getCount()<qty||locked(i)&&!ItemStack.isSameItemSameTags(v,locks[i])){
                d.status="检查第 "+(i+1)+" 格 · "+r.inputs().get(i);return;
            }
        }
        boolean surveying=scan&&k.equals("spectrum");
        if(surveying&&!d.getItem(7).isEmpty()){d.status="取走扫描副产物";return;}
        Item result=R2.item(r.output());
        if(!d.room(8,result)||d.getItem(8).getCount()+qty>result.getMaxStackSize()){d.status="主产物槽已满";return;}
        if(extra()!=null&&!d.room(7,R2.item(extra()))){d.status="副产物槽已满";return;}
        if(k.equals("anneal")&&!HollowGate.isAuthentic(w,d.getItem(1))){d.status="间隙物质缺少有效来源";return;}
        int debit=price();
        if(d.energy<debit){d.status="缺能 · 保留进度";return;}
        if(k.equals("spectrum")&&!signal(w,true))return;
        if(k.equals("anneal")&&w.hasNeighborSignal(d.getBlockPos())&&red==1){
            if(!force){d.status="应力扰动 · 移除红石或强行退火";return;}
            if(!HollowGate.consume(w,d.getItem(1),UUID.randomUUID(),HollowGate.Use.ORBIT_HEART))return;
            d.getItem(0).shrink(1);d.getItem(2).shrink(1);clear();paused=true;d.status="应力过载 · 原料损毁";return;
        }
        if(batch==0){
            batch=qty;
            for(int i=0;i<r.inputs().size();i++)locks[i]=d.getItem(i).copyWithCount(qty);
        }
        boolean resonating=surveying&&restored(0);
        if(baseLevel>0&&debit<r.price()&&INDUSTRIAL.contains(k)){
            int saving=(r.price()-debit)*100/r.price();
            int phase=baseLevel>=6?baseLevel-2:baseLevel;
            String speed=surveying?(resonating?" 扫描+25%":" 扫描中"):
                phase>=3?" 制造+"+(manufactureStep(baseLevel)*10)+"%":"";
            d.status="基地"+phase+(baseLevel>=6?" 联动":"")+" · 节能"+saving+"%"+speed;
        }else d.status=resonating?"谐振塔 · 扫描提速 25%":
            k.equals("anneal")&&debit<r.price()?"退火工坊 · 节能 25%":surveying?"扫描中":"运行";
        d.rate=-debit;d.energy-=debit;
        // Credit only a running, paid scan tick with a valid beam. Bonus progress
        // never repeats the completion transaction or issues a second reward.
        int advance=1;
        if(resonating&&++scanCredit==4){scanCredit=0;advance++;}
        if(!surveying&&INDUSTRIAL.contains(k)){
            manufactureCredit+=manufactureStep(baseLevel);
            if(manufactureCredit>=10){manufactureCredit-=10;advance++;}
        }
        d.progress+=advance;
        d.setChanged();
        if(d.progress<duration())return;
        if(k.equals("anneal")&&!HollowGate.consume(w,d.getItem(1),UUID.randomUUID(),HollowGate.Use.ORBIT_HEART)){
            clear();d.status="凭证已使用";return;
        }
        for(int i=0;i<r.inputs().size();i++)if(!k.equals("anneal")||i!=1)d.getItem(i).shrink(qty);
        for(int i=0;i<qty;i++)d.output(8,result);
        if(extra()!=null)d.output(7,R2.item(extra()));
        if(surveying){
            var matter=HollowGate.scan(w,owner,d.getBlockPos());
            d.setItem(7,matter.isEmpty()?new ItemStack(Items.DIAMOND):matter);
        }
        if(k.equals("abyss"))ignited=true;
        finish();
    }
    boolean signal(ServerLevel w,boolean spend){
        d.status="光口未连接 · 同高直线 32 格";fault=null;
        for(Direction dir:Direction.Plane.HORIZONTAL)if(mode(dir)==5){
            for(int i=1;i<=32;i++){
                var q=d.getBlockPos().relative(dir,i);
                if(!w.isLoaded(q)){d.status="光路区块未加载";fault=q;break;}
                if(w.getBlockEntity(q) instanceof R2Device src&&src.id().equals("well")){
                    fault=q;
                    if(src.line.mode(dir.getOpposite())!=5||!src.line.beam){d.status="光井端口未相向或关闭";break;}
                    if(!src.formed||src.line.paused||src.energy<20){d.status="检查锁光井结构与供电";break;}
                    if(spend){
                        src.energy-=20;src.setChanged();
                        if(w.getGameTime()%5==0)for(int j=1;j<i;j++){
                            var p=d.getBlockPos().relative(dir,j);
                            w.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,p.getX()+.5,p.getY()+.6,p.getZ()+.5,1,0,0,0,0);
                        }
                    }
                    fault=null;return true;
                }
                var state=w.getBlockState(q);
                if(i==1&&state.is(R2.IRON.get()))continue;
                if(i>1&&state.is(R2.IRON.get())&&i<32&&w.isLoaded(q.relative(dir))&&w.getBlockEntity(q.relative(dir)) instanceof R2Device well&&well.id().equals("well"))continue;
                if(!state.isAir()&&!state.is(net.minecraftforge.common.Tags.Blocks.GLASS)&&!state.is(net.minecraftforge.common.Tags.Blocks.GLASS_PANES)){
                    fault=q;d.status="光路遮挡 "+q.toShortString();break;
                }
            }
        }
        return false;
    }
    static final int SHIELD_RADIUS=64;
    static final int SHIELD_COST=2000;
    private long nextTicket;
    void maintain(){
        if(!protect){d.status="保护已关";return;}
        if(d.getLevel().dimension()!=HollowGate.KEY){d.status="仅折光空腔内提供保护 · 未扣维护费";return;}
        if(d.energy<SHIELD_COST){d.status="保护中断 · 需要 2 LE/t";return;}
        d.energy-=SHIELD_COST;d.rate=-SHIELD_COST;
        d.status="共享保护 · 半径 "+SHIELD_RADIUS+" 格"+(d.energy<SHIELD_COST*600?" · 不足 30 秒":"");
        d.setChanged();
    }
    // Renew a short-lived vanilla ticket only while someone needs the active field.
    private static final TicketType<BlockPos> FIELD=TicketType.create("void_aperture:field",BlockPos::compareTo,60);
    static void sustain(R2Device source){
        if(source.getLevel() instanceof ServerLevel level&&level.dimension()==HollowGate.KEY
                &&!source.isRemoved()&&source.line.ignited&&source.line.protect&&!source.line.paused
                &&level.getGameTime()>=source.line.nextTicket){
            // Multiple players sharing the same sphere should renew one ticket per second.
            source.line.nextTicket=level.getGameTime()+20;
            level.resetEmptyTime();
            var pos=source.getBlockPos();
            level.getChunkSource().addRegionTicket(FIELD,new net.minecraft.world.level.ChunkPos(pos),2,pos);
        }
    }
    static R2Device protection(ServerLevel w){
        // Legacy machine-status query, never used to protect an individual player.
        return R2Device.ACTIVE.stream().filter(d->d.getLevel() instanceof ServerLevel l
            &&l.getServer()==w.getServer()&&eligible(l,d)).max(Comparator.comparingInt(d->d.energy)).orElse(null);
    }
    static R2Device protection(ServerLevel w,ServerPlayer player){
        return player==null?protection(w):player.serverLevel()==w?nearestShield(player,0):null;
    }
    private static boolean eligible(ServerLevel level,R2Device d){
        var pos=d.getBlockPos();
        // A successful maintenance tick pays for the current interval even if it spent the last 2 LE.
        return level.dimension()==HollowGate.KEY&&d.getLevel()==level&&!d.isRemoved()
            &&d.shielding&&d.formed&&d.line.ignited&&d.line.protect&&!d.line.paused
            &&level.isLoaded(pos)&&level.isPositionEntityTicking(pos)&&level.getBlockEntity(pos)==d
            &&d.structure(level)&&d.line.redstoneOK(level);
    }
    // Positive margins are for boundary previews only. A query never adds a chunk ticket.
    static R2Device nearestShield(ServerPlayer p,int margin){
        var level=p.serverLevel();
        if(level.dimension()!=HollowGate.KEY)return null;
        double radius=SHIELD_RADIUS+(double)Math.max(0,margin),best=radius*radius;
        R2Device selected=null;
        for(var d:R2Device.ACTIVE){
            if(d.getLevel()!=level)continue;
            double distance=d.getBlockPos().distToCenterSqr(p.position());
            if(distance>best||!eligible(level,d))continue;
            if(distance==best&&selected!=null&&d.getBlockPos().compareTo(selected.getBlockPos())>=0)continue;
            selected=d;
            best=distance;
        }
        return selected;
    }
}
