package dev.voidaperture.orbitprint;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Frozen R6.6 cell order and collision bounds. Rendering detail never affects saved slots. */
final class TripodCells {
    record Cell(int x,int y,int z,int skin,float[] bounds){}
    static final List<Cell> ALL=load();
    static final Map<Integer,Cell> BY_POS=index();
    static int key(int x,int y,int z){return (x+16)*1024+y*32+z+16;}
    static Cell at(int slot){
        var v=PrismPlan.TRIO.get(slot);
        return BY_POS.get(key(v.x(),v.y(),v.z()));
    }
    private static Map<Integer,Cell> index(){
        var map=new HashMap<Integer,Cell>();
        for(var c:ALL)if(map.put(key(c.x,c.y,c.z),c)!=null)throw new IllegalStateException("Duplicate R6 cell");
        return Map.copyOf(map);
    }
    private static List<Cell> load(){
        var list=new ArrayList<Cell>();
        try(var gz=new GZIPInputStream(Objects.requireNonNull(TripodCells.class.getResourceAsStream("/orbit-tripod.layout.gz")));
            var in=new DataInputStream(new ByteArrayInputStream(gz.readAllBytes()))){
            while(in.available()>0){
                int x=in.readByte(),y=in.readByte(),z=in.readByte(),skin=in.readByte();
                float[] bounds=new float[6];
                for(int i=0;i<6;i++)bounds[i]=in.readUnsignedShort()/16384f;
                list.add(new Cell(x,y,z,skin,bounds));
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
        return List.copyOf(list);
    }
}