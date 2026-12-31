package dev.voidaperture.hollow;

import dev.voidaperture.R2;
import dev.voidaperture.RuinNodes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The meridian engine. All coordinates are local except for the absolute deck heights. */
final class GrandRuin {
    private GrandRuin() {}
    private static final Block HULL=Blocks.DEEPSLATE_TILES, EDGE=Blocks.POLISHED_BLACKSTONE_BRICKS,
        STONE=Blocks.SMOOTH_BASALT, WHITE=Blocks.SMOOTH_QUARTZ, LAMP=Blocks.SEA_LANTERN,
        CYAN=Blocks.CYAN_TERRACOTTA, GOLD=Blocks.YELLOW_TERRACOTTA, VIOLET=Blocks.AMETHYST_BLOCK;

    static void draw(ShardGenerator.Strata c,int x,int z,long seed){
        // Mirror the damaged wing, but keep both stairways and the south dock aligned.
        if((seed&1)!=0)x=-x;
        int a=Math.abs(x), b=Math.abs(z);
        int noise=(int)((x*73471L+z*91283L+x*z*227L+(seed>>>7))&7);
        boolean nave=a<=32&&b<=34&&a+b<=56;
        boolean pier=z>=30&&z<=50&&a<=10;
        boolean wing=a>32&&a<=55&&b<=15&&a+b<=63;
        boolean broken=wing&&x<0;
        boolean debris=broken&&a>42+noise/2&&b>2;
        if(!nave&&!pier&&!wing)return;
        c.clear(89,181);
        if(debris){
            if(noise<4){
                int level=96-(a-43)/3+noise/2;
                c.put(level-1,STONE);
                c.put(level,noise==0?CYAN:HULL);
            }
            return;
        }
        boolean rim=nave&&(a==32&&b>15||a+b==56||b==34&&a>10)||pier&&a==10;
        boolean rib=a%8<=1||b%12<=1;
        int depth=wing?4:rib?10:5;
        for(int y=100-depth;y<100;y++)
            c.put(y,y==98&&rim?CYAN:y==100-depth?STONE:EDGE);
        Block tile=rim?WHITE:rib?STONE:HULL;
        if(z>=0&&a==3||b==2&&a>3)tile=(a+b)%7==0?LAMP:b==2&&a>3?VIOLET:CYAN;
        if(z>=23&&z<=30&&a>=4&&a<=14&&b==26)tile=a%4==0?LAMP:GOLD;
        if(Math.abs(z+9)+a==6)tile=a%3==0?LAMP:VIOLET;
        c.put(100,tile);
        if(wing){
            // One loading bay survives. Its twin opens onto sheared floor plates.
            if(a%8<=1&&b>=10&&b<=12){
                int h=broken?4+noise:18;
                for(int i=1;i<=h;i++)c.put(100+i,i==h-1?LAMP:EDGE);
            }
            if(!broken&&a<=49&&b<=12){
                if(a%8<=1)c.put(118,WHITE);
                c.put(119,b<3?Blocks.CYAN_STAINED_GLASS:HULL);
                if(a>=37&&a<=47&&b>=6&&b<=8)
                    for(int i=1;i<=3;i++)c.put(100+i,i==3&&a%5==0?LAMP:STONE);
            }
            if(broken&&a>=38&&a<=42&&b>=5&&b<=9)
                for(int i=0;i<=42-a;i++)c.put(101+i,i==42-a?WHITE:EDGE);
            return;
        }
        if(pier&&a==9&&z%6==0){
            for(int i=1;i<=5;i++)c.put(100+i,i==4?LAMP:EDGE);
        }
        if(!nave)return;

        // Open clerestory with three transverse arches, cut short on the damaged side.
        int bay=Math.min(Math.abs(z+22),Math.min(Math.abs(z-16),Math.abs(z+3)));
        if(bay<=1&&a<=30){
            int ceiling=166-a*a/44;
            boolean fracture=x<-9&&z>10;
            if(a>=27){
                int end=fracture?120+noise:ceiling;
                for(int y=101;y<=end;y++)
                    c.put(y,y%12==0&&bay==0?LAMP:y%12==1?WHITE:a==27?STONE:EDGE);
            }
            if(!fracture){
                for(int i=0;i<4;i++)c.put(ceiling+i,i==0?bay==0&&a%7==0?LAMP:WHITE:EDGE);
            }
        }
        if(a>=28&&a<=30&&z>=-22&&z<=16&&!(x<0&&z>1))
            c.put(150,a==29?CYAN:EDGE);
        if(b==33&&a>=8&&a<=15){
            int end=124+(15-a)*2;
            for(int y=101;y<=end;y++)c.put(y,y==end-1?LAMP:a==8?WHITE:EDGE);
        }

        // First flight ends at z=3 on the transfer gallery. Cross outward, then
        // ascend the second flight at x=+/-22 to the northern archive.
        if(a>=9&&a<=13&&z>=3&&z<=26)flight(c,127-z,a==9||a==13);
        if(a>=7&&a<=26&&z>=0&&z<=3)deck(c,124,z==0||z==3);
        if(a>=20&&a<=24&&z<=-1&&z>=-24)flight(c,124-z,a==20||a==24);
        if(z<=-24&&z>=-30&&a<=25)deck(c,148,z==-24||z==-30);
        if(a<=3&&z==-29)for(int y=149;y<=155;y++)c.put(y,a==3?WHITE:y==154?LAMP:EDGE);
        if(x==0&&z==-27)c.put(149,R2.CACHE.get());
        if(x==2&&z==-27)c.put(149,dev.voidaperture.ArchiveTerminal.city());
        if(x==0&&z==-9)c.put(101,RuinNodes.dormant());
        if(a<=19&&Math.abs(z+9)<=4)engine(c,x,z+9);
    }

    private static void flight(ShardGenerator.Strata c,int y,boolean side){
        c.put(y-2,STONE);
        c.put(y-1,EDGE);
        c.put(y,side?y%6==0?LAMP:GOLD:HULL);
    }
    private static void deck(ShardGenerator.Strata c,int y,boolean side){
        c.put(y-2,EDGE);c.put(y-1,STONE);c.put(y,side?GOLD:HULL);
    }

    // A broken rotor surrounds a suspended faceted bearing visible from the dock.
    private static void engine(ShardGenerator.Strata c,int x,int dz){
        int a=Math.abs(x),b=Math.abs(dz);
        for(int t=-19;t<=19;t++){
            int d=x*x+t*t, y=136+t;
            if(a+b+Math.abs(t)<=6){
                c.put(y,a+b+Math.abs(t)<=3||x==0||t==0?LAMP:VIOLET);
            }else if(b<=2&&d>=196&&d<=361){
                if(x>4&&t>7&&x+t>19)continue;
                boolean tooth=a<=2||Math.abs(t)<=2||Math.abs(a-Math.abs(t))<=1;
                if(d>289&&!tooth)continue;
                c.put(y,d<225?tooth?LAMP:CYAN:tooth?WHITE:b==2?STONE:EDGE);
            }else if(b<=1&&d<196&&d>=64&&(x==0||t==0||a==Math.abs(t))){
                c.put(y,b==1?GOLD:EDGE);
            }
        }
    }
}
