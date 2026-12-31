package dev.voidaperture.hollow;

import dev.voidaperture.R2;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Stranded survey vessel. Coordinates are relative to the sample hall, bow towards -Z. */
final class ResearchShip {
    private static final Block HULL=Blocks.POLISHED_DEEPSLATE, FRAME=Blocks.DEEPSLATE_TILES;
    private static final Block PLATE=Blocks.SMOOTH_QUARTZ, WINDOW=Blocks.CYAN_STAINED_GLASS;
    private static final Block LAMP=Blocks.SEA_LANTERN, TRIM=Blocks.YELLOW_TERRACOTTA;
    private ResearchShip(){}

    static void draw(ShardGenerator.Strata c,int x,int z,int floor,long seed){
        int a=Math.abs(x);
        if(a>18||Math.abs(z)>26)return;
        // The two broken sides mirror from ship to ship, without shifting the centreline.
        int side=((seed^(seed>>>32))&1)==0?x:-x;
        int width=z<-15?9-(-15-z+1)/2:z>13?9-(z-13)/2:9;
        if(a>width||z>20){
            if(z>20&&a<=3){
                c.clear(floor-2,floor+5);
                c.put(floor-1,FRAME);
                c.put(floor,a==3?z%3==0?LAMP:TRIM:HULL);
            }else if(a>=10)outrigger(c,side,z,floor);
            return;
        }

        boolean bridge=z<=-13;
        int roof=bridge?11:z< -7?10:z<=6?8:6;
        int inset=width-a;
        int keel=Math.min(6,inset+2);
        c.clear(floor-8,floor+roof+3);
        // Chamfered underside, interrupted by transverse frames.
        for(int k=1;k<=keel;k++)
            c.put(floor-k,k==keel&&a==1&&z%5==0?LAMP:k==keel||z%6==0?FRAME:HULL);
        boolean rim=inset==0||z==-26||z==20;
        boolean hatch=z==20&&a<=2||inset==0&&Math.abs(z)<=1;
        boolean torn=side>0&&inset<=3&&Math.abs(z+5)+inset<=3;
        Block deck=a==2?z%5==0?LAMP:Blocks.CYAN_TERRACOTTA:
                Math.abs(z)<=1&&a>=4?TRIM:rim?FRAME:HULL;
        c.put(floor,deck);
        if(!torn){
            if(rim){
                for(int k=1;k<roof;k++){
                    if(hatch&&k<=4)continue;
                    boolean glass=bridge?k>=7&&k<=9:k>=2&&k<=3&&z%5!=0;
                    c.put(floor+k,glass?WINDOW:k==1||k==roof-1?FRAME:k==5?TRIM:PLATE);
                }
            }
            c.put(floor+roof,inset<=1||z%6==0?FRAME:
                    a<=2&&z<7?WINDOW:a==4?Blocks.CYAN_TERRACOTTA:PLATE);
            if(!rim&&a==3&&z%5==0)c.put(floor+roof-1,LAMP);
        }else if(inset==0&&z%2==0){
            c.put(floor+1,FRAME);
            c.put(floor+2,Blocks.AMETHYST_BLOCK);
        }
        if(rim)return;

        // A continuous three-wide stair leads straight from the relic hall to the bridge.
        if(bridge){
            c.put(floor+5,a==2?TRIM:HULL);
            if(z==-20&&a<=4)c.put(floor+6,a==0?R2.CACHE.get():a==3?LAMP:FRAME);
            if(x==2&&z==-20)c.put(floor+6,dev.voidaperture.ArchiveTerminal.ship());
            if(z==-21&&a==3)c.put(floor+7,Blocks.LIGHT_BLUE_STAINED_GLASS);
            if(z==-16&&a==4)c.put(floor+6,Blocks.POLISHED_BLACKSTONE);
            if(z==-14&&a==5){
                for(int k=12;k<=17;k++)c.put(floor+k,k==17?LAMP:FRAME);
            }
        }else if(z<=-9&&a<=1){
            int step=-8-z;
            c.put(floor+step-1,FRAME);
            c.put(floor+step,a==0?TRIM:HULL);
        }
        // Sealed specimen columns, workbenches and a lamp ring around the central berth.
        if(z>=-11&&z<=5&&!torn){
            if(a==6&&(z==-10||z==-5||z==4)){
                for(int k=1;k<=5;k++)c.put(floor+k,k==1||k==5?LAMP:
                        k==3?Blocks.AMETHYST_BLOCK:Blocks.PURPLE_STAINED_GLASS);
            }else if(a==5&&Math.abs(z)>=3)c.put(floor+1,PLATE);
            if(a+Math.abs(z)==3)c.put(floor,a==0||z==0?LAMP:Blocks.AMETHYST_BLOCK);
        }
        // Aft pressure door and paired reactors. The aisle stays open even in the wreck.
        if(z==7){
            for(int k=1;k<roof;k++)if(a>2||k>4)
                c.put(floor+k,k==5&&a<=2?LAMP:a==3?TRIM:FRAME);
        }else if(z>8&&z<17&&a>=4&&a<=6){
            int d=Math.abs(a-5)+Math.abs(z-12);
            if(d<=2)for(int k=1;k<=5;k++)
                c.put(floor+k,k==1||k==5?FRAME:d==0?LAMP:WINDOW);
        }
    }

    private static void outrigger(ShardGenerator.Strata c,int side,int z,int y){
        int a=Math.abs(side);
        // Swept spars and independent drive nacelles, one with a sheared nozzle.
        int sweep=z-(a-10);
        boolean spar=sweep>=-6&&sweep<=4;
        int end=side>0?18:24;
        boolean pod=a>=12&&a<=16&&z>=4&&z<=end;
        if(!spar&&!pod)return;
        c.clear(y-5,y+10);
        if(spar){
            c.put(y-1,FRAME);
            c.put(y,sweep==-6?TRIM:sweep==4?FRAME:PLATE);
            if(a==18)c.put(y+1,sweep%3==0?LAMP:HULL);
        }
        if(!pod)return;
        int span=Math.min(3,4-Math.abs(a-14));
        for(int k=-span;k<=span;k++){
            int r=Math.max(Math.abs(a-14),Math.abs(k));
            c.put(y+k,z==end&&r<=1?side>0?Blocks.BLACKSTONE:LAMP:
                    z%5==0||z==end?FRAME:k==0?Blocks.CYAN_TERRACOTTA:HULL);
        }
        if(a==14&&z>=9&&z<16){
            int fin=z-5;
            for(int k=4;k<=fin;k++)c.put(y+k,k==fin?TRIM:FRAME);
        }
    }
}
