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
        return switch(part){
            case 0->"一级折跃站 · 与控制器同高，放在四角";
            case 1->"一级折跃站 · 与控制器同高，放在四边正中";
            default->"折跃站第 "+part+" 层 · 四角各 1 个，放在"+NAMES[part==2?0:part-1]+"上";
        };
    }
    record Cell(int tier,int x,int y,int z,int part){
        // The authored corner is NW, the authored rail faces north.
        int turn(){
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
    static int filled(ServerLevel w,Node n,ServerPlayer p){
        int mask=0;
        for(int i=0;i<PLAN.size();i++){
            var c=PLAN.get(i);BlockPos pos=n.getBlockPos().offset(c.x,c.y,c.z);
            if(w.hasChunkAt(pos)&&w.getWorldBorder().isWithinBounds(pos)&&w.mayInteract(p,pos)
                &&!ProjectionClaims.blocked(w,pos)&&c.accepts(w.getBlockState(pos).getBlock()))mask|=1<<i;
        }
        return mask;
    }
    static int complete(int mask){
        for(int i=0;i<PLAN.size();i++)if((mask&(1<<i))==0)return PLAN.get(i).tier-1;
        return 5;
    }
    static boolean powersCrystals(int rank,int mask){
        return rank>=1&&complete(mask)>=rank;
    }
    static boolean permits(ServerLevel w,Node n,ServerPlayer p){
        int required=n.kind.tier();
        if(n.rank>=required&&complete(filled(w,n,p))>=required)return true;
        say(p,n.kind.title+"需要 "+required+" 级折跃站。潜行空手右击折跃站查看缺件并升级。");
        return false;
    }
}
