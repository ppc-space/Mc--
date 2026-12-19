package dev.voidaperture.orbitprint;

import dev.voidaperture.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.*;
import static dev.voidaperture.orbitprint.WarpPreview.*;

/** Permanent certification is limited by the actual structure present at the start and commit ticks. */
final class WarpUpgrade {
    record Cell(int tier,int x,int y,int z,String name){
        boolean accepts(Block b){
            if(tier!=1||x*z!=0)return b==block();
            return b==Blocks.COPPER_BLOCK||b==Blocks.EXPOSED_COPPER||b==Blocks.WEATHERED_COPPER||b==Blocks.OXIDIZED_COPPER
                ||b==Blocks.WAXED_COPPER_BLOCK||b==Blocks.WAXED_EXPOSED_COPPER||b==Blocks.WAXED_WEATHERED_COPPER||b==Blocks.WAXED_OXIDIZED_COPPER;
        }
        Block block(){
            return switch(tier){
                case 1->x*z==0?Blocks.COPPER_BLOCK:Blocks.IRON_BLOCK;
                case 2->Blocks.AMETHYST_BLOCK;
                case 3->Blocks.TINTED_GLASS;
                case 4->Blocks.CRYING_OBSIDIAN;
                case 5->Blocks.GOLD_BLOCK;
                default->throw new IllegalArgumentException();
            };
        }
    }
    static final List<Cell> PLAN=plan();
    private static List<Cell> plan(){
        var list=new ArrayList<Cell>();
        var names=new String[]{"","","紫水晶块","遮光玻璃","哭泣的黑曜石","金块"};
        for(int t=1;t<=5;t++)for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++){
            if(x==0&&z==0||t>1&&x*z==0)continue;
            list.add(new Cell(t,x,t-1,z,t==1?(x*z==0?"铜块":"铁块"):names[t]));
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
    static boolean permits(ServerLevel w,Node n,ServerPlayer p){
        int required=n.kind.tier();
        if(n.rank>=required&&complete(filled(w,n,p))>=required)return true;
        say(p,n.kind.title+"需要 "+required+" 级折跃站。潜行空手右击折跃站查看缺件并升级。");
        return false;
    }
}
