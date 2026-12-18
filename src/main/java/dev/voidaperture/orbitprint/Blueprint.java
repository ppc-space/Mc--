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
    private Blueprint(){}
}
