package dev.voidaperture;

import java.util.*;
import dev.voidaperture.orbit.OrbitShape;
import dev.voidaperture.orbit.OrbitShape.Arm;
import static dev.voidaperture.LayerBlueprintGrid.*;

/** Exhausts reachable pages, all ports/optical slots and every cell descriptor. No worlds/plugins. */
final class LayerBlueprintChecks {
    private static int assertions;
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);assertions++;}
    static void put(Map<Point,String> map,Point p,String val){check(map.putIfAbsent(p,val)==null,"independent point count");}
    static void shape(String name,Map<Point,String> cells,int expected){
        check(cells.size()==expected,name+" canonical count");
        var model=new LayerBlueprintGrid<>(cells);
        var wanted=new TreeSet<Integer>();for(var p:cells.keySet())wanted.add(p.y());
        check(model.count()==wanted.size(),name+" true distinct heights");
        var at=model.initial();check(metaValid(model,at),"valid home");
        var expectedHome=wanted.floor(0);if(expectedHome==null)expectedHome=wanted.first();
        check(model.height(at)==expectedHome,name+" core layer is initial");
        Set<View> seen=new HashSet<>();Set<Point> shown=new HashSet<>();Set<Integer> ys=new HashSet<>();
        Deque<View> queue=new ArrayDeque<>(List.of(at));seen.add(at);
        for(;!queue.isEmpty();){
            View page=queue.remove();int y=model.height(page);ys.add(y);
            check(metaValid(model,page),name+" bounded coordinates");
            check(model.at(page,-1)==null&&model.at(page,SIZE*SIZE)==null,"strict tile boundaries");
            check(model.move(page,-1).equals(page)&&model.move(page,8).equals(page),"invalid button cannot move");
            check(model.move(page,BACK).equals(page),"back does not mutate the index");
            for(int i=0;i<SIZE*SIZE;i++){
                Point p=new Point(page.x()+i%SIZE,y,page.z()+i/SIZE);
                var tile=model.at(page,i);
                check(Objects.equals(tile,cells.get(p)),name+" no transposition, no false air");
                if(tile!=null)shown.add(p);
            }
            for(int step=PREV;step<=CENTER;step++){
                var next=model.move(page,step);
                check(((model.buttons(page)&1<<step)!=0)==!next.equals(page),"hint matches server bounds");
                if(step<=NEXT&&!next.equals(page))check(Math.abs(next.level()-page.level())==1,"layer changes one real row");
                if(seen.add(next))queue.add(next);
            }
            check(seen.size()<=8000,"whole-index bound");
        }
        check(shown.equals(cells.keySet())&&ys.equals(wanted),name+" no layer or canonical tile is unreachable");
        System.out.printf("%s layers=%d pages=%d canonical=%d%n",name,wanted.size(),seen.size(),shown.size());
    }
    static boolean metaValid(LayerBlueprintGrid<?> model,View v){
        return v.level()>=0&&v.level()<model.count()&&Math.abs(v.x())<=MAX_REACH+SIZE&&Math.abs(v.z())<=MAX_REACH+SIZE;
    }
    static void reject(Map<Point,String> map){
        try{new LayerBlueprintGrid<>(map);throw new AssertionError("Rejected viewport accepted");}
        catch(IllegalArgumentException good){assertions++;}
    }
    static Point rotated(int x,int y,int z,int card){
        return switch(card){case 0->new Point(x,y,z);case 1->new Point(-z,y,x);case 2->new Point(-x,y,-z);default->new Point(z,y,-x);};
    }
    public static void main(String[] args){
        for(int rotation=0;rotation<4;rotation++){
            Map<Point,String> w=new HashMap<>();
            for(int x=-1;x<=1;x++)for(int z=0;z<=1;z++)put(w,rotated(x,0,z,rotation),"base");
            for(int x:new int[]{-1,1})put(w,rotated(x,1,0,rotation),"top");put(w,rotated(0,1,1,rotation),"mount");
            shape("warehouse "+rotation,w,9);
            var facing=RelayStructure.Facing.values()[rotation];
            var relay=RelayStructure.plan(new RelayStructure.Pos(0,0,0),facing);
            check(relay.left().face()==facing.clockwise()&&relay.right().face()==facing.counterClockwise(),"two real outward directions");
            Map<Point,String> r=new HashMap<>();for(var p:relay.parts())put(r,new Point(p.pos().x(),p.pos().y(),p.pos().z()),p.kind().name());
            shape("relay "+rotation,r,15);
            Map<Point,String> ring=new HashMap<>();
            for(int z=0;z<=4;z++)for(int x=-2;x<=2;x++){
                if(z!=0&&z!=4&&Math.abs(x)!=2)continue;
                put(ring,rotated(x,0,z,rotation),x==0&&z==0?"core":"frame");
                if((z==0||z==4)&&Math.abs(x)==2)put(ring,rotated(x,1,z,rotation),"probe");
            }
            put(ring,rotated(0,0,2,rotation),"manual projector");
            shape("ring "+rotation,ring,21);
            Map<Point,String> sing=new HashMap<>();
            for(var c:SingularityShape.rotated(rotation))put(sing,new Point(c.x(),c.y(),c.z()),Character.toString(c.type()));
            check(sing.values().stream().filter("+"::equals).count()==5,"true clear slots");
            shape("singularity "+rotation,sing,53);
        }
        for(var layout:OrbitShape.Layout.values()){
            int total=layout==OrbitShape.Layout.LEGACY_V2?2511:1647;
            for(var configured:List.of(Set.of(Arm.E),EnumSet.allOf(Arm.class))){
                Map<Point,String> orbit=new HashMap<>();
                var cells=layout.cells(configured);
                for(var c:cells)put(orbit,new Point(c.point().x(),c.point().y(),c.point().z()),c.role().name());
                shape(layout+" "+configured,orbit,configured.size()==4?total:cells.size());
                check(orbit.values().stream().filter("BEACON"::equals).count()==configured.size(),"east or full array endpoints");
                for(var arm:configured){
                    var end=layout.beacon(arm);check("BEACON".equals(orbit.get(new Point(end.x(),end.y(),end.z()))),"anchor yaw invariant");
                }
            }
        }
        Map<Point,String> extreme=Map.of(new Point(-96,-96,-96),"low",new Point(96,-96,96),"high",
            new Point(20,0,84),"anchor",new Point(-96,96,96),"above");
        shape("bounded sparse signed coordinates",extreme,4);
        reject(Map.of());reject(Map.of(new Point(Integer.MIN_VALUE,0,0),"overflow"));reject(Map.of(new Point(0,97,0),"outside"));
        for(var h:Health.values())for(var p:Part.values())for(int face=0;face<=6;face++){
            int word=pack(h,p,face);
            check(word==(short)word&&health(word)==h&&part(word)==p&&orientation(word)==face,"all 630 transport combinations");
        }
        check(health(0)==Health.EMPTY&&health(0xffff)==Health.EMPTY&&part(0xffff)==Part.NONE&&orientation(0xffff)==0,"stale/unknown word bounds");
        System.out.println("VA LAYERS PASS assertions="+assertions);
    }
}
