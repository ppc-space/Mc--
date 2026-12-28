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
    private static void checkOutline(){
        var origin=new net.minecraft.core.BlockPos(-120000,80,321000);
        var live=new java.util.ArrayList<net.minecraft.core.BlockPos>();
        if(!WarpField.socket(24,8,0)||!WarpField.socket(0,-8,-32)||WarpField.socket(23,0,0)
            ||WarpField.socket(32,0,1)||WarpField.socket(24,9,0))throw new AssertionError("crystal install band");
        int area=0;
        for(int n=0;n<=4;n++){
            var edges=WarpField.outline(origin,live);
            var lines=new java.util.HashSet<String>();
            for(var edge:edges)for(int j=0;j<edge.dx()+edge.dz();j++){
                int x=edge.x()+(edge.dx()>0?j:0),z=edge.z()+(edge.dz()>0?j:0);
                if(!lines.add(x+","+z+","+(edge.dx()>0)+","+edge.extension()))throw new AssertionError("duplicate edge");
            }
            int count=0;
            for(int x=-57;x<=57;x++)for(int z=-57;z<=57;z++){
                int expected=x*x+z*z<=1024?1:0;
                for(var c:live){
                    int dx=x+origin.getX()-c.getX(),dz=z+origin.getZ()-c.getZ();
                    if(expected==0&&dx*dx+dz*dz<=576)expected=2;
                }
                if(expected!=WarpField.zone(origin,live,x+origin.getX(),z+origin.getZ()))throw new AssertionError("field mismatch");
                if(expected==0)continue;
                count++;
                for(int d=0;d<4;d++){
                    int u=d==0?-1:d==1?1:0,v=d==2?-1:d==3?1:0;
                    if(WarpField.zone(origin,live,x+origin.getX()+u,z+origin.getZ()+v)!=0)continue;
                    if(!lines.remove((x+Math.max(0,u))+","+(z+Math.max(0,v))+","+(v!=0)+","+(expected==2)))
                        throw new AssertionError("missing edge");
                }
            }
            if(count<=area||!lines.isEmpty())throw new AssertionError("internal seam or no growth");
            area=count;
            if(n<4)live.add(origin.offset(n==0?32:n==2?-32:0,n*2,n==1?32:n==3?-32:0));
        }
        live.clear();
        if(WarpField.zone(origin,live,origin.getX()+56,origin.getZ())!=0)throw new AssertionError("stale range");
        System.out.println("Field overlay: 66,125 columns and exposed edges passed");
    }
    public static void main(String[] args){
        if(WarpLayout.CELLS.length!=1736||PrismPlan.R5C.count()!=1952||Blueprint.TOTAL+1!=2023)throw new AssertionError("incomplete plan");
        var console=PrismPlan.TRIO.get(Blueprint.CONSOLE);
        if(console.x()!=0||console.y()!=2||console.z()!=14)throw new AssertionError("console moved");
        int lamps=0;
        var counts=new int[3];
        for(int slot:PrismPlan.TRIO.order)counts[PrismPlan.TRIO.ingredient(slot).ordinal()]++;
        if(!java.util.Arrays.equals(counts,new int[]{1699,32,4}))throw new AssertionError("materials");
        for(var c:WarpLayout.CELLS){
            if(c.x()==0&&c.z()==0&&c.y()>=3&&c.y()<15)throw new AssertionError("solid crystal or beam");
            if(c.y()>=6&&c.y()<10)throw new AssertionError("blocked air gap");
            if(c.y()==12&&((c.x()==-9&&c.z()==-8)||(c.x()==-2&&c.z()==11)||(c.x()==11&&c.z()==-4)))lamps++;
        }
        if(lamps!=3)throw new AssertionError("column count");
        var bounds=WarpLayout.bounds(WarpLayout.CELLS);
        if(bounds.height()!=18||bounds.radiusX()!=14.5||bounds.radiusZ()!=14.5||bounds.offsetZ()!=0)
            throw new AssertionError("orbit pivot "+bounds);
        for(int depth:new int[]{2,5,29}){
            int half=(depth-1)/2;
            var shape=WarpLayout.bounds(new WarpLayout.Part[]{new WarpLayout.Part(-1,0,half,0,0),new WarpLayout.Part(1,0,half-depth+1,0,0)});
            if(shape.radiusZ()!=depth*.5||shape.offsetZ()!=(depth==2?-.5:0))throw new AssertionError("centre");
        }
        System.out.println("Warp foundation pivots and beam dimensions passed: "+bounds);
        checkOutline();
        expect(17,0,0);expect(18,0,8);expect(32,0,1003);expect(32,1,261);
        expect(32,2,245);expect(32,3,0);expect(33,3,4);
        System.out.println("Warp coverage: 28 cases passed");
    }
}
