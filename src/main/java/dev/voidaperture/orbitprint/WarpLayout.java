package dev.voidaperture.orbitprint;

import java.util.*;
import static dev.voidaperture.orbitprint.Blueprint.*;

final class WarpLayout {
    // One delay per column keeps blocks in vertical order even on the tallest blueprint.
    static double landing(int x,int y,int z,int height){
        int hash=x*73856093 ^ z*19349663;
        return .70 + .35*((hash^(hash>>>8))&255)/255. + y/(double)Math.max(1,height-1);
    }
    static double drop(int x,int y,int z,int height,double seconds){
        double remaining=landing(x,y,z,height)-seconds;
        if(remaining>.68)return -1; // waiting above the aperture
        if(remaining<=0)return 0;
        double u=1-remaining/.68;
        return Math.max(9,height*.65)*(1-u*u);
    }
    record Part(int x,int y,int z,int skin,int faces) {}
    static final Part[] CELLS=layout();
    record Footprint(double radiusX,double radiusZ,double offsetZ,int height){}
    static Footprint bounds(Part[] parts){
        int loX=Integer.MAX_VALUE,hiX=Integer.MIN_VALUE,loZ=loX,hiZ=hiX,top=0;
        for(var c:parts){
            loX=Math.min(loX,c.x);hiX=Math.max(hiX,c.x);
            loZ=Math.min(loZ,c.z);hiZ=Math.max(hiZ,c.z);top=Math.max(top,c.y+1);
        }
        if(loX+hiX!=0||Math.abs(loZ+hiZ)>1)throw new IllegalArgumentException("Off-centre foundation");
        return new Footprint((hiX-loX+1)*.5,(hiZ-loZ+1)*.5,(hiZ+loZ)*.5,top);
    }
    static boolean inRange(int x,int z,int r){return (long)x*x+(long)z*z<=(long)r*r;}
    private static int key(int x,int y,int z){return ((x+32)*64+y+1)*64+z+32;}
    private static Part[] layout(){
        List<Part> all=new ArrayList<>();
        for(int i=0;i<PrismPlan.TRIO.count();i++){
            var c=PrismPlan.TRIO.get(i);
            int palette=switch(c.skin()){
                case 16,33 -> 9;case 17,26,34,36 -> 12;case 18,21,27,29,30,35,37 -> 13;
                case 19,22,23,25 -> 14;default -> 15;
            };
            all.add(new Part(c.x(),c.y(),c.z(),i==CONSOLE?16:palette,0));
        }
        all.add(new Part(0,0,14,17,0));
        return faces(all);
    }
    static Part[] faces(List<Part> all){
        Set<Integer> occupied=new HashSet<>();
        for(var c:all)if(!occupied.add(key(c.x,c.y,c.z)))throw new IllegalStateException("Warp overlap");
        int[] steps={-4096,4096,-64,64,-1,1};
        return all.stream().map(c->{
            int faces=0;for(int i=0;i<6;i++)if(!occupied.contains(key(c.x,c.y,c.z)+steps[i]))faces|=1<<i;
            return new Part(c.x,c.y,c.z,c.skin,faces);
        }).toArray(Part[]::new);
    }
}
