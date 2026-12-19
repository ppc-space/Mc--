package dev.voidaperture.orbitprint;

import java.util.*;
import static dev.voidaperture.orbitprint.Blueprint.*;

final class WarpLayout {
    record Part(int x,int y,int z,int skin,int faces) {}
    static final Part[] CELLS=layout();
    static boolean inRange(int x,int z,int r){return (long)x*x+(long)z*z<=(long)r*r;}
    private static int key(int x,int y,int z){return ((x+32)*64+y+1)*64+z+32;}
    private static Part[] layout(){
        List<Part> all=new ArrayList<>();
        for(int i=0;i<SIZE;i++){
            Cell c=PLAN.get(i);
            all.add(new Part(c.x(),c.y(),c.z(),i==CONSOLE?16:skin(i,0,true),0));
        }
        for(var v:VOLUME)all.add(new Part(v.x(),v.y(),v.z(),v.skin(),0));
        all.add(new Part(0,0,14,17,0));
        Set<Integer> occupied=new HashSet<>();
        for(var c:all)if(!occupied.add(key(c.x,c.y,c.z)))throw new IllegalStateException("Warp overlap");
        int[] steps={-4096,4096,-64,64,-1,1};
        return all.stream().map(c->{
            int faces=0;for(int i=0;i<6;i++)if(!occupied.contains(key(c.x,c.y,c.z)+steps[i]))faces|=1<<i;
            return new Part(c.x,c.y,c.z,c.skin,faces);
        }).toArray(Part[]::new);
    }
}
