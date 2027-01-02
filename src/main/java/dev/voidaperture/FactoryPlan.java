package dev.voidaperture;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.world.level.block.Block;

/** Bottom up. A slash starts the next row toward the rear. C faces north.
 * Keep the first two material slots stable for existing station escrows. */
public final class FactoryPlan {
    public enum Part {
        CORE('C',"","核心"), IRON('I',"rift_iron_block","隙铁块"),
        BEAM('B',"truss","桁架"), COIL('W',"winding","磁绕组"),
        LENS('L',"optic","聚光镜"), HEAT('H',"heat_sink","热栅"),
        DATA('D',"register_bank","算板"), SEED('P',"seed_tube","晶筒");
        public final char token;
        public final String id,label;
        Part(char token,String id,String label){this.token=token;this.id=id;this.label=label;}
        static Part from(char ch){
            for(var part:values())if(part.token==ch)return part;
            throw new IllegalArgumentException("Part "+ch);
        }
        private Block resolved;
        Block block(String device){
            if(this==CORE)return Block.byItem(R2.item(device));
            if(resolved==null)resolved=Block.byItem(R2.item(id));
            return resolved;
        }
    }
    public record Cell(BlockPos offset,Part part){}
    public final String name;
    public final int width,depth,height;
    public final List<Cell> cells;
    private final int[] bill=new int[Part.values().length];
    private final Map<Direction,List<Cell>> rotations=new EnumMap<>(Direction.class);

    private static final Map<String,FactoryPlan> ALL=Map.ofEntries(
        // A pair of polarizers feeds a side-mounted register.
        plan("polar","偏振微格",".CI/III","..D/LLD"),
        // Two focusing rails rise to a single suspended objective.
        plan("well","锁光井","ICI/I.I","W.W/B.B","L.L/B.B",".../BLB"),
        // Forked accelerator. The two channels remain open between the tips.
        plan("parallel","平行折向阵","I.I/B.B/B.B/ICI","L.L/W.W/W.W/B.B",".../.../.../L.L"),
        // Two growing beds and a raised central mother crystal.
        plan("grow","培晶工棚","..C../IIIII/BB.BB","...../PP.PP/.BPB.","...../BBLBB/..L.."),
        // A single load column carries the press. Rear heat stack vents above the gantry.
        plan("forge","晶锻异化炉","IC./III","B../H.H","BHB/HWH",".../..H"),
        // The neck sits behind the operating panel, inside a belt of windings.
        plan("kettle","定隙聚能釜",".C./III/B.B/BIB",".../WWW/WHW/.W.",".../.B./BWB/.B.",".../.../.L./..."),
        // Freestanding faceted containment ring, with an unobstructed centre.
        plan("abyss","空腔黑洞","..ICI../.IB.BI.","..B.B../.W...W.",".BW.WB./.B...B.",
             "BW...WB/.B...B.","W.....W/BB...BB","BW...WB/.......",".BW.WB./.......","..BLB../......."),
        // Ribbed tunnel, alternating heat and quench stages.
        plan("anneal","空间应力退火炉","ICI/B.B/I.I/B.B/I.I","H.H/B.B/W.W/B.B/H.H","BHB/.../BWB/.../BHB"),
        // Stepped logic banks with a tall clock spine on one side.
        plan("logic","相位推演阵列","..CI./BIIIB/BB.BB","...../D...D/DDDDB","...../...../DD.DB","...../...../...DL"),
        // Stepped interferometer wings. Leave both horizontal optical ports clear.
        plan("spectrum","光谐振星轨","..ICI../.BI.IB.","..B.B../.W...W.",".BL.LB./.B...B.",
             "BL...LB/BB...BB","L.....L/.......")
    );
    static final FactoryPlan OLD=new FactoryPlan("旧十字",".I./ICI/.I.");
    private static Map.Entry<String,FactoryPlan> plan(String id,String name,String... layers){
        return Map.entry(id,new FactoryPlan(name,layers));
    }
    public static FactoryPlan of(String id){return ALL.get(id);}
    static Set<String> ids(){return ALL.keySet();}
    private FactoryPlan(String name,String... layers){
        this.name=name;
        height=layers.length;
        String[] base=layers[0].split("/");
        width=base[0].length();depth=base.length;
        int origin=layers[0].indexOf('C')/(width+1);
        var list=new ArrayList<Cell>();
        for(int y=0;y<height;y++){
            String[] rows=layers[y].split("/");
            if(rows.length!=depth)throw new IllegalArgumentException(name);
            for(int z=0;z<depth;z++){
                if(rows[z].length()!=width)throw new IllegalArgumentException(name);
                for(int x=0;x<width;x++){
                    char ch=rows[z].charAt(x);
                    if(ch=='.')continue;
                    var p=Part.from(ch);
                    var c=new Cell(new BlockPos(x-width/2,y,z-origin),p);
                    bill[p.ordinal()]++;
                    if(p==Part.CORE)list.add(0,c);else list.add(c);
                }
            }
        }
        if(bill[0]!=1||bill[1]<4||!list.get(0).offset.equals(BlockPos.ZERO)
            ||list.stream().anyMatch(c->c.offset.equals(BlockPos.ZERO.above())))throw new IllegalArgumentException(name);
        cells=List.copyOf(list);
        for(Direction face:Direction.Plane.HORIZONTAL){
            var rotated=new ArrayList<Cell>();
            for(var c:cells){
                var p=c.offset;
                var pos=BlockPos.ZERO.relative(face.getClockWise(),p.getX()).relative(face.getOpposite(),p.getZ()).above(p.getY());
                rotated.add(new Cell(pos,c.part));
            }
            rotations.put(face,List.copyOf(rotated));
        }
    }
    public List<Cell> facing(Direction face){return rotations.get(face);}
    public int count(int i){return i<bill.length?bill[i]:0;}
    public String materials(){
        var s=new StringJoiner("  ");
        for(var p:Part.values())if(count(p.ordinal())>0)s.add(p.label+"×"+count(p.ordinal()));
        return s.toString();
    }
    public String size(){return width+"×"+depth+"×"+height;}
}
