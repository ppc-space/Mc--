import dev.voidaperture.orbit.OrbitProduction;
import dev.voidaperture.orbit.OrbitProduction.*;
import dev.voidaperture.orbit.OrbitShape;
import dev.voidaperture.orbit.OrbitShape.Arm;
import dev.voidaperture.orbitprint.Blueprint;
import java.util.*;

public final class OrbitBaselineCheck {
    static int checks;
    static void require(boolean ok,String name) {if(!ok)throw new AssertionError(name);checks++;}
    record P(int x,int y,int z) {}
    static void geometry(){
        require(Blueprint.SIZE==722,"R6 paid footprint stable");
        var console=Blueprint.PLAN.get(Blueprint.CONSOLE);
        require(console.equals(new Blueprint.Cell(0,2,14,Blueprint.Material.FRAME)),"console paid slot stable");
        int[] all=Blueprint.remaining(new BitSet());
        require(Arrays.stream(all).sum()==722,"R6 materials accounting");
        for(int r=0;r<4;r++){
            Set<P> used=new HashSet<>();
            for(int i=0;i<Blueprint.TOTAL;i++){
                var c=i<Blueprint.SIZE?Blueprint.PLAN.get(i):null;
                var v=c==null?Blueprint.VOLUME.get(i-Blueprint.SIZE):null;
                int x=c!=null?c.x():v.x(),y=c!=null?c.y():v.y(),z=(c!=null?c.z():v.z())-14;
                int rx=Blueprint.rotatedX(r,x,z),rz=Blueprint.rotatedZ(r,x,z);
                require(Blueprint.rotatedX(4-r,rx,rz)==x&&Blueprint.rotatedZ(4-r,rx,rz)==z,"rotation invertible");
                require(used.add(new P(rx,y,rz)),"duplicate printed coordinate "+rx+","+y+","+rz);
                require(!(rx==0&&y==0&&rz==0),"printer must remain");
                int skin=Blueprint.skin(i,r,true);
                require(skin>=0&&skin<=15,"formed surface out of 0..15");
            }
            require(Blueprint.skin(Blueprint.CONSOLE,r,true)==15,"console formed skin");
        }
        var b=new BitSet();
        b.set(0,Blueprint.SIZE);
        require(Arrays.stream(Blueprint.remaining(b)).sum()==0,"no second construction bill");
        b.clear(Blueprint.CONSOLE);
        require(Arrays.equals(Blueprint.remaining(b),new int[]{1,0,0}),"one-frame repair costs one frame");
        System.out.printf("blueprint: paid=%d (%s) volume=%d total=%d; unique in all 4 orientations%n",Blueprint.SIZE,Arrays.toString(all),Blueprint.VOLUME.size(),Blueprint.TOTAL);
    }
    static void production(){
        UUID uuid=UUID.fromString("00000000-0000-0000-0000-000000000001");
        for(var arm:Arm.values())for(var s:List.of(new Sample(Medium.ITEM,"minecraft:stone",64),new Sample(Medium.FLUID,"minecraft:water",1))){
            var empty=Ledger.fresh(new Identity(uuid,arm,0));
            var l=empty.configure(s);
            long t=0;
            require(l.tick(empty.port(),Gate.READY,t).state()==State.BLOCKED,"stale port");
            for(var gate:Gate.values())if(gate!=Gate.READY){
                var a=l.tick(l.port(),gate,t++);
                require(a.state()==State.BLOCKED&&a.added()==0&&a.next().progress()==0,"blocked gate "+gate);
                l=a.next();
            }
            int batches=OrbitProduction.BUCKET/OrbitProduction.FLUID_BATCH;
            for(int batch=0;batch<batches;batch++)for(int j=0;j<OrbitProduction.PERIOD;j++){
                var a=l.tick(l.port(),Gate.READY,t);
                require(a.added()==(j+1==OrbitProduction.PERIOD?s.batch():0),"exact output cadence");
                l=a.next();
                require(l.tick(l.port(),Gate.READY,t).state()==State.DUPLICATE,"no double advance");
                require(l.tick(l.port(),Gate.READY,t-1).state()==State.INVALID_TIME,"no time rewind");
                if(s.medium()==Medium.FLUID&&batch<3)require(l.withdraw(l.port(),Gate.READY,1000,true).removed()==0,"only complete buckets");
                t++;
            }
            int full=l.buffer();
            require(l.completed()==batches&&full==batches*s.batch(),"consistent order count");
            require(l.retireSample(l.port(),Gate.READY).backing()==null,"no retire while buffered");
            require(l.withdraw(empty.port(),Gate.READY,full,false).removed()==0,"old version cannot withdraw");
            require(l.withdraw(l.port(),Gate.UNAUTHORIZED,full,false).removed()==0,"closed gate cannot withdraw");
            var take=l.withdraw(l.port(),Gate.READY,full,s.medium()==Medium.FLUID);
            require(take.removed()==full&&take.next().buffer()==0,"whole capacity withdrawal");
            var retired=take.next().retireSample(l.port(),Gate.READY);
            require(s.equals(retired.backing())&&retired.units()==s.backingUnits(),"return only backing units");
            require(retired.next().retireSample(l.port(),Gate.READY).backing()==null,"backing cannot be returned twice");
            l=new Ledger(l.port(),s,s.capacity(),0,t,1);
            require(l.tick(l.port(),Gate.READY,t+1).state()==State.FULL,"full blocks progression");
            var partial=empty.configure(s).tick(new Identity(uuid,arm,1),Gate.READY,5).next();
            require(partial.tick(partial.port(),Gate.READY,50000).next().progress()==2,"no unloaded-time catch-up");
        }
    }
    public static void main(String[] args){ geometry();production();System.out.println("PASS: "+checks+" assertions (production classes, not a Forge world)");}
}
