package dev.voidaperture;

import java.util.*;
import net.minecraft.core.*;
import static dev.voidaperture.orbitprint.WarpPattern.*;

final class WarpGeometryCheck {
    private static int checks;
    private static void equal(Object a,Object b){
        if(!Objects.equals(a,b))throw new AssertionError("Warp geometry "+a+" != "+b);
        checks++;
    }
    private static BlockPos at(RelayStructure.Pos p){return new BlockPos(p.x(),p.y(),p.z());}
    static void run(){
        var owner=UUID.randomUUID();
        var origin=BlockPos.ZERO;
        var base=new Warehouse.Station(origin,Direction.NORTH,owner);
        var ring=new CriticalRing.Station(origin,Direction.NORTH,owner);
        var relay=RelayStructure.plan(new RelayStructure.Pos(0,0,0),RelayStructure.Facing.NORTH);
        var hole=SingularityShape.rotated(0);
        equal(base.cells.size(),9);equal(ring.footprint.size(),21);equal(relay.parts().size(),15);
        equal(hole.stream().filter(c->c.type()=='+').count(),5L);equal(hole.size(),53);
        for(int turns=0;turns<4;turns++){
            var core=new BlockPos(-17,67,31);
            var front=facing(Direction.NORTH,turns);
            equal(front,Direction.from2DDataValue((turns+2)&3).getOpposite());
            var depot=new Warehouse.Station(core,front,owner);
            equal(rotate(core,base.input,turns),depot.input);equal(rotate(core,base.output,turns),depot.output);
            for(var c:base.cells)equal(depot.cells.contains(rotate(core,c,turns)),true);
            var observer=new CriticalRing.Station(core,front,owner);
            for(var c:ring.footprint.entrySet())equal(observer.footprint.get(rotate(core,c.getKey(),turns)),c.getValue());
            equal(rotate(core,ring.center,turns),observer.center);
            var line=RelayStructure.plan(new RelayStructure.Pos(-17,67,31),RelayStructure.Facing.valueOf(front.name()));
            for(int i=0;i<line.parts().size();i++){
                var from=relay.parts().get(i);var to=line.parts().get(i);
                equal(rotate(core,at(from.pos()),turns),at(to.pos()));
                if(from.face()!=null)equal(facing(Direction.valueOf(from.face().name()),turns).name(),to.face().name());
            }
            var local=SingularityShape.rotated((turns+2)&3);
            for(int i=0;i<hole.size();i++){
                var from=hole.get(i);var to=local.get(i);
                equal(rotate(core,new BlockPos(from.x(),from.y(),from.z()),turns),core.offset(to.x(),to.y(),to.z()));
                equal(facing(Direction.from2DDataValue((from.facing()+2)&3),turns),Direction.from2DDataValue((to.facing()+2)&3));
                equal(from.type(),to.type());
            }
        }
        System.out.println("Warp controllers, ports, mirrors, probes and clearances: "+checks+" checks");
    }
}
