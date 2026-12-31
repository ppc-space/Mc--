package dev.voidaperture.orbitprint;
import java.util.BitSet;
import static dev.voidaperture.orbitprint.Blueprint.*;

public final class PrinterRepairRenderCheck {
    private static int checked;
    private static void check(boolean ok){if(!ok)throw new AssertionError("repair skin check "+checked);checked++;}
    public static void main(String[] args){
        var built=new BitSet(SIZE);
        var manual=new BitSet(SIZE);
        built.set(0,SIZE);
        for(int i=0;i<SIZE;i++){
            manual.set(i);
            var restored=BitSet.valueOf(manual.toLongArray());
            check(needsRepairSkin(true,built,restored,i)==(i!=CONSOLE));
            check(!needsRepairSkin(false,built,restored,i));
            built.clear(i);
            check(!needsRepairSkin(true,built,restored,i));
            built.set(i);
            manual.clear(i);
            check(!needsRepairSkin(true,built,manual,i));
            for(int turns=0;turns<4;turns++){
                int skin=skin(i,turns,true);
                check(skin>=9&&skin<=15);
            }
        }
        check(!needsRepairSkin(true,built,manual,-1)&&!needsRepairSkin(true,built,manual,SIZE));
        var plan=PrismPlan.TRIO;
        manual.set(0,plan.count());
        var seen=new BitSet();
        int denied=plan.count()/2;
        check(PrismPlan.bindRepairs(plan,manual,i->{
            if(i==denied)return false;
            seen.set(i);return true;
        })==denied);
        check(manual.get(denied)&&manual.cardinality()==plan.count()-denied);
        check(PrismPlan.bindRepairs(plan,manual,i->{check(!seen.get(i));seen.set(i);return true;})==-1);
        check(manual.isEmpty()&&seen.cardinality()==1735);
        manual.set(0);
        check(PrismPlan.bindRepairs(PrismPlan.R5,manual,i->false)==-1&&manual.get(0));
        System.out.println("Printer repair rendering selection: "+checked+" checks passed");
    }
}
