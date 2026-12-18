import dev.voidaperture.orbit.OrbitOrders;
import dev.voidaperture.orbit.OrbitOrders.*;
import dev.voidaperture.orbit.OrbitProduction.*;
import java.util.*;

public class OrbitOrdersCheck {
    private static int checks;
    private static void check(boolean passed,String message) {
        checks++;
        if(!passed) throw new AssertionError(message);
    }
    private static Sample item(String key) { return new Sample(Medium.ITEM,"minecraft:"+key,64); }
    private static Sample fluid(String key) { return new Sample(Medium.FLUID,"minecraft:"+key,1); }
    private static Stock s(Sample sample,int amount) { return new Stock(sample,amount,true); }
    private static Rule r(int remaining,int balance) { return new Rule(remaining,balance,0,0,false,true,false); }
    private static Plan only(Rule[] rules,Stock[] stocks,int substrates) {
        var result=OrbitOrders.select(rules,stocks,substrates);
        check(result.size()==1,"exactly one plan: "+result);
        return result.get(0);
    }
    public static void main(String[] args) {
        var iron=item("iron_ingot");
        for(int total=1;total<=576;total++) {
            Rule[] rules={r(total,100000),r(0,0),r(0,0),r(0,0)};
            int produced=0,ticks=0,paid=0;
            while(rules[0].remaining()>0) {
                var p=only(rules,new Stock[]{s(iron,0),s(null,0),s(null,0),s(null,0)},0);
                boolean lend=rules[0].remaining()>=3;
                check(p.units()==(lend?3:1)&&p.mask()==(lend?5:1)&&p.targetArm()==0,"exact tail / opposite seat mask");
                produced+=p.units();ticks+=p.ticks();paid+=p.energy();
                rules[0]=rules[0].settled(p);
            }
            check(produced==total&&ticks==20*(total/3)+10*(total%3),"exact cumulative quantity and time");
            check(paid==72*(total/3)+30*(total%3)&&rules[0].budget()==100000-paid,"exact contracted debit");
        }
        Stock[] room={s(iron,iron.capacity()-2),s(null,0),s(null,0),s(null,0)};
        check(only(new Rule[]{r(6,144),r(0,0),r(0,0),r(0,0)},room,0).kind()==Kind.NORMAL,"insufficient room falls back safely");
        check(only(new Rule[]{r(6,30),r(0,0),r(0,0),r(0,0)},room,0).energy()==30,"budget-safe single fallback");
        check(OrbitOrders.select(new Rule[]{r(6,29),r(0,0),r(0,0),r(0,0)},room,0).isEmpty(),"budget 29 cannot pay 30");
        var refill=new Rule(0,4000,16,64,false,true,false);
        check(!refill.observe(17,1).replenishing(),"17 does not start a completed refill");
        refill=refill.observe(16,1);
        check(refill.replenishing()&&refill.observe(17,1).replenishing(),"16 starts and 17 does not interrupt");
        check(!refill.observe(64,1).replenishing(),"64 finishes a refill");
        var waterRule=new Rule(0,4000,1000,3000,true,true,false);
        check(!waterRule.observe(2751,250).replenishing()&&waterRule.observe(2750,250).replenishing(),"fluid sub-batch tail");
        var gold=item("gold_ingot");
        var netherite=new Stock[]{s(item("netherite_scrap"),0),s(item("quartz"),0),s(gold,0),s(fluid("lava"),0)};
        Rule[] rare={r(1,720),r(0,0),r(0,0),r(0,0)};
        check(OrbitOrders.select(rare,netherite,1).isEmpty(),"one substrate cannot reserve two");
        var merge=only(rare,netherite,2);
        check(merge.kind()==Kind.CONVERGE&&merge.mask()==15&&merge.seats()==4&&merge.ticks()==3600
            &&merge.energy()==720&&merge.substrates()==2,"all-ring recipe");
        rare[2]=new Rule(0,720,4,16,false,true,true);
        netherite[2]=s(gold,4);
        var guarantee=only(rare,netherite,2);
        check(guarantee.kind()==Kind.GUARANTEE&&guarantee.mask()==4&&guarantee.targetArm()==2,"low stock blocks merge only for guaranteed refill");
        var rings=new Stock[]{s(item("diamond"),0),s(item("emerald"),0),s(item("amethyst_shard"),0),s(gold,0)};
        Rule[] resonance={r(1,600),r(1,450),r(0,0),r(0,0)};
        check(only(resonance,rings,1).mask()==5,"one shared substrate can start only one opposite pair");
        var both=OrbitOrders.select(resonance,rings,2);
        check(both.size()==2&&both.get(0).mask()==5&&both.get(1).mask()==10
            &&both.get(0).ticks()==1200&&both.get(1).ticks()==900,"two disjoint resonance masks and recipe durations");
        priorities(iron);
        System.out.println("Order planner checks: "+checks);
    }
    private static void priorities(Sample iron) {
        var copper=item("copper_ingot");
        Rule[] rules={r(12,360),r(0,0),r(6,180),r(0,0)};
        Stock[] pair={s(iron,0),s(null,0),s(copper,0),s(null,0)};
        var independent=OrbitOrders.select(rules,pair,0,p->true,new int[4]);
        check(independent.size()==2&&independent.get(0).mask()==1&&independent.get(1).mask()==4,"no priority means independent valid orders");
        var first=OrbitOrders.select(rules,pair,0,p->true,new int[]{1,0,0,0});
        check(first.size()==1&&first.get(0).targetArm()==0&&first.get(0).units()==1&&first.get(0).mask()==1,"priority one does not overshoot or charge lending");
        var third=OrbitOrders.select(rules,pair,0,p->true,new int[]{3,0,0,0});
        check(third.size()==1&&third.get(0).targetArm()==0&&third.get(0).units()==3&&third.get(0).mask()==5,"priority three can borrow occupied partner");
        var serial=OrbitOrders.select(rules,pair,0,p->true,new int[]{0,0,-1,0});
        check(serial.size()==1&&serial.get(0).targetArm()==2&&serial.get(0).kind()==Kind.LEND,"serial can prioritize opposite direction");
        var fallback=OrbitOrders.select(rules,pair,0,p->p.targetArm()!=0,new int[]{3,0,0,0});
        check(fallback.size()==1&&fallback.get(0).targetArm()==2&&fallback.get(0).mask()==4,"blocked priority restores other ordinary order");
        var lendingBlocked=OrbitOrders.select(rules,pair,0,p->p.kind()!=Kind.LEND,new int[]{3,0,0,0});
        check(lendingBlocked.size()==1&&lendingBlocked.get(0).targetArm()==0&&lendingBlocked.get(0).energy()==30,"affordable priority fallback uses single-leg fee");
    }
}
