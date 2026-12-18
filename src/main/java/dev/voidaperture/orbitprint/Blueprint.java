package dev.voidaperture.orbitprint;

import java.util.*;

/** Coordinates relative to the shaft. The actual controller is at (0,0,+14). */
public final class Blueprint {
    public enum Material {
        FRAME("reality_frame","框架"), LENS("orbit_lens","透镜"), BEACON("orbit_beacon","信标");
        public final String path,label;
        Material(String path,String label){this.path=path;this.label=label;}
    }
    public record Cell(int x,int y,int z,Material material) {}
    public static final List<Cell> PLAN = create();
    public static final int SIZE=PLAN.size(), BATCH=4;
    // Keep all paid slot numbers stable. Only the formed station owns the extra volume.
    public record Voxel(int x,int y,int z,int skin){}
    public static final List<Voxel> VOLUME=volume();
    public static final int TOTAL=SIZE+VOLUME.size();
    public static final int CONSOLE=PLAN.indexOf(new Cell(0,2,14,Material.FRAME));
    private static List<Voxel> volume(){
        List<Voxel> out=new ArrayList<>();
        for(int x=-3;x<=3;x++)for(int y=-3;y<=3;y++)for(int z=-3;z<=3;z++){
            int[] d={Math.abs(x),Math.abs(y),Math.abs(z)};
            Arrays.sort(d);
            int skin=d[2]<3?9:d[1]==3?(d[0]==3?12:9):
                d[1]==2?(d[0]==2?10:14):d[1]==1&&d[0]==1?14:15;
            out.add(new Voxel(x,16+y,z,skin));
        }
        for(int r=0;r<4;r++){
            for(int x=-1;x<=1;x++){
                out.add(new Voxel(rotatedX(r,x,13),3,rotatedZ(r,x,13),12));
                out.add(new Voxel(rotatedX(r,x,13),1,rotatedZ(r,x,13),x==0?11:9));
            }
        }
        // Append only. Old saves keep their paid slots, central cube and feet.
        Set<List<Integer>> occupied=new HashSet<>();
        for(Cell c:PLAN)occupied.add(List.of(c.x(),c.y(),c.z()));
        for(Voxel v:out)occupied.add(List.of(v.x(),v.y(),v.z()));
        java.util.function.Consumer<Voxel> put=v->{
            if(occupied.add(List.of(v.x(),v.y(),v.z())))out.add(v);
        };
        // Three stepped, concentric rails and the eight radial struts.
        for(int[] ring:new int[][]{{5,10},{12,14},{26,12}}){
            int h=ring[0],radius=ring[1];
            for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
                if(Math.abs(Math.sqrt(x*x+z*z)-radius)<.67)
                    put.accept(new Voxel(x,h,z,(Math.abs(x)+Math.abs(z))%5==0?13:12));
            }
        }
        for(int r=0;r<4;r++){
            for(int n=0;n<=13;n++){
                put.accept(new Voxel(rotatedX(r,0,n),12,rotatedZ(r,0,n),9));
                if(n<10){
                    put.accept(new Voxel(rotatedX(r,n,n),12,rotatedZ(r,n,n),12));
                    put.accept(new Voxel(rotatedX(r,n+1,n),12,rotatedZ(r,n+1,n),9));
                }
            }
            // Stacked open lanterns on the diagonals, with a luminous spindle.
            for(int base:new int[]{5,13,21}){
                for(int y=base;y<=base+5;y++){
                    for(int i=-1;i<=1;i++)for(int j=-1;j<=1;j++){
                        boolean cap=y==base||y==base+5;
                        if(!cap&&(i==0)!=(j==0))continue;
                        int x=i+9,z=j+9;
                        put.accept(new Voxel(rotatedX(r,x,z),y,rotatedZ(r,x,z),
                            i==0&&j==0?11:cap?12:10));
                    }
                }
            }
            for(int y:new int[]{5,12,18,26})for(int x=-1;x<=1;x++)for(int z:new int[]{12,14})
                put.accept(new Voxel(rotatedX(r,x,z),y,rotatedZ(r,x,z),x==0?13:12));
        }
        return List.copyOf(out);
    }
    public static int skin(int slot,int turns,boolean formed){
        if(slot==CONSOLE&&formed)return 15;
        if(slot>=SIZE)return VOLUME.get(slot-SIZE).skin();
        var c=PLAN.get(slot);
        int face=c.x()<0?3:c.x()>0?1:c.z()<0?0:2;
        if(formed&&c.material()!=Material.FRAME)return c.material()==Material.LENS?13:14;
        if(c.material()!=Material.FRAME)return (c.material()==Material.LENS?1:5)+((face+turns)&3);
        if(!formed)return 0;
        int y=c.y(),side=Math.min(Math.abs(c.x()),Math.abs(c.z()));
        if(y>=4&&y<=27){
            if(y==4||y==27||y==15||y==16)return side==0?13:12;
            return side==0?11:10;
        }
        if(y==31||y==3||y==0)return 9;
        if(y==29||y==2&&side==0)return 11;
        return y==30?12:10;
    }
    private static List<Cell> create(){
        List<Cell> out=new ArrayList<>();
        for(int y=0;y<=2;y++) out.add(new Cell(0,y,0,Material.FRAME));
        for(int side=0;side<4;side++){
            for(int r=1;r<=14;r++){
                line(out,side,r,0,0);
                line(out,side,r,2,r==1?0:1);
                if(r>=8)for(int dx:new int[]{-2,2})add(out,side,dx,3,r,Material.FRAME);
                if(r>=3)for(int y=28;y<=30;y++)line(out,side,r,y,0);
                if(r>=11)line(out,side,r,31,0);
            }
            for(int y=4;y<=27;y++)line(out,side,13,y,1);
        }
        out.removeIf(c->c.x==0&&c.y==0&&c.z==14);
        out.sort(Comparator.comparingInt(Cell::y).thenComparingInt(c->c.x*c.x+c.z*c.z));
        if(out.size()!=722)throw new IllegalStateException("Invalid orbit plan "+out.size());
        return List.copyOf(out);
    }
    private static void line(List<Cell> out,int side,int r,int y,int half){
        for(int x=-half;x<=half;x++){
            boolean lens=x==0&&(y==2||y==29)&&(r==4||r==6||r==9||r==12);
            add(out,side,x,y,r,lens?Material.LENS:(y==31&&r==13?Material.BEACON:Material.FRAME));
        }
    }
    private static void add(List<Cell> out,int side,int x,int y,int z,Material m){
        for(int j=0;j<side;j++){int old=x;x=z;z=-old;}
        out.add(new Cell(x,y,z,m));
    }
    /** Only hand repairs need a formed visual skin; owned shell blocks already draw it. */
    static boolean needsRepairSkin(boolean formed,BitSet built,BitSet manual,int slot){
        return formed&&slot>=0&&slot<SIZE&&slot!=CONSOLE&&built.get(slot)&&manual.get(slot);
    }
    public static int[] remaining(BitSet built){
        int[] amount=new int[3];
        for(int i=built.nextClearBit(0);i<SIZE;i=built.nextClearBit(i+1))
            amount[PLAN.get(i).material.ordinal()]++;
        return amount;
    }
    public static boolean enough(int[] need,int[] stock){
        for(int k=0;k<3;k++)if(stock[k]<need[k])return false;
        return true;
    }
    public static int rotatedX(int turns,int x,int z){
        return switch(turns&3){case 1->-z;case 2->-x;case 3->z;default->x;};
    }
    public static int rotatedZ(int turns,int x,int z){return rotatedX(turns-1,x,z);}
    private Blueprint(){}
}
