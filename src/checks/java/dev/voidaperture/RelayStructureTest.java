package dev.voidaperture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import static dev.voidaperture.RelayStructure.*;

public final class RelayStructureTest {
    private static int checks;
    private static void verify(boolean pass) { if (!pass) throw new AssertionError("check "+checks); checks++; }
    private static void expect(Failure kind, Part part, Check c) {
        verify(!c.ok() && c.issues().size()==1 && c.first().failure()==kind && c.first().part().equals(part));
    }
    // Explicit opposite rotations independent from code under test:
    // local offset is (left, up, back) for the north face.
    private static Pos world(Pos at, Facing f, int left, int height, int back) {
        return switch (f) {
            case NORTH -> new Pos(at.x()+left, at.y()+height, at.z()+back);
            case EAST -> new Pos(at.x()-back, at.y()+height, at.z()+left);
            case SOUTH -> new Pos(at.x()-left, at.y()+height, at.z()-back);
            case WEST -> new Pos(at.x()+back, at.y()+height, at.z()-left);
        };
    }
    private static final String[][] TEMPLATE = {{"FCF","FFF"},{"I.O","FMF"},{"FFF",".F."}};
    private static final Facing[][] FACES = {
        {Facing.EAST,Facing.WEST,Facing.SOUTH},
        {Facing.SOUTH,Facing.NORTH,Facing.WEST},
        {Facing.WEST,Facing.EAST,Facing.NORTH},
        {Facing.NORTH,Facing.SOUTH,Facing.EAST}
    };
    private static final class AccessProbe implements Access {
        final Set<Pos> expected;
        final Set<Chunk> allowedChunks;
        final Set<Chunk> pending = new LinkedHashSet<>();
        final Set<Chunk> available = new LinkedHashSet<>();
        final Set<Pos> badBounds = new HashSet<>(), claims = new HashSet<>(), unavailableDuringRead = new HashSet<>();
        final Map<Pos, Observed> world = new HashMap<>();
        int reads,claimLookups,chunkProbes,boundaryProbes;
        AccessProbe(Plan p) {
            expected = Set.copyOf(p.claims());
            allowedChunks = Set.copyOf(p.chunks());
            pending.addAll(allowedChunks);
            available.addAll(allowedChunks);
            for (Part part : p.parts()) world.put(part.pos(),new Observed(part.material(),part.face(),part.port()));
        }
        @Override public boolean inBounds(Pos p) {
            verify(expected.contains(p));boundaryProbes++;return !badBounds.contains(p);
        }
        @Override public boolean loaded(Chunk c) {
            verify(pending.remove(c));verify(claimLookups==0 && reads==0);chunkProbes++;return available.contains(c);
        }
        @Override public boolean claimedByOther(Pos p) {
            verify(expected.contains(p));verify(pending.isEmpty() && available.equals(allowedChunks));claimLookups++;return claims.contains(p);
        }
        @Override public Observed readLoaded(Pos p) {
            verify(expected.contains(p));verify(pending.isEmpty() && !claims.contains(p) && available.contains(p.chunk()));reads++;
            return unavailableDuringRead.contains(p) ? null : world.get(p);
        }
    }
    private static Set<Pos> structure(Plan p) {
        Set<Pos> result = new TreeSet<>(), gaps = new HashSet<>(); Set<Chunk> chunks = new TreeSet<>();
        final Facing f = p.front();
        var byPosition = new HashMap<Pos,Part>();
        for (Part part : p.parts()) verify(byPosition.put(part.pos(),part)==null);
        for (int y=0;y<3;y++) for (int z=0;z<2;z++) for(int c=0;c<3;c++) {
            Pos pos=world(p.at(),f,1-c,y,z);
            char tag=TEMPLATE[y][z].charAt(c);
            if (tag=='.') { gaps.add(pos);verify(!byPosition.containsKey(pos));continue; }
            Part part=byPosition.get(pos);
            verify(part!=null);
            Kind k=switch(tag) {
                case 'C' -> Kind.CONTROLLER;case 'I' -> Kind.LEFT_PORT;case 'O' -> Kind.RIGHT_PORT;case 'M' -> Kind.MOUNT;default -> Kind.FRAME;
            };
            Facing face=switch(tag) {
                case 'C' -> f;case 'I' -> FACES[f.ordinal()][0];case 'O' -> FACES[f.ordinal()][1];case 'M' -> FACES[f.ordinal()][2];default -> null;
            };
            verify(part.kind()==k && part.face()==face);
            if (k==Kind.LEFT_PORT) verify(p.left().equals(part));
            if (k==Kind.RIGHT_PORT) verify(p.right().equals(part));
            if (k==Kind.MOUNT) verify(p.mount().equals(part));
            result.add(pos);
            chunks.add(new Chunk((int)Math.floor(pos.x()/16.0),(int)Math.floor(pos.z()/16.0)));
        }
        verify(Collections.disjoint(result,gaps) && result.size()==15 && gaps.size()==3);
        verify(p.claims().equals(new ArrayList<>(result)));
        verify(p.chunks().equals(new ArrayList<>(chunks)) && p.chunks().size()<=4);
        verify(p.left().pos().y()==p.at().y()+1 && p.mount().pos().y()==p.at().y()+1 && p.right().pos().y()==p.at().y()+1);
        return gaps;
    }
    public static void main(String[] args) {
        for (Facing f : Facing.values()) {
            for (int x=-18;x<=17;x++) for (int z=-18;z<=17;z++) {
                Plan p=plan(new Pos(x,64,z),f);
                Set<Pos> gaps=structure(p);
                AccessProbe ok = new AccessProbe(p);
                for (Pos dot : gaps) {
                    ok.claims.add(dot);
                    ok.world.put(dot,new Observed(BlockKind.OTHER,null,false));
                    ok.badBounds.add(dot);
                }
                verify(inspect(p,ok,PortFacingPolicy.EXACT).ok());
                verify(ok.reads==15 && ok.claimLookups==15 && ok.chunkProbes==p.chunks().size() && ok.boundaryProbes==15);
            }
            Plan p=plan(new Pos(15,-62,15),f);
            int idx=0;
            for (Part part : p.parts()) {
                AccessProbe a = new AccessProbe(p);
                a.badBounds.add(part.pos());
                expect(Failure.OUT_OF_BOUNDS,part,inspect(p,a,PortFacingPolicy.EXACT));
                verify(a.reads==0 && a.claimLookups==0 && a.chunkProbes==0);
                a=new AccessProbe(p);
                a.claims.add(part.pos());
                if (idx++%2==0) a.world.put(part.pos(),new Observed(BlockKind.OTHER,null,false));
                expect(Failure.CLAIMED,part,inspect(p,a,PortFacingPolicy.EXACT));
                verify(a.reads==0 && a.claimLookups==15 && a.chunkProbes==p.chunks().size());
                a=new AccessProbe(p);
                a.world.put(part.pos(),new Observed(BlockKind.OTHER,null,false));
                expect(Failure.WRONG_BLOCK,part,inspect(p,a,PortFacingPolicy.EXACT));
            }
            for (Part port : List.of(p.left(),p.right())) {
                AccessProbe e = new AccessProbe(p);
                e.world.put(port.pos(),new Observed(BlockKind.PORT,port.face(),false));
                expect(Failure.MISSING_PORT_ENTITY,port,inspect(p,e,PortFacingPolicy.EXACT));

                AccessProbe swapped=new AccessProbe(p);
                swapped.world.put(port.pos(),new Observed(BlockKind.PORT,port.face().opposite(),true));
                expect(Failure.WRONG_FACING,port,inspect(p,swapped,PortFacingPolicy.EXACT));
                swapped=new AccessProbe(p);
                swapped.world.put(port.pos(),new Observed(BlockKind.PORT,port.face().opposite(),true));
                verify(inspect(p,swapped,PortFacingPolicy.NORMALIZE_ON_FORM).ok());
            }
            Part ctrl=p.parts().stream().filter(a->a.kind()==Kind.CONTROLLER).findFirst().orElseThrow();
            AccessProbe a=new AccessProbe(p);
            a.world.put(ctrl.pos(),new Observed(BlockKind.CONTROLLER,f.opposite(),false));
            expect(Failure.WRONG_FACING,ctrl,inspect(p,a,PortFacingPolicy.NORMALIZE_ON_FORM));
            a=new AccessProbe(p);
            a.available.clear();
            Check notLoaded=inspect(p,a,PortFacingPolicy.EXACT);
            verify(notLoaded.issues().size()==p.chunks().size());
            verify(notLoaded.issues().stream().allMatch(i->i.failure()==Failure.UNLOADED));
            verify(notLoaded.issues().stream().map(i->i.part().pos().chunk()).toList().equals(p.chunks()));
            verify(a.reads==0&&a.claimLookups==0&&a.chunkProbes==p.chunks().size());
            for (Chunk target : p.chunks()) {
                a=new AccessProbe(p);a.available.remove(target);
                Check single=inspect(p,a,PortFacingPolicy.EXACT);
                verify(single.issues().size()==1 && single.first().failure()==Failure.UNLOADED && single.first().part().pos().chunk().equals(target));
                verify(a.reads==0&&a.claimLookups==0&&a.chunkProbes==p.chunks().size());
            }
            a=new AccessProbe(p);
            a.unavailableDuringRead.add(p.mount().pos());
            a.world.put(ctrl.pos(),new Observed(BlockKind.OTHER,null,false));
            expect(Failure.UNLOADED,p.mount(),inspect(p,a,PortFacingPolicy.EXACT));
        }
        System.out.println("RelayStructure PASS: "+checks+" checks; 5,184 origins/rotations; 15 cells, 3 unclaimed, null-load and conflict gates.");
    }
}
