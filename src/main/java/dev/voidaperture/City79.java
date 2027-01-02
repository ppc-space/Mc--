package dev.voidaperture;

import dev.voidaperture.hollow.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** An anchor owns one satellite. Only the plot, funding and commissioning are
 * saved. Operational status is recovered from the physical buildings. */
final class City79 extends SavedData {
    static final String[] THEME={"漂流工业港","光学科研城","重型铸造厂","轨道空间站","深空研究所"};
    static final String[] NAME={"前哨指挥站","能源中枢","工业生产区","轨道接驳港","文明枢纽"};
    static final int[] WIDTH={17,31,49,65,97};
    private static final int BATCH=40;
    private record Cell(BlockPos offset,Block block){}
    private static final Map<Integer,List<List<Cell>>> templates=new HashMap<>();
    private static List<List<Cell>> plan(int theme){
        return templates.computeIfAbsent(theme,key->{
            var stages=new ArrayList<List<Cell>>();
            Set<BlockPos> previous=new HashSet<>();
            for(int phase=1;phase<=5;phase++){
                Map<BlockPos,Block> blocks=new LinkedHashMap<>();
                Campus79.Sink add=(x,y,z,m)->{
                    var q=new BlockPos(x,y,z);
                    if(!previous.contains(q))blocks.put(q,Panels79.get(key,m));
                };
                Campus79.design(phase,key,add);
                Landmarks79.design(phase,key,add);
                previous.addAll(blocks.keySet());
                var layer=new ArrayList<Cell>();
                blocks.forEach((q,b)->layer.add(new Cell(q,b)));
                layer.sort(Comparator.comparingInt(c->c.offset.getY()));
                stages.add(List.copyOf(layer));
            }
            return List.copyOf(stages);
        });
    }
    static final class Site {
        final BlockPos anchor,center;
        final UUID owner;
        final int theme;
        int completed,active,paid,cursor,funded,room;
        boolean enabled,printing;
        UUID builder;
        BlockPos fault;
        String reason="";
        Site(BlockPos a,BlockPos c,UUID id,int theme){
            anchor=a.immutable();center=c.immutable();owner=id;this.theme=theme;
        }
        int reach(){return Industry79.radius(active);}
        int rank(ServerLevel w){return active>=4&&Relay77.online(w,anchor)?active+2:active;}
        BlockPos door(){return center.offset(0,1,6);}
        BlockPos console(int phase){return center.offset(Campus79.consoleX(phase),1,Campus79.consoleZ(phase));}
        String state(){
            if(printing)return "施工 "+NAME[paid-1]+" "+(cursor*100/plan(theme).get(paid-1).size())+"%";
            if(!reason.isEmpty())return reason+(fault==null?"":" "+fault.toShortString());
            return paid>0?"第 "+paid+" 期已付款 · 蓝图续建":active<5?"下一期 "+NAME[active]:"五期全部运行";
        }
    }
    final Map<BlockPos,Site> sites=new LinkedHashMap<>();
    private record Preview(Site site,int phase,int count,int cost,long expiry){}
    private static final WeakHashMap<ServerPlayer,Preview> pending=new WeakHashMap<>();
    private static City79 data(ServerLevel w){
        return w.getDataStorage().computeIfAbsent(City79::read,City79::new,"void_aperture_cities79");
    }
    static Site site(ServerLevel w,BlockPos anchor){
        return w.dimension()==HollowGate.KEY?data(w).sites.get(anchor):null;
    }
    static void remove(ServerLevel w,BlockPos anchor){
        var d=data(w);
        var s=d.sites.remove(anchor);
        if(s!=null){
            Industry79.remove(w,anchor);
            d.setDirty();
        }
    }
    static City79 read(CompoundTag tag){
        var d=new City79();
        for(var entry:tag.getList("Cities",Tag.TAG_COMPOUND)){
            var t=(CompoundTag)entry;
            int theme=t.getInt("Theme");
            if(theme<0||theme>=5||!t.hasUUID("Owner"))continue;
            var s=new Site(BlockPos.of(t.getLong("Anchor")),BlockPos.of(t.getLong("Center")),t.getUUID("Owner"),theme);
            s.completed=Math.max(0,Math.min(5,t.getInt("Completed")));
            s.funded=t.getInt("Funded")&62;
            s.paid=s.funded==0?0:Integer.numberOfTrailingZeros(s.funded);
            s.enabled=t.getBoolean("Enabled");
            d.sites.put(s.anchor,s);
        }
        return d;
    }
    @Override public CompoundTag save(CompoundTag out){
        var list=new ListTag();
        for(var s:sites.values()){
            var t=new CompoundTag();
            t.putLong("Anchor",s.anchor.asLong());t.putLong("Center",s.center.asLong());
            t.putUUID("Owner",s.owner);t.putInt("Theme",s.theme);t.putInt("Completed",s.completed);
            t.putInt("Funded",s.funded);t.putBoolean("Enabled",s.enabled);list.add(t);
        }
        out.put("Cities",list);return out;
    }

    static Site nearest(ServerLevel w,Vec3 point,int margin){
        if(w.dimension()!=HollowGate.KEY)return null;
        Site best=null;double depth=-margin;
        for(var s:data(w).sites.values()){
            if(s.active==0||!w.isLoaded(s.center)||!w.isLoaded(s.anchor))continue;
            double d=s.reach()-Math.sqrt(s.center.distToCenterSqr(point));
            if(d>depth||d==depth&&best==null){depth=d;best=s;}
        }
        return best;
    }
    static int rank(ServerLevel w,Vec3 point){
        int n=0;
        if(w.dimension()==HollowGate.KEY)for(var s:data(w).sites.values()){
            int r=s.reach();
            if(r>0&&s.center.distToCenterSqr(point)<=r*r&&w.isLoaded(s.anchor)&&w.isLoaded(s.center))
                n=Math.max(n,s.rank(w));
        }
        return n;
    }
    private static boolean online(ServerLevel w,BlockPos anchor){
        if(!w.isLoaded(anchor)||Restoration.flags(w,anchor)!=7)return false;
        var state=w.getBlockState(anchor);
        return state.is(RuinNodes.dormant())&&state.getValue(LIT);
    }
    private static boolean intact(ServerLevel w,BlockPos q,Block b){
        var chunk=w.getChunkSource().getChunkNow(q.getX()>>4,q.getZ()>>4);
        return chunk!=null&&chunk.getBlockState(q).is(b);
    }
    private static void audit(ServerLevel w,Site s){
        int n=0;
        if(online(w,s.anchor)){
            for(int i=0;i<s.completed;i++){
                for(var c:plan(s.theme).get(i)){
                    var q=s.center.offset(c.offset);
                    if(!intact(w,q,c.block)){
                        if(!s.printing){s.fault=q;s.reason=w.isLoaded(q)?"结构缺损":"等待区块";}
                        s.active=n;return;
                    }
                }
                n++;
            }
            if(!s.printing&&s.paid==0){s.reason="";s.fault=null;}
        }
        s.active=n;
    }
    private static boolean reserved(ServerLevel w,Site candidate){
        for(var other:data(w).sites.values())if(other!=candidate&&
            Math.abs(other.center.getX()-candidate.center.getX())<99&&
            Math.abs(other.center.getZ()-candidate.center.getZ())<99&&
            Math.abs(other.center.getY()-candidate.center.getY())<74)return true;
        return false;
    }
    private static boolean vacant(ServerLevel w,BlockPos q){
        var chunk=w.getChunkSource().getChunkNow(q.getX()>>4,q.getZ()>>4);
        return chunk!=null&&!w.isOutsideBuildHeight(q)&&chunk.getBlockState(q).isAir();
    }
    // Search only resident chunks. Prefer a site with room for the complete skyline.
    private static Site select(ServerPlayer p,BlockPos anchor){
        var w=p.serverLevel();var face=p.getDirection();
        int theme=Frontier77.theme(w,anchor);
        var design=plan(theme);
        Site best=null;int bestScore=0;
        for(int dist:new int[]{36,60,84,16})for(int y:new int[]{119,105,92,76,48,18}){
            var center=anchor.relative(face,dist).atY(y);
            if(!w.getWorldBorder().isWithinBounds(center.offset(-48,0,-48))||
                !w.getWorldBorder().isWithinBounds(center.offset(48,0,48)))continue;
            var s=new Site(anchor,center,p.getUUID(),theme);
            if(reserved(w,s))continue;
            int score=0;
            check:for(var phase:design){
                for(var cell:phase)if(!vacant(w,center.offset(cell.offset)))break check;
                score++;
            }
            if(score<=bestScore)continue;
            boolean clear=true;
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)for(int h=0;h<3;h++)
                if(!vacant(w,s.door().offset(x,h,z)))clear=false;
            if(!clear)continue;
            bestScore=score;best=s;s.room=score;
            if(score==5)return s;
        }
        return best;
    }
    private static void say(ServerPlayer p,String message){p.sendSystemMessage(Component.literal(message));}
    private static boolean owner(ServerPlayer p,Site s){return p.getUUID().equals(s.owner)||p.hasPermissions(2);}
    private record Cost(Item item,int count,String label){}
    private static List<Cost> cost(int phase,int units){
        if(units==0)return List.of();
        if(units<0)return List.of(new Cost(R2.item("raw_refraction"),-units,"折光晶体"));
        return List.of(new Cost(Items.POLISHED_DEEPSLATE,21*phase,"磨制深板岩"),
            new Cost(Items.WAXED_CUT_COPPER,9*phase,"涂蜡切制铜块"),
            new Cost(Items.SEA_LANTERN,3*phase,"海晶灯"),new Cost(Items.AMETHYST_BLOCK,2*phase,"紫水晶块"));
    }
    private static boolean pay(ServerPlayer p,List<Cost> bill,boolean debit){
        if(p.isCreative())return true;
        for(var c:bill){
            int left=c.count;
            for(var stack:p.getInventory().items)if(stack.is(c.item)&&!stack.hasTag())left-=stack.getCount();
            if(left>0)return false;
        }
        if(debit){
            for(var c:bill){
                int left=c.count;
                for(var stack:p.getInventory().items)if(stack.is(c.item)&&!stack.hasTag()){
                    int n=Math.min(left,stack.getCount());stack.shrink(n);left-=n;if(left==0)break;
                }
            }
            p.getInventory().setChanged();
        }
        return true;
    }
    static void build(ServerPlayer p,BlockPos at){
        var w=p.serverLevel();var d=data(w);
        if(p.getCooldowns().isOnCooldown(R2.item("plan")))return;
        p.getCooldowns().addCooldown(R2.item("plan"),10);
        var current=d.sites.get(at);
        if(current!=null&&!owner(p,current)){say(p,"仅基地建造者或管理员可继续施工。");return;}
        if(current!=null&&current.printing){
            if(p.isShiftKeyDown()){current.printing=false;current.reason="已暂停 · 蓝图续建";current.fault=null;}
            say(p,current.state()+" · 潜行持蓝图右击可暂停。");return;
        }
        var prev=pending.remove(p);
        boolean confirm=p.isShiftKeyDown();
        if(confirm&&(prev==null||!prev.site.anchor.equals(at)||prev.expiry<w.getGameTime()
                ||current!=null&&prev.site!=current)){
            say(p,"请先普通右击预览，30 秒内潜行右击同一座锚确认。");return;
        }
        var s=current!=null?current:confirm?prev.site:select(p,at);
        if(s==null||reserved(w,s)){say(p,"未找到空位，请换到空间锚另一侧面向锚，或加载周边区块后重试。");return;}
        audit(w,s);
        int phase=s.active+1;
        if(phase>5){say(p,"§b"+THEME[s.theme]+" · 五期完好，空手潜行右击锚进入。");return;}
        if(s.paid>0&&s.paid<phase){
            s.funded&=~((1<<phase)-1);
            s.paid=s.funded==0?0:Integer.numberOfTrailingZeros(s.funded);
            d.setDirty();
        }
        var cells=plan(s.theme).get(phase-1);
        int needs=0;BlockPos first=null;
        for(var cell:cells){
            var q=s.center.offset(cell.offset);
            if(intact(w,q,cell.block))continue;
            if(!vacant(w,q)||!w.mayInteract(p,q)||ProjectionClaims.blockedForCity(w,q)){
                say(p,"§e第 "+phase+" 期受阻 "+q.toShortString()+" · 请检查区块、占用与权限。");return;
            }
            if(first==null)first=q;
            needs++;
        }
        int units=(s.funded&(1<<phase))!=0?0:phase<=s.completed?-(needs+127)/128:1;
        var bill=cost(phase,units);
        if(!confirm){
            var cost=new StringJoiner("  ");
            for(var part:bill)cost.add(part.label+" ×"+part.count);
            pending.put(p,new Preview(s,phase,needs,units,w.getGameTime()+600));
            int r=WIDTH[phase-1]/2;
            for(int k=-r;k<=r;k+=2)for(int j:new int[]{-r,r}){
                w.sendParticles(p,ParticleTypes.END_ROD,true,s.center.getX()+k+.5,s.center.getY()+1.,s.center.getZ()+j+.5,1,0,0,0,0);
                w.sendParticles(p,ParticleTypes.END_ROD,true,s.center.getX()+j+.5,s.center.getY()+1.,s.center.getZ()+k+.5,1,0,0,0,0);
            }
            if(current==null)say(p,"§7已加载范围内，连续 "+s.room+"/5 期的建筑位置为空。"+(s.room<5?"后期可能需要清障，换方向可重新选址。":""));
            say(p,"§b"+THEME[s.theme]+" · "+NAME[phase-1]+"  "+phase+"/5 · "+WIDTH[phase-1]+" 格 · 待铺 "+needs+" 块\n§f中心 "+s.center.toShortString()+" · "+(units==0?"已付款":cost.toString())+
                (pay(p,bill,false)?"":" §c材料不足")+"\n§7普通右击重新预览，30 秒内潜行右击确认。首期锁定选址，后续各期保留现有建筑。");
            return;
        }
        if(prev.phase!=phase||prev.count!=needs||prev.cost!=units||!owner(p,s)||!online(w,at)){
            say(p,"现场状态已改变，请重新预览。");return;
        }
        if(current!=null&&prev.site.completed!=current.completed)return;
        if(!pay(p,bill,true)){say(p,"材料不足，补齐后重新预览。");return;}
        s.funded|=1<<phase;
        s.paid=phase;s.printing=true;s.builder=p.getUUID();s.cursor=0;s.fault=first;s.reason="";
        d.sites.put(s.anchor,s);d.setDirty();
        say(p,"§a"+NAME[phase-1]+"开工 · 保持在线并留在锚或工地附近。受阻后用蓝图续建，已付部分不重复扣料。");
    }
    private static boolean place(ServerLevel w,ServerPlayer p,Site site,BlockPos at,Block b){
        if(!vacant(w,at)||w.getBlockEntity(at)!=null||!w.mayInteract(p,at)||!w.getWorldBorder().isWithinBounds(at)
           ||ProjectionClaims.blockedForCity(w,at)||!w.getEntities((net.minecraft.world.entity.Entity)null,new AABB(at),e->!e.isSpectator()).isEmpty()
           ||w.captureBlockSnapshots||w.restoringBlockSnapshots||!w.capturedBlockSnapshots.isEmpty())return false;
        var before=BlockSnapshot.create(w.dimension(),w,at,Block.UPDATE_ALL);
        var state=b.defaultBlockState();
        boolean commit=false;
        try{
            w.captureBlockSnapshots=true;
            try{
                if(!w.setBlock(at,state,Block.UPDATE_ALL)||w.capturedBlockSnapshots.size()!=1)return false;
            }finally{
                w.captureBlockSnapshots=false;
                w.capturedBlockSnapshots.clear();
            }
            if(ForgeEventFactory.onBlockPlace(p,before,Direction.UP)||!p.isAlive()||p.serverLevel()!=w
                ||!p.mayBuild()||!w.mayInteract(p,at)||!intact(w,at,b)||site(w,site.anchor)!=site||!site.printing)return false;
            commit=true;
            var chunk=w.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
            state.onPlace(w,at,before.getReplacedBlock(),false);
            w.markAndNotifyBlock(at,chunk,before.getReplacedBlock(),state,Block.UPDATE_ALL,512);
            return true;
        }finally{
            if(!commit&&intact(w,at,b)){
                w.restoringBlockSnapshots=true;
                try{before.restore(true,false);}finally{w.restoringBlockSnapshots=false;}
            }
        }
    }
    private void print(ServerLevel w,Site s,int budget){
        var p=w.getServer().getPlayerList().getPlayer(s.builder);
        if(p==null||p.serverLevel()!=w||!p.isAlive()||p.isSpectator()||!p.mayBuild()||!owner(p,s)
            ||!online(w,s.anchor)||!w.mayInteract(p,s.anchor)
            ||Math.min(s.center.distToCenterSqr(p.position()),s.anchor.distToCenterSqr(p.position()))>112*112){
            s.printing=false;s.reason="施工暂停 · 返回后续建";s.fault=null;
            if(p!=null)say(p,s.reason);return;
        }
        var cells=plan(s.theme).get(s.paid-1);
        int scanned=0;
        while(s.cursor<cells.size()&&budget>0&&scanned++<384){
            var c=cells.get(s.cursor);
            var q=s.center.offset(c.offset);
            if(!intact(w,q,c.block)){
                if(!place(w,p,s,q,c.block)){
                    s.printing=false;s.fault=q;s.reason="施工受阻";
                    say(p,"§e"+s.state()+" · 检查区块、权限和占用，清理后持蓝图续建。");return;
                }
                if(budget%12==0)w.sendParticles(ParticleTypes.END_ROD,q.getX()+.5,q.getY()+1.15,q.getZ()+.5,2,.25,.25,.25,.025);
                budget--;
            }
            s.cursor++;
        }
        if(s.cursor<cells.size()){
            if(w.getGameTime()%20==0)Gate.note(p,s.state());
            return;
        }
        int phase=s.paid;
        s.printing=false;s.completed=Math.max(s.completed,phase);
        s.funded&=~(1<<phase);
        s.paid=s.funded==0?0:Integer.numberOfTrailingZeros(s.funded);
        s.fault=null;s.reason="";setDirty();audit(w,s);
        if(s.active<phase){say(p,s.state()+" · 请复查施工现场。");return;}
        if(phase==2)say(p,"红石粉右击主控台切换五类设备供能 · 优先维持黑洞保护");
        if(phase==3)say(p,"三期物流已启用 · 持漏斗右击折距货栈加入或退出 · 生产设备可选连续生产");
        w.playSound(null,s.center,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1.2f,.65f+phase*.13f);
        say(p,"§b"+NAME[phase-1]+"已启用 · 主控台 "+s.console(phase).toShortString()+
            " · 空手潜行右击空间锚进城，空手潜行右击主控台返回。");
    }
    static void tick(ServerLevel w){
        if(w.dimension()!=HollowGate.KEY)return;
        var d=data(w);
        if(d.sites.isEmpty())return;
        boolean second=w.getGameTime()%20==0;
        int jobs=0;
        for(var s:d.sites.values())if(s.printing)jobs++;
        if(jobs==0&&!second)return;
        for(var s:List.copyOf(d.sites.values())){
            if(s.printing)d.print(w,s,Math.max(4,BATCH/Math.max(1,jobs)));
            if(!second||d.sites.get(s.anchor)!=s)continue;
            audit(w,s);
            boolean linked=s.active>=4&&Relay77.online(w,s.anchor);
            Industry79.tick(w,s.anchor,s.center,s.active,linked,s.owner,s.enabled);
            if(s.active>0){
                var q=s.console(s.active);
                w.sendParticles(ParticleTypes.END_ROD,q.getX()+.5,q.getY()+1.25,q.getZ()+.5,3,.18,.14,.18,.025);
                if(linked){
                    var dock=s.console(4);
                    for(int i=0;i<8;i++){
                        double a=w.getGameTime()*.06+i*Math.PI/4;
                        w.sendParticles(ParticleTypes.END_ROD,dock.getX()+.5+Math.cos(a)*2,dock.getY()+3,dock.getZ()+.5+Math.sin(a)*2,0,0,1,0,.12);
                    }
                }
            }
        }
    }
    private static boolean land(ServerPlayer p,BlockPos feet){
        var w=p.serverLevel();
        if(!w.isLoaded(feet)||!w.getWorldBorder().isWithinBounds(feet)||!w.mayInteract(p,feet)
            ||!w.getBlockState(feet.below()).isFaceSturdy(w,feet.below(),Direction.UP)
            ||!w.getBlockState(feet).isAir()||!w.getBlockState(feet.above()).isAir())return false;
        var vec=Vec3.atBottomCenterOf(feet);
        if(!w.noCollision(p,p.getBoundingBox().move(vec.subtract(p.position()))))return false;
        p.teleportTo(w,vec.x,vec.y,vec.z,180,0);
        p.setDeltaMovement(Vec3.ZERO);p.fallDistance=0;
        return true;
    }
    private static boolean travel(ServerPlayer p,Site s,boolean back){
        var w=p.serverLevel();
        if(p.isPassenger()||p.isVehicle()||p.isSleeping()||!online(w,s.anchor)||!w.mayInteract(p,s.anchor))return false;
        if(!back)return s.active>0&&land(p,s.door());
        for(int r=1;r<=3;r++)for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++){
            if(Math.max(Math.abs(x),Math.abs(z))!=r)continue;
            for(int y=0;y<=1;y++)if(land(p,s.anchor.offset(x,y,z)))return true;
        }
        return false;
    }
    static void enter(ServerPlayer p,BlockPos anchor){
        var s=site(p.serverLevel(),anchor);
        if(s==null)return;
        if(!travel(p,s,false))say(p,"前哨未就绪、未加载或落点受阻。"+s.state());
        else say(p,"§b"+THEME[s.theme]+" · 一期主控台 "+s.console(1).toShortString()+" · 潜行空手右击主控台返锚。");
    }
    static void console(ServerPlayer p,BlockPos at){
        var w=p.serverLevel();
        for(var s:data(w).sites.values())for(int phase=1;phase<=s.completed;phase++){
            if(!at.equals(s.console(phase)))continue;
            var hand=p.getMainHandItem();
            if(hand.isEmpty()&&p.isShiftKeyDown()){
                if(!travel(p,s,true))say(p,"锚点未加载或落点受阻。空间锚 "+s.anchor.toShortString());
                return;
            }
            if(hand.is(Items.REDSTONE)){
                if(!owner(p,s)||!p.mayBuild()){say(p,"仅建造者或管理员可切换集中供能。");return;}
                if(s.active<2){say(p,"能源中枢尚未运行。");return;}
                if(p.getCooldowns().isOnCooldown(Items.REDSTONE))return;
                p.getCooldowns().addCooldown(Items.REDSTONE,15);
                s.enabled=!s.enabled;data(w).setDirty();
                if(!s.enabled)Industry79.remove(w,s.anchor);
                say(p,s.enabled?"§b五类设备集中供能已开启 · 优先黑洞保护 · 同主电池保留 25%。":"集中供能已关闭。");return;
            }
            if(hand.is(R2.item("guide"))){
                if(s.active<5||!owner(p,s)){say(p,"五期基地建造者可持光导器往返本人已加载的枢纽。");return;}
                var hubs=new ArrayList<Site>();
                for(var other:data(w).sites.values())if(other.active==5&&s.owner.equals(other.owner)&&w.isLoaded(other.center))hubs.add(other);
                hubs.sort(Comparator.comparing(h->h.anchor));
                int idx=hubs.indexOf(s);
                if(idx<0||hubs.size()<2){say(p,"没有其他已加载的同主五期枢纽。");return;}
                var dest=hubs.get((idx+1)%hubs.size());
                if(!travel(p,dest,false))say(p,"枢纽落点受阻。");else say(p,"已抵达 "+dest.center.toShortString());
                return;
            }
            if(hand.is(R2.item("plan"))&&p.mayBuild()&&owner(p,s)&&EyeCore.qualified(p)&&online(w,s.anchor)&&w.mayInteract(p,s.anchor)){
                build(p,s.anchor);return;
            }
            Base77.inspect(p,s.anchor);
            return;
        }
        say(p,"等待区域完工。");
    }
}
