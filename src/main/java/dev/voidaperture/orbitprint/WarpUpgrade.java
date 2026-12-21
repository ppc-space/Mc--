package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import static dev.voidaperture.orbitprint.WarpPreview.*;

/** Permanent certification is limited by the actual structure present at the start and commit ticks. */
final class WarpUpgrade {
    static final String[] PARTS={"warp_foot","warp_conduit","warp_repeater","warp_prism","warp_focus","warp_crown"};
    static final String[] NAMES={"折跃基座","折能导轨","中继线圈柱","相位棱镜","引力聚束器","穹轨天线"};
    static String hint(int part){
        return "经典 "+Math.max(1,part)+" 阶 · 棱镜 "+Math.min(5,part+1)+" 阶 · 背包自动装配";
    }
    record Cell(int tier,int x,int y,int z,int part,int variant){
        Cell(int tier,int x,int y,int z,int part){this(tier,x,y,z,part,0);}
        net.minecraft.world.level.block.state.BlockState state(){
            return block().defaultBlockState().setValue(WarpPart.TURN,turn());
        }
        boolean matches(net.minecraft.world.level.block.state.BlockState s){
            return accepts(s.getBlock())&&s.getValue(WarpPart.TURN)/4==variant/4;
        }
        // The authored corner is NW, the authored rail faces north.
        int turn(){
            if(variant!=0)return variant;
            if(part==1)return z<0?0:x>0?1:z>0?2:3;
            return z<0?(x<0?0:1):(x<0?3:2);
        }
        Block block(){return WarpPart.BLOCKS[part];}
        boolean accepts(Block b){return b!=null&&b==block();}
    }
    static final List<Cell> PLAN=plan();
    private static List<Cell> plan(){
        var list=new ArrayList<Cell>();
        for(int t=1;t<=5;t++)for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++){
            if(x==0&&z==0||t>1&&x*z==0)continue;
            list.add(new Cell(t,x,t-1,z,t==1?(x*z==0?1:0):t));
        }
        return List.copyOf(list);
    }
    // Groups of four TURN values select a housing, then its clockwise rotation.
    static final List<Cell> PRISM=prismPlan();
    private static List<Cell> prismPlan(){
        var cells=new ArrayList<Cell>();
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
            int r=Math.abs(x)+Math.abs(z);
            if(r==0||r>3)continue;
            int dir=z<0?0:x>0?1:z>0?2:3;
            cells.add(new Cell(1,x,0,z,0,r==3?4:x*z==0?8+dir:12));
        }
        for(int d=0;d<4;d++){
            int dx=new int[]{0,1,0,-1}[d],dz=new int[]{-1,0,1,0}[d];
            for(int side:new int[]{-1,1}){
                int x=2*dx-side*dz,z=2*dz+side*dx;
                cells.add(new Cell(2,x,1,z,1,4+d));
                cells.add(new Cell(3,x,2,z,2,4+d));
                cells.add(new Cell(4,x,3,z,3,(side<0?4:8)+d));
            }
            cells.add(new Cell(4,2*dx,3,2*dz,3,12+d));
            cells.add(new Cell(4,dx,3,dz,3,16+d));
            cells.add(new Cell(5,dx,4,dz,4,4+d));
        }
        cells.add(new Cell(5,0,5,0,5,4));
        cells.sort(Comparator.comparingInt(Cell::tier));
        return List.copyOf(cells);
    }
    static long filled(ServerLevel w,Node n,ServerPlayer p){
        long mask=0;var plan=n.plan();
        for(int i=0;i<plan.size();i++){
            var c=plan.get(i);BlockPos pos=n.getBlockPos().offset(c.x,c.y,c.z);
            if(w.hasChunkAt(pos)&&w.getWorldBorder().isWithinBounds(pos)&&w.mayInteract(p,pos)
                &&!ProjectionClaims.blocked(w,pos)&&c.matches(w.getBlockState(pos)))mask|=1L<<i;
        }
        return mask;
    }
    static int complete(int mask){return complete(PLAN,mask);}
    static int complete(List<Cell> PLAN,long mask){
        for(int i=0;i<PLAN.size();i++)if((mask&(1L<<i))==0)return PLAN.get(i).tier-1;
        return 5;
    }
    static boolean powersCrystals(int rank,int mask){
        return rank>=1&&complete(mask)>=rank;
    }
    static boolean permits(ServerLevel w,Node n,ServerPlayer p){
        int required=n.kind.tier();
        if(n.rank>=required&&complete(n.plan(),filled(w,n,p))>=required)return true;
        say(p,n.kind.title+"需要 "+required+" 级折跃站。潜行空手右击折跃站查看缺件并升级。");
        return false;
    }
}
