package dev.voidaperture.orbitprint;

import java.util.*;
import static dev.voidaperture.orbitprint.Blueprint.*;

/** Physical R5 cells. The four output slots keep their original identities. */
final class PrismPlan {
    private record Point(int x,int y,int z){}
    private final Map<Point,Integer> blocks=new LinkedHashMap<>();
    private final List<Voxel> slots=new ArrayList<>();
    final List<Integer> order=new ArrayList<>();
    Material ingredient(int slot){
        var v=get(slot);
        if(this==TRIO){
            int r=Math.max(Math.abs(v.x()),Math.abs(v.z()));
            if(v.y()==2&&r==13&&(v.x()==0||v.z()==0))return Material.BEACON;
            if(v.y()==1&&(v.x()==0||v.z()==0)&&r>=4&&r<=11)return Material.LENS;
            return Material.FRAME;
        }
        if(v.skin()==25)return Material.BEACON;
        int r=Math.max(Math.abs(v.x()),Math.abs(v.z()));
        if((v.x()==0||v.z()==0)&&(v.y()==3||v.y()==22)&&(r==4||r==6||r==8||r==9))return Material.LENS;
        return Material.FRAME;
    }
    // R5c keeps its original slot numbering, including two paid cap blocks.
    static final PrismPlan R5C=new PrismPlan(true), R5=new PrismPlan(false);
    static final PrismPlan TRIO=new PrismPlan();
    private final Map<Point,Integer> positions=new HashMap<>();
    int slot(int x,int y,int z){return positions.getOrDefault(new Point(x,y,z),-1);}
    private PrismPlan(){
        for(var c:TripodCells.ALL)put(c.x(),c.y(),c.z(),c.skin());
        assign();
        for(int i=0;i<count();i++){
            var v=get(i);
            positions.put(new Point(v.x(),v.y(),v.z()),i);
        }
    }
    static PrismPlan read(boolean blocks,boolean effects){return !blocks?null:effects?R5:R5C;}
    boolean rotates(int slot){return this==TRIO&&get(slot).y()>=10;}
    static int looseRotor(PrismPlan plan,BitSet manual){
        if(plan!=TRIO)return -1;
        for(int i=manual.nextSetBit(0);i>=0&&i<plan.count();i=manual.nextSetBit(i+1))
            if(plan.rotates(i))return i;
        return -1;
    }
    static int bindRotor(PrismPlan plan,BitSet manual,java.util.function.IntPredicate install){
        for(int slot=looseRotor(plan,manual);slot>=0;slot=looseRotor(plan,manual)){
            if(!install.test(slot))return slot;
            manual.clear(slot);
        }
        return -1;
    }
    static int looseRepair(PrismPlan plan,BitSet manual){
        if(plan!=TRIO)return -1;
        int slot=manual.nextSetBit(0);
        return slot<plan.count()?slot:-1;
    }
    static int bindRepairs(PrismPlan plan,BitSet manual,java.util.function.IntPredicate install){
        for(int slot=looseRepair(plan,manual);slot>=0;slot=looseRepair(plan,manual)){
            if(!install.test(slot))return slot;
            manual.clear(slot);
        }
        return -1;
    }
    int count(){return slots.size();}
    Voxel get(int slot){return slots.get(slot);}
    private void put(int x,int y,int z,int skin){blocks.put(new Point(x,y,z),skin);}
    private void four(int x,int y,int z,int skin){
        for(int i=0;i<4;i++)put(rotatedX(i,x,z),y,rotatedZ(i,x,z),skin);
    }
    private PrismPlan(boolean solidCap){
        for(int x=-11;x<=11;x++)for(int z=-11;z<=11;z++){
            double r=Math.hypot(x,z);
            int side=Math.min(Math.abs(x),Math.abs(z));
            if(r<11.8)put(x,0,z,16);
            if(r<10.9)put(x,1,z,r>9&&r<10?18:16);
            if(r<4.6)put(x,2,z,r<2?20:16);
            if(r>=5.6&&r<8&&side>1){
                put(x,2,z,16);put(x,3,z,r>=7?26:31);
            }
            if(r>=4&&r<5.5&&side>0){
                if(side==1||side==3)put(x,3,z,16);put(x,4,z,20);put(x,5,z,side==1?30:26);
            }
            if(r>10.32&&r<11.68){put(x,22,z,21);}
            if(r>=2.45&&r<=3.5)put(x,22,z,19);
            if(r>=1.35&&r<2.2){put(x,19,z,29);put(x,24,z,29);}
        }
        for(int r=1;r<=14;r++){
            four(0,0,r,16);
            for(int x=-1;x<=1;x++){
                four(x,1,r,16);
                four(x,2,r,x==0?19:17);
                if(r>=12)four(x,0,r,16);
            }
            if(r>=4)four(0,3,r,19);
            if(r>=3&&r<=11)four(0,22,r,21);
        }
        for(int z=12;z<=14;z++){
            for(int sign:new int[]{-1,1}){
                for(int y=0;y<=5;y++)four(sign*2,y,z,y==0?16:y==4?32:y==5?30:17);
                four(sign,3,z,17);
            }
        }
        four(0,2,14,27);
        four(0,3,14,16);
        for(int y=14;y<=22;y++){
            boolean cap=y<=15||y>=21;
            for(int x=-1;x<=1;x++)for(int z=10;z<=12;z++){
                if(!cap&&x!=0&&z!=11&&y!=18)continue;
                boolean lamp=(x==0)!=(z==11);
                four(x,y,z,cap?(lamp&&(y==14||y==22)?23:16):y==18?24:22);
            }
        }
        four(0,23,11,25);
        if(solidCap){put(0,24,0,28);put(0,25,0,28);}
        blocks.remove(new Point(0,0,14));
        assign();
    }
    private void assign(){
        // Reserve the four horizontal interfaces before allocating ordinary frames.
        Set<Point> ports=new HashSet<>();
        for(int i=0;i<4;i++)ports.add(new Point(rotatedX(i,0,14),2,rotatedZ(i,0,14)));
        var available=new ArrayDeque<>(blocks.keySet().stream().filter(p->!ports.contains(p))
            .sorted(Comparator.comparingInt(Point::y).thenComparingInt(p->p.x*p.x+p.z*p.z)).toList());
        for(var cell:PLAN){
            var old=new Point(cell.x(),cell.y(),cell.z());
            Point p=ports.contains(old)?old:available.remove();
            add(p);
        }
        for(var p:available)add(p);
        if(slots.size()!=blocks.size())throw new IllegalStateException("Orbit slot overlap");
        for(int i=0;i<count();i++)order.add(i);
        order.sort(Comparator.comparingInt(i->get(i).y()));
        blocks.clear();
    }
    private void add(Point p){slots.add(new Voxel(p.x,p.y,p.z,blocks.get(p)));}
}