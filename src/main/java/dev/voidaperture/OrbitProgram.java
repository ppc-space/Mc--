package dev.voidaperture;

import dev.voidaperture.orbit.OrbitOrders;
import dev.voidaperture.orbit.OrbitOrders.*;
import dev.voidaperture.orbit.OrbitProduction.*;
import dev.voidaperture.orbit.OrbitShape.Arm;
import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** One owner's optional printed-array order book, saved with the station and its output buffers. */
final class OrbitProgram {
    private static final Arm[] ARMS=Arm.values();
    private static final Rule EMPTY=new Rule(0,0,0,0,false,false,false);
    private final Rule[] rules={EMPTY,EMPTY,EMPTY,EMPTY};
    private final Batch[] batches=new Batch[4];
    private final int[] priority=new int[4];
    private record Previous(String sample,Rule rule){}
    private final Previous[] previous=new Previous[4];
    void remember(Arm arm,String sample,Rule rule){previous[arm.ordinal()]=new Previous(sample,rule);}
    boolean repeatable(Arm arm,String sample){
        var last=previous[arm.ordinal()];
        return enabled&&last!=null&&last.sample().equals(sample)&&rule(arm).remaining()==0&&!hasStarted(arm);
    }
    boolean repeat(Arm arm,String sample,int stock){
        if(!repeatable(arm,sample))return false;
        var saved=previous[arm.ordinal()].rule();
        var now=rule(arm);
        return configure(arm,new Rule(saved.remaining(),saved.budget(),now.low(),now.high(),
            now.high()>0&&stock<now.high(),now.lend(),now.guarantee()));
    }
    private boolean enabled;
    private int substrates,splitMask;
    private int progressedMask, refillMask;
    private Stock[] tickStocks;
    private long lastTick=-1;
    private record Batch(Plan plan,int progress,long[] versions,int[] supply){
        boolean rare(){return plan.substrates()>0;}
        Batch step(){return new Batch(plan,progress+1,versions,supply);}
    }
    boolean enabled(){return enabled;}
    boolean setEnabled(boolean value){enabled=value;return true;}
    Rule rule(Arm arm){return rules[arm.ordinal()];}
    int substrates(){return substrates;}
    int progress(Arm arm){var b=batches[arm.ordinal()];return b==null?0:b.progress;}
    int duration(Arm arm){var b=batches[arm.ordinal()];return b==null?0:b.plan.ticks();}
    boolean configure(Arm arm,Rule rule){
        if(rule.low()>4000||rule.high()>4000)return false;
        int i=arm.ordinal();
        if(hasStarted(arm))return false;
        cancel(arm);priority[i]=0;rules[i]=rule;return true;
    }
    int priority(Arm arm){return priority[arm.ordinal()];}
    boolean prioritize(Arm arm,int quantity){
        int i=arm.ordinal(), other=OrbitOrders.opposite(i);
        if(quantity< -1||quantity>rules[i].remaining()||quantity!=0&&
           (rules[i].remaining()==0||rules[other].remaining()==0||!rules[i].lend()||!rules[other].lend()))return false;
        priority[i]=quantity;priority[other]=0;return true;
    }
    ItemStack takeSubstrates(){
        int reserved=0;
        for(var b:batches)if(b!=null&&b.progress>0)reserved+=b.plan.substrates();
        int remove=substrates-reserved;if(remove<=0)return ItemStack.EMPTY;
        for(int i=0;i<4;i++)if(batches[i]!=null&&batches[i].progress==0&&batches[i].rare())batches[i]=null;
        substrates-=remove;return new ItemStack(FoldEnergy.SUBSTRATE.get(),remove);
    }
    boolean toggleSplit(Arm arm){splitMask^=1<<arm.ordinal();return true;}
    boolean split(Arm arm){return (splitMask&(1<<arm.ordinal()))!=0;}
    private Batch protectedSupply(Arm arm){
        if(!enabled || !split(arm) || !rules[arm.ordinal()].guarantee())return null;
        for(var b:batches)if(b!=null&&b.rare()&&b.progress>0&&b.plan.targetArm()!=arm.ordinal()
            &&(b.plan.mask()&(1<<arm.ordinal()))!=0)return b;
        return null;
    }
    /** Output adapters use this in both simulation and execution. Manual collection ignores it. */
    int exportable(Arm arm,int stock){
        var b=protectedSupply(arm);int i=arm.ordinal();
        return b==null?Math.max(0,stock):Math.max(0,Math.min(b.supply[i],stock-rules[i].low()));
    }
    /** Call only after actual output was transferred, together with marking SavedData dirty. */
    void exported(Arm arm,int count){
        var b=protectedSupply(arm);int i=arm.ordinal();
        if(b!=null&&count>0&&b.supply[i]>0)b.supply[i]=Math.max(0,b.supply[i]-count);
    }
    private boolean grantSplit(Batch b,Stock[] stocks){
        if(!b.rare()||b.progress<=0)return false;
        boolean changed=false;
        for(int i=0;i<4;i++){
            var r=rules[i];
            if(i!=b.plan.targetArm()&&(b.plan.mask()&(1<<i))!=0&&b.supply[i]<0&&r.guarantee()
               &&r.high()>r.low()&&stocks[i].amount()>=r.high()){
                b.supply[i]=r.high()-r.low();changed=true;
            }
        }
        return changed;
    }
    boolean armBusy(Arm arm){
        for(var b:batches)if(b!=null&&(b.plan.mask()&(1<<arm.ordinal()))!=0)return true;
        return false;
    }
    boolean hasStarted(Arm arm){
        for(var b:batches)if(b!=null&&b.progress>0&&(b.plan.mask()&(1<<arm.ordinal()))!=0)return true;
        return false;
    }
    boolean cancel(Arm arm){
        for(int j=0;j<4;j++)if(batches[j]!=null&&(batches[j].plan.mask()&(1<<arm.ordinal()))!=0)batches[j]=null;
        return true;
    }
    private static int liveFee(ServerLevel level, Plan p,Sample sample) {
        int floor=sample.medium()==Medium.ITEM?FoldFuelGraph.floor(sample.key(),0):FoldWorldProfile.orbitFluidPrice(level);
        if(sample.medium()==Medium.FLUID&&floor<=0)return 0;
        long minCost=(long)floor*(sample.medium()==Medium.ITEM?p.units():p.units()/sample.batch());
        return Math.max(p.energy(),(int)Math.min(Integer.MAX_VALUE,minCost));
    }
    boolean addSubstrates(ItemStack stack,int amount){
        if(amount<=0||amount>64-substrates||stack.isEmpty()||stack.hasTag()
          ||!stack.is(FoldEnergy.SUBSTRATE.get())||stack.getCount()<amount)return false;
        stack.shrink(amount);substrates+=amount;return true;
    }
    private static Sample sample(OrbitMachine.ArmState a){return a==null?null:a.ledger().sample();}
    private static boolean sampleAllowed(Sample s){
        if(s==null)return true;
        if(s.medium()==Medium.FLUID)return OrbitMachine.fluidAllowed(OrbitMachine.fluid(s,1));
        // Adapter permits rare backing samples only in advanced mode, not in legacy tick.
        var stack=OrbitMachine.item(s,1);
        return !stack.isEmpty()&&OrbitMachine.programSampleAllowed(stack);
    }
    private static boolean compatible(Batch batch,OrbitMachine.Station station){
        for(int i=0;i<4;i++)if((batch.plan.mask()&(1<<i))!=0){
            var a=station.arms.get(ARMS[i]);
            if(a==null||batch.versions[i]!=a.ledger().port().version())return false;
        }
        return true;
    }

    private void prepareTick(ServerLevel level,OrbitMachine.Station station,long now,OrbitMachine machine){
        lastTick=now;progressedMask=0;tickStocks=null;
        var owner=level.getServer().getPlayerList().getPlayer(station.owner);
        if(owner==null||owner.serverLevel()!=level||!machine.gate(level,new OrbitMachine.PortKey(station,Arm.E)))return;
        Stock[] stocks=new Stock[4];
        for(int i=0;i<4;i++){
            var a=station.arms.get(ARMS[i]);var s=sample(a);int amount=a==null?0:a.ledger().buffer();
            boolean allowed=a!=null&&a.enabled()&&sampleAllowed(s);
            stocks[i]=new Stock(s,amount,allowed);
            if(s!=null&&rules[i].high()<=s.capacity()){
                var r=rules[i].observe(amount,s.batch());
                if(r!=rules[i]){rules[i]=r;machine.setDirty();}
            }
        }
        int available=FoldEnergy.availableAt(level,station.origin,station.owner);
        int reserved=0,protectedMask=0,occupied=0,refills=0,priorityHeld=0;
        for(int i=0;i<4;i++){
            var b=batches[i];if(b==null)continue;
            if(b.progress==0||!compatible(b,station)){batches[i]=null;machine.setDirty();continue;}
            if(b.rare()){
                if(grantSplit(b,stocks))machine.setDirty();
                reserved+=b.plan.substrates();protectedMask|=b.plan.mask();
                if(b.progress%10==0&&FoldWorldProfile.active(level,FoldWorldProfile.PROCESS))
                    for(int j=0;j<4;j++)if(j!=i&&(b.plan.mask()&(1<<j))!=0&&rules[j].guarantee()&&rules[j].replenishing())refills|=1<<j;
            }
            if(b.plan.kind()==Kind.NORMAL&&priority[i]!=0&&batches[OrbitOrders.opposite(i)]==null){
                var input=stocks[i];
                if(input.allowed()&&input.sample()!=null&&input.sample().capacity()-input.amount()>=b.plan.units()
                   &&b.plan.energy()<=available&&rules[i].hasBudget(b.plan.energy())&&liveFee(level,b.plan,input.sample())==b.plan.energy())
                    priorityHeld|=1<<OrbitOrders.opposite(i);
            }
            occupied|=b.plan.mask();
        }
        Rule[] planningRules=rules.clone();
        Stock[] planningStocks=stocks.clone();
        boolean process=FoldWorldProfile.active(level,FoldWorldProfile.PROCESS);
        for(int i=0;i<4;i++){
            boolean refill=(refills&(1<<i))!=0;
            var r=rules[i];
            if(refill)planningRules[i]=new Rule(0,r.budget(),r.low(),r.high(),true,false,true);
            if(((occupied|priorityHeld)&(1<<i))!=0&&!refill || stocks[i].sample()!=null&&
               (r.high()>stocks[i].sample().capacity()||!process&&OrbitOrders.isRare(stocks[i].sample())))
                planningStocks[i]=new Stock(stocks[i].sample(),stocks[i].amount(),false);
        }
        int availableSubstrates=Math.max(0,substrates-reserved);
        // At a batch boundary, let an affordable collective order drain existing ordinary work.
        // Without this, two ordinary arms with offset finish times can block it forever.
        if(process&&availableSubstrates>0&&occupied!=0){
            int draining=0;
            for(var intent:OrbitOrders.select(rules,stocks,availableSubstrates, candidate->{
                int fee=liveFee(level,candidate,stocks[candidate.targetArm()].sample());
                return fee>0&&fee<=available&&rules[candidate.targetArm()].hasBudget(fee);
            }))if(intent.substrates()>0&&(intent.mask()&occupied)!=0&&(intent.mask()&protectedMask)==0)draining|=intent.mask();
            for(int i=0;i<4;i++)if((draining&(1<<i))!=0)
                planningStocks[i]=new Stock(stocks[i].sample(),stocks[i].amount(),false);
        }
        for(var planned:OrbitOrders.select(planningRules,planningStocks,availableSubstrates, candidate->{
            int target=candidate.targetArm();
            int fee=liveFee(level,candidate,stocks[target].sample());
            if(fee<=0||!rules[target].hasBudget(fee)){station.waitPrice|=1<<target;return false;}
            if(available<fee){station.waitPower|=1<<target;return false;}
            return true;
        },priority)){
            int target=planned.targetArm();
            if(batches[target]!=null)continue;
            var p=planned;
            if((refills&(1<<target))!=0){
                if(p.kind()!=Kind.REPLENISH)continue;
                p=new Plan(p.mask(),target,p.units(),p.ticks(),p.energy(),0,Kind.GUARANTEE);
            }
            if((p.mask()&protectedMask)!=0&&p.kind()!=Kind.GUARANTEE)continue;
            int live=liveFee(level,p,stocks[target].sample());
            if(live<=0||!rules[target].hasBudget(live)){station.waitPrice|=1<<target;continue;}

            p=new Plan(p.mask(),target,p.units(),p.ticks(),live,p.substrates(),p.kind());
            long[] versions=new long[4]; Arrays.fill(versions,-1);
            for(int i=0;i<4;i++)if((p.mask()&(1<<i))!=0)versions[i]=station.arms.get(ARMS[i]).ledger().port().version();
            int[] supply={-1,-1,-1,-1};
            batches[target]=new Batch(p,0,versions,supply);machine.setDirty();
        }
        tickStocks=stocks;refillMask=refills;
    }
    int advance(ServerLevel level,OrbitMachine.Station station,long now,int arm,int seatBudget){
        if(!enabled||!station.printed||arm<0||arm>=4||seatBudget<1||now<lastTick
            ||!FoldWorldProfile.active(level,FoldWorldProfile.STRUCTURES))return 0;
        var machine=OrbitMachine.get(level);
        if(now!=lastTick)prepareTick(level,station,now,machine);
        if(tickStocks==null)return 0;
        var b=batches[arm];if(b==null)return 0;
        var p=b.plan;
        if(p.seats()>seatBudget||(progressedMask&p.mask())!=0||
           b.rare()&&(!FoldWorldProfile.active(level,FoldWorldProfile.PROCESS)||(refillMask&p.mask())!=0)||
           !allAvailable(tickStocks,p.mask()))return 0;
        var a=station.arms.get(ARMS[arm]);var ledger=a.ledger();var s=ledger.sample();
        if(s==null||now<=ledger.lastTick()||s.capacity()-ledger.buffer()<p.units()||ledger.completed()==Long.MAX_VALUE)return 0;
        int fee=p.energy();
        if(liveFee(level,p,s)!=fee){station.waitPrice|=1<<arm;return 0;}
        if(!rules[arm].hasBudget(fee)){station.waitPrice|=1<<arm;return 0;}
        if(FoldEnergy.availableAt(level,station.origin,station.owner)<fee){station.waitPower|=1<<arm;return 0;}
        boolean counted=p.kind()!=Kind.REPLENISH&&p.kind()!=Kind.GUARANTEE;
        if(counted&&rules[arm].remaining()<p.units())return 0;
        if(b.progress+1<p.ticks()){
            batches[arm]=b.step();grantSplit(batches[arm],tickStocks);machine.setDirty();
        }else{
            if(substrates<p.substrates()||!compatible(b,station)||!machine.gate(level,new OrbitMachine.PortKey(station,ARMS[arm])))return 0;
            var remaining=rules[arm].settled(p);
            var after=new Ledger(ledger.port(),s,ledger.buffer()+p.units(),0,now,ledger.completed()+1);
            if(!FoldEnergy.tryWork(level,station.origin,station.owner,fee,()->{
                station.arms.put(ARMS[arm],new OrbitMachine.ArmState(after,a.enabled()));
                rules[arm]=remaining;
                if(counted&&priority[arm]>0)priority[arm]=Math.max(0,priority[arm]-p.units());
                if(counted&&remaining.remaining()==0)priority[arm]=0;
                substrates-=p.substrates();batches[arm]=null;machine.setDirty();return true;
            }))return 0;
        }
        progressedMask|=p.mask();
        for(int j=0;j<4;j++)if((p.mask()&(1<<j))!=0)OrbitMachine.recordVisualWork(station,ARMS[j]);
        return p.seats();
    }
    private static boolean allAvailable(Stock[] stocks,int mask){
        for(int i=0;i<4;i++)if((mask&(1<<i))!=0&&!stocks[i].allowed())return false;
        return true;
    }
    CompoundTag save(){
        var n=new CompoundTag(); n.putBoolean("enabled",enabled);n.putInt("substrates",substrates);n.putInt("splitMask",splitMask);n.putIntArray("priority",priority);
        var list=new ListTag();
        for(int i=0;i<4;i++){
            var a=new CompoundTag();var r=rules[i];
            if(previous[i]!=null){
                var last=previous[i];a.putString("lastSample",last.sample());
                a.putInt("lastQuantity",last.rule().remaining());a.putInt("lastBudget",last.rule().budget());
            }
            a.putIntArray("rule",new int[]{r.remaining(),r.budget(),r.low(),r.high(),r.replenishing()?1:0,r.lend()?1:0,r.guarantee()?1:0});
            var b=batches[i];if(b!=null){
                var p=b.plan;
                a.putIntArray("plan",new int[]{p.mask(),p.targetArm(),p.units(),p.ticks(),p.energy(),p.substrates(),p.kind().ordinal(),b.progress});
                a.putLongArray("versions",b.versions);
                a.putIntArray("supply",b.supply);
            }
            list.add(a);
        }
        n.put("arms",list);return n;
    }
    void load(CompoundTag n){
        if(n.isEmpty())return;
        var list=n.getList("arms",Tag.TAG_COMPOUND);int stored=n.getInt("substrates");
        if(list.size()!=4||stored<0||stored>64)throw new IllegalArgumentException("Invalid Orbit program");
        int reserved=0;
        for(int i=0;i<4;i++){
            var a=list.getCompound(i);var r=a.getIntArray("rule");
            if(r.length!=7||r[3]>4000)throw new IllegalArgumentException("Invalid Orbit rule");
            rules[i]=new Rule(r[0],r[1],r[2],r[3],r[4]!=0,r[5]!=0,r[6]!=0);
            previous[i]=null;
            if(a.contains("lastSample")){
                int qty=a.getInt("lastQuantity"),budget=a.getInt("lastBudget");
                if(qty>0&&qty<=32767&&budget>=0&&budget<=1000000)
                    previous[i]=new Previous(a.getString("lastSample"),new Rule(qty,budget,0,0,false,false,false));
            }
            if(!a.contains("plan"))continue;
            var p=a.getIntArray("plan");var v=a.getLongArray("versions");
            if(p.length!=8||v.length!=4||p[1]!=i||p[6]<0||p[6]>=Kind.values().length||p[7]<0||p[7]>=p[3])
                throw new IllegalArgumentException("Invalid Orbit batch");
            var plan=new Plan(p[0],p[1],p[2],p[3],p[4],p[5],Kind.values()[p[6]]);
            int single=1<<i, pair=single|(1<<OrbitOrders.opposite(i));
            boolean shape=switch(plan.kind()){
                case NORMAL,REPLENISH,GUARANTEE->plan.mask()==single&&plan.substrates()==0
                    &&(plan.units()==1||plan.units()==250)&&(plan.ticks()==10||plan.ticks()==20);
                case LEND->plan.mask()==pair&&plan.substrates()==0&&(plan.units()==3||plan.units()==750)
                    &&(plan.ticks()==20||plan.ticks()==40);
                case RESONANCE->plan.mask()==pair&&plan.substrates()==1&&plan.units()==1
                    &&(plan.ticks()==900||plan.ticks()==1200);
                case CONVERGE->plan.mask()==15&&plan.substrates()==2&&plan.units()==1&&plan.ticks()==3600;
            };
            if(!shape)throw new IllegalArgumentException("Invalid Orbit plan shape");
            int[] supply=a.contains("supply")?a.getIntArray("supply"):new int[]{-1,-1,-1,-1};
            if(supply.length!=4)throw new IllegalArgumentException("Invalid Orbit supply allowance");
            for(int q:supply)if(q< -1||q>4000)throw new IllegalArgumentException("Invalid Orbit supply allowance");
            batches[i]=new Batch(plan,p[7],v,supply);reserved+=plan.substrates();
        }
        int nonGuaranteeMask=0;
        for(var batch:batches)if(batch!=null&&batch.plan.kind()!=Kind.GUARANTEE){
            if((nonGuaranteeMask&batch.plan.mask())!=0)throw new IllegalArgumentException("Overlapping Orbit batches");
            nonGuaranteeMask|=batch.plan.mask();
        }
        if(reserved>stored)throw new IllegalArgumentException("Overbooked Orbit substrates");
        var storedPriority=n.getIntArray("priority");
        if(storedPriority.length!=0){
            if(storedPriority.length!=4)throw new IllegalArgumentException("Invalid Orbit priorities");
            for(int i=0;i<4;i++){
                if(storedPriority[i]< -1||storedPriority[i]>rules[i].remaining()||storedPriority[i]!=0&&storedPriority[OrbitOrders.opposite(i)]!=0)
                    throw new IllegalArgumentException("Invalid Orbit priority");
                priority[i]=storedPriority[i];
            }
        }
        splitMask=n.getInt("splitMask");if((splitMask&~15)!=0)throw new IllegalArgumentException("Invalid Orbit supply mode");
        enabled=n.getBoolean("enabled");substrates=stored;
    }
}
