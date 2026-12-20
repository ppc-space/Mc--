package dev.voidaperture.projection;

import java.util.*;
import static dev.voidaperture.projection.ProjectionPlan.*;

/** Deterministic, server-side model tests, independent of client or launcher. */
public final class ProjectionChecks {
    static int count;
    static void ok(boolean b) {
        count++;
        if (!b) throw new AssertionError("assertion " + count);
    }
    static final UUID OWNER=UUID.randomUUID(), OTHER=UUID.randomUUID();
    static final Cell P = new Cell(-1,64,0);
    static ProjectionPlan plan(){ return new ProjectionPlan(UUID.randomUUID(), OWNER, "minecraft:overworld", P, -64,320); }
    static final Access ALLOW = new Access() {};
    static Result add(ProjectionPlan p, Kind kind, Cell pos) {
        final Ticket t = p.select(OWNER,kind,64);
        return p.place(OWNER,t,pos,Side.EAST,ALLOW);
    }
    static void lines(ProjectionPlan p,int count){
        for (int i=0;i<count;i++) ok(add(p,Kind.STONE,new Cell(i%12,65,i/12))==Result.OK);
    }
    static void run(ProjectionPlan p,int n){for(int i=0;i<n;i++) p.tick(true);}
    public static void main(String... args) throws Exception {
        var batch=ConditionerCycle.restore(ConditioningRecipe.TICKS,false);
        ok(batch.remaining()==2&&!batch.deliver(1));
        var partial=ConditionerCycle.restore(batch.progress(),false,batch.remaining());
        ok(partial.remaining()==1&&partial.deliver(1));
        try{partial.deliver(1);throw new AssertionError("duplicate substrate");}
        catch(IllegalArgumentException expected){ok(true);}
        try{ConditionerCycle.restore(1,false,1);throw new AssertionError("early substrate");}
        catch(IllegalArgumentException expected){ok(true);}
        var p=plan();
        for(int x=-34;x<=17;x++) for(int z=-18;z<=33;z++) for(int y:new int[]{-65,-64,0,319,320})
            ok(p.in(new Cell(x,y,z))==(x>=-32&&x<=15&&z>=-16&&z<=31&&y>=-64&&y<320));
        var t=p.select(OWNER,Kind.DOOR,5);
        ok(p.select(OTHER,Kind.DOOR,3)!=null);
        ok(p.select(OWNER,Kind.COAL_IMAGE,4)!=null);
        ok(p.place(OWNER,p.ticket(),P.up(),Side.NORTH,ALLOW)==Result.BLUEPRINT);
        ok(p.place(OWNER,t,P.up(),Side.WEST,ALLOW)==Result.STALE);
        ok(p.select(OWNER,Kind.DOOR,65)==null);
        ok(p.place(OWNER,p.select(OWNER,Kind.DOOR,2),new Cell(0,319,0),Side.NORTH,ALLOW)==Result.OUTSIDE);
        ok(p.ticket().quantity()==1 && p.size()==0);
        ok(add(p,Kind.BED,new Cell(15,70,0))==Result.OUTSIDE && p.size()==0);
        t=p.select(OWNER,Kind.DOOR,4);
        final Cell c=new Cell(2,65,0);
        ok(p.place(OWNER,t,c,Side.EAST,new Access(){ public boolean loaded(Cell a){return !a.equals(c.up());} })==Result.UNLOADED);
        ok(p.place(OWNER,t,c,Side.EAST,new Access(){ public boolean available(Cell a){return !a.equals(c.up());} })==Result.OCCUPIED);
        ok(p.place(OWNER,t,c,Side.EAST,new Access(){ public boolean support(Cell a){return false;} })==Result.SUPPORT);
        ok(p.place(OWNER,t,c,Side.EAST,new Access(){ public boolean permitted(Cell a){return !a.equals(c.up());} })==Result.DENIED);
        ok(p.place(OWNER,t,c,Side.EAST,new Access(){public boolean apply(Collection<Group> g,Action a){return false;}})==Result.CONFLICT);
        ok(p.size()==0 && p.ticket().quantity()==4);
        ok(p.place(OTHER,t,c,Side.EAST,ALLOW)==Result.OK);
        ok(p.place(OWNER,t,c,Side.EAST,ALLOW)==Result.STALE);
        ok(p.place(OWNER,t,c.move(Side.SOUTH),Side.EAST,ALLOW)==Result.STALE);
        ok(p.size()==2 && p.ticket().quantity()==3);
        ok(p.place(OWNER,p.ticket(),c,Side.EAST,ALLOW)==Result.OCCUPIED);
        ok(p.place(OWNER,p.ticket(),c.move(Side.WEST),Side.WEST,ALLOW)==Result.OK);
        ok(p.remove(OTHER,c.up(),ALLOW)==Result.OK && p.size()==2);
        ok(p.remove(OWNER,c.up(),ALLOW)==Result.STALE);
        ok(!p.carried(OWNER,"minecraft:the_nether",c) && p.ticket()==null);
        ok(p.activate(OWNER,p.revision()-1,ALLOW)==Result.STALE);
        ok(p.activate(OWNER,p.revision(),new Access(){ public boolean owned(Cell a){return false;}})==Result.CONFLICT);
        ok(p.mode()==Mode.EDIT);
        ok(p.activate(OWNER,p.revision(),ALLOW)==Result.OK);
        ok(p.remove(OWNER,c.move(Side.WEST),ALLOW)==Result.LOCKED);
        ok(p.operateDoor(OWNER,c.move(Side.WEST).up(),ALLOW)==Result.OK);
        ok(p.at(c.move(Side.WEST)).open);
        ok(p.edit(OWNER,p.revision())==Result.OK && !p.at(c.move(Side.WEST)).open);
        ok(p.size()==2 && p.load()==6);
        var f=plan();
        ok(add(f,Kind.FURNACE,c)==Result.OK);
        ok(add(f,Kind.BARREL,c.up())==Result.OK);
        ok(f.activate(OWNER,f.revision(),ALLOW)==Result.OK);
        ok(f.insert(OWNER,c,Goods.IRON,4)==0);
        ok(f.insert(OWNER,c,Goods.ORE,1)==1 && f.take(OTHER,c,Goods.ORE,1)==1);
        ok(f.insert(OWNER,c,Goods.ORE,2)==2 && f.insert(OWNER,c,Goods.COAL,2)==2);
        ok(f.insert(OWNER,c.up(),Goods.IRON,9)==9);
        ok(f.load()==10);
        run(f,199); f.tick(false); ok(f.at(c).store.count(Goods.IRON)==0);
        byte[] bytes=f.save();
        f=read(bytes); ok(Arrays.equals(bytes,f.save()));
        f.tick(true); ok(f.at(c).store.count(Goods.IRON)==1);
        ok(f.at(c).store.count(Goods.COAL)==1 && f.at(c).store.count(Goods.ORE)==1);
        ok(f.take(OTHER,c,Goods.IRON,64)==1 && f.take(OWNER,c,Goods.IRON,1)==0);
        ok(f.take(OWNER,c,Goods.IRON,64)==0);
        ok(f.edit(OWNER,f.revision())==Result.OK);
        ok(f.load()>=2 && f.size()==2);
        ok(f.claim(OWNER,Goods.IRON,64)==9 && f.claim(OWNER,Goods.IRON,64)==0);
        ok(f.claim(OTHER,Goods.ORE,64)==1 && f.claim(OWNER,Goods.ORE,64)==0);
        ok(f.claim(OWNER,Goods.COAL,64)==1 && f.claim(OWNER,Goods.COAL,64)==0);
        bytes[bytes.length/2]^=1;
        try {read(bytes);throw new AssertionError();} catch(java.io.IOException expected){count++;}
        var q=plan();
        lines(q,127); ok(q.band()==0);
        ok(add(q,Kind.STONE,new Cell(7,65,10))==Result.OK && q.band()==1);
        for(int i=128;i<192;i++){
            if(i==191) ok(q.band()==1);
            ok(add(q,Kind.STONE,new Cell(i%12,65,i/12))==Result.OK);
        }
        ok(q.band()==2);run(q,99); for(int i=0;i<100;i++) q.tick(false);
        ok(q.streak()==99 && q.mode()==Mode.EDIT);
        var last=new Cell(11,65,15);
        ok(q.remove(OWNER,last,ALLOW)==Result.OK && q.streak()==0);
        ok(add(q,Kind.STONE,last)==Result.OK); run(q,99);
        q=read(q.save());ok(q.streak()==99);q.tick(true);
        ok(q.mode()==Mode.SETTLE && q.size()==0 && q.receipt()!=null);
        var receipt=q.receipt();run(q,200);
        ok(q.receipt().equals(receipt));
        q=read(q.save()); ok(q.consume(OTHER,receipt) && !q.consume(OWNER,receipt) && !q.consume(OWNER,receipt));
        ok(!q.begin(OWNER) && q.cleanup().size()==192);
        for(Cell clear:List.copyOf(q.cleanup()))q.cleared(clear);
        ok(q.begin(OWNER) && q.mode()==Mode.EDIT && q.epoch()==2);
        var w=plan();lines(w,152);
        for(int i=0;i<8;i++) ok(add(w,Kind.FURNACE,new Cell(i,70,2))==Result.OK);
        ok(w.activate(OWNER,w.revision(),ALLOW)==Result.OK);
        for(int i=0;i<8;i++) ok(w.insert(OWNER,new Cell(i,70,2),Goods.ORE,16)==16);
        ok(w.load()==192);
        run(w,99);ok(w.load()==192);run(w,1);ok(w.load()==160 && w.streak()==0);
        System.out.println("VA PROJECTION PASS checks="+count);
    }
}
