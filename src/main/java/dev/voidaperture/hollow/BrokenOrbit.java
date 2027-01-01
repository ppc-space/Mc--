package dev.voidaperture.hollow;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Polar coordinates keep each deck, docking bay and torn end continuous across chunks. */
final class BrokenOrbit {
    private BrokenOrbit() {}

    private static final double ARC=Math.PI/6;
    private static final Block FRAME=Blocks.DEEPSLATE_TILES, RIB=Blocks.POLISHED_BASALT,
        LIGHT=Blocks.SEA_LANTERN, LENS=Blocks.CYAN_STAINED_GLASS, TRIM=Blocks.SMOOTH_QUARTZ;

    private static double noise(long seed,int x,int z){
        long h=seed+x*341873128712L+z*132897987541L;
        h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;
        h=(h^(h>>>27))*0x94d049bb133111ebL;
        return ((h^(h>>>31))>>>11)*0x1.0p-52-1;
    }

    static HollowHorizon.Arc first(long seed){
        int mask=0;
        for(int n=0;n<12;n++)if(n==4||n==9||noise(seed+327+n,0,0)<-.32)mask|=1<<n;
        return new HollowHorizon.Arc(8,-158,123,-.50f,mask,4095,0,125,39);
    }

    static HollowHorizon.Arc variant(int x,int z,int form,float phase,java.util.SplittableRandom rng){
        int mask=0;
        for(int k=0;k<12;k++)if(rng.nextDouble()<.32)mask|=1<<k;
        mask|=1<<rng.nextInt(12);
        int sectors=switch(form){
            case 2 -> 63;
            case 4 -> 0b100010010001;
            default -> 4095;
        };
        return new HollowHorizon.Arc(x,z,rng.nextInt(109,207),phase,mask,sectors,
                (float)rng.nextDouble(2*Math.PI),form==4?34:form==3?103:118,
                form==4?12:form==3?62:rng.nextInt(8,39));
    }

    static void draw(ShardGenerator.Strata c,long seed,int x,int z,HollowHorizon.Arc arc){
        int u=x-arc.x(),v=z-arc.z();
        boolean first=arc.x()==8&&arc.z()==-158;
        double radius=arc.radius();
        double radial=Math.hypot(u,v)-radius, width=Math.abs(radial);
        if(width>23)return;
        double angle=Math.atan2(v,u), span=ARC*radius;
        if(!arc.visible(angle))return;
        int local=(int)Math.floor((angle-arc.spin())/ARC+.5), sector=Math.floorMod(local,12);
        double along=(angle-arc.spin()-local*ARC)*radius, distance=Math.abs(along);
        int joint=(sector+(along>0?1:0))%12;
        double damage=noise(seed+327+joint,first?0:arc.x(),first?0:arc.z());
        boolean broken=(arc.breaks()&(1<<joint))!=0;
        double torn=span*.5-distance-(broken?9+damage*4:0);
        int y=Math.round(arc.base()+(float)(arc.tilt()*Math.cos(angle+arc.phase())));
        if(arc.debris()){
            // Buried girders, severed rail and detached inspection plates.
            double shear=radial+2*Math.sin(along*.22);
            if(Math.abs(shear)>8||distance>span*.41||noise(seed+91,x,z)<-.63)return;
            int deck=y+(int)(shear*.45+Math.sin(along*.23)*2);
            if(Math.abs(shear)>4||Math.abs(along%13)<2){
                c.put(deck-1,RIB);
                c.put(deck,noise(seed+181,x,z)>.94?LIGHT:FRAME);
            }else if(noise(seed+83,x,z)>.25)c.put(deck-2,Blocks.CRACKED_DEEPSLATE_TILES);
            return;
        }
        // Leave the original entry crown (top Y=108) visible under the southern span.
        if(first)y=Math.max(123-Math.max(0,72-v),y);
        // A fixed five-wide radial transfer corridor joins the eastern ruin bridge.
        if(first&&u>=101&&u<=131&&Math.abs(v)<=2){
            c.clear(154,165);
            c.put(157,FRAME);
            c.put(158,RIB);
            c.put(159,v==0?(u%6==0?LIGHT:Blocks.CYAN_TERRACOTTA):
                    Math.abs(v)==2?TRIM:Blocks.POLISHED_DEEPSLATE);
            if(u<=114)c.put(166,FRAME);
            if(u>=116&&u<=130){c.put(167,FRAME);c.put(168,TRIM);}
            return;
        }
        if(broken){
            double cut=torn+2.3*Math.sin(radial*1.17+joint)+radial*.29;
            if(cut<0){
                if(cut>-5&&Math.abs(width-4)<.9)c.put(y-2,cut<-3?Blocks.AMETHYST_BLOCK:RIB);
                else if(cut<-5&&width<6&&noise(seed+320,x,z)>.91)
                    c.put(y-7+(int)(noise(seed+321,x,z)*5),FRAME);
                return;
            }
        }
        boolean dock=sector%3==0;
        int side=sector==3||sector==6?1:-1;
        if(dock&&distance<=12&&radial*side>=5&&radial*side<=22){
            terminal(c,y,radial*side,distance);
            return;
        }
        int bays=(int)Math.round(span/16);
        double bay=span/bays;
        double strut=Math.abs(along-bay*Math.rint(along/bay));
        boolean rib=strut<1.25;
        if(width>(rib?8:6))return;
        boolean warning=broken&&torn<5;
        // Twin longitudinal spars with exposed diagonal bracing and a hollow keel.
        c.clear(y-10,y+5);
        c.put(y-1,FRAME);
        if(width>3.4){
            c.put(y-2,warning?Blocks.ORANGE_TERRACOTTA:rib?LIGHT:Blocks.CYAN_TERRACOTTA);
            c.put(y-3,RIB);
            if(width<5.6){
                c.put(y-9,FRAME);
                c.put(y-8,Blocks.POLISHED_BLACKSTONE);
                int diag=(int)Math.round(strut*5/(bay*.5));
                c.put(y-8+diag,RIB);
                c.put(y-7+diag,RIB);
            }
        }
        if(rib){
            for(int h=-10;h<=-2;h++)if(width>4||h<=-8)
                c.put(y+h,h==-9&&width<1?LIGHT:FRAME);
        }
        Block deck=width<.72?Blocks.POLISHED_BLACKSTONE:Blocks.POLISHED_DEEPSLATE;
        if(Math.abs(width-3)<.58)deck=warning?Blocks.ORANGE_TERRACOTTA:rib?LIGHT:TRIM;
        if(warning&&width<1)deck=LIGHT;
        c.put(y,deck);
        if(width>5)c.put(y+1,warning?Blocks.YELLOW_TERRACOTTA:FRAME);
        if(rib&&width>=6){
            for(int h=2;h<=5;h++)c.put(y+h,h==4?LIGHT:RIB);
        }
        // Inspection portals span the central lanes without clipping headroom.
        if(distance<1.35){
            if(width>4.5)for(int h=1;h<=8;h++)c.put(y+h,h==6?LIGHT:RIB);
            c.put(y+8,FRAME);
            c.put(y+9,width<1?LIGHT:TRIM);
        }
    }

    /** Side-loading hall with a glazed observation ledge and paired signal masts. */
    private static void terminal(ShardGenerator.Strata c,int y,double out,double along){
        if(out+along>29||out<9&&along>6)return;
        c.clear(y-5,y+12);
        c.put(y-2,FRAME);
        c.put(y-1,out>20?LIGHT:RIB);
        c.put(y,along<1?Blocks.CYAN_TERRACOTTA:out>20?TRIM:Blocks.POLISHED_DEEPSLATE);
        if(out<9){
            if(along>5)c.put(y+1,RIB);
            return;
        }
        boolean post=along>=7&&along<9&&(out<11||out>=17&&out<19);
        boolean wall=out>20||along>10||out+along>27||out<10.5&&along>3;
        if(post){
            for(int h=-5;h<=12;h++)c.put(y+h,h==10||h==4?LIGHT:FRAME);
        }else if(wall){
            for(int h=1;h<=6;h++)c.put(y+h,h>=2&&h<=5?LENS:RIB);
        }
        if(!post){
            c.put(y+7,along>9||out>20?TRIM:FRAME);
            if(along<1||Math.abs(out-14)<.7)c.put(y+6,LIGHT);
            if(along<5&&out<16)c.put(y+8,Blocks.POLISHED_BASALT);
        }
    }
}
