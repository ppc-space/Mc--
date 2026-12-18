package dev.voidaperture;

import java.util.*;
import dev.voidaperture.orbit.OrbitShape.*;

/** Cosmetic dimensions and eligible silver coordinates, always derived from the versioned physical template. */
final class OrbitVisualLayout {
    private static final Map<Integer,OrbitVisualLayout> VERSIONS;
    static {
        var byId=new HashMap<Integer,OrbitVisualLayout>();
        for(var version:Layout.values())byId.put(version.id,new OrbitVisualLayout(version.cells(EnumSet.allOf(Arm.class))));
        VERSIONS=Map.copyOf(byId);
    }
    final double cx,cy,cz,diameter,height;
    final List<List<Point>> frames;
    final Point[] beacons=new Point[Arm.values().length];

    static OrbitVisualLayout get(int id){return VERSIONS.get(id);}

    OrbitVisualLayout(List<Cell> all){
        var core=all.stream().filter(c->c.role()==Role.CORE).findFirst().orElseThrow().point();
        int bottom=core.y();
        int top=all.stream().filter(c->c.role()==Role.FRAME&&(c.mask()&1)!=0).mapToInt(c->c.point().y()).max().orElseThrow();
        cx=core.x()+.5;cz=core.z()+.5;cy=(bottom+top)/2.0+.5;
        double clear=all.stream().filter(c->c.role()==Role.FRAME&&(c.mask()&1)!=0&&Math.abs(c.point().y()+.5-cy)<=1.5)
            .mapToDouble(c->Math.hypot(Math.max(0,Math.abs(c.point().x()+.5-cx)-.5),
                    Math.max(0,Math.abs(c.point().z()+.5-cz)-.5))).min().orElse(1.2);
        diameter=Math.max(.5,Math.min(2.25,1.65*clear));height=Math.max(.5,Math.min(5.5,(top-bottom)*.25));
        for(var cell:all)if(cell.role()==Role.BEACON)beacons[cell.outward().ordinal()]=cell.point();
        for(var end:beacons)Objects.requireNonNull(end);
        var frameMasks=new ArrayList<List<Point>>(16);
        for(int mask=0;mask<16;mask++){
            int members=1|(mask<<1);
            frameMasks.add(mask==0?List.of():all.stream().filter(c->c.role()==Role.FRAME&&(c.mask()&members)!=0)
                .map(Cell::point).toList());
        }
        frames=List.copyOf(frameMasks);
    }
}
