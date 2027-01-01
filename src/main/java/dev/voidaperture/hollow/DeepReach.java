package dev.voidaperture.hollow;

import dev.voidaperture.R2;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import static dev.voidaperture.hollow.ShardGenerator.field;

/** Two mineral shelves separated by a wandering axial fissure, below the regular islands. */
final class DeepReach {
    private DeepReach(){}

    // Resolve the registered ores only during world generation, after block registration.
    private static final class Ores {
        static final Block IRON=Block.byItem(R2.item("deepslate_rift_iron_ore"));
        static final Block PRISM=Block.byItem(R2.item("deepslate_refraction_ore"));
        static final Block OLD_IRON=Block.byItem(R2.item("rift_iron_ore"));
        static final Block OLD_PRISM=Block.byItem(R2.item("refraction_ore"));
    }

    private static boolean natural(ShardGenerator.Strata c){
        // Refuse an entire column at a station, staircase, old light shaft or gantry.
        for(int y=Math.max(c.low,5),end=Math.min(c.high,38);y<=end;y++){
            Block b=c.cells[y];
            if(b!=null&&b!=Blocks.BLACKSTONE&&b!=Blocks.BASALT&&b!=Blocks.DEEPSLATE
                    &&b!=Blocks.TUFF&&b!=Blocks.CALCITE&&b!=Blocks.SMOOTH_BASALT
                    &&b!=Ores.OLD_IRON&&b!=Ores.OLD_PRISM)return false;
        }
        return true;
    }

    static void draw(ShardGenerator.Strata c,long seed,int x,int z,double wild,double outer){
        if(outer<=0||wild<=-.42)return;
        double province=field(seed+7601,x,z,211)+.32*wild-(1-outer)*1.25;
        if(province<-.22)return;
        int u=x+(int)Math.round(29*field(seed+7602,x,z,83));
        int v=z+(int)Math.round(26*field(seed+7603,x,z,97));
        double side=field(seed+7604,u,v,89)+.16*field(seed+7605,x,z,27);
        double band=Math.abs(side);
        if(band>.64)return;
        double grain=field(seed+7606,x,z,13);
        double capacity=.36+Math.min(.2,province*.33)+.064*grain;
        if(band>capacity||!natural(c))return;

        // A few level stone tongues cross the gap. Elsewhere leave a clear vertical drop.
        double seam=field(seed+7607,x,z,38);
        boolean bridge=Math.abs(seam)<.056;
        if(band<.075+.025*grain&&!bridge){
            c.clear(5,38);
            return;
        }
        double roll=field(seed+7608,x,z,51);
        int floor=15+(int)Math.round(3*roll+1.5*grain+4*side);
        int root=Math.max(5,floor-3-(int)(12*(capacity-band)));
        int ceiling=31+(int)Math.round(2*roll+2*seam+grain);
        ceiling=Math.max(floor+6,ceiling);
        c.clear(floor+1,ceiling-1);

        // Short ore seams run along the inside of a lip. Only one bed per column
        // can carry ore; fractured white bands show where the mineral bed outcrops.
        boolean vein=band<.25&&Math.abs(seam-.34)<.044&&field(seed+7609,u,v,8)>.31;
        for(int y=root;y<=floor;y++){
            if(c.cells[y]!=null)continue;
            int depth=floor-y;
            Block b=depth==0?(bridge?Blocks.TUFF:Blocks.BLACKSTONE)
                    :depth==1&&band<.19?Blocks.CALCITE:y==root?Blocks.BASALT:Blocks.DEEPSLATE;
            if(vein&&depth==2)b=side<0?Ores.PRISM:Ores.IRON;
            c.put(y,b);
        }

        // The independent roof field leaves skylights and open ends. Crystal length
        // follows the centre of each clump, keeping at least four air blocks below.
        double canopy=.48*province+.42*grain-.52*seam+.22*side;
        if(canopy<.085||bridge)return;
        int thickness=2+Math.min(5,(int)(canopy*6));
        for(int y=ceiling;y<=Math.min(38,ceiling+thickness);y++)
            if(c.cells[y]==null)c.put(y,y==ceiling?Blocks.SMOOTH_BASALT:Blocks.DEEPSLATE);
        double peak=field(seed+7610,u,v,6)+grain*.3;
        if(peak<=.36)return;
        int length=Math.min(ceiling-floor-5,1+(int)((peak-.36)*15));
        for(int n=1;n<=length;n++){
            Block b=n<=2?Blocks.PURPUR_BLOCK:n*3<=length*2?Blocks.AMETHYST_BLOCK:Blocks.PURPLE_STAINED_GLASS;
            if(n==length&&peak>.94)b=Blocks.SEA_LANTERN;
            c.put(ceiling-n,b);
        }
    }
}
