package dev.voidaperture;

import dev.voidaperture.orbit.OrbitPresetSwap;
import dev.voidaperture.orbit.OrbitOrders.Rule;
import dev.voidaperture.orbit.OrbitProduction.*;
import dev.voidaperture.orbit.OrbitShape.Arm;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.ForgeRegistries;

/** Numbered sample layouts; no saved preset itself owns items. */
final class OrbitPresets {
    static final int SLOTS=4;
    record LayoutRule(int low,int high,boolean lend,boolean guarantee) {
        LayoutRule {
            if(low<0||high<0||high>4000||low>4000||high==0&&low!=0||high!=0&&low>=high)
                throw new IllegalArgumentException("invalid preset thresholds");
        }
        static LayoutRule from(Rule rule){return new LayoutRule(rule.low(),rule.high(),rule.lend(),rule.guarantee());}
        Rule merge(Rule live){return new Rule(live.remaining(),live.budget(),low,high,false,lend,guarantee);}
    }
    record Preset(Map<Arm,Sample> samples,Map<Arm,LayoutRule> rules) {
        Preset { samples=Map.copyOf(samples);rules=Map.copyOf(rules); }
    }
    private OrbitPresets(){}
    private static boolean available(ServerLevel l,ServerPlayer p,OrbitMachine.Station s){
        return l.getServer().isSameThread()&&s!=null&&s.printed&&s.owner.equals(p.getUUID())
            &&OrbitMachine.may(l,p,s.origin)&&OrbitMachine.get(l).stations.get(s.origin)==s
            &&OrbitMachine.command(l,s.origin,p.getUUID())!=null;
    }
    static boolean capture(ServerLevel l,ServerPlayer p,OrbitMachine.Station s,Map<Integer,Preset> presets,int slot){
        if(slot<0||slot>=SLOTS||!available(l,p,s))return false;
        var samples=new EnumMap<Arm,Sample>(Arm.class);
        s.arms.forEach((a,x)->{if(x.ledger().sample()!=null)samples.put(a,x.ledger().sample());});
        var rules=new EnumMap<Arm,LayoutRule>(Arm.class);
        s.arms.keySet().forEach(arm->rules.put(arm,LayoutRule.from(s.program.rule(arm))));
        presets.put(slot,new Preset(samples,rules));
        OrbitMachine.get(l).setDirty();
        return true;
    }
    static boolean apply(ServerLevel l,ServerPlayer p,OrbitMachine.Station s,Map<Integer,Preset> presets,int slot,Predicate<Arm> busy,boolean commit){
        if(slot<0||slot>=SLOTS)return false;
        if(!available(l,p,s)||busy==null||s.epoch==Long.MAX_VALUE)return false;
        var selected=presets.get(slot);if(selected==null)return false;
        var d=OrbitMachine.get(l);
        var inv=p.getInventory().items;
        var before=inv.stream().map(ItemStack::copy).toList();
        var slots=new ArrayList<OrbitPresetSwap.Slot>();
        for(int i=0;i<before.size();i++){
            var x=before.get(i);
            if(x.isEmpty()){slots.add(OrbitPresetSwap.Slot.empty());continue;}
            if(x.getCount()>x.getMaxStackSize()||x.getMaxStackSize()>64)return false;
            String key=x.hasTag()||!x.save(new CompoundTag()).getCompound("ForgeCaps").isEmpty()?"opaque-"+i:Objects.toString(ForgeRegistries.ITEMS.getKey(x.getItem()),"opaque-"+i);
            slots.add(new OrbitPresetSwap.Slot(key,x.getCount(),x.getMaxStackSize()));
        }
        var towers=new ArrayList<OrbitPresetSwap.Tower>();
        var desired=new HashMap<Integer,Sample>();
        var replacements=new EnumMap<Arm,OrbitMachine.ArmState>(Arm.class);
        var ruleChanges=new EnumMap<Arm,Rule>(Arm.class);
        for(var arm:Arm.values()){
            var state=s.arms.get(arm);var target=selected.samples.get(arm);
            if(state==null){
                if(target!=null||selected.rules.containsKey(arm))return false;
                towers.add(new OrbitPresetSwap.Tower(null,0,true));continue;
            }
            var ledger=state.ledger();
            boolean changed=!Objects.equals(ledger.sample(),target);
            var live=s.program.rule(arm);var layout=selected.rules.get(arm);
            boolean ruleChanged=layout!=null&&!layout.equals(LayoutRule.from(live));
            if(changed||ruleChanged){
                if(busy.test(arm)||s.program.hasStarted(arm)||live.remaining()>0
                    ||(s.outputMask&(1<<arm.ordinal()))!=0
                    ||!d.gate(l,new OrbitMachine.PortKey(s,arm))||!d.hasBuildRights(l,s,p,arm))return false;
                if(ruleChanged){
                    if(layout.high()>0&&(target==null||layout.high()>target.capacity()))return false;
                    ruleChanges.put(arm,layout.merge(live));
                }else if(live.high()>0&&(target==null||live.high()>target.capacity()))return false;
            }
            if(changed){
                if(state.enabled()||ledger.port().version()==Long.MAX_VALUE)return false;
                if(target!=null&&(target.medium()==Medium.ITEM
                    ?!(s.program.enabled()?OrbitMachine.programSampleAllowed(OrbitMachine.item(target,1)):OrbitMachine.itemAllowed(OrbitMachine.item(target,1)))
                    :!OrbitMachine.fluidAllowed(OrbitMachine.fluid(target,1000))))return false;
                var empty=new Ledger(ledger.port(),null,0,0,ledger.lastTick(),0);
                replacements.put(arm,new OrbitMachine.ArmState(empty.configure(target),false));
            }
            towers.add(new OrbitPresetSwap.Tower(ledger.sample(),ledger.buffer(),false));
            desired.put(arm.ordinal(),target);
        }
        var plan=OrbitPresetSwap.plan(new OrbitPresetSwap.Snapshot(s.epoch,slots,towers),desired);
        if(!plan.ok())return false;
        var after=new ArrayList<ItemStack>();
        for(int i=0;i<inv.size();i++){
            var out=plan.next().inventory().get(i);
            if(!ItemStack.matches(before.get(i),inv.get(i)))return false;
            if(out.equals(slots.get(i))){after.add(before.get(i));continue;}
            if(out.count()==0){after.add(ItemStack.EMPTY);continue;}
            var id=ResourceLocation.tryParse(out.key());
            if(id==null)return false;
            var item=ForgeRegistries.ITEMS.getValue(id);
            if(item==null||item==Items.AIR||!id.equals(ForgeRegistries.ITEMS.getKey(item)))return false;
            var result=new ItemStack(item,out.count());
            if(result.getMaxStackSize()!=out.max())return false;
            after.add(result);
        }
        if(!commit){
            for(var arm:Arm.values()){
                var next=replacements.get(arm);
                if(next==null&&!ruleChanges.containsKey(arm))continue;
                var old=s.arms.get(arm).ledger();
                var target=next==null?old.sample():next.ledger().sample();
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal(arm.name()+"："+
                    (old.sample()==null?"空样本":old.sample().key())+" → "+(target==null?"空样本":target.key())+
                    (next==null?"（仅修改规则）":"；退回产物 "+old.buffer())));
            }
            return true;
        }
        if(replacements.isEmpty()&&ruleChanges.isEmpty())return true;
        if(!available(l,p,s)||s.epoch+(replacements.isEmpty()?0:1)!=plan.next().revision())return false;
        // All configure rejection predicates were checked above; server-thread commit does not yield.
        ruleChanges.forEach(s.program::configure);
        replacements.keySet().forEach(s.program::cancel);
        for(int i=0;i<inv.size();i++)if(!ItemStack.matches(after.get(i),before.get(i)))inv.set(i,after.get(i));
        s.arms.putAll(replacements);s.epoch++;d.dirty=true;d.setDirty();p.getInventory().setChanged();
        return true;
    }
    static CompoundTag save(Map<Integer,Preset> presets){
        var out=new CompoundTag();
        presets.forEach((slot,preset)->{
            var entry=new CompoundTag();
            preset.samples.forEach((arm,sample)->{
                var q=new CompoundTag();
                q.putString("key",sample.key());q.putString("medium",sample.medium().name());q.putInt("cap",sample.stackCap());
                entry.put(arm.name(),q);
            });
            var rules=new CompoundTag();
            preset.rules.forEach((arm,r)->rules.putIntArray(arm.name(),new int[]{r.low(),r.high(),r.lend()?1:0,r.guarantee()?1:0}));
            entry.put("rules",rules);
            out.put(Integer.toString(slot),entry);
        });
        return out;
    }
    static void load(Map<Integer,Preset> into,CompoundTag tag){
        into.clear();
        for(int slot=0;slot<SLOTS;slot++){
            String name=Integer.toString(slot);if(!tag.contains(name,Tag.TAG_COMPOUND))continue;
            var entry=tag.getCompound(name);
            var samples=new EnumMap<Arm,Sample>(Arm.class);
            try{
                for(var arm:Arm.values())if(entry.contains(arm.name())){
                    if(!entry.contains(arm.name(),Tag.TAG_COMPOUND))throw new IllegalArgumentException("malformed preset");
                    var q=entry.getCompound(arm.name());
                    samples.put(arm,new Sample(Medium.valueOf(q.getString("medium")),q.getString("key"),q.getInt("cap")));
                }
                var rules=new EnumMap<Arm,LayoutRule>(Arm.class);
                if(entry.contains("rules")){
                    if(!entry.contains("rules",Tag.TAG_COMPOUND))throw new IllegalArgumentException("malformed rules");
                    var map=entry.getCompound("rules");
                    for(var arm:Arm.values())if(map.contains(arm.name())){
                        int[] r=map.getIntArray(arm.name());
                        if(r.length!=4||r[2]<0||r[2]>1||r[3]<0||r[3]>1)throw new IllegalArgumentException("malformed rule");
                        rules.put(arm,new LayoutRule(r[0],r[1],r[2]!=0,r[3]!=0));
                    }
                }
                into.put(slot,new Preset(samples,rules));
            }catch(IllegalArgumentException ignored){/* Discard malformed optional layout, never the production ledger. */}
        }
    }
}
