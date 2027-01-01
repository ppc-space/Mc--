package dev.voidaperture.hollow;

import dev.voidaperture.R2;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import static dev.voidaperture.hollow.ShardGenerator.field;

/** Province names follow the dominant band. Relief fades independently on both
 * sides of the boundary, with narrow incursions from the neighbouring band. */
final class Province77 {
    private Province77(){}
    private static final double EDGE=.19;
    private static final class Ore {
        static final Block PRISM=Block.byItem(R2.item("refraction_ore"));
        static final Block IRON=Block.byItem(R2.item("deepslate_rift_iron_ore"));
    }
    private static double climate(long seed,int x,int z){
        int u=x+(int)(159*field(seed+7701,x,z,361));
        int v=z+(int)(173*field(seed+7702,x,z,397));
        return field(seed+7703,u,v,863)+.32*field(seed+7704,x,z,252);
    }
    static int kind(long seed,int x,int z){
        double band=climate(seed,x,z);
        return band>EDGE?1:band< -EDGE?2:0;
    }
    private static double fade(double t){
        return t<=0?0:t>=1?1:t*t*(3-2*t);
    }
    static void draw(ShardGenerator.Strata c,long seed,int x,int z,double wild,double outer){
        if(outer<=0||wild<=-.43)return;
        double density=outer*fade((wild+.43)/.43);
        double band=climate(seed,x,z);
        double side=fade((Math.abs(band)-EDGE+.12)/.24);
        double flow=field(seed+7705,x,z,78);
        double grit=field(seed+7706,x,z,18);
        if(side<1)shoal(c,seed,x,z,density*(1-side),flow,grit);
        if(side>0){
            if(band>0)prism(c,seed,x,z,density*side,flow,grit);
            else canyon(c,seed,x,z,density*side,flow,grit);
        }
    }
    // Wind-swept suspended ribs. Narrow bands break up into smaller, lower
    // satellites at their extremities. The pale underside marks copper lenses.
    private static void shoal(ShardGenerator.Strata c,long seed,int x,int z,double strength,double flow,double grit){
        double stream=field(seed+7711,x,z,116)+.20*flow+.065*grit;
        double width=strength*(.13+.062*grit+.035*flow);
        if(Math.abs(stream)>=width)return;
        double grain=field(seed+7712,x,z,7);
        double mass=(width-Math.abs(stream))*6+.21*grain-.11;
        if(mass<=0||strength<.1)return;
        int y=130+(int)Math.round(19*flow+5*grit+3*mass);
        int depth=1+(int)(mass*10);
        boolean copper=depth>=5&&grain>.53&&Math.abs(stream)<.029&&field(seed+7713,x,z,4)>.49;
        for(int i=0;i<depth;i++){
            if(c.cells[y-i]!=null)continue;
            c.put(y-i,i==0?Blocks.DIORITE:i==depth-1?Blocks.CALCITE:
                i==depth-2&&copper?Blocks.COPPER_ORE:i==2?Blocks.TUFF:Blocks.SMOOTH_BASALT);
        }
    }
    // Broken ledges with a transparent apron, opaque root and variable spires.
    private static void prism(ShardGenerator.Strata c,long seed,int x,int z,double strength,double flow,double grit){
        double mass=flow+.4*grit+.22-(1-strength)*1.7;
        if(mass<=0||strength<.08)return;
        int floor=93+(int)Math.round(12*flow+5*grit);
        int depth=1+(int)(mass*7);
        double cut=field(seed+7721,x,z,10);
        double crest=(cut+.28*grit-.27)*Math.min(1,mass*2);
        int height=(int)(Math.max(0,crest)*53);
        boolean vein=height>=9&&depth>=4&&Math.abs(cut-.64)<.059&&field(seed+7722,x,z,4)>.53;
        for(int i=0;i<depth;i++){
            if(c.cells[floor-i]!=null)continue;
            c.put(floor-i,i==2&&vein?Ore.PRISM:mass<.16?Blocks.LIGHT_BLUE_STAINED_GLASS:
                i==0||i==depth-1?Blocks.CALCITE:i==1&&height>8?Blocks.AMETHYST_BLOCK:Blocks.DIORITE);
        }
        for(int i=1;i<=height;i++){
            if(c.cells[floor+i]!=null)continue;
            c.put(floor+i,i==height&&height>32&&cut>.93&&field(seed+7723,x,z,3)>.66?Blocks.SEA_LANTERN:
                i==1?Blocks.CALCITE:i*4>height*3?Blocks.LIGHT_BLUE_STAINED_GLASS:
                i*3>height?Blocks.CYAN_STAINED_GLASS:Blocks.PURPLE_STAINED_GLASS);
        }
    }
    private static boolean stone(Block b){
        return b==Blocks.BASALT||b==Blocks.SMOOTH_BASALT||b==Blocks.BLACKSTONE||
            b==Blocks.CALCITE||b==Blocks.TUFF||b==Blocks.DEEPSLATE;
    }
    // Strip natural strata only. Protected columns, old structures, optics and
    // previous ore seams stay intact. Ragged pipes grow below both fault lips.
    private static void canyon(ShardGenerator.Strata c,long seed,int x,int z,double strength,double flow,double grit){
        double fault=Math.abs(field(seed+7731,x,z,127)+.32*flow+.085*grit);
        double reach=strength*(.39+.09*grit);
        if(fault>=reach||strength<.1)return;
        double inner=reach*.34;
        if(fault<inner){
            int from=Math.max(c.low,5),to=Math.min(c.high,99);
            for(int y=from;y<=to;y++)if(c.cells[y]!=null&&!stone(c.cells[y]))return;
            c.clear(from,to);
            return;
        }
        double ridge=(reach-fault)/(reach-inner);
        double note=field(seed+7732,x,z,6);
        double height=strength*(ridge+.41*note+.16*grit);
        if(height<.16)return;
        int cap=44+(int)Math.round(10*flow+5*grit+17*height);
        int foot=Math.max(6,cap-(int)(42*height+4));
        boolean iron=height>.72&&Math.abs(note-.37)<.065&&field(seed+7733,x,z,5)>.43;
        for(int y=foot;y<=cap;y++){
            if(c.cells[y]!=null)continue;
            c.put(y,y==foot?Blocks.RED_TERRACOTTA:y==foot+2&&iron?Ore.IRON:
                y==cap||y<foot+4?Blocks.BLACKSTONE:note>.12?Blocks.BASALT:Blocks.SMOOTH_BASALT);
        }
    }
}
