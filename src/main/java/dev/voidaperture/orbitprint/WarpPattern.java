package dev.voidaperture.orbitprint;

import dev.voidaperture.StructureGuide;
import dev.voidaperture.StructureGuide.Role;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Derived from the actual formation templates. North-going warps put the control face south. */
public final class WarpPattern {
    record Piece(BlockPos at,BlockState state,Role role) {}
    private static final Map<WarpKind,WarpPattern> PATTERNS=new EnumMap<>(WarpKind.class);
    final WarpLayout.Part[] parts;
    final List<StructureGuide.Cell> cells;
    final int shift;

    static synchronized WarpPattern of(WarpKind kind){
        if(PATTERNS.isEmpty()){
            for(var plan:StructureGuide.stationPlans()){
                var k=switch(plan.path()){
                    case "warehouse"->WarpKind.WAREHOUSE;
                    case "relay"->WarpKind.RELAY;
                    case "critical_ring"->WarpKind.RING;
                    case "singularity"->WarpKind.SINGULARITY;
                    default->Arrays.stream(WarpKind.values()).filter(v->plan.path().equals(v.device)).findFirst().orElseThrow();
                };
                PATTERNS.put(k,new WarpPattern(k,plan));
            }
        }
        return Objects.requireNonNull(PATTERNS.get(kind));
    }
    private WarpPattern(WarpKind k,StructureGuide.Plan plan){
        if(plan.solid()!=k.blocks||plan.height()!=k.height)throw new IllegalStateException("Blueprint mismatch "+k);
        shift=(plan.minZ()+plan.maxZ())/2;
        cells=plan.cells();
        var list=new ArrayList<WarpLayout.Part>();
        for(var c:cells)if(c.role()!=Role.CLEAR)
            list.add(new WarpLayout.Part(-c.pos().getX(),c.pos().getY(),shift-c.pos().getZ(),0,0));
        parts=WarpLayout.faces(list);
    }
    static WarpLayout.Part[] layout(WarpKind kind){
        return kind==WarpKind.ORBIT?WarpLayout.CELLS:of(kind).parts;
    }
    public static BlockPos rotate(BlockPos core,BlockPos p,int turns){
        return core.offset(Blueprint.rotatedX(turns+2,p.getX(),p.getZ()),p.getY(),
            Blueprint.rotatedZ(turns+2,p.getX(),p.getZ()));
    }
    public static Direction facing(Direction d,int turns){
        for(int i=0;i<((turns+2)&3);i++)d=d.getClockWise();
        return d;
    }
    List<Piece> pieces(BlockPos core,int turns){
        var out=new ArrayList<Piece>();
        for(var c:cells){
            var p=c.pos();
            var at=rotate(core,p,turns);
            BlockState state=c.block()==null?null:c.block().defaultBlockState();
            var facing=BlockStateProperties.HORIZONTAL_FACING;
            if(state!=null&&state.hasProperty(facing)){
                Direction d=c.face()==null?Direction.NORTH:c.face();
                state=state.setValue(facing,facing(d,turns));
            }
            out.add(new Piece(at,state,c.role()));
        }
        return out;
    }
}
