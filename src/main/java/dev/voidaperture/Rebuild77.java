package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

/** Only the chosen footprint survives a restart. A bonus always depends on the real blocks. */
final class Rebuild77 {
    private Rebuild77(){}
    private static final Block ROCK=Blocks.POLISHED_DEEPSLATE, LIGHT=Blocks.SEA_LANTERN,
        CU=Blocks.WAXED_CUT_COPPER, GEM=Blocks.AMETHYST_BLOCK;
    private static final String[] NAMES={"工业基座","供能桁架","轨道接收塔"};
    private record Cell(BlockPos at,Block block){}
    private record Site(BlockPos base,Direction face,List<List<Cell>> phases){}
    private record Preview(BlockPos anchor,BlockPos base,int phase,List<Cell> needs,long expires){}
    private static final WeakHashMap<ServerPlayer,Preview> previews=new WeakHashMap<>();

    private static Site design(BlockPos base,Direction face){
        var floor=new ArrayList<Cell>();
        var frame=new ArrayList<Cell>();
        var dish=new ArrayList<Cell>();
        var right=face.getClockWise();
        for(int x=-2;x<=2;x++)for(int z=-1;z<=1;z++)
            floor.add(new Cell(base.relative(right,x).relative(face,z),x==0&&z!=0?LIGHT:ROCK));
        for(int y=1;y<=3;y++)for(int x:new int[]{-1,1})
            frame.add(new Cell(base.above(y).relative(right,x),y==2?CU:ROCK));
        for(int x=-1;x<=1;x++)frame.add(new Cell(base.above(4).relative(right,x),CU));
        dish.add(new Cell(base.above(5),GEM));
        dish.add(new Cell(base.above(6),GEM));
        dish.add(new Cell(base.above(7),LIGHT));
        for(Direction d:Direction.Plane.HORIZONTAL){
            dish.add(new Cell(base.above(6).relative(d),CU));
            dish.add(new Cell(base.above(7).relative(d,2),ROCK));
        }
        return new Site(base,face,List.of(floor,frame,dish));
    }

    private static final class Index extends SavedData {
        final Map<BlockPos,Site> sites=new HashMap<>();
        static Index get(ServerLevel w){
            return w.getDataStorage().computeIfAbsent(Index::read,Index::new,"void_aperture_rebuild");
        }
        static Index read(CompoundTag root){
            var data=new Index();
            for(Tag row:root.getList("Sites",Tag.TAG_COMPOUND)){
                var n=(CompoundTag)row;
                var anchor=BlockPos.of(n.getLong("Anchor"));
                var base=BlockPos.of(n.getLong("Base"));
                Direction face=Direction.from2DDataValue(n.getInt("Facing")&3);
                int rise=base.getY()-anchor.getY();
                if(rise<0||rise>4)continue;
                for(int i=4;i<=12;i++)if(anchor.relative(face,i).above(rise).equals(base)){
                    data.sites.put(anchor,design(base,face));
                    break;
                }
            }
            return data;
        }
        @Override public CompoundTag save(CompoundTag root){
            var list=new ListTag();
            sites.forEach((anchor,site)->{
                var n=new CompoundTag();
                n.putLong("Anchor",anchor.asLong());
                n.putLong("Base",site.base.asLong());
                n.putInt("Facing",site.face.get2DDataValue());
                list.add(n);
            });
            root.put("Sites",list);
            return root;
        }
    }
    static boolean exists(ServerLevel w,BlockPos anchor){return Index.get(w).sites.containsKey(anchor);}
    static void remove(ServerLevel w,BlockPos anchor){
        var data=Index.get(w);
        if(data.sites.remove(anchor)!=null)data.setDirty();
    }
    private static boolean matches(ServerLevel w,BlockPos pos,Block block){
        var chunk=w.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk!=null&&chunk.getBlockState(pos).is(block);
    }
    private static boolean lit(ServerLevel w,BlockPos anchor){
        return w.dimension()==HollowGate.KEY&&matches(w,anchor,RuinNodes.dormant())
            &&w.getBlockState(anchor).getValue(LIT);
    }
    static void pulse(ServerLevel w,BlockPos anchor){
        var site=Index.get(w).sites.get(anchor);
        if(site==null)return;
        var apex=site.base.above(7);
        double angle=w.getGameTime()*.037;
        for(int i=0;i<6;i++){
            double theta=angle+i*Math.PI/3;
            w.sendParticles(ParticleTypes.END_ROD,apex.getX()+.5+Math.cos(theta)*1.4,
                apex.getY()+1.15,apex.getZ()+.5+Math.sin(theta)*1.4,0,0,1,0,.075);
        }
    }
    static int stage(ServerLevel w,BlockPos anchor){
        if(!lit(w,anchor))return 0;
        var site=Index.get(w).sites.get(anchor);
        return site==null?0:intact(w,site);
    }
    private static int intact(ServerLevel w,Site site){
        int n=0;
        for(var phase:site.phases){
            for(Cell c:phase)if(!matches(w,c.at,c.block))return n;
            n++;
        }
        return n;
    }
    private static boolean free(ServerPlayer p,Cell c){
        var w=p.serverLevel();
        var q=c.at;
        return !w.isOutsideBuildHeight(q)&&w.getWorldBorder().isWithinBounds(q)&&w.isLoaded(q)
            &&w.getBlockState(q).isAir()&&w.getFluidState(q).isEmpty()&&w.getBlockEntity(q)==null
            &&w.mayInteract(p,q)&&!ProjectionClaims.blockedForCity(w,q)
            &&w.getEntities((net.minecraft.world.entity.Entity)null,new AABB(q),e->!e.isSpectator()).isEmpty();
    }
    private static Site select(ServerPlayer p,BlockPos anchor){
        for(int y:new int[]{0,1,3,4})for(int d=4;d<=12;d++){
            var face=p.getDirection();
            var site=design(anchor.relative(face,d).above(y),face);
            boolean clear=true;
            check:for(var phase:site.phases)for(Cell c:phase)if(!free(p,c)){clear=false;break check;}
            if(clear)return site;
        }
        return null;
    }
    private static void say(ServerPlayer p,String msg){p.sendSystemMessage(Component.literal(msg));}
    private static boolean pays(ItemStack s,Block b){
        return s.is(b.asItem())&&BuildPrinter.plainBlock(s);
    }
    private static int available(ServerPlayer p,Block b){
        int count=0;
        for(var s:p.getInventory().items)if(pays(s,b))count+=s.getCount();
        return count;
    }

    static void interact(ServerPlayer p,BlockPos anchor){
        var w=p.serverLevel();
        if(!lit(w,anchor)||!p.mayBuild()||!p.mayInteract(w,anchor)||!p.isAlive()||p.isSpectator()
                ||!p.getMainHandItem().is(R2.item("plan")))return;
        if(p.getCooldowns().isOnCooldown(R2.item("plan")))return;
        p.getCooldowns().addCooldown(R2.item("plan"),8);
        var index=Index.get(w);
        var prev=previews.remove(p);
        var site=index.sites.get(anchor);
        boolean first=site==null;
        if(first)site=select(p,anchor);
        if(site==null){
            say(p,"§e前方没有可用工位。换到锚的另一侧面向锚预览，或清出 5×8×5 的空间。");
            return;
        }
        int phase=intact(w,site);
        String where=site.base.toShortString();
        if(phase==3){
            say(p,"§b工业基地 3/3 · 轨道接收塔完好 · "+where);
            return;
        }
        List<Cell> needs=new ArrayList<>();
        Map<Block,Integer> amounts=new LinkedHashMap<>();
        for(Cell c:site.phases.get(phase)){
            if(matches(w,c.at,c.block))continue;
            if(!free(p,c)){
                say(p,"§e"+NAMES[phase]+"暂停 · 请检查 "+c.at.toShortString()+" 的占用、区块或建造权限。");
                return;
            }
            needs.add(c);
            amounts.merge(c.block,1,Integer::sum);
        }
        boolean confirm=prev!=null&&prev.expires>=w.getGameTime()&&prev.anchor.equals(anchor)
            &&prev.base.equals(site.base)&&prev.phase==phase&&prev.needs.equals(needs);
        StringBuilder cost=new StringBuilder();
        boolean ready=true;
        for(var e:amounts.entrySet()){
            int missing=p.isCreative()?0:Math.max(0,e.getValue()-available(p,e.getKey()));
            if(missing>0)ready=false;
            String label=e.getKey()==ROCK?"磨制深板岩":e.getKey()==LIGHT?"海晶灯":e.getKey()==CU?"涂蜡切制铜块":"紫水晶块";
            cost.append("  §f").append(label).append(" ×").append(e.getValue());
            if(missing>0)cost.append(" §c缺 ").append(missing);
        }
        if(p.isShiftKeyDown()&&!confirm){
            say(p,"§e请先普通右击空间锚预览本期，保持选址，15 秒内潜行右击确认。");
            return;
        }
        if(!p.isShiftKeyDown()||!ready){
            previews.put(p,new Preview(anchor.immutable(),site.base,phase,needs,w.getGameTime()+300));
            for(var c:needs)w.sendParticles(p,ParticleTypes.END_ROD,false,c.at.getX()+.5,c.at.getY()+.5,c.at.getZ()+.5,3,.16,.16,.16,.004);
            say(p,"§b第 "+(phase+1)+" 期 · "+NAMES[phase]+" · 基座 "+where+"\n"+cost+
                "\n§7"+(first?"换方向可另选工位。":"原址补建。")+"备齐普通方块，15 秒内潜行右击确认本期。");
            return;
        }
        for(Cell cell:needs){
            if(!place(p,anchor,cell)){
                say(p,"§e施工中止 · "+cell.at.toShortString()+" 无法放置。已建部分保留，再次预览可续建。");
                return;
            }
            if(first){
                index.sites.put(anchor.immutable(),site);
                index.setDirty();
                first=false;
            }
        }
        int done=intact(w,site);
        w.playSound(null,site.base,SoundEvents.BEACON_ACTIVATE,SoundSource.BLOCKS,1f,.7f+done*.2f);
        w.sendParticles(ParticleTypes.END_ROD,site.base.getX()+.5,site.base.getY()+phase*3+1,site.base.getZ()+.5,42,1,.6,1,.045);
        say(p,"§b工业基地 "+done+"/3 · "+(done==3?"轨道接收塔重建完成":"持蓝图右击空间锚继续施工"));
    }

    // Commit one paid block at a time. A denied placement leaves earlier paid cells in place.
    private static boolean place(ServerPlayer p,BlockPos anchor,Cell c){
        var w=p.serverLevel();
        if(!lit(w,anchor)||!p.mayBuild()||!p.getMainHandItem().is(R2.item("plan"))||!free(p,c)
                ||w.captureBlockSnapshots||w.restoringBlockSnapshots||!w.capturedBlockSnapshots.isEmpty())return false;
        var inv=p.getInventory();
        boolean creative=p.isCreative();
        int slot=0;
        if(!creative){
            while(slot<inv.items.size()&&!pays(inv.items.get(slot),c.block))slot++;
            if(slot==inv.items.size())return false;
        }
        var payment=inv.items.get(slot);
        var before=BlockSnapshot.create(w.dimension(),w,c.at,Block.UPDATE_ALL);
        var state=c.block.defaultBlockState();
        boolean published=false;
        try{
            w.captureBlockSnapshots=true;
            try{
                if(!w.setBlock(c.at,state,Block.UPDATE_ALL)||w.capturedBlockSnapshots.size()!=1)return false;
            }finally{
                w.captureBlockSnapshots=false;
                w.capturedBlockSnapshots.clear();
            }
            if(ForgeEventFactory.onBlockPlace(p,before,Direction.UP)||!lit(w,anchor)||!p.isAlive()
                    ||!p.mayBuild()||p.serverLevel()!=w||!p.getMainHandItem().is(R2.item("plan"))
                    ||!w.mayInteract(p,c.at)||!matches(w,c.at,c.block)||creative!=p.isCreative())return false;
            if(!creative){
                if(inv.items.get(slot)!=payment||!pays(payment,c.block))return false;
                payment.shrink(1);
                inv.setChanged();
            }
            published=true;
            var chunk=w.getChunkSource().getChunkNow(c.at.getX()>>4,c.at.getZ()>>4);
            state.onPlace(w,c.at,before.getReplacedBlock(),false);
            w.markAndNotifyBlock(c.at,chunk,before.getReplacedBlock(),state,Block.UPDATE_ALL,512);
            return true;
        }finally{
            if(!published&&matches(w,c.at,c.block)){
                w.restoringBlockSnapshots=true;
                try{before.restore(true,false);}
                finally{w.restoringBlockSnapshots=false;}
            }
        }
    }
}

