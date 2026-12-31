package dev.voidaperture.hollow;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The first expedition has a connected approach. Farther cities rotate as a unit. */
final class Expedition {
    private static final int STEP=576;
    private static final Block GOLD=Blocks.YELLOW_TERRACOTTA, CYAN=Blocks.CYAN_TERRACOTTA,
        VIOLET=Blocks.AMETHYST_BLOCK, LIGHT=Blocks.SEA_LANTERN;
    private Expedition(){}
    private static int offset(int t){return Math.floorMod(t+STEP/2,STEP)-STEP/2;}
    static boolean reserveLower(int x,int z){
        return Math.abs(offset(x-8))<=78&&Math.abs(offset(z+184))<=78
            || x>=-14&&x<=150&&z>=-215&&z<=-64;
    }
    static boolean inside(int x,int y,int z){
        return y>=89&&y<=181&&Math.hypot(offset(x-8),offset(z+184))<=56;
    }

    // Keep the top five blocks empty even where a bridge passes through a cliff.
    private static void way(ShardGenerator.Strata c,int side,int step,int y,Block paint){
        int a=Math.abs(side);
        if(a>2)return;
        c.clear(y+1,y+5);
        c.put(y-1,Blocks.DEEPSLATE_TILES);
        c.put(y,a==0?step%7==0?LIGHT:paint:a==2?Blocks.SMOOTH_BASALT:Blocks.POLISHED_DEEPSLATE);
        if(a==2){
            c.put(y-2,Blocks.POLISHED_BLACKSTONE_BRICKS);
            if(step%12==0){
                c.put(y-3,Blocks.POLISHED_BASALT);
                c.put(y-4,LIGHT);
            }
        }
    }
    static void draw(ShardGenerator.Strata c,int x,int z,long seed){
        int u=offset(x-8),v=offset(z+184);
        int cx=x-u,cz=z-v;
        boolean first=cx==8&&cz==-184;
        long city=seed^(cx*341873128712L+cz*132897987541L);
        city^=city>>>29;
        if(!first){
            int turns=(int)(city>>>17)&3;
            for(int i=0;i<turns;i++){int t=u;u=-v;v=t;}
        }
        if(Math.abs(u)<=60&&Math.abs(v)<=60)GrandRuin.draw(c,u,v,city);
        if(!first){
            if(v>50&&v<=90)way(c,u,v,100-Math.min(36,v-50),GOLD);
            return;
        }
        // A flat turn at every corner leaves the stair centreline unobstructed.
        if(x>=34&&x<=42&&Math.abs(z+24)<=2)way(c,z+24,x,64,GOLD);
        if(z<=-24&&z>=-122&&Math.abs(x-40)<=2)
            way(c,x-40,z,64+Math.min(36,Math.max(0,(-z-29)/2)),GOLD);
        if(x>=6&&x<=40&&Math.abs(z+120)<=2)way(c,z+120,x,100,GOLD);
        if(z>=-133&&z<=-120)way(c,x-8,z,100,GOLD);

        // East gallery -> radial transfer terminal. 59 blocks of ascent.
        if(x>=64&&x<=97&&Math.abs(z+184)<=2)
            way(c,z+184,x,100+Math.min(28,x-64),VIOLET);
        if(z>=-184&&z<=-156&&Math.abs(x-95)<=2)
            way(c,x-95,z,128+Math.min(22,Math.max(0,z+182)),VIOLET);
        if(x>=95&&x<=108&&Math.abs(z+158)<=2)
            way(c,z+158,x,150+Math.min(9,Math.max(0,x-97)),VIOLET);
    }

    // Align with the seed-dependent port hatch, keeping the central relic free.
    static void dock(ShardGenerator.Strata c,int x,int z,BlockPos ship){
        int port=ship.getX()-9,level=ship.getY()-1,channel=ship.getZ();
        if(x>40&&x<=54&&Math.abs(z+24)<=2)way(c,z+24,x,64,CYAN);
        if(z>=-24&&z<=channel+2&&Math.abs(x-52)<=2)way(c,x-52,z,64,CYAN);
        if(x>=52&&x<port&&Math.abs(z-channel)<=2){
            int dh=level-64;
            way(c,z-channel,x,64+Integer.signum(dh)*Math.min(Math.abs(dh),Math.max(0,x-55)),CYAN);
        }
    }
}
