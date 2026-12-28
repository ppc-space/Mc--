package dev.voidaperture.orbitprint;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Block-local faces are compiled offline by qa/tripod.cjs. No client classes in the layout. */
final class TripodCells {
    record Cell(int x,int y,int z,int skin,byte[] faces,float[] bounds){}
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
        try(var gz=new GZIPInputStream(Objects.requireNonNull(TripodCells.class.getResourceAsStream("/orbit-tripod.cells.gz")));
            var in=new DataInputStream(new ByteArrayInputStream(gz.readAllBytes()))){
            while(in.available()>0){
                int x=in.readByte(),y=in.readByte(),z=in.readByte(),skin=in.readByte();
                byte[] faces=new byte[27*in.readUnsignedShort()];
                in.readFully(faces);
                float[] bounds={1,1,1,0,0,0};
                for(int f=0;f<faces.length;f+=27)for(int i=0;i<12;i++){
                    int at=f+3+i*2,k=i%3;
                    float v=((faces[at]&255)*256+(faces[at+1]&255))/16384f;
                    bounds[k]=Math.min(bounds[k],v);
                    bounds[k+3]=Math.max(bounds[k+3],v);
                }
                list.add(new Cell(x,y,z,skin,faces,bounds));
            }
        }catch(IOException ex){throw new UncheckedIOException(ex);}
        return List.copyOf(list);
    }
}