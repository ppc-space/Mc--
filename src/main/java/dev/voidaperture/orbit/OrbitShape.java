package dev.voidaperture.orbit;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Versioned, physical templates; rendering does not define cells or clearance. */
public final class OrbitShape {
    private OrbitShape() {}
    public enum Arm {
        E(1,0), N(0,-1), W(-1,0), S(0,1);
        public final int dx,dz;
        Arm(int dx,int dz) { this.dx=dx; this.dz=dz; }
        public Point beacon() { return new Point(32*dx,32,32*dz); }
    }
    public enum Role { CORE, FRAME, FOCUSER, BEACON, CLEAR }
    public enum Port { SAMPLE_IN, OUTPUT, CLOSED }
    public enum Status { READY, OUTSIDE, UNLOADED, CLAIMED, WRONG_BLOCK }
    public record Point(int x,int y,int z) {
        public Point at(Point origin) {
            return new Point(Math.addExact(x,origin.x),Math.addExact(y,origin.y),Math.addExact(z,origin.z));
        }
    }
    public record Cell(Point point,Role role,int mask) {
        public Arm outward() {
            if (role!=Role.FOCUSER && role!=Role.BEACON) return null;
            return Arm.values()[Integer.numberOfTrailingZeros(mask)-1];
        }
    }
    public record Check(Status status,Point point) { public boolean ready(){return status==Status.READY;} }
    public record Assembly(Check hub,Map<Arm,Check> arms) {
        public Assembly { arms=Map.copyOf(arms); }
        public boolean permits(Arm arm){return hub.ready()&&arms.containsKey(arm)&&arms.get(arm).ready();}
    }
    public interface World {
        /** No block or chunk access. Checks build limits, dimension policy and world border. */
        boolean legal(Point p);
        /** Must only ask whether the chunk is already loaded; never request a ticket. */
        boolean loaded(Point p);
        /** True only for a foreign claim; called for loaded coordinates only. */
        boolean foreign(Point p);
        /** Matches registered blocks/path safety; no loading or writes. */
        boolean matches(Point p,Role expected,Arm outward);
    }

    private static final int HUB=1;
    private static int bit(Arm a){return 2<<a.ordinal();}
    public enum Layout {
        LEGACY_V2(2,32,2511), COMPACT_V3(3,14,1647);

        public final int id, radius;
        private final List<Cell> full, center;
        private final EnumMap<Arm,List<Cell>> branches=new EnumMap<>(Arm.class);
        private final EnumMap<Arm,Point> endpoints=new EnumMap<>(Arm.class);

        Layout(int id,int radius,int count) {
            this.id=id;this.radius=radius;
            full=load(id,radius,count);
            center=full.stream().filter(c->(c.mask&HUB)!=0).toList();
            for(var arm:Arm.values()){
                var branch=full.stream().filter(c->(c.mask&HUB)==0&&(c.mask&bit(arm))!=0).toList();
                branches.put(arm,branch);
                var beacons=branch.stream().filter(c->c.role==Role.BEACON).toList();
                if(beacons.size()!=1)throw new IllegalStateException("Expected one arm beacon: "+arm);
                endpoints.put(arm,beacons.get(0).point);
            }
        }
        public static Layout byId(int id){
            for(var layout:values())if(layout.id==id)return layout;
            throw new IllegalArgumentException("Unknown Orbit layout id: "+id);
        }
        public List<Cell> cells(Set<Arm> arms){
            int mask=HUB;
            for(var arm:arms)mask|=bit(arm);
            final int selected=mask;
            return full.stream().filter(c->(c.mask&selected)!=0).toList();
        }
        public List<Cell> hub(){return center;}
        public List<Cell> branch(Arm arm){return branches.get(arm);}
        public Point beacon(Arm arm){return endpoints.get(arm);}
        public boolean aligned(Point origin){
            if(this==LEGACY_V2)return Math.floorMod(origin.x,16)==8&&Math.floorMod(origin.z,16)==8;
            return fitsTwoColumns(origin.x)&&fitsTwoColumns(origin.z);
        }
        private boolean fitsTwoColumns(int axis){
            return Math.floorDiv((long)axis+radius,16)-Math.floorDiv((long)axis-radius,16)<=1;
        }
        public int template(Arm arm){return (this==LEGACY_V2?20:30)+arm.ordinal();}
        public Assembly audit(World world,Point origin,Set<Arm> installed){
            var statuses=new EnumMap<Arm,Check>(Arm.class);
            Check hub=aligned(origin)?check(world,origin,center):new Check(Status.OUTSIDE,origin);
            if(hub.ready())for(var arm:installed)statuses.put(arm,check(world,origin,branch(arm)));
            return new Assembly(hub,statuses);
        }
    }

    public static int nearestAxis(int axis){
        for(int delta=0;delta<16;delta++){
            long below=(long)axis-delta,above=(long)axis+delta;
            if(below>=Integer.MIN_VALUE&&Layout.COMPACT_V3.fitsTwoColumns((int)below))return (int)below;
            if(above<=Integer.MAX_VALUE&&Layout.COMPACT_V3.fitsTwoColumns((int)above))return (int)above;
        }
        throw new IllegalStateException("No compact Orbit site");
    }
    public static List<Cell> cells(Set<Arm> arms){return Layout.COMPACT_V3.cells(arms);}
    public static List<Cell> hub(){return Layout.COMPACT_V3.hub();}
    public static List<Cell> branch(Arm arm){return Layout.COMPACT_V3.branch(arm);}
    public static boolean aligned(Point origin){return Layout.COMPACT_V3.aligned(origin);}
    /** A beacon's top is intentionally not an automation insert; it is a player sample intake. */
    public static Port port(Arm arm,int dx,int dy,int dz) {
        if (dx==0&&dy==1&&dz==0) return Port.SAMPLE_IN;
        if (dx==arm.dx&&dy==0&&dz==arm.dz) return Port.OUTPUT;
        return Port.CLOSED;
    }
    public static Assembly audit(World world,Point origin,Set<Arm> installed) {
        return Layout.COMPACT_V3.audit(world,origin,installed);
    }
    private static Check check(World world,Point origin,List<Cell> cells) {
        for (Cell c:cells) {
            Point p;
            try{p=c.point.at(origin);}catch(ArithmeticException e){return new Check(Status.OUTSIDE,origin);}
            if(!world.legal(p)) return new Check(Status.OUTSIDE,p);
            if(!world.loaded(p)) return new Check(Status.UNLOADED,p);
            if(world.foreign(p)) return new Check(Status.CLAIMED,p);
            if(!world.matches(p,c.role,c.outward())) return new Check(Status.WRONG_BLOCK,p);
        }
        return new Check(Status.READY,null);
    }
    private static List<Cell> load(int id,int radius,int count) {
        String name="/data/void_aperture/orbit/shape-v"+id+".csv";
        try(var stream=Objects.requireNonNull(OrbitShape.class.getResourceAsStream(name),name);
            var input=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
            var out=new ArrayList<Cell>(count);var seen=new HashSet<Point>();
            for(String line;(line=input.readLine())!=null;){
                String[] f=line.split(",");
                if(f.length!=5)throw new IllegalStateException(line);
                Point p=new Point(Integer.parseInt(f[0]),Integer.parseInt(f[1]),Integer.parseInt(f[2]));
                Role role=Role.valueOf(f[3]);int mask=0;
                for(String member:f[4].split("[|]"))mask|=member.equals("Hub")?HUB:bit(Arm.valueOf(member));
                if(p.x<-radius||p.x>radius||p.y<0||p.y>32||p.z<-radius||p.z>radius||!seen.add(p)||mask==0
                    ||(role!=Role.CLEAR&&Integer.bitCount(mask)!=1)
                    ||((role==Role.BEACON||role==Role.FOCUSER)&&(mask&HUB)!=0))
                    throw new IllegalStateException("Invalid orbit cell "+line);
                out.add(new Cell(p,role,mask));
            }
            if(out.size()!=count)throw new IllegalStateException("Incomplete orbit template");
            return List.copyOf(out);
        } catch(IOException e) {throw new UncheckedIOException(e);}
    }
}
