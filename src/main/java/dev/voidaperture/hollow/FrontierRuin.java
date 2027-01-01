package dev.voidaperture.hollow;

import dev.voidaperture.FrontierVault;
import dev.voidaperture.RuinNodes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Columns in the site's reversible local frame. The approach, active stairs,
 * landing and vault never depend on the fracture field. */
final class FrontierRuin {
    private FrontierRuin(){}
    private static final Block PLATE=Blocks.DEEPSLATE_TILES, STEEL=Blocks.SMOOTH_BASALT,
        BLACK=Blocks.POLISHED_BLACKSTONE_BRICKS, BONE=Blocks.CALCITE, GOLD=Blocks.YELLOW_TERRACOTTA,
        LAMP=Blocks.SEA_LANTERN, CYAN=Blocks.CYAN_TERRACOTTA, WINDOW=Blocks.CYAN_STAINED_GLASS,
        WHITE=Blocks.SMOOTH_QUARTZ, GEM=Blocks.AMETHYST_BLOCK, VIOLET=Blocks.PURPUR_BLOCK,
        MIRROR=Blocks.LIGHT_BLUE_STAINED_GLASS, INK=Blocks.TINTED_GLASS, RUST=Blocks.RED_TERRACOTTA,
        HOT=Blocks.SHROOMLIGHT, BRASS=Blocks.ORANGE_TERRACOTTA, SLAG=Blocks.POLISHED_BASALT;

    static int entryZ(int kind){return switch(kind){case 0->68;case 1->67;default->70;};}
    static int height(int kind){return switch(kind){case 0->99;case 1->133;default->25;};}
    static void draw(ShardGenerator.Strata c,int x,int z,long seed,int kind){
        if(Math.abs(x)>96||Math.abs(z)>96)return;
        if((seed&1)!=0)x=-x;
        int a=Math.abs(x),b=Math.abs(z);
        double wear=ShardGenerator.field(seed^0x98b3L,x,z,11);
        switch(kind){
            case 0->yard(c,x,z,a,b,wear,seed);
            case 1->shrine(c,x,z,a,b,wear,seed);
            case 2->forge(c,x,z,a,b,wear,seed);
            default->{return;}
        }
        if(a+b==0)c.put(height(kind),FrontierVault.block(kind));
    }
    private static void deck(ShardGenerator.Strata c,int y,Block top){
        c.put(y-2,BLACK);c.put(y-1,STEEL);c.put(y,top);
        c.clear(y+1,y+4);
    }
    private static void landing(ShardGenerator.Strata c,int y,int a,int b,Block stripe){
        int d=Math.max(a,b);
        deck(c,y,d==5?(a==b?LAMP:stripe):d==1?BONE:PLATE);
        if(d==5&&a==b){
            for(int h=1;h<=5;h++)c.put(y+h,h==4?LAMP:h==5?stripe:BLACK);
        }
    }

    // A ship hangs open in the gantry. Its stern is torn off behind the bridge.
    // The two yellow catwalks gain one block every two columns, above the slip.
    private static void yard(ShardGenerator.Strata c,int x,int z,int a,int b,double wear,long seed){
        if(b>89||a>45||a+b>111)return;
        int bay=Math.floorMod(z+9,18);
        boolean girder=bay<=2;
        int aft=-54+(int)(wear*9);
        boolean quay=a>=25&&a<=40&&z>=-70&&z<=72;
        boolean pier=z>=56&&z<=86&&a<=33;
        boolean stern=z<aft;
        boolean cut=stern&&x>0&&wear<.25;
        if(!quay&&!pier&&a>33)return;
        c.clear(64,149);
        if((quay||pier)&&!cut){
            boolean edge=a==25||a==40||z==86;
            deck(c,76,edge?(bay==1?LAMP:BONE):a==30||z==62?GOLD:PLATE);
            if(girder||pier&&a%8<2)
                for(int y=66;y<74;y++)c.put(y,y==68?CYAN:BLACK);
            if(quay&&a>=36&&a<=38&&bay>=7&&bay<=10&&wear>.09)
                for(int y=77;y<=79;y++)c.put(y,y==79?STEEL:bay==8?GOLD:BLACK);
        }
        // Opposed travelling cranes, broken at different reach on each rail.
        if(girder&&a>=6&&a<=35&&z>=-66&&z<=52){
            int rib=Math.floorDiv(z+9,18);
            int h=128+Math.floorMod(seed+rib*7,13);
            boolean snapped=(x>0)==(((seed>>>(rib+12))&1)!=0);
            int end=snapped?h-19+(int)(wear*10):h;
            if(a>=30&&a<=34)
                for(int y=77;y<=end;y++)c.put(y,y%11==0?GOLD:a==32&&bay==1?LAMP:BLACK);
            if(!snapped){
                int top=h-Math.max(0,30-a)/5;
                for(int y=top-2;y<=top;y++)c.put(y,y==top-1?GOLD:STEEL);
                if(a==8&&bay==1){
                    for(int y=top-15;y<top-2;y++)c.put(y,BLACK);
                    c.put(top-16,LAMP);
                }
            }
        }
        // The keel and ribs support an interior cargo hold under the command deck.
        if(a<=24&&z<=55&&z>=-78){
            int beam=Math.min(23,7+(55-z)/2);
            if(a<=beam){
                int keel=70+a*a/31;
                if(!stern||wear>.05){
                    c.put(keel-1,BLACK);c.put(keel,a<=2?CYAN:STEEL);
                    if(a>=beam-1||girder&&a>=beam-4){
                        int tip=stern?89+(int)(wear*12):a>=beam-1?103:96;
                        for(int y=keel;y<=tip;y++)
                            c.put(y,y==tip?BONE:y%9==0?CYAN:y>98?WINDOW:PLATE);
                    }
                    if(a<=beam-3)deck(c,88,a==2?CYAN:STEEL);
                    if((z<19||a<4)&&!(stern&&wear<.55))
                        deck(c,98,a==beam-2?BONE:a==2?(bay==1?LAMP:GOLD):PLATE);
                    if(a>=10&&z>=-36&&z<=-10&&bay<3)
                        for(int y=99;y<=111-a/3;y++)c.put(y,y%5==0?LAMP:CYAN);
                }else if(girder&&wear>-.3)deck(c,keel-4,BLACK);
            }
        }
        if(z>=12&&z<=56&&a>=10&&a<=16){
            int y=76+(56-z)/2;
            c.clear(y+1,105);
            deck(c,y,a==10||a==16?(z%8==0?LAMP:GOLD):STEEL);
        }
        if(z>=12&&z<=32&&a>=5&&a<=8){
            int hold=98-(z-12)/2;
            c.clear(hold+1,100);
            deck(c,hold,a==5?CYAN:STEEL);
        }
        if(z>=9&&z<=12&&a<=18||z>=0&&z<9&&a<=3)
            deck(c,98,z==10||a==0?GOLD:PLATE);
        if(a<=7&&b<=7)landing(c,98,a,b,GOLD);
        if(x==5&&z==68)c.put(77,RuinNodes.dormant());
    }

    // Four paired mirror courts. A faceted lantern is suspended inside the
    // open roof; its inverted facets are visible through the walkable glass.
    private static void shrine(ShardGenerator.Strata c,int x,int z,int a,int b,double wear,long seed){
        int n=Math.max(a,b),m=Math.min(a,b),d=a+b;
        if(n>82||d>91)return;
        boolean porch=n>=58&&m<=14;
        boolean cloister=d>=57&&d<=70;
        boolean spoke=m<=4&&n<=60;
        int u=Math.abs(a-29),v=Math.abs(b-29),tip=u+v;
        if(d>71&&!porch&&tip>13)return;
        c.clear(89,187);
        if(porch||cloister&&(m<17||wear>-.4)){
            deck(c,104,d==61||d==66||m==3?(n%7==0?LAMP:VIOLET):WHITE);
            if(m>=9&&m<=11&&n>=68&&n<=71){
                for(int y=105;y<=125;y++)c.put(y,y==122?LAMP:y%5==0?VIOLET:BONE);
            }
            if(n>=68&&n<=71&&m<=10)deck(c,128-m/3,MIRROR);
        }
        if(tip<=12){
            int quadrant=(x>0?2:0)+(z>0?1:0);
            boolean split=((seed>>>8)&3)==quadrant;
            int crown=split?130+(int)(wear*11):179-2*tip;
            for(int y=90+tip;y<=crown;y++){
                if(tip<7&&y>=104&&y<=122)continue;
                if(y>=104&&y<=114&&(u<=2||v<=2))continue;
                if(tip>8&&y>134)continue;
                c.put(y,y==crown?LAMP:u==0||v==0?WHITE:
                    y%12<=1?GEM:y<104?VIOLET:tip>=7?MIRROR:WINDOW);
            }
            deck(c,104,tip<=2?GEM:WHITE);
        }
        if(d>=26&&d<=48&&m>=7&&wear>.1){
            int y=95+(int)(wear*8);
            deck(c,y,d%6==0?GEM:MIRROR);
        }
        if(spoke){
            int y=104+Math.min(28,(60-n)*7/11);
            deck(c,y,m==4?(n%8==0?LAMP:VIOLET):m==0?MIRROR:WHITE);
        }
        if(d<=22){
            int top=184-d;
            if(d<=12){
                int low=145+d;
                for(int y=low;y<=top-11;y++)c.put(y,y==low||m==0?LAMP:d<=5?GEM:MIRROR);
            }
            if(m<=1||d>=17&&wear>-.42){
                c.put(top,WHITE);c.put(top-1,d%4==0?LAMP:VIOLET);
            }
            if(d<=16){
                deck(c,132,d==13?VIOLET:m==0?WHITE:MIRROR);
                if(d<=7)landing(c,132,a,b,VIOLET);
            }
        }
        if(x==7&&z==67)c.put(105,RuinNodes.dormant());
    }

    // Open eight-sided shaft. The orange stair pair runs down opposite banks
    // to a transverse bridge above the hot floor. No simulated fluids or fire.
    private static void forge(ShardGenerator.Strata c,int x,int z,int a,int b,double wear,long seed){
        int r=Math.max(Math.max(a,b),(a+b)*7/10);
        if(r>85)return;
        boolean outer=r>=59&&r<=73,entry=b>=64&&a<=14;
        if(!entry&&r>73&&wear<.2)return;
        c.clear(5,104);
        if(outer||entry){
            if(entry||a<=24||wear>-.53){
                for(int y=52+(int)(wear*6);y<=61;y++)c.put(y,y==58?RUST:SLAG);
                deck(c,64,r==60||r==72||a==16?(b%7==0?HOT:BRASS):BLACK);
            }
        }
        if(r>=56&&r<=59){
            for(int y=6;y<=64;y++)
                c.put(y,y%13==0?RUST:r==56&&y%13==1?HOT:PLATE);
        }
        if(r<=55){
            if(r>14&&wear>-.35){
                int low=9+(int)(wear*3);
                deck(c,low,r%9==0||wear>.67?HOT:wear>.46?RUST:BLACK);
            }
            if(r>=42&&r<=48&&wear>-.5)deck(c,40,r==43?BRASS:STEEL);
            if(r>=28&&r<=34&&wear>-.62)deck(c,24,r==32?HOT:PLATE);
        }
        // Banks of tapered chimneys flank the open chasm.
        int stack=Math.max(Math.abs(a-39),Math.abs(b-28));
        if(stack<=8){
            int q=(x>0?2:0)+(z>0?1:0);
            int top=83+(int)((seed>>>(10+q*5))&15);
            if(q==((seed>>>4)&3))top=49+(int)(wear*14);
            for(int y=9;y<=top;y++){
                int rim=y<38?8:y<59?7:6;
                if(stack>rim||stack<rim-2&&y>14)continue;
                c.put(y,stack<rim-2?HOT:y==top?BRASS:y%12==0?HOT:y%12<3?RUST:SLAG);
            }
        }
        if(a>=11&&a<=19&&b<=64){
            int y=24+Math.max(0,(b-4)*2/3);
            c.clear(y+1,70);
            deck(c,y,a==11||a==19?(b%6==0?HOT:BRASS):PLATE);
        }
        if(b<=4&&a<=32)deck(c,24,b==4?BRASS:STEEL);
        if(a<=8&&b<=8){
            for(int y=6;y<=21;y++)c.put(y,y%6==0?HOT:BLACK);
            landing(c,24,a,b,BRASS);
        }
        if(x==5&&z==70)c.put(65,RuinNodes.dormant());
    }
}

