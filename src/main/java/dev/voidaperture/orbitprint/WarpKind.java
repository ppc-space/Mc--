package dev.voidaperture.orbitprint;

import java.util.*;
import dev.voidaperture.FactoryPlan;

/** Persist enum names, never ordinals. Ingredient positions follow the original Dev.5.6 ledger. */
public enum WarpKind {
    WAREHOUSE("折距货栈",400,80,9,2, 24,18,4,0,2,2,4,2,0,0,0,4),
    RELAY("界流中继阵",800,160,15,3, 44,32,8,0,4,6,8,4,0,2,1,8),
    RING("临界试验环",1200,240,21,2, 52,40,10,2,8,12,12,8,4,4,2,10),
    SINGULARITY("拟似黑洞",2400,400,48,5, 96,84,18,8,14,36,20,12,4,8,4,16,4),
    ORBIT("穹轨折向阵",4800,800,PrismPlan.TRIO.count()+1,18),
    POLAR("偏振微格","polar"), WELL("锁光井","well"), PARALLEL("平行折向阵","parallel"),
    GROW("培晶工棚","grow"), FORGE("晶锻异化炉","forge"), KETTLE("定隙聚能釜","kettle"),
    ABYSS("空腔黑洞","abyss"), ANNEAL("空间应力退火炉","anneal"),
    LOGIC("相位推演阵列","logic"), SPECTRUM("光谐振星轨","spectrum");

    final String title;
    public final String device;
    public final FactoryPlan plan;
    WarpKind(String title,String device){
        this.title=title;this.device=device;
        plan=FactoryPlan.of(device);
        blocks=plan.cells.size();height=plan.height;cost=400;move=80;
        quantities=new int[16];for(int i=0;i<quantities.length;i++)quantities[i]=plan.count(i);
    }
    WarpOrder.Ingredient ingredient(int i){
        if(device!=null){
            if(i==0)return new WarpOrder.Ingredient("void_aperture:"+device,title,1);
            if(plan.count(i)>0){
                var part=FactoryPlan.Part.values()[i];
                return new WarpOrder.Ingredient("void_aperture:"+part.id,part.label,plan.count(i));
            }
        }
        return WarpOrder.BILL.get(i);
    }
    // Preserve the original five packet IDs. Actions 17..24 are already assigned.
    int action(){return device==null?12+ordinal():32+ordinal();}
    static WarpKind selected(int action){
        for(var k:values())if(k.action()==action)return k;
        return null;
    }
    final int cost,move,blocks,height;
    private final int[] quantities;
    WarpKind(String title,int cost,int move,int blocks,int height,int... amounts){
        this.title=title;this.device=null;this.plan=null;this.cost=cost;this.move=move;this.blocks=blocks;this.height=height;
        quantities=Arrays.copyOf(amounts,16);
    }
    boolean hollowOnly(){return this==LOGIC||this==ANNEAL||this==SPECTRUM;}
    int tier(){return device==null?ordinal()+1:1;}
    int required(int index){
        return this==ORBIT?WarpOrder.BILL.get(index).required():quantities[index];
    }
    static WarpKind fromIndex(int index){
        return index>=0&&index<values().length?values()[index]:ORBIT;
    }
    static WarpKind read(String name){
        try{return valueOf(name);}catch(IllegalArgumentException absent){return ORBIT;}
    }
}
