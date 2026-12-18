package dev.voidaperture.orbitprint;

import java.util.ArrayList;
import java.util.List;

/** Exercises production packing without starting Minecraft or accepting the Forge server EULA. */
public final class PrinterRefundCheck {
    private record Stack(String key,int count,int cap,boolean tagged) {}
    private static final Stack EMPTY=new Stack("",0,64,false);
    private static final Stack CORE=new Stack("core",1,1,false);
    private static final Stack MATERIAL=new Stack("frame",1,64,false);
    private static final RefundPacking.Slots<Stack> SLOTS=new RefundPacking.Slots<>(){
        public boolean empty(Stack value){return value.count()==0;}
        public boolean merge(Stack into,Stack sample){
            return into.key().equals(sample.key())&&!into.tagged()&&!sample.tagged();
        }
        public int count(Stack value){return value.count();}
        public int cap(Stack value){return value.cap();}
        public Stack withCount(Stack value,int count){return new Stack(value.key(),count,value.cap(),value.tagged());}
    };
    private static int checks;
    private static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args){
        var protectedStack=new Stack("frame",63,64,true);
        var partial=new Stack("frame",60,64,false);
        var live=List.of(protectedStack,partial,EMPTY,EMPTY);
        var stage=new ArrayList<>(live);
        check(RefundPacking.add(stage,CORE,1,SLOTS),"core reserves a separate slot");
        check(RefundPacking.add(stage,MATERIAL,68,SLOTS),"exactly fills 4 in old stack and 64 in last slot");
        check(stage.get(0).equals(protectedStack),"does not merge with tagged lookalike");
        check(stage.get(1).count()==64&&stage.get(2).equals(CORE)&&stage.get(3).count()==64,"right amounts and item");
        check(live.get(1).count()==60&&live.get(2).equals(EMPTY)&&live.get(3).equals(EMPTY),"staging does not mutate live inventory");
        check(!RefundPacking.add(stage,MATERIAL,1,SLOTS),"full inventory rejects surplus");
        var mixed=new ArrayList<>(java.util.Collections.nCopies(14,EMPTY));
        check(RefundPacking.add(mixed,CORE,1,SLOTS)&&RefundPacking.add(mixed,MATERIAL,686,SLOTS)
                &&RefundPacking.add(mixed,new Stack("lens",1,64,false),32,SLOTS)
                &&RefundPacking.add(mixed,new Stack("beacon",1,64,false),4,SLOTS),"entire paid structure and core fit exactly");
        check(mixed.stream().noneMatch(SLOTS::empty),"full structure requires fourteen empty slots without stacks to merge");
        System.out.println("Printer refund inventory: "+checks+" checks passed");
    }
}
