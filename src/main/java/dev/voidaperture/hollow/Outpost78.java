package dev.voidaperture.hollow;

import dev.voidaperture.Survey78;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Standalone regional survey stations. Local +Z is the illuminated approach.
 * Keep the landings and routes intact even when a secondary wing has collapsed. */
final class Outpost78 {
    private Outpost78(){}
    private static final Block WALL=Blocks.POLISHED_BLACKSTONE_BRICKS, TILE=Blocks.DEEPSLATE_TILES,
        METAL=Blocks.SMOOTH_BASALT, WHITE=Blocks.CALCITE, LIGHT=Blocks.SEA_LANTERN,
        BLUE=Blocks.CYAN_STAINED_GLASS, GOLD=Blocks.YELLOW_TERRACOTTA, VIOLET=Blocks.PURPUR_BLOCK,
        GEM=Blocks.AMETHYST_BLOCK, ICE=Blocks.LIGHT_BLUE_STAINED_GLASS, HOT=Blocks.SHROOMLIGHT,
        ORANGE=Blocks.ORANGE_TERRACOTTA, RUST=Blocks.RED_TERRACOTTA, PIPE=Blocks.POLISHED_BASALT;

    static int height(int kind){return kind==0?104:kind==1?125:32;}

    static void draw(ShardGenerator.Strata c,int x,int z,long seed,int kind){
        int a=Math.abs(x),b=Math.abs(z);
        if(a>40||b>40)return;
        if((seed&1)!=0)x=-x;
        double wear=ShardGenerator.field(seed^0xb6019L,x,z,7);
        switch(kind){
            case 0->tram(c,x,z,a,b,wear);
            case 1->prism(c,x,z,a,b,wear);
            case 2->pump(c,x,z,a,b,wear);
            default->{return;}
        }
        if(a==0&&b==0)c.put(height(kind),Survey78.block(kind));
    }

    private static void floor(ShardGenerator.Strata c,int y,Block block){
        c.put(y-2,WALL);c.put(y-1,METAL);c.put(y,block);
        c.clear(y+1,y+4);
    }
    private static void approach(ShardGenerator.Strata c,int a,int z,int y,int width,Block stripe){
        floor(c,y,a==width||a==2?z%5==0?LIGHT:stripe:TILE);
        if(a==width&&z==34){
            for(int k=1;k<=7;k++)c.put(y+k,k==6?LIGHT:k==7?stripe:METAL);
        }
    }

    // A hanging car, a sheared cable and a glass-walled dispatcher booth.
    private static void tram(ShardGenerator.Strata c,int x,int z,int a,int b,double wear){
        if(a>26||z>37)return;
        boolean jetty=z>=29&&a<=14;
        boolean track=a>=14&&a<=23&&z<=20;
        boolean hall=a<=14&&z>=-14&&z<=30;
        if(!jetty&&!track&&!hall)return;
        c.clear(83,130);
        if(jetty)approach(c,a,z,90,14,GOLD);
        if(hall){
            floor(c,90,a==12||a==6?GOLD:TILE);
            if(a==13||a==5||b==12){
                int drop=a==13&&b%8<=1?15:4;
                for(int y=90-drop;y<=87;y++)c.put(y,y==76?GOLD:WALL);
            }
            if(a<=12&&z>=-12&&z<=5){
                floor(c,103,a==7||b==3?GOLD:WHITE);
                boolean wall=a==12||z==-12||z==5&&(a<4||a>10);
                if(wall){
                    for(int y=104;y<=111;y++)
                        c.put(y,y==105?GOLD:y>105&&y<110&&a%5!=1&&b%6!=2?BLUE:METAL);
                }
                if(!(x< -4&&z< -6&&wear<.15)){
                    c.put(112,a==8?LIGHT:WALL);c.put(113,b%5==0?GOLD:METAL);
                }
                if(a==8&&z==-7)for(int y=91;y<=100;y++)c.put(y,y%6==0?GOLD:METAL);
                if(z==-5&&a<=6)floor(c,104,a%4==0?LIGHT:TILE);
            }
            if(z>=5&&a>=4&&a<=10){
                int h=90+(31-z)/2;
                floor(c,h,a==4||a==10?z%6==0?LIGHT:GOLD:METAL);
            }
            if(z>=6&&z<=28&&a==0&&z%6==0)c.put(90,LIGHT);
        }
        if(!track)return;
        if(z>=-17&&z<=19&&a<=21)floor(c,90,a==20?GOLD:METAL);
        boolean broken=x<0;
        if(b<=16&&Math.abs(b-14)<=1){
            if(a==15||a==22)
                for(int y=84;y<122;y++)c.put(y,y%9==0?GOLD:WALL);
            if(a<=22)for(int y=121;y<=123;y++)c.put(y,y==122?GOLD:METAL);
        }
        if(a==18&&(!broken||z>-22+wear*6)){
            int line=121-Math.max(0,-z-14)/4;
            c.put(line,WALL);
            if(broken&&z==-20)for(int y=107;y<line;y++)c.put(y,WALL);
        }
        int d=Math.abs(a-18),q=Math.abs(z-(broken?2:-28));
        if(d>3||q>5)return;
        int y=broken?90:95;
        floor(c,y,d==3?GOLD:TILE);
        if((d==3||q==5)&&!(broken&&a==15&&q<=2))
            for(int i=1;i<=6;i++)c.put(y+i,i==1||i==6?GOLD:q==5&&d==3?WALL:ICE);
        c.put(y+7,d==0?LIGHT:METAL);
        if(d==0&&q<=1)for(int k=y+8;k<=(broken?121:117);k++)c.put(k,WALL);
    }

    // A faceted beam splitter feeds three open-ended light guides.
    private static void prism(ShardGenerator.Strata c,int x,int z,int a,int b,double wear){
        int r=a+b;
        boolean porch=z>=21&&z<=37&&a<=9;
        boolean guide=(a<=4&&z<0||b<=4)&&Math.max(a,b)<=36;
        if(!porch&&!guide&&r>30)return;
        c.clear(111,162);
        if(porch)approach(c,a,z,116,9,BLUE);
        if(r<=30){
            floor(c,116,r%7==0?VIOLET:WHITE);
            if(r==28&&!(z>0&&a<=6)&&Math.min(a,b)>3){
                for(int y=117;y<=133;y++)
                    c.put(y,y%6==0?VIOLET:a%6==0?WHITE:ICE);
            }
            if(r<=14)floor(c,124,r==11?GEM:r==4?LIGHT:r%3==0?ICE:WHITE);
            if(r<=28){
                int roof=161-r;
                if(x>0&&z<0&&wear<-.15&&r>13)return;
                c.put(roof,r%6==0||Math.min(a,b)<=1?WHITE:BLUE);
                if(r%6==0)c.put(roof-1,VIOLET);
            }
            if(r<=6){
                int bottom=132+r,top=149-r;
                for(int y=bottom;y<=top;y++)c.put(y,r==0?LIGHT:y==bottom||y==top?GEM:BLUE);
            }
            if(a>=9&&a<=11&&b>=9&&b<=11){
                for(int y=117;y<=160-r;y++)c.put(y,y%5==0?LIGHT:y%5==1?GEM:VIOLET);
            }
        }
        if(guide){
            int h=Math.max(a,b),s=Math.min(a,b);
            if(h>=14&&!(x<0&&h>26+wear*4)){
                floor(c,124,s==3?VIOLET:WHITE);
                if(s<=1)c.put(140,x<0?Blocks.MAGENTA_STAINED_GLASS:x>4?ICE:BLUE);
                if(h==24||h==35){
                    if(s==4)for(int y=125;y<=143;y++)c.put(y,y%5==0?LIGHT:VIOLET);
                    c.put(144,GEM);
                }
            }
        }
        if(a<=5&&z>=8&&z<=30)
            floor(c,116+Math.min(8,(30-z)/2),a==5?z%5==0?LIGHT:GEM:a==0?VIOLET:WHITE);
    }

    // The intake court is open to the upper shelf. Follow the pipes into a
    // recessed service hall behind two banks of pressure vessels.
    private static void pump(ShardGenerator.Strata c,int x,int z,int a,int b,double wear){
        if(a>29||z< -26||z>38||a+b>49)return;
        if(z>=29&&a>15)return;
        c.clear(23,71);
        if(z>=28)approach(c,a,z,51,15,ORANGE);
        if(a>=25||z<=-23){
            int cap=54+(int)(wear*9);
            for(int y=14;y<=cap;y++)c.put(y,y%7==0?RUST:y==cap?ORANGE:WALL);
        }
        if(z<=27&&a<=24&&z>=-22){
            floor(c,31,a==13||z==-8?ORANGE:TILE);
            if(a==21||b==19)
                for(int y=11;y<=28;y++)c.put(y,y%5==0?ORANGE:PIPE);
            if(z<=8&&a<=15){
                if(z==8&&a<5||a==15&&b>3||z==-19)
                    for(int y=32;y<=41;y++)c.put(y,y==39?ORANGE:a%5==0?PIPE:y>33&&y<38?BLUE:WALL);
                c.put(42,a==5?HOT:WALL);
                c.put(43,b%5==0?RUST:PIPE);
            }
            if(b<=6&&a<=6)floor(c,31,a==5||b==5?HOT:PIPE);
            int u=Math.abs(a-19),v=Math.abs(b-11),d=u*u+v*v;
            if(d<=25){
                int cap=x<0&&z<0?42+(int)(wear*7):62;
                for(int y=32;y<=cap;y++){
                    if(d<12&&y<cap-1)c.put(y,y%7==0?HOT:ORANGE);
                    else c.put(y,y==cap?PIPE:y%6==0?RUST:u<=1||v<=1?Blocks.ORANGE_STAINED_GLASS:WALL);
                }
            }
        }
        if(a>=6&&a<=13&&z>=0&&z<=30){
            int h=31+Math.max(0,(z-3)*20/27);
            c.clear(h+1,z<=8?41:64);
            floor(c,h,a==6||a==13?z%6==0?HOT:ORANGE:TILE);
            if(a==13)c.put(h+1,PIPE);
        }
        if(a==14&&z>=2&&z<=27)c.put(58,z%6==0?HOT:PIPE);
        if(b<=3&&a<=16)floor(c,31,a%5==0?HOT:ORANGE);
    }
}

