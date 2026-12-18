package dev.voidaperture.orbit;

import java.util.*;
import dev.voidaperture.orbit.OrbitProduction.Sample;

/** Pure order selection. The world adapter owns persistence and atomic settlement. */
public final class OrbitOrders {
    private OrbitOrders() {}
    public enum Kind { NORMAL, LEND, REPLENISH, GUARANTEE, RESONANCE, CONVERGE }
    /** Opposite directions in OrbitShape.Arm's E,N,W,S order. */
    public static int opposite(int arm) { return (arm+2)&3; }
    public record Rule(int remaining, int budget, int low, int high, boolean replenishing,
                       boolean lend, boolean guarantee) {
        public Rule {
            if(remaining<0 || budget<0 || low<0 || high<0 || (high!=0&&low>=high) || (high==0&&(low!=0||replenishing)))
                throw new IllegalArgumentException("Invalid Orbit order");
        }
        public boolean hasBudget(int fee) { return budget>=fee; }
        public Rule observe(int stock,int batch) {
            if(high==0 || batch<=0) return this;
            boolean refill=(replenishing||stock<=low)&&high-stock>=batch;
            return refill==replenishing?this:new Rule(remaining,budget,low,high,refill,lend,guarantee);
        }
        public Rule settled(Plan plan) {
            if(!hasBudget(plan.energy)) throw new IllegalArgumentException("Budget exhausted");
            boolean counted=plan.kind!=Kind.REPLENISH && plan.kind!=Kind.GUARANTEE;
            if(counted&&remaining<plan.units)throw new IllegalArgumentException("Order exhausted");
            return new Rule(counted?remaining-plan.units:remaining,budget-plan.energy,low,high,replenishing,lend,guarantee);
        }
    }
    public record Stock(Sample sample,int amount,boolean allowed) {
        public Stock {
            if(amount<0 || (sample==null?amount!=0:amount>sample.capacity()))throw new IllegalArgumentException("Invalid Orbit stock");
        }
    }
    public record Plan(int mask,int targetArm,int units,int ticks,int energy,int substrates,Kind kind) {
        public Plan {
            if(targetArm<0 || targetArm>3 || (mask & ~15)!=0 || (mask&(1<<targetArm))==0 || units<=0 || ticks<=0 || energy<=0
                || substrates<0 || substrates>2 || kind==null)throw new IllegalArgumentException("Invalid Orbit batch");
        }
        public int seats(){return Integer.bitCount(mask);}
    }
    private static final Set<String> FAST=Set.of("minecraft:stone","minecraft:cobblestone","minecraft:sand","minecraft:glass",
        "minecraft:iron_ingot","minecraft:copper_ingot","minecraft:redstone","minecraft:amethyst_shard","minecraft:water");
    private static final Set<String> SLOW=Set.of("minecraft:gold_ingot","minecraft:obsidian","minecraft:quartz","minecraft:lava");
    private static String key(Stock stock){return stock.sample==null?"":stock.sample.key();}
    public static boolean isRare(Sample sample) {return sample!=null&&Set.of("minecraft:diamond","minecraft:emerald","minecraft:netherite_scrap").contains(sample.key());}
    public static boolean isOrdinary(Sample sample){return sample!=null&&(FAST.contains(sample.key())||SLOW.contains(sample.key()));}
    /** Calculate eligible batches from one coherent server snapshot. Caller reserves their masks/unspent substrate,
      * and pins a started batch rather than replacing its mode or progress every tick. */
    public static List<Plan> select(Rule[] rules, Stock[] stocks, int substrates) {
        return select(rules,stocks,substrates,p->true);
    }
    public static List<Plan> select(Rule[] rules, Stock[] stocks, int substrates, java.util.function.Predicate<Plan> ready) {
        return select(rules,stocks,substrates,ready,new int[4]);
    }
    /** Per-arm preferred quantity: zero means independent, -1 means finish this order first. */
    public static List<Plan> select(Rule[] rules, Stock[] stocks, int substrates, java.util.function.Predicate<Plan> ready, int[] preferred) {
        if(preferred.length!=4)throw new IllegalArgumentException("Invalid Orbit priorities");
        if(rules.length!=4||stocks.length!=4||substrates<0||substrates>64)throw new IllegalArgumentException("Invalid Orbit snapshot");
        Rule[] rs=rules.clone();
        for(int i=0;i<4;i++) if(stocks[i].sample!=null) rs[i]=rs[i].observe(stocks[i].amount,stocks[i].sample.batch());
        List<Plan> plans=new ArrayList<>();int used=0;
        for(Kind kind:new Kind[]{Kind.CONVERGE,Kind.RESONANCE}) for(int i=0;i<4;i++) {
            Plan rare=rare(i,rs,stocks);
            if(rare==null || rare.kind!=kind || (used&rare.mask)!=0 || substrates<rare.substrates||!ready.test(rare))continue;
            int blocking=0;
            for(int j=0;j<4;j++)if(j!=i&&(rare.mask&(1<<j))!=0&&rs[j].guarantee&&rs[j].replenishing)blocking|=1<<j;
            if(blocking!=0){
                for(int j=0;j<4;j++)if((blocking&(1<<j))!=0){
                    Plan fill=ordinary(j,rs[j],stocks[j],Kind.GUARANTEE,false);
                    if(fill!=null&&ready.test(fill)){plans.add(fill);used|=fill.mask;}
                }
                continue;
            }
            plans.add(rare);used|=rare.mask;substrates-=rare.substrates;
        }
        for(int i=0;i<4;i++) {
            int partner=opposite(i); int pair=(1<<i)|(1<<partner);
            if(preferred[i]==0||(used&pair)!=0||!stocks[partner].allowed||!rs[i].lend||!rs[partner].lend
                ||rs[i].remaining<=0||rs[partner].remaining<=0||rs[partner].guarantee&&rs[partner].replenishing
                ||!isOrdinary(stocks[i].sample)||!isOrdinary(stocks[partner].sample))continue;
            Plan p=ordinary(i,rs[i],stocks[i],Kind.NORMAL,true);
            if(p==null||preferred[i]>0&&p.units()>preferred[i]||!ready.test(p))p=ordinary(i,rs[i],stocks[i],Kind.NORMAL,false);
            if(p!=null&&(preferred[i]<0||p.units()<=preferred[i])&&ready.test(p)){plans.add(p);used|=pair;}
        }
        for(int i=0;i<4;i++) {
            if((used&(1<<i))!=0)continue;
            int partner=opposite(i);
            boolean lend=rs[i].remaining>0 && rs[i].lend && rs[partner].lend && stocks[partner].allowed
                && (used&(1<<partner))==0 && rs[partner].remaining==0 && !rs[partner].replenishing;
            Kind kind=rs[i].remaining>0?Kind.NORMAL:Kind.REPLENISH;
            Plan p=lend?ordinary(i,rs[i],stocks[i],kind,true):null;
            if(p==null||!ready.test(p))p=ordinary(i,rs[i],stocks[i],kind,false);
            if(p!=null&&ready.test(p)){plans.add(p);used|=p.mask;}
        }
        return List.copyOf(plans);
    }
    private static Plan ordinary(int arm,Rule rule,Stock stock,Kind kind,boolean lending){
        String k=key(stock);int ticks=FAST.contains(k)?10:SLOW.contains(k)?20:0;
        if(!stock.allowed||ticks==0 || stock.sample==null)return null;
        if((kind==Kind.REPLENISH||kind==Kind.GUARANTEE) && !rule.replenishing)return null;
        int units=stock.sample.batch()*(lending?3:1);
        int fee=ticks*(lending?72:30)/10;
        int room=stock.sample.capacity()-stock.amount;
        if(units>room || !rule.hasBudget(fee) || (kind==Kind.NORMAL?units>rule.remaining:units>rule.high-stock.amount))return null;
        return new Plan((1<<arm)|(lending?1<<opposite(arm):0),arm,units,ticks*(lending?2:1),fee,0,lending?Kind.LEND:kind);
    }
    private static Plan rare(int arm,Rule[] rules,Stock[] stocks) {
        Stock target=stocks[arm];int partner=opposite(arm);
        if(!target.allowed||target.sample==null||target.amount>=target.sample.capacity()||rules[arm].remaining<1||!stocks[partner].allowed)return null;
        String source=key(target), helper=key(stocks[partner]);int mask=(1<<arm)|(1<<partner),ticks,fee,substrates;
        Kind kind=Kind.RESONANCE;
        if(source.equals("minecraft:diamond")&&helper.equals("minecraft:amethyst_shard")){ticks=1200;fee=600;substrates=1;}
        else if(source.equals("minecraft:emerald")&&helper.equals("minecraft:gold_ingot")){ticks=900;fee=450;substrates=1;}
        else if(source.equals("minecraft:netherite_scrap")&&helper.equals("minecraft:gold_ingot")){
            int a=(arm+1)&3,b=opposite(a);
            String left=key(stocks[a]),right=key(stocks[b]);
            if(!stocks[a].allowed||!stocks[b].allowed||!(left.equals("minecraft:quartz")&&right.equals("minecraft:lava")||right.equals("minecraft:quartz")&&left.equals("minecraft:lava")))return null;
            kind=Kind.CONVERGE;mask=15;ticks=3600;fee=720;substrates=2;
        }else return null;
        return rules[arm].hasBudget(fee)?new Plan(mask,arm,1,ticks,fee,substrates,kind):null;
    }
}
