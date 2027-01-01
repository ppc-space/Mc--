package dev.voidaperture;

import java.util.TreeMap;

/** Five additive, disjoint construction envelopes. The north-west plots belong
 * to the regional builders; the civic works supply their floor and approach. */
final class Campus79 {
    interface Sink { void put(int x,int y,int z,int material); }
    private static final int ARMOR=0,FLOOR=1,TRIM=2,PAINT=3,LIGHT=4,GLASS=5,PIPE=6,NEON=7,CONSOLE=8;
    private static final int[] X={0,0,12,-20,0,0},Z={0,-4,-3,4,-29,-42};
    private static final int[] SIZE={0,8,15,24,32,48},HEIGHT={0,12,20,28,48,72};
    private static final int[] PLOT={0,-5,-9,-16,-12,-13};
    private static final int[] SIDE={-1,1};
    static int consoleX(int phase){return X[phase];}
    static int consoleZ(int phase){return Z[phase];}

    private final TreeMap<Integer,Integer> cells=new TreeMap<>();
    private final int phase,theme;
    private Campus79(int phase,int theme){this.phase=phase;this.theme=theme;}
    static void design(int phase,int theme,Sink sink){
        if(phase<1||phase>5)return;
        var p=new Campus79(phase,theme);
        p.build();
        p.cells.forEach((k,m)->sink.put((k&127)-48,k>>14,((k>>7)&127)-48,m));
    }
    private void at(int x,int y,int z,int m){
        int a=Math.abs(x),r=Math.max(a,Math.abs(z));
        if(r>SIZE[phase]||phase>1&&r<=SIZE[phase-1]||y<0||y>=HEIGHT[phase])return;
        if(y>0&&x<=PLOT[phase]&&z<=(phase==1?-5:-SIZE[phase-1]-1))return;
        if(z>8&&a<=2)return;
        if(a<=1&&z>=5&&z<=8&&y>0&&y<=3)return;
        cells.put((y<<14)|((z+48)<<7)|(x+48),m);
    }
    private void vertical(int x,int z,int lo,int hi,int m){
        for(int y=lo;y<=hi;y++)at(x,y,z,m);
    }
    private void slab(int x1,int x2,int z1,int z2,int y,int m){
        for(int x=x1;x<=x2;x++)for(int z=z1;z<=z2;z++)at(x,y,z,m);
    }
    private void pier(int x,int z,int top){
        for(int y=1;y<=top;y++)at(x,y,z,y==top?TRIM:y==top-1||y%12==7?LIGHT:
            y<3||y%12==6?PAINT:y%4==0?ARMOR:PIPE);
    }
    private void build(){
        int outer=SIZE[phase],inner=SIZE[phase-1];
        switch(phase){
            case 1 -> command();
            case 2 -> power();
            case 3 -> works();
            case 4 -> docks();
            case 5 -> nexus();
        }
        // Boardwalks meet at the edge of each annulus without replacing earlier floors.
        for(int x=-outer;x<=PLOT[phase];x++)for(int z=-outer;z< -inner;z++)
            at(x,0,z,x==-outer||z==-outer?TRIM:z==-inner-1&&x%4==0?NEON:FLOOR);
        for(int i=-outer;i<=outer;i++)for(int j=-2;j<=2;j++){
            int m=j==0?(i%5==0?LIGHT:PAINT):Math.abs(j)==2?TRIM:FLOOR;
            at(i,0,j,m);
            if(i<=8)at(j,0,i,m);
        }
        at(X[phase],1,Z[phase],CONSOLE);
    }
    // Command hall, service benches, east stair and walkable observation roof.
    private void command(){
        for(int x=-8;x<=8;x++)for(int z=-8;z<=8;z++){
            int a=Math.abs(x),b=Math.abs(z);
            if(a+b<=14)at(x,0,z,Math.max(a,b)==8?(x*z%3==0?LIGHT:TRIM):FLOOR);
            if(a>4||b>5)continue;
            boolean side=a==4,end=b==5;
            if(side&&end)pier(x,z,7);
            else if(side||end){
                boolean door=side?b<=1:a<=1;
                for(int y=1;y<=6;y++){
                    if(door&&y<=4)continue;
                    at(x,y,z,y==5?door?NEON:TRIM:y==1||y==6?ARMOR:GLASS);
                }
            }
            at(x,7,z,side||end?TRIM:a+b<4?GLASS:b==4||a==3?PAINT:FLOOR);
            if(a==3&&b>=2&&b<=4){
                at(x,1,z,PIPE);at(x,2,z,b==3?NEON:ARMOR);
            }
        }
        for(int i=1;i<=7;i++)for(int x=6;x<=7;x++){
            at(x,i,6-i,x==7?PAINT:FLOOR);
            if(x==7)at(x,i+1,6-i,i%3==0?LIGHT:TRIM);
        }
        // The north-west exhibit's door opens south, onto the service walk.
        for(int z=-4;z<=-1;z++)at(-6,0,z,z==-4?LIGHT:PAINT);
        slab(5,7,-4,-2,7,FLOOR);
        for(int s:SIDE){
            pier(7*s,6,9);pier(3*s,-4,11);
            for(int y=2;y<=5;y++)at(6*s,y,6,y==4?NEON:PAINT);
            vertical(s*3,4,8,9,TRIM);at(s*3,10,4,LIGHT);
        }
        for(int x=-3;x<=3;x++)at(x,9,-4,Math.abs(x)==2?LIGHT:TRIM);
    }
    // A pair of capacitor stacks per side, connected by a suspended supply bus.
    private void power(){
        for(int s:SIDE){
            for(int u=9;u<=15;u++)for(int z=-8;z<=8;z++)
                at(s*u,0,z,u==15||Math.abs(z)==8?TRIM:u==12?PAINT:FLOOR);
            for(int t:SIDE){
                int cx=12*s,cz=6*t;
                for(int y=1;y<=15;y++){
                    at(cx,y,cz,y%4==0?LIGHT:NEON);
                    for(int i:SIDE){
                        at(cx+2*i,y,cz,y%4==1?PAINT:y%4==0?TRIM:GLASS);
                        at(cx,y,cz+i,y%4==0?TRIM:GLASS);
                        if(y%4==0)at(cx+i,y,cz,PIPE);
                    }
                }
                for(int i:SIDE)for(int j:SIDE)pier(cx+2*i,cz+2*j,17);
                for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
                    if(Math.abs(x)+Math.abs(z)<=3)at(cx+x,16,cz+z,x==0&&z==0?NEON:ARMOR);
                for(int y=1;y<=3;y++)at(s*15,y,t*3,y==2?LIGHT:TRIM);
            }
            for(int z=-6;z<=6;z++){
                at(12*s,17,z,PIPE);at(12*s,18,z,z%3==0?NEON:PAINT);
                if(z%3==0)for(int i:SIDE)at(12*s+i,17,z,TRIM);
            }
            at(12*s,19,0,LIGHT);
            // A fan of transformer fins framing the southern entrance.
            for(int x=4;x<=12;x++)for(int z=9;z<=14;z++)
                at(s*x,0,z,x==7?PAINT:z==14?TRIM:FLOOR);
            for(int x=5;x<=11;x+=2){
                int top=5+(11-x)/2;
                pier(x*s,12,top);vertical(x*s,13,1,top-2,ARMOR);
                at(x*s,top-1,13,NEON);
            }
        }
        slab(-8,8,-13,-9,0,FLOOR);
        for(int s:SIDE){
            pier(4*s,-11,10);
            for(int y=1;y<10;y++)at(5*s,y,-11,y%3==0?LIGHT:PAINT);
        }
        for(int x=-4;x<=4;x++)at(x,10,-11,x==0?NEON:TRIM);
    }
    // Production houses. Machine pads face an open three-wide central aisle;
    // roof galleries can be reached by the stair along each outer wall.
    private void works(){
        for(int s:SIDE){
            for(int x=16;x<=24;x++)for(int z=-15;z<=15;z++){
                int a=Math.abs(z),u=x*s;
                boolean wall=x==16||x==24;
                at(u,0,z,wall||a==15?TRIM:x==20?PAINT:a%10==5?PIPE:FLOOR);
                if(wall&&a>=3){
                    if(a%6==3)pier(u,z,14);
                    else for(int y=1;y<=10;y++)at(u,y,z,y==1||y==10?ARMOR:y%5==0?PAINT:GLASS);
                }
                if(a==15&&x!=20&&x!=19&&x!=21)vertical(u,z,1,6,TRIM);
                if(z%6==0||a==15)at(u,11,z,x==20?LIGHT:TRIM);
                else if(x<=17||x>=23)at(u,11,z,ARMOR);
                else if(x==20)at(u,11,z,GLASS);
                if(x==17||x==22)at(u,9,z,z%4==0?LIGHT:PIPE);
                if(a>=4&&a<=13&&(x==17||x==21)&&a%5==3){
                    at(u,1,z,PIPE);at(u,2,z,NEON);
                }
            }
            for(int z=-14;z<=14;z++){
                at(18*s,6,z,z%5==0?LIGHT:FLOOR);
                at(17*s,6,z,TRIM);
            }
            for(int i=1;i<=6;i++){
                at(19*s,i,14-i,i%3==0?PAINT:FLOOR);
                if(i>2)at(19*s,i-1,14-i,PIPE);
            }
            // High exhaust stacks and a vertical status strip.
            for(int i=0;i<2;i++){
                int x=(17+i*5)*s,z=-13,top=27-i*4;
                for(int y=12;y<=top;y++){
                    at(x,y,z,y%5==0?TRIM:PIPE);
                    at(x,y,z+1,y==top||y%5==1?NEON:PAINT);
                    if(y%5==0)for(int d:SIDE)at(x+d,y,z,ARMOR);
                }
            }
            for(int z=16;z<=24;z++)for(int x=16;x<=24;x++){
                int a=Math.abs(x-20),b=Math.abs(z-20);
                at(s*x,0,z,a==4||b==4?TRIM:a==3||b==3?PAINT:FLOOR);
                if(a==4&&b==4)pier(s*x,z,6);
            }
        }
        slab(-15,24,-22,-18,0,FLOOR);
        slab(18,22,-24,-15,0,FLOOR);
        for(int i=-14;i<=21;i++){
            at(i,0,-20,i%5==0?LIGHT:PAINT);
            if(Math.abs(i)>3&&i%5==0)pier(i,-22,4);
        }
    }
    // North-side vertical transfer torus. The deck crosses below the inner rim;
    // side docks have two independent booms and a ramp onto each cargo berth.
    private void docks(){
        slab(-11,30,-32,-25,0,FLOOR);
        for(int x=-11;x<=29;x++){
            int a=Math.abs(x-9);
            at(x,0,-29,x%5==0?LIGHT:PAINT);
            for(int y=8;y<=47;y++){
                double r=Math.hypot(a,y-27.5);
                if(r>19.9||r<17.3)continue;
                boolean guide=Math.abs(r-18.7)<.6;
                at(x,y,-30,guide?NEON:ARMOR);
                at(x,y,-31,guide?PIPE:TRIM);
                if((a%8<2||y%9==1)&&r>18)at(x,y,-29,guide?LIGHT:PAINT);
            }
        }
        for(int i:SIDE){
            int x=9+i*15;
            pier(x,-31,23);
            for(int y=1;y<=15;y++){
                at(x+i,y,-31,y%5==0?LIGHT:TRIM);
                at(x,y,-30,y%5==0?PAINT:PIPE);
            }
            // Parallel open-ended mooring towers.
            for(int x0=25;x0<=32;x0++)for(int z=-24;z<=28;z++){
                int u=i*x0;
                if(z< -5&&i<0||z>23&&x0<27)continue;
                at(u,0,z,x0==28||z==6||z==22?PAINT:x0==32||x0==25?TRIM:FLOOR);
                if(z>=9&&z<=19&&x0>=26&&x0<=31){
                    int y=Math.min(4,z-8);
                    at(u,y,z,x0==26||x0==31?LIGHT:z==13||x0==29?PAINT:FLOOR);
                }
            }
            for(int z:new int[]{6,22}){
                pier(32*i,z,29);pier(31*i,z,26);pier(25*i,z,17);
                for(int y=1;y<=25;y++){
                    at(32*i,y,z+1,y%6==0?NEON:ARMOR);
                    at(31*i,y,z+1,y%5==0?TRIM:PIPE);
                }
                for(int x0=25;x0<=32;x0++){
                    int lower=17+(x0-25)/2;
                    at(x0*i,lower,z,TRIM);
                    at(x0*i,lower+1,z,PAINT);
                    at(x0*i,21,z,PIPE);
                    if(x0%3==0)vertical(x0*i,z,lower+2,21,TRIM);
                }
                vertical(27*i,z,13,17,PIPE);at(27*i,12,z,LIGHT);
            }
            for(int z=6;z<=22;z++)at(32*i,24,z,z%3==0?LIGHT:PIPE);
            for(int x0=12;x0<=31;x0++)for(int z=25;z<=29;z++)
                at(i*x0,0,z,z==27?PAINT:z==25||z==29?TRIM:FLOOR);
            for(int z=30;z<=32;z++)for(int x0=13;x0<=16;x0++)
                at(i*x0,0,z,x0==13||x0==16?TRIM:PAINT);
            for(int x0=14;x0<=30;x0+=4){
                int h=9+(x0-14)/2;
                pier(x0*i,29,h);
                for(int j=0;j<=3;j++)at((x0-j)*i,h-j,29,j==3?NEON:TRIM);
            }
        }
    }

    // The final exchange is a six-bay radial lobby around a suspended core.
    // Two outer promenades terminate at open viaducts, leaving the southern
    // sight line and original approach completely clear.
    private void nexus(){
        slab(-12,38,-38,-33,0,FLOOR);
        for(int x=-12;x<=38;x++)at(x,0,-35,x%5==0?LIGHT:PAINT);
        for(int x=-12;x<=12;x++)for(int z=-48;z<=-33;z++){
            int a=Math.abs(x),b=Math.abs(z+41);
            if(a+b>15)continue;
            at(x,0,z,b==0||a==0?PAINT:a+b==15?TRIM:FLOOR);
            if(a>=7&&a<=10&&b<=5&&(a==7||a==10||z<=-41)){
                if(a==7||b==5)at(x,9,z,TRIM);
                else at(x,9,z,b==0?LIGHT:FLOOR);
            }
            if(a+b==7||a+b==8)at(x,14,z,a%4==0?LIGHT:TRIM);
            if((a==3||a==7)&&b==5)pier(x,z,16);
            if(b==6&&a<=6)for(int y=8;y<=12;y++)at(x,y,z,y==11?PAINT:a%3==0?TRIM:GLASS);
        }
        for(int s:SIDE){
            // Axial galleries and electrical chases.
            for(int z=-36;z<=39;z++){
                for(int x=34;x<=38;x++){
                    if(s<0&&z< -32)continue;
                    at(s*x,0,z,x==34||x==38?TRIM:x==36?z%6==0?LIGHT:PAINT:FLOOR);
                }
                if(z%10==0){
                    pier(38*s,z,9);
                    for(int x=34;x<=38;x++)at(s*x,8,z,x==36?NEON:ARMOR);
                }
            }
            for(int z=-2;z<=2;z++)for(int x=33;x<=48;x++)
                at(s*x,0,z,z==0?x%5==0?LIGHT:PAINT:FLOOR);
            for(int x=33;x<=47;x++)for(int z=-8;z<=8;z++){
                int a=Math.abs(x-40),b=Math.abs(z);
                if(a+b>10)continue;
                at(s*x,0,z,a+b==10?TRIM:a+b==9?PAINT:FLOOR);
                if(a+b==9&&b>=3){
                    if(a==4||a==2)pier(s*x,z,19);
                    else {
                        at(s*x,1,z,ARMOR);
                        at(s*x,2,z,b%3==0?LIGHT:GLASS);
                    }
                }
                if(a+b==9||a==0||b==0)at(s*x,17,z,b%4==0?NEON:TRIM);
            }
            for(int z:new int[]{-6,6}){
                pier(40*s,z,23);vertical(41*s,z,3,22,PIPE);
                for(int y=5;y<=21;y+=4)at(39*s,y,z,NEON);
            }
            for(int x=8;x<=38;x++)for(int z=35;z<=39;z++)
                at(x*s,0,z,z==37?x%5==0?LIGHT:PAINT:z==35||z==39?TRIM:FLOOR);
            // The southern terminals open onto unbuilt sky. Their column
            // cadence and crown direction vary by regional architectural kit.
            for(int x=7;x<=21;x++)for(int z=33;z<=48;z++){
                int a=Math.abs(x-14),b=Math.abs(z-41);
                if(a+b>11)continue;
                at(x*s,0,z,a+b==11?TRIM:a==0||b==0?PAINT:FLOOR);
                if(a==5&&b==4)pier(x*s,z,15);
                if(a+b==7||a==0&&b<7)at(x*s,14,z,b%4==0?LIGHT:TRIM);
            }
            for(int x=13;x<=16;x++)for(int z=33;z<=34;z++){
                at(s*x,0,z,x==13?TRIM:FLOOR);
            }
            // Stairs to the two observation galleries in the capital.
            for(int j=1;j<=9;j++)for(int dx=0;dx<=1;dx++)
                at(s*(8+dx),j,-32-j,dx==0?PAINT:TRIM);
        }
        spindle();
    }

    private void spindle(){
        for(int y=15;y<=71;y++){
            int radius=y>63?Math.max(1,(72-y)/2):y<24?5:y<42?4:3;
            boolean band=y==16||y==23||y==39||y==54||y==62;
            at(0,y,-41,y%8==0?LIGHT:NEON);
            for(int s:SIDE){
                at(s*radius,y,-41,band?LIGHT:PAINT);
                at(0,y,-41+s*radius,band?LIGHT:PIPE);
                at(s*(radius-1),y,-41+s,band?TRIM:GLASS);
                at(s,y,-41-s*(radius-1),band?TRIM:GLASS);
            }
            if(band){
                for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++)
                    if(Math.max(Math.abs(x),Math.abs(z))==radius)at(x,y,-41+z,(x+z)%3==0?NEON:TRIM);
            }
        }
        // Two counter-sloped coronae. Minor axes stay within the north strip.
        for(int x=-12;x<=12;x++)for(int z=-7;z<=7;z++){
            double r=x*x/144.0+z*z/49.0;
            if(r<.72||r>1.05)continue;
            int delta=(theme%2==0?x:-x)/2;
            int m=(Math.abs(x)+Math.abs(z))%5==0?LIGHT:TRIM;
            at(x,34+delta,-41+z,m);
            at(x,35+delta,-41+z,PAINT);
            at(x,52-delta,-41+z,m);
        }
    }
}

