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
    private static void lightPlan(){
        var center=new net.minecraft.core.BlockPos(-127,62,259);
        if(!TripodLightPlan.sample(center,0,0,0,0).isEmpty())throw new AssertionError("inactive lights");
        var first=new TripodLightPlan.Claims();
        var second=new TripodLightPlan.Claims();
        var next=center.east();
        var lights=new java.util.HashMap<net.minecraft.core.BlockPos,Integer>();
        java.util.function.BiConsumer<net.minecraft.core.BlockPos,Boolean> sync=(pos,changed)->{
            if(!changed)return;
            int n=Math.max(first.at(pos,15),second.at(pos,15));
            if(n==0)lights.remove(pos);else lights.put(pos,n);
        };
        first.replace(java.util.Map.of(center,15),0,sync);
        second.replace(java.util.Map.of(center,10),5,sync);
        if(lights.get(center)!=15)throw new AssertionError("overlap dimmed");
        first.replace(java.util.Map.of(next,13),10,sync);
        if(lights.get(center)!=10||lights.get(next)!=13)throw new AssertionError("moving light");
        second.replace(java.util.Map.of(),15,sync);
        if(lights.containsKey(center)||first.at(next,29)!=13||first.at(next,30)!=0)
            throw new AssertionError("stale light");
        first.replace(java.util.Map.of(),15,sync);
        if(!lights.isEmpty())throw new AssertionError("shutdown");
        System.out.println("Tripod lights: overlapping claims, movement, expiry, shutdown passed");
        int samples=0;
        for(int tick=0;tick<1440;tick+=5){
            float spin=(float)(tick*Math.PI/360);
            for(int mode=1;mode<=2;mode++){
                var base=TripodLightPlan.sample(center,0,mode,tick*.05,spin);
                if(base.size()<16||base.size()>22)throw new AssertionError("light count "+base.size());
                for(int y=6;y<=14;y+=2)if(base.getOrDefault(center.above(y),0)!=(mode==2?15:13))
                    throw new AssertionError("beam gap");
                for(int turn=0;turn<4;turn++){
                    var rotated=TripodLightPlan.sample(center,turn,mode,tick*.05,spin);
                    for(var entry:base.entrySet()){
                        var q=entry.getKey().subtract(center);
                        int x=q.getX(),z=q.getZ(),y=q.getY();
                        if(PrismPlan.TRIO.slot(x,y,z)>=0)throw new AssertionError("overlap");
                        if((x!=0||z!=0)&&entry.getValue()!=(mode==2?13:10))throw new AssertionError("mote level");
                        for(int n=0;n<turn;n++){int prev=x;x=-z;z=prev;}
                        if(!entry.getValue().equals(rotated.get(center.offset(x,y,z))))throw new AssertionError("facing");
                        samples++;
                    }
                }
            }
        }
        System.out.println("Tripod world light positions, levels and orientations passed: "+samples);
    }
    public static void main(String[] args){
        lightPlan();
        if(WarpLayout.CELLS.length!=1736||PrismPlan.R5C.count()!=1952||Blueprint.TOTAL+1!=2023)throw new AssertionError("incomplete plan");
        var console=PrismPlan.TRIO.get(Blueprint.CONSOLE);
        if(console.x()!=0||console.y()!=2||console.z()!=14)throw new AssertionError("console moved");
        var plan=PrismPlan.TRIO;
        var manual=new java.util.BitSet();
        int upper=0;
        for(int slot:plan.order){
            manual.set(slot);
            boolean moving=plan.get(slot).y()>=10;
            if((PrismPlan.looseRotor(plan,manual)==slot)!=moving)throw new AssertionError("repair slot "+slot);
            if(moving){
                if(plan.ingredient(slot)!=Blueprint.Material.FRAME)throw new AssertionError("unexpected rotor material");
                upper++;
            }
            manual.clear(slot);
        }
        manual.set(plan.slot(0,1,14));
        for(int[] xyz:new int[][]{{-2,12,11},{11,12,-4},{0,16,0}})manual.set(plan.slot(xyz[0],xyz[1],xyz[2]));
        var installed=new java.util.HashSet<Integer>();
        int failed=PrismPlan.bindRotor(plan,manual,installed::add);
        if(failed!=-1||upper!=373||installed.size()!=3||manual.cardinality()!=1||!manual.get(plan.slot(0,1,14)))throw new AssertionError("mixed repairs");
        int ring=plan.slot(0,16,11);
        manual.set(ring);
        if(PrismPlan.bindRotor(plan,manual,i->false)!=ring||PrismPlan.looseRotor(plan,manual)!=ring)
            throw new AssertionError("denied ring repair must remain pending");
        if(PrismPlan.bindRotor(plan,manual,i->i==ring&&installed.add(i))!=-1
                ||!installed.contains(ring)||PrismPlan.looseRotor(plan,manual)>=0||manual.cardinality()!=1)
            throw new AssertionError("retry failed to attach ring");
        System.out.println("Ring repair rejection and retry passed");
        System.out.println("Rotor repair selection passed: "+upper+" upper cells, three simultaneous repairs");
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
