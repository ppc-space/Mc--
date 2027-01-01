package dev.voidaperture.hollow;

import dev.voidaperture.FrontierVault;
import dev.voidaperture.RuinNodes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A second silhouette in each province. The terminal, anchor and approach
 * coincide with the original site, including the handedness of the anchor.
 * Build the route last so a broken wall never closes the intended passage. */
final class GrandSites78 {
    private GrandSites78(){}
    private static final Block DARK=Blocks.POLISHED_BLACKSTONE_BRICKS, TILE=Blocks.DEEPSLATE_TILES,
        RIB=Blocks.SMOOTH_BASALT, EDGE=Blocks.POLISHED_DEEPSLATE, WHITE=Blocks.SMOOTH_QUARTZ,
        SEA=Blocks.CYAN_TERRACOTTA, GLOW=Blocks.SEA_LANTERN, SAIL=Blocks.WHITE_STAINED_GLASS,
        SKY=Blocks.LIGHT_BLUE_STAINED_GLASS, IRIS=Blocks.PURPUR_BLOCK, GEM=Blocks.AMETHYST_BLOCK,
        LENS=Blocks.PURPLE_STAINED_GLASS, BRASS=Blocks.YELLOW_TERRACOTTA,
        COPPER=Blocks.ORANGE_TERRACOTTA, RUST=Blocks.RED_TERRACOTTA, FIRE=Blocks.SHROOMLIGHT,
        SLAG=Blocks.POLISHED_BASALT;

    static void draw(ShardGenerator.Strata c,int x,int z,long seed,int kind){
        if((seed&1)!=0)x=-x;
        int a=Math.abs(x),b=Math.abs(z);
        double wear=ShardGenerator.field(seed+7827,x,z,12);
        switch(kind){
            case 0->port(c,x,z,a,b,wear,seed);
            case 1->lens(c,x,z,a,b,wear,seed);
            case 2->city(c,x,z,a,b,wear,seed);
            default->{return;}
        }
        int gate=FrontierRuin.entryZ(kind),y=kind==0?76:kind==1?104:64;
        Block stripe=kind==0?SEA:kind==1?IRIS:COPPER;
        if(a<=18&&Math.abs(z-gate)<=10){
            c.clear(y-4,y+16);
            floor(c,y,a==0||a==16||z==gate+8?(a%8==0&&z%5==0?GLOW:stripe):TILE);
            if(a==17&&Math.abs(z-gate)==8)pier(c,y+1,y+9,stripe);
        }
        if(x==(kind==1?7:5)&&z==gate)c.put(y+1,RuinNodes.dormant());
        if(a+b<=6){
            int top=FrontierRuin.height(kind)-1;
            floor(c,top,a+b==5?stripe:a+b==4&&a*b==0?GLOW:WHITE);
            if(a+b==0){c.put(top,Blocks.CHISELED_POLISHED_BLACKSTONE);c.put(top+1,FrontierVault.grand(kind));}
        }
    }
    private static void floor(ShardGenerator.Strata c,int y,Block tile){
        c.put(y-2,DARK);c.put(y-1,RIB);c.put(y,tile);
        c.clear(y+1,y+5);
    }
    private static void pier(ShardGenerator.Strata c,int low,int high,Block trim){
        for(int y=low;y<=high;y++)
            c.put(y,y==high-1?GLOW:y==high||y%11==0?trim:TILE);
    }

    // The cyan spine crosses two cable pylons. Beyond them, cantilevered
    // passenger pods hang off an open wind rose, above a second service deck.
    private static void port(ShardGenerator.Strata c,int x,int z,int a,int b,double w,long seed){
        if(a>86||z< -80||z>78)return;
        double radius=Math.hypot(a,z+12);
        boolean wing=b<=10&&a<=74;
        int pod=Math.max(Math.abs(a-63),Math.abs(z+4)/2);
        boolean hub=radius<32||radius>=38&&radius<=46;
        boolean bow=z< -36&&a<=15;
        boolean mast=z>=7&&z<=53&&a<=53;
        if(!hub&&!wing&&pod>14&&!bow&&!mast&&!(a<=8&&z>=12))return;
        c.clear(56,180);
        if(hub&&(radius<25||w>-.35)){
            int band=(int)radius;
            floor(c,98,band%10==0?WHITE:band==23?SEA:TILE);
            if(band>=39&&band<=42||band==26)
                for(int i=87;i<=95;i++)c.put(i,i==90?GLOW:EDGE);
            if(band>=17&&band<23)floor(c,82,band==18?SEA:EDGE);
        }
        if(bow&&a*2+Math.abs(z+45)<32+(int)(w*8)){
            floor(c,98,a<=2?SEA:EDGE);
            if(a>=7&&a<=8&&b%8<=1)pier(c,76,110+z%7,SEA);
        }
        if(pod<=14&&(x<0||z>=-12||w>-.05)){
            floor(c,98,pod==13?WHITE:DARK);
            if(pod>=12&&!(b<5&&a<63)){
                for(int y=99;y<=110;y++)c.put(y,b%7==0||y<102?WHITE:SKY);
            }
            if(pod<=13)floor(c,112+(13-pod)/4,pod%5==0?SEA:WHITE);
            if(pod>=8&&pod<=10&&b%7<=1)pier(c,66+pod,97,SEA);
        }
        if(wing&&a<64&&b<=4)floor(c,98,b==3?(a%8==0?GLOW:WHITE):b==0?SEA:EDGE);
        for(int station=0;station<2;station++){
            int f=station==0?19:44, offset=Math.abs(z-f);
            int summit=(station==0?168:145)+(int)((seed>>>(station*7+4))&7);
            if(offset<=2&&a>=9&&a<=12){
                pier(c,60,summit,SEA);
                if(a==10)c.put(summit+1,GLOW);
            }
            if(offset<=1&&a<10){
                c.put(summit-20,WHITE);c.put(summit-19,a%4==0?GLOW:SEA);
            }
            if(a==8&&offset<=20){
                int y=summit-8-offset*3;
                c.put(y,WHITE);c.put(y-1,offset%6==0?GLOW:EDGE);
            }
            if(a>12&&a<52){
                int spread=a-12;
                int low=106+spread/4,top=summit-3-spread*spread/26;
                int arc=f+spread*(40-spread)/58;
                if(z==arc&&top>=low&&(w>-.31||spread<6)){
                    for(int y=low;y<=top;y++){
                        if(y>top-9&&w<-.12)continue;
                        c.put(y,y==top||y==low?WHITE:(y-low+spread)%13<3?SKY:SAIL);
                    }
                }
            }
        }
        if(z>=0&&z<=58&&a<=6){
            int y=76+Math.min(22,Math.max(0,(56-z)/2));
            floor(c,y,a<=1?SEA:a==5?(z%6==0?GLOW:WHITE):EDGE);
            if(a==6&&z>=14)c.put(y+1,WHITE);
        }
        if(a<=3&&z<=-7&&z>=-36){
            int y=98-Math.min(16,Math.max(0,(-z-8)*2/3));
            floor(c,y,a==2?SEA:EDGE);
        }
    }

    // Prism observatory: two return stairs run around a sunken star map,
    // then cross the circular gallery under a pair of tilted sighting hoops.
    private static void lens(ShardGenerator.Strata c,int x,int z,int a,int b,double w,long seed){
        double r=Math.hypot(x,z);
        if(r>78&&!(z>50&&a<20))return;
        int ring=(int)r;
        c.clear(86,190);
        if(r<=49||ring>=54&&ring<=68&&w>-.34){
            boolean meridian=a<2||b<2||Math.abs(a-b)<=1;
            floor(c,104,meridian?IRIS:ring%11==0?GLOW:ring%11<3?SKY:EDGE);
            if(ring>56&&ring<=61)for(int i=91;i<=101;i++)c.put(i,i==95?GEM:TILE);
        }
        if(r<=39){
            int roof=145+(int)Math.sqrt(39*39-r*r);
            boolean rib=Math.min(a,b)<2||Math.abs(a-b)<=1;
            if(rib||w>-.36){
                c.put(roof,rib?WHITE:ring%8==0?IRIS:LENS);
                if(rib)c.put(roof-1,ring%9==0?GLOW:IRIS);
                if(r<10)c.put(roof-3,ring<4?GLOW:SKY);
            }
            if(r<=12){
                int drop=145+(int)r;
                for(int y=drop;y<=169-r;y++)c.put(y,y==drop?GLOW:r<3?GEM:SKY);
            }
        }
        if(ring>=36&&ring<=39&&b>12&&Math.min(a,b)%13<=3){
            int top=w<-.21?128+(int)(w*13):146;
            pier(c,105,top,IRIS);
        }
        if(ring>=32&&ring<=40&&(w>-.45||b<=11))floor(c,132,ring==35?IRIS:WHITE);
        if(ring>=49&&ring<=51){
            int slant=(seed&2)==0?x/2:z/2;
            int y=153+slant;
            if(w>-.42)for(int i=-1;i<=1;i++)c.put(y+i,i==0?GLOW:BRASS);
            if(w<.55&&Math.abs(slant)>3)c.put(153-slant,IRIS);
        }
        if(r<=12){
            for(int y=105;y<=129;y++)if(r<6||y>126)c.put(y,y%6==0?GEM:WHITE);
            floor(c,132,ring==10?GLOW:IRIS);
        }
        // Join both wings to the fixed entry at 104; each flight gains 14.
        if(z>=49&&z<=57&&a<=46){
            int y=104+Math.min(14,Math.max(0,(a-8)/2));
            floor(c,y,z==53?IRIS:z==50&&a%5==0?GLOW:WHITE);
        }
        if(a>=38&&a<=46&&z>=4&&z<=53){
            int y=118+Math.min(14,(53-z)/3);
            floor(c,y,a==42?IRIS:a==39&&z%6==0?GLOW:WHITE);
        }
        if(a<=46&&z>=3&&z<=10)floor(c,132,z==7?IRIS:z==4&&a%5==0?GLOW:WHITE);
    }

    // A brass-lined twin descent is cut across the crater lip. Banked
    // furnace chapels, staggered roof vents and a broken flywheel surround it.
    private static void city(ShardGenerator.Strata c,int x,int z,int a,int b,double w,long seed){
        if(a>82||b>82||a+b>130)return;
        int r=Math.max(a,b);
        c.clear(4,127);
        if(r>52&&(r<65||w>-.12)){
            floor(c,64,r%9==0?COPPER:SLAG);
            for(int y=47+(int)(w*7);y<=61;y++)c.put(y,y==57?FIRE:RUST);
        }
        if(r<=52&&w>-.52)floor(c,9,(x-z)%13==0?FIRE:SLAG);
        if(a>=43&&a<=64&&b<=48){
            int aisle=Math.floorMod(z+8,20);
            int top=81+(int)((seed>>>(6+Math.floorDiv(z+48,20)*5))&15);
            if(x<0&&w<-.23)top-=23;
            floor(c,24,aisle==8?COPPER:DARK);
            if(aisle<3||aisle>13){
                for(int y=25;y<=top;y++)
                    c.put(y,y==top?RUST:y%12==0?COPPER:y%12==1&&a<46?FIRE:SLAG);
            }else if(aisle==7&&a>59){
                for(int y=25;y<44;y++)c.put(y,y<38?FIRE:RUST);
            }else if(w>-.36)floor(c,top-(aisle-8)*(aisle-8)/4,RUST);
        }
        if(z< -23&&Math.abs(z+38)<5){
            double ring;
            int teeth=a%11<4?3:0;
            for(int y=15;y<111;y++){
                ring=Math.hypot(x,y-58);
                if((ring>=36&&ring<=42+teeth&&w>-.35)||ring<=8||
                    (ring<36&&(a<=2||Math.abs(y-58)<=2||Math.abs(a-Math.abs(y-58))<=2)))
                    c.put(y,ring<5?FIRE:ring>41?COPPER:ring>36?BRASS:SLAG);
            }
        }
        if(a<=19&&b<=16){
            floor(c,24,a==14||b==14?COPPER:TILE);
            if(a>=16||b>=14&&a>=7){
                int h=52+(19-a)/2;
                for(int y=25;y<=h;y++){
                    if(b<4&&y<=32)continue;
                    c.put(y,y%7==0?RUST:y%7==1&&a%4==0?FIRE:DARK);
                }
            }
            if(b>=13&&a<=8)for(int y=36-a/2;y<=42;y++)c.put(y,y==37?FIRE:RUST);
            if(b<=12&&a<16&&a+b>9&&w>-.22)floor(c,63-(a+b)/2,RUST);
        }
        if(b<=3&&a<=53)floor(c,24,b==0?BRASS:TILE);
        if(a<=35&&z>=56&&z<=64)floor(c,64,z==60?COPPER:TILE);
        if(a>=27&&a<=35&&z>=18&&z<=57){
            int y=64-Math.min(20,Math.max(0,(57-z)*5/9));
            floor(c,y,a==31?COPPER:z%5==0&&a==28?FIRE:EDGE);
        }
        if(z>=17&&z<=23&&a<=35){
            int y=24+Math.min(20,Math.max(0,(a-4)*5/6));
            floor(c,y,z==20?COPPER:z==18&&a%4==0?FIRE:EDGE);
        }
        if(a<=4&&z>=0&&z<=22)floor(c,24,a==0?COPPER:TILE);
    }
}

