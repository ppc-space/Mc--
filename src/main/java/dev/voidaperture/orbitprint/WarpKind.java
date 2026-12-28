package dev.voidaperture.orbitprint;

import java.util.*;

/** Persist enum names, never ordinals. Ingredient positions follow the original Dev.5.6 ledger. */
public enum WarpKind {
    WAREHOUSE("折距货栈",400,80,9,2, 24,18,4,0,2,2,4,2,0,0,0,4),
    RELAY("界流中继阵",800,160,15,3, 44,32,8,0,4,6,8,4,0,2,1,8),
    RING("临界试验环",1200,240,21,2, 52,40,10,2,8,12,12,8,4,4,2,10),
    SINGULARITY("拟似黑洞",2400,400,48,5, 96,84,18,8,14,36,20,12,4,8,4,16,4),
    ORBIT("穹轨折向阵",4800,800,PrismPlan.TRIO.count()+1,18);

    final String title;
    final int cost,move,blocks,height;
    private final int[] quantities;
    WarpKind(String title,int cost,int move,int blocks,int height,int... amounts){
        this.title=title;this.cost=cost;this.move=move;this.blocks=blocks;this.height=height;
        quantities=Arrays.copyOf(amounts,16);
    }
    int tier(){return ordinal()+1;}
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
