package dev.voidaperture.orbitprint;

import dev.voidaperture.orbitprint.PrismEffects.Tile;
import dev.voidaperture.orbitprint.PrismEffects.V;
import java.util.HashSet;

/** Exercise the same quad stream used by the block entity renderer without loading a client. */
final class PrismEffectsCheck implements PrismEffects.Sink {
    private int quads,horizons,horizonIndex;
    private long fingerprint;

    private static void check(boolean pass,String reason){
        if(!pass)throw new AssertionError(reason);
    }

    private void vertex(V v){
        check(Math.abs(v.x())<5&&Math.abs(v.z())<5&&v.y()>-1&&v.y()<11,"invalid vertex");
        fingerprint=31*fingerprint+v.hashCode();
    }

    public void quad(Tile tile,V a,V b,V c,V d,int color,double gain){
        check(gain>0&&gain<4,"invalid brightness");
        vertex(a);vertex(b);vertex(c);vertex(d);
        fingerprint=31*fingerprint+color;
        if(tile==Tile.HORIZON){
            horizons++;
            horizonIndex=quads;
        }
        quads++;
    }

    static void run(){
        var shapes=new HashSet<Long>();
        int frames=0;
        for(int rank=0;rank<=5;rank++){
            int near=0;
            for(double distance:new double[]{8,30,60}){
                int peak=0;
                for(int angle=0;angle<3;angle++){
                    V right=angle==1?new V(0,0,1):new V(1,0,0);
                    V down=angle==2?new V(0,0,1):new V(0,-1,0);
                    long start=0;
                    for(int i=0;i<=80;i++){
                        var stream=new PrismEffectsCheck();
                        new PrismEffects(stream,right,down,i/20.,distance,rank).render(rank);
                        check((stream.quads==0)==(rank==0),"unexpected visibility");
                        check(stream.horizons==(rank==5?1:0),"horizon count");
                        if(rank==5)check(stream.horizonIndex>0&&stream.horizonIndex<stream.quads-1,"disk order");
                        if(i==0)start=stream.fingerprint;
                        if(i==17&&rank!=0)check(stream.fingerprint!=start,"static animation");
                        if(i==80)check(stream.fingerprint==start,"loop mismatch");
                        peak=Math.max(peak,stream.quads);
                        frames++;
                    }
                    if(distance==8&&angle==0)check(shapes.add(start),"duplicate tier");
                }
                if(distance==8)near=peak;
                if(rank>0&&distance>8)check(peak<near,"distant geometry not reduced");
            }
        }
        System.out.println("Prism FX: "+frames+" frames, five distinct loops, view axes, bounds, horizon and distance checks passed");
    }
}
