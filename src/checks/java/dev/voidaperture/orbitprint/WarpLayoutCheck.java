package dev.voidaperture.orbitprint;

/** The two crystals flank the far side of the footprint at ±15 lateral, 28 forward. */
public final class WarpLayoutCheck {
    private static void expect(int distance,int mask,int expected){
        for(int turns=0;turns<4;turns++){
            int count=0;
            for(var c:WarpLayout.CELLS){
                int x=Blueprint.rotatedX(turns,c.x(),c.z()-distance);
                int z=Blueprint.rotatedZ(turns,c.x(),c.z()-distance);
                boolean ok=WarpLayout.inRange(x,z,32);
                for(int i=0;i<2;i++)if((mask&(1<<i))!=0)
                    ok|=WarpLayout.inRange(x-Blueprint.rotatedX(turns,30*i-15,-28),
                                           z-Blueprint.rotatedZ(turns,30*i-15,-28),24);
                if(!ok)count++;
            }
            if(count!=expected)throw new AssertionError("outside="+count+" expected="+expected);
        }
    }
    public static void main(String[] args){
        if(WarpLayout.CELLS.length!=2023)throw new AssertionError("incomplete plan");
        var bounds=WarpLayout.bounds(WarpLayout.CELLS);
        if(bounds.radiusX()!=14.5||bounds.radiusZ()!=14.5||bounds.offsetZ()!=0)
            throw new AssertionError("orbit pivot "+bounds);
        for(int depth:new int[]{2,5,29}){
            int half=(depth-1)/2;
            var shape=WarpLayout.bounds(new WarpLayout.Part[]{new WarpLayout.Part(-1,0,half,0,0),new WarpLayout.Part(1,0,half-depth+1,0,0)});
            if(shape.radiusZ()!=depth*.5||shape.offsetZ()!=(depth==2?-.5:0))throw new AssertionError("centre");
        }
        System.out.println("Warp foundation pivots and beam dimensions passed: "+bounds);
        expect(17,0,0);expect(18,0,18);expect(32,0,1237);expect(32,1,348);
        expect(32,2,349);expect(32,3,0);expect(33,3,10);
        System.out.println("Warp coverage: 28 cases passed");
    }
}
