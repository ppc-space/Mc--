package dev.voidaperture;

import dev.voidaperture.orbit.OrbitForgeWorld;
import dev.voidaperture.orbit.OrbitShape;
import dev.voidaperture.orbit.OrbitShape.Layout;
import dev.voidaperture.projection.ProjectionModule;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Read-only guide calculated from the same footprints used for validation in the world. */
public final class StructureGuide {
    private static final Direction FRONT = Direction.NORTH;
    private static final UUID NO_OWNER = new UUID(0,0);
    private StructureGuide() {}

    public enum Role {
        CORE(0xffbf833a), FRAME(0xff7690ac), LEFT(0xff4fa880), RIGHT(0xff477bd3), INPUT(0xff4fa880), OUTPUT(0xff477bd3),
        MOUNT(0xffd2b95d), PROJECTOR(0xffe28bd4), PROBE(0xff9d60ce), LENS(0xff9d60ce),
        BEACON(0xff38a8b8), CLEAR(0xff56506f);
        public final int color;
        Role(int color) { this.color=color; }
    }
    public record Cell(BlockPos pos, Block block, Role role, Direction face) {
        public Cell { pos=pos.immutable(); Objects.requireNonNull(role); }
    }
    public record Plan(String path, Block core, List<Cell> cells, Direction front,
                       Map<Block,Integer> materials, int minX, int maxX, int minZ, int maxZ, int height) {
        private static Plan of(String path, Block core, List<Cell> cells, Direction front) {
            var positions=new HashSet<BlockPos>();
            var materials=new LinkedHashMap<Block,Integer>();
            int minX=0,maxX=0,minZ=0,maxZ=0,height=0;
            for(var c:cells) {
                if(!positions.add(c.pos)||c.pos.getY()<0||((c.block==null)!=(c.role==Role.CLEAR)))
                    throw new IllegalArgumentException("Invalid guide cell: "+path+" "+c);
                if(c.block!=null)materials.merge(c.block,1,Integer::sum);
                minX=Math.min(minX,c.pos.getX()); maxX=Math.max(maxX,c.pos.getX());
                minZ=Math.min(minZ,c.pos.getZ()); maxZ=Math.max(maxZ,c.pos.getZ());
                height=Math.max(height,c.pos.getY()+1);
            }
            return new Plan(path,core,List.copyOf(cells),front,Collections.unmodifiableMap(materials),minX,maxX,minZ,maxZ,height);
        }
        public int solid() { return materials.values().stream().mapToInt(Integer::intValue).sum(); }
        public int keepClear() { return cells.size()-solid(); }
        public int width() { return maxX-minX+1; }
        public int depth() { return maxZ-minZ+1; }
    }

    /** Call only after the normal block registry is populated. No world, player, or claims are touched. */
    public static List<Plan> plans() {
        return List.of(warehouse(),relay(),ring(),singularity(),
            orbit(false,Layout.COMPACT_V3),orbit(true,Layout.COMPACT_V3),
            orbit(false,Layout.LEGACY_V2),orbit(true,Layout.LEGACY_V2));
    }

    public static List<Plan> stationPlans(){
        var plans=new ArrayList<>(List.of(warehouse(),relay(),ring(),singularity()));
        for(var kind:dev.voidaperture.orbitprint.WarpKind.values()){
            if(kind.device==null)continue;
            Block core=Block.byItem(R2.item(kind.device));
            if(!(core instanceof R2Device.Housing h)||!h.id.equals(kind.device))
                throw new IllegalStateException("Missing device "+kind.device);
            var cells=new ArrayList<Cell>();
            for(var c:kind.plan.cells){
                boolean control=c.part()==FactoryPlan.Part.CORE;
                cells.add(new Cell(c.offset(),c.part().block(kind.device),control?Role.CORE:Role.FRAME,control?FRONT:null));
            }
            plans.add(Plan.of(kind.device,core,cells,FRONT));
        }
        return List.copyOf(plans);
    }

    private static Plan warehouse() {
        var station=new Warehouse.Station(BlockPos.ZERO,FRONT,NO_OWNER);
        var cells=new ArrayList<Cell>();
        for (var pos:station.cells) {
            var role=pos.equals(station.pos)?Role.CORE:pos.equals(station.input)?Role.INPUT:pos.equals(station.output)
                    ?Role.OUTPUT:pos.equals(station.back.pos())?Role.MOUNT:Role.FRAME;
            Block block=switch(role){case CORE->WarehouseBlocks.CONTROL.get();case INPUT,OUTPUT->WarehouseBlocks.PORT.get();
                default->WarehouseBlocks.FRAME.get();};
            Direction direction=switch(role){case CORE,INPUT,OUTPUT->FRONT;case MOUNT->station.back.face();default->null;};
            cells.add(new Cell(pos,block,role,direction));
        }
        return Plan.of("warehouse",WarehouseBlocks.CONTROL.get(),cells,FRONT);
    }

    private static Plan relay() {
        var plan=RelayStructure.plan(new RelayStructure.Pos(0,0,0),RelayStructure.Facing.NORTH);
        var cells=plan.parts().stream().map(part-> {
            var role=switch(part.kind()){case CONTROLLER->Role.CORE;case FRAME->Role.FRAME;
                case LEFT_PORT->Role.LEFT;case RIGHT_PORT->Role.RIGHT;case MOUNT->Role.MOUNT;};
            // Left and right are physical positions only; actual media and direction can be configured.
            var block=switch(part.material()){case CONTROLLER->WarehouseBlocks.RELAY.get();case PORT->WarehouseBlocks.PORT.get();
                case FRAME->WarehouseBlocks.FRAME.get();default->throw new IllegalStateException();};
            var p=part.pos();
            return new Cell(new BlockPos(p.x(),p.y(),p.z()),block,role,part.face()==null?null:Direction.valueOf(part.face().name()));
        }).toList();
        return Plan.of("relay",WarehouseBlocks.RELAY.get(),cells,FRONT);
    }

    private static Plan ring() {
        var station=new CriticalRing.Station(BlockPos.ZERO,FRONT,NO_OWNER);
        var cells=station.footprint.entrySet().stream().map(entry->switch(entry.getValue()){
            case CONTROL->new Cell(entry.getKey(),CriticalRing.CONTROL.get(),Role.CORE,FRONT);
            case FRAME->new Cell(entry.getKey(),WarehouseBlocks.FRAME.get(),Role.FRAME,null);
            case PROJECTOR->new Cell(entry.getKey(),ProjectionModule.MACHINE.get(),Role.PROJECTOR,null);
            case QUARTZ_PROBE->new Cell(entry.getKey(),Blocks.AMETHYST_BLOCK,Role.PROBE,null);
        }).toList();
        return Plan.of("critical_ring",CriticalRing.CONTROL.get(),cells,FRONT);
    }

    private static Plan singularity() {
        var cells=SingularityShape.rotated(0).stream().map(c-> {
            var role=switch(c.type()){case 'C'->Role.CORE;case 'F'->Role.FRAME;case 'L'->Role.LENS;
                case 'I'->Role.INPUT;case 'O'->Role.OUTPUT;case '+'->Role.CLEAR;default->throw new IllegalStateException();};
            var block=switch(role){case CORE->SingularityBlocks.CORE.get();case FRAME->WarehouseBlocks.FRAME.get();
                case LENS->SingularityBlocks.LENS.get();case INPUT,OUTPUT->WarehouseBlocks.PORT.get();case CLEAR->null;
                default->throw new IllegalStateException();};
            return new Cell(new BlockPos(c.x(),c.y(),c.z()),block,role,role==Role.CLEAR||role==Role.FRAME?null:Singularity.DIR[c.facing()]);
        }).toList();
        return Plan.of("singularity",SingularityBlocks.CORE.get(),cells,FRONT);
    }

    private static Plan orbit(boolean full,Layout layout) {
        var arms=full?EnumSet.allOf(OrbitShape.Arm.class):EnumSet.of(OrbitShape.Arm.E);
        var cells=layout.cells(arms).stream().map(c-> {
            var role=switch(c.role()){case CORE->Role.CORE;case FRAME->Role.FRAME;case FOCUSER->Role.LENS;
                case BEACON->Role.BEACON;case CLEAR->Role.CLEAR;};
            var block=switch(role){case CORE->OrbitMachine.CORE.get();case FRAME->WarehouseBlocks.FRAME.get();
                case LENS->OrbitMachine.LENS.get();case BEACON->OrbitMachine.BEACON.get();case CLEAR->null;
                default->throw new IllegalStateException();};
            var p=c.point();
            return new Cell(new BlockPos(p.x(),p.y(),p.z()),block,role,c.outward()==null?null:OrbitForgeWorld.direction(c.outward()));
        }).toList();
        String key=full?"orbit_full":"orbit_east";
        if(layout==Layout.LEGACY_V2)key+="_legacy";
        return Plan.of(key,OrbitMachine.CORE.get(),cells,null);
    }
}
