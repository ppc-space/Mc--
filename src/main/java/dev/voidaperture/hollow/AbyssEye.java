package dev.voidaperture.hollow;

import dev.voidaperture.EyeCore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** The south causeway looks through the sanctum to a stopped, vertical iris.
 * All walkable rings and the four interaction plinths share the same datum.
 */
final class AbyssEye {
    private AbyssEye() {}
    private static final Block PLATE=Blocks.DEEPSLATE_TILES, EDGE=Blocks.POLISHED_BLACKSTONE_BRICKS,
        STONE=Blocks.SMOOTH_BASALT, SEAM=Blocks.POLISHED_DEEPSLATE, BONE=Blocks.CALCITE,
        LAMP=Blocks.SEA_LANTERN, GLASS=Blocks.CYAN_STAINED_GLASS, FOCUS=Blocks.AMETHYST_BLOCK,
        BLUE=Blocks.CYAN_TERRACOTTA, GOLD=Blocks.YELLOW_TERRACOTTA, VIOLET=Blocks.PURPUR_BLOCK;

    static void draw(ShardGenerator.Strata c,int x,int z,long seed){
        int a=Math.abs(x),b=Math.abs(z),sq=x*x+z*z;
        boolean bridge=a<=3&&z>=27&&z<=56;
        if(sq>43*43&&!bridge)return;
        double r=Math.sqrt(sq),angle=Math.atan2(z,x);
        int phase=(int)Math.floorMod(seed^(seed>>>31),16L);
        double spoke=angle*8/Math.PI;
        int sector=Math.floorMod((int)Math.round(spoke)+phase,16);
        double axis=r*Math.abs(Math.sin((spoke-Math.rint(spoke))*Math.PI/8));
        if(sq<=43*43)shell(c,sq,r,axis,sector,x,z);
        if(bridge){
            // Splay the entrance arch so the iris is visible from the last stair.
            c.clear(17,Math.min(67,34+(56-z)*2));
        }
        if(a<=24&&Math.abs(z+11)<=7)iris(c,x,z+11,phase);

        boolean inner=Math.abs(r-20)<=3.25,outer=Math.abs(r-30)<=2.5;
        boolean aisle=Math.min(a,b)<=2&&r<=31;
        boolean plinth=(a-20)*(a-20)+z*z<=21||x*x+(z+20)*(z+20)<=21;
        boolean hub=r<=7.4;
        if(bridge||inner||outer||aisle||hub||plinth){
            c.clear(23,28);
            boolean rib=axis<1.3||bridge&&z%6==0;
            int bottom=hub?10+(int)(r*.85):plinth?14:rib?17:20;
            for(int y=bottom;y<22;y++)c.put(y,y==bottom?STONE:y==21?EDGE:PLATE);
            Block tile=PLATE;
            if(inner||outer){
                double edge=Math.abs(r-(inner?20:30));
                tile=edge>(inner?2.3:1.6)?SEAM:axis<.7?STONE:PLATE;
                if(edge<.54)tile=axis<.85?LAMP:inner?BLUE:VIOLET;
            }
            if(aisle||bridge){
                int off=bridge?a:Math.min(a,b),run=Math.max(a,b);
                Block paint=z>0&&a<4?BLUE:a>b?(x>0?GOLD:VIOLET):BONE;
                if(off==0)tile=run%6==0?LAMP:paint;
                if(off==2)tile=run%8==0?LAMP:SEAM;
                if(off==3)tile=EDGE;
            }
            if(hub||plinth){
                double d=hub?r:Math.min(Math.hypot(a-20,z),Math.hypot(x,z+20));
                tile=d<1.6?BONE:Math.abs(d-2.4)<.48?axis<.6?LAMP:GOLD:
                    hub&&Math.abs(r-5.6)<.55?axis<.7?LAMP:VIOLET:SEAM;
            }
            c.put(22,tile);
            if(bridge&&a==3&&z>=34&&z<=54){
                c.put(23,EDGE);
                if(z%6==0){c.put(24,LAMP);c.put(25,STONE);}
            }
            if(x==0&&z==0)c.put(23,EyeCore.block());
            if(a==20&&z==0||x==0&&z==-20)c.put(23,EyeCore.lens());
        }
        // Four pairs of stelae occupy the void between the spokes, outside the ring.
        if((a==11||a==12)&&(b==6||b==7)){
            int tip=z>0?34:39;
            if(a==12)tip+=3;
            for(int y=12;y<=tip;y++)
                c.put(y,y==tip-1?LAMP:y==tip||y==22?BONE:y%5==0?EDGE:STONE);
        }
        if(a>=4&&a<=6&&z>=32&&z<=34){
            int top=38+a;
            for(int y=13;y<=top;y++)
                c.put(y,y==top-1||y==24&&a==4?LAMP:y==top?BONE:z==33?EDGE:STONE);
        }
    }

    private static void shell(ShardGenerator.Strata c,int sq,double r,double axis,int sector,int x,int z){
        // A hollow spherical pressure hull, cut through by meridian ribs and a polar vent.
        int outer=(int)Math.sqrt(43*43-sq);
        int inner=sq>=41*41?0:(int)Math.sqrt(41*41-sq);
        c.clear(46-outer,46+outer);
        boolean frame=axis<1.2;
        for(int sign=-1;sign<=1;sign+=2){
            boolean breach=sector==4||sector==11||sign>0&&sector%5==1;
            if(!frame&&breach&&inner>5)continue;
            if(r<7)continue;
            for(int h=inner;h<=outer;h++){
                int y=46+sign*h;
                if(z>20&&Math.abs(x)<=5&&y>=20&&y<=40)continue;
                Block skin=frame?EDGE:h<3||r<10?SEAM:h%12==0?Blocks.TUFF:STONE;
                if(frame&&h%9==0&&axis<.6&&h==inner)skin=LAMP;
                if(h==inner&&r>=7&&r<8)skin=FOCUS;
                c.put(y,skin);
            }
        }
        // A segmented equatorial belt with inward-pointing teeth.
        if(r>=38&&r<41&&sector!=4&&sector!=11){
            for(int y=44;y<=48;y++)c.put(y,y==46?axis<.8?LAMP:BLUE:EDGE);
        }
        if(r>9&&r<27&&axis<.65&&sector%3!=0){
            int root=46+inner;
            int length=3+(sector*7+(int)r)%9;
            for(int k=1;k<=length;k++)c.put(root-k,k==length?GLASS:k%4==0?FOCUS:SEAM);
        }
    }

    private static void iris(ShardGenerator.Strata c,int x,int depth,int phase){
        // The front brass bevel, split outer race and swept shutters occupy separate planes.
        int side=Math.abs(depth);
        for(int t=-21;t<=23;t++){
            int y=43+t;
            double r=Math.hypot(x,t);
            if(r>23.5)continue;
            if(r<=5.5){
                int facet=Math.abs(x)+Math.abs(t)+side;
                if(facet<=7)c.put(y,facet<3?LAMP:facet==7?GLASS:x==0||t==0?LAMP:FOCUS);
                continue;
            }
            double theta=Math.atan2(t,x);
            double tooth=theta*12/Math.PI;
            int n=Math.floorMod((int)Math.round(tooth),24);
            boolean missing=n==2||n==3||n==15||n==17+phase%4;
            if(r>=17){
                if(missing)continue;
                boolean joint=Math.abs(tooth-Math.rint(tooth))<.13;
                if(r>21&&(!joint||side>2))continue;
                if(side<=(joint?4:2)){
                    Block face=r<18?depth==2?GOLD:SEAM:r>20?STONE:
                        joint?depth==4?LAMP:BONE:depth==2?SEAM:EDGE;
                    c.put(y,face);
                }
                continue;
            }
            if(r<8||r>16.7||missing)continue;
            double sweep=theta*4/Math.PI+(r-8)*.077;
            double edge=sweep-Math.floor(sweep);
            int blade=Math.floorMod((int)Math.floor(sweep)+phase,8);
            if(blade==3||edge>.84)continue;
            int layer=blade%3-1;
            if(depth==layer||depth==layer+1)
                c.put(y,r<9?FOCUS:edge<.13?depth==layer?BLUE:BONE:blade%2==0?PLATE:SEAM);
        }
    }
}
