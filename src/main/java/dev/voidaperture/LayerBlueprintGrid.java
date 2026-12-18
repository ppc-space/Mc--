package dev.voidaperture;

import java.util.*;

/** Fixed, core-relative topology. A client never supplies coordinates and sees only one 11x11 page. */
final class LayerBlueprintGrid<T> {
    static final int SIZE=11, STEP=9, MAX_REACH=96, MAX_CELLS=4096;
    static final int PREV=0,NEXT=1, WEST=2,EAST=3,NORTH=4,SOUTH=5,CENTER=6,BACK=7;
    record Point(int x,int y,int z){}
    record View(int level,int x,int z){}
    private record Layer<T>(int y,int minX,int maxX,int minZ,int maxZ,Map<Point,T> cells){}
    private final List<Layer<T>> layers;
    private final int home;
    LayerBlueprintGrid(Map<Point,T> cells){
        if(cells.isEmpty()||cells.size()>MAX_CELLS)throw new IllegalArgumentException("Invalid blueprint size");
        Map<Integer,Map<Point,T>> byY=new TreeMap<>();
        cells.forEach((pos,cell)->{
            if(Math.abs((long)pos.x)>MAX_REACH||Math.abs((long)pos.z)>MAX_REACH||Math.abs((long)pos.y)>MAX_REACH)
                throw new IllegalArgumentException("Outside core-relative blueprint");
            byY.computeIfAbsent(pos.y,v->new HashMap<>()).put(pos,Objects.requireNonNull(cell));
        });
        var sorted=new ArrayList<Layer<T>>();
        int found=0;
        for(var e:byY.entrySet()){
            var p=e.getValue().keySet();
            if(e.getKey()<=0)found=sorted.size();
            sorted.add(new Layer<>(e.getKey(),p.stream().mapToInt(Point::x).min().orElseThrow(),
                p.stream().mapToInt(Point::x).max().orElseThrow(),p.stream().mapToInt(Point::z).min().orElseThrow(),
                p.stream().mapToInt(Point::z).max().orElseThrow(),Map.copyOf(e.getValue())));
        }
        home=found;layers=List.copyOf(sorted);
    }
    int count(){return layers.size();}
    int height(View view){return layers.get(view.level).y;}
    View initial(){return centered(home);}
    private View centered(int i){return constrain(i,-SIZE/2,-SIZE/2);}
    private static int bound(int proposal,int min,int max){
        if(max-min+1<=SIZE)return Math.floorDiv(min+max-SIZE+1,2);
        return Math.max(min,Math.min(max-SIZE+1,proposal));
    }
    private View constrain(int i,int x,int z){
        var layer=layers.get(i);
        return new View(i,bound(x,layer.minX,layer.maxX),bound(z,layer.minZ,layer.maxZ));
    }
    View move(View v,int action){
        return switch(action){
            case PREV -> v.level==0?v:centered(v.level-1);
            case NEXT -> v.level+1>=layers.size()?v:centered(v.level+1);
            case WEST -> constrain(v.level,v.x-STEP,v.z);
            case EAST -> constrain(v.level,v.x+STEP,v.z);
            case NORTH -> constrain(v.level,v.x,v.z-STEP);
            case SOUTH -> constrain(v.level,v.x,v.z+STEP);
            case CENTER -> centered(v.level);
            default -> v;
        };
    }
    int buttons(View v){
        int mask=1<<BACK;
        for(int a=PREV;a<=CENTER;a++)if(!move(v,a).equals(v))mask|=1<<a;
        return mask;
    }
    T at(View v,int tile){
        if(tile<0||tile>=SIZE*SIZE)return null;
        var l=layers.get(v.level);
        return l.cells.get(new Point(v.x+tile%SIZE,l.y,v.z+tile/SIZE));
    }
    enum Health { EMPTY, MATCH, MISSING, WRONG, CLEAR, OBSTRUCTED, UNLOADED, PROTECTED, MANUAL }
    enum Part { NONE, CORE, FRAME, PORT, PROJECTOR, PROBE, LENS, BEACON, OTHER, AIR }
    private static final Health[] HEALTH=Health.values();
    private static final Part[] PARTS=Part.values();
    // No signed-short truncation. A zero word is an unsynchronized or out-of-shape cell, never air.
    static int pack(Health h,Part p,int orientation){
        if(orientation<0||orientation>6)throw new IllegalArgumentException("Invalid face");
        return h.ordinal()|p.ordinal()<<4|orientation<<8;
    }
    static Health health(int n){int v=n&15;return v<HEALTH.length?HEALTH[v]:Health.EMPTY;}
    static Part part(int n){int v=n>>>4&15;return v<PARTS.length?PARTS[v]:Part.NONE;}
    static int orientation(int n){int v=n>>>8&7;return v<7?v:0;}
}
