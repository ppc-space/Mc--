import dev.voidaperture.orbit.OrbitSeatRotation;
import dev.voidaperture.orbit.OrbitProduction.*;
import dev.voidaperture.orbit.OrbitShape.Arm;
import java.util.*;
import java.util.function.BiPredicate;

/** Standalone test of the same scheduler used by the server tick; no Minecraft world or Forge dependencies. */
public final class OrbitSeatRotationCheck {
    interface Runner { void run(BiPredicate<String,Integer> attempt); }
    record Slot(String station,int arm) {}
    record Round(Set<Slot> visited, Set<Slot> advanced) {}
    static int checks;
    static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
    static Round tick(Runner schedule, List<String> live, BiPredicate<String,Integer> ready){
        Set<Slot> seen=new HashSet<>(), wins=new HashSet<>();
        schedule.run((station,arm)->{
            check(live.contains(station),"stale or unknown station "+station);
            check(arm>=0&&arm<4,"not a cardinal arm "+arm);
            Slot slot=new Slot(station,arm);
            check(seen.add(slot),"retried a slot this tick: "+slot);
            if(!ready.test(station,arm))return false;
            check(wins.add(slot),"duplicate progression");
            check(wins.size()<=4,"more than four successful advances in one tick");
            return true;
        });
        return new Round(seen,wins);
    }
    static int roundSize(int n){return (n+3)/4;}
    static List<String> stations(int n){var s=new ArrayList<String>();for(int i=0;i<n;i++)s.add("station-"+i);return List.copyOf(s);}
    static void balanced(Collection<Integer> counts,String label){check(!counts.isEmpty()&&Collections.max(counts)-Collections.min(counts)<=1,label+": "+counts);}
    static void boundedLiveness(int n){
        var roster=stations(roundSize(n));
        var rot=new OrbitSeatRotation<String,String>();
        rot.setRoster(roster,s->"owner");
        Map<Slot,Integer> count=new HashMap<>();
        for(int i=0;i<n;i++)count.put(new Slot(roster.get(i/4),i%4),0);
        for(int t=0;t<60;t++){
            var r=tick(f->rot.run((s,a)->f.test(s,a)),roster,(s,a)->count.containsKey(new Slot(s,a)));
            check(r.advanced.size()==Math.min(4,n),"idle even though a runnable arm exists, n="+n);
            for(var slot:r.advanced)count.merge(slot,1,Integer::sum);
        }
        for(var wins:count.values())check(wins>0,"permanent starvation, n="+n);
        if(n%4==0&&n>0)balanced(count.values(),"same owner, equally sized stations");
    }
    static void unequalOwners(){
        var roster=List.of("A-1","A-2","A-3","B-1");
        var rot=new OrbitSeatRotation<String,String>();
        rot.setRoster(roster,s->s.substring(0,1));
        Map<String,Integer> byOwner=new HashMap<>(),byStation=new HashMap<>();
        Map<String,int[]> byArm=new HashMap<>();
        for(String s:roster)byArm.put(s,new int[4]);
        for(int i=0;i<120;i++){
            var r=tick(f->rot.run((s,a)->f.test(s,a)),roster,(s,a)->true);
            check(r.advanced.size()==4,"all healthy, underutilised");
            for(var k:r.advanced){
                byOwner.merge(k.station.substring(0,1),1,Integer::sum);
                byStation.merge(k.station,1,Integer::sum);byArm.get(k.station)[k.arm]++;
            }
        }
        check(byOwner.getOrDefault("A",0)==240&&byOwner.getOrDefault("B",0)==240,"owner fairness: "+byOwner);
        balanced(List.of(byStation.get("A-1"),byStation.get("A-2"),byStation.get("A-3")),"station fairness");
        for(var e:byArm.entrySet())balanced(Arrays.stream(e.getValue()).boxed().toList(),"arm fairness "+e.getKey());
    }
    static void gatesAndRosterChanges(){
        var rot=new OrbitSeatRotation<String,String>();
        List<String> full=List.of("A-1","A-2","B-1");
        rot.setRoster(full,s->s.substring(0,1));
        for(int i=0;i<6;i++)check(tick(f->rot.run((s,a)->f.test(s,a)),full,(s,a)->false).advanced.isEmpty(),"blocked arms advanced");
        var single=tick(f->rot.run((s,a)->f.test(s,a)),full,(s,a)->s.equals("B-1")&&a==3);
        check(single.advanced.equals(Set.of(new Slot("B-1",3))),"failed arms consumed seats");
        for(int t=0;t<6;t++){
            var recovered=tick(f->rot.run((s,a)->f.test(s,a)),full,(s,a)->s.equals("B-1")||a==0);
            check(recovered.advanced.size()==4,"budget stranded instead of lending idle capacity");
        }
        var small=List.of("B-1");
        rot.setRoster(small,s->"B");
        var after=tick(f->rot.run((s,a)->f.test(s,a)),small,(s,a)->true);
        check(after.advanced.size()==4,"removed stations prevented survivors from working");
        rot.setRoster(List.of(),s->"unused");
        check(tick(f->rot.run((s,a)->f.test(s,a)),List.of(),(s,a)->true).visited.isEmpty(),"empty roster retained old stations");
        var added=List.of("A-4","B-1");
        rot.setRoster(added,s->s.substring(0,1));
        Set<Slot> wins=new HashSet<>();
        for(int t=0;t<8;t++)wins.addAll(tick(f->rot.run((s,a)->f.test(s,a)),added,(s,a)->true).advanced);
        check(wins.size()==8,"some re-registered stations never resumed");
    }
    static void schedulerPlusLedger(){
        // Both classes are production code. Only the two stations, ownership and gate inputs are fixtures.
        var roster=List.of("A","B"); var rot=new OrbitSeatRotation<String,String>();
        rot.setRoster(roster,k->k);
        var ledgers=new HashMap<Slot,Ledger>();
        for(int i=0;i<roster.size();i++)for(int arm=0;arm<4;arm++){
            var sample=arm%2==0?new Sample(Medium.ITEM,"minecraft:stone",64):new Sample(Medium.FLUID,"minecraft:water",1);
            var id=new Identity(new UUID(0,i+1),Arm.values()[arm],0);
            ledgers.put(new Slot(roster.get(i),arm),Ledger.fresh(id).configure(sample));
        }
        for(long tick=0;tick<80;tick++){
            final long now=tick;
            var round=tick(f->rot.run((s,a)->f.test(s,a)),roster,(station,arm)->{
                Slot key=new Slot(station,arm); var current=ledgers.get(key);
                var update=current.tick(current.port(),Gate.READY,now);
                boolean advanced=update.state()==State.ADVANCED||update.state()==State.PRODUCED;
                if(advanced)ledgers.put(key,update.next());
                return advanced;
            });
            check(round.advanced.size()==4,"four valid ledgers should progress");
        }
        for(var l:ledgers.values()){
            check(l.completed()==4&&l.progress()==0&&l.buffer()==4*l.sample().batch(),
                "each of eight arms gets 40 advances, four batches: "+l.port());
        }
    }
    static void weightedGroups(){
        var rot=new OrbitSeatRotation<String,String>();
        rot.setRoster(List.of("ordinary","pair","merge"),key->key);
        var wins=new HashMap<String,Integer>();
        int lastMerge=-1;
        for(int tick=0;tick<120;tick++){
            int[] spent={0};
            var seen=new HashSet<Slot>();
            boolean mergeReady=tick<40||tick>=80;
            int before=wins.getOrDefault("merge",0);
            rot.runGroups((station,arm,available)->{
                check(seen.add(new Slot(station,arm)),"group retried in same tick");
                check(available==4-spent[0],"partial/group seat budget mismatch");
                int seats=switch(station){
                    case "merge"->mergeReady&&arm==0?4:0;
                    case "pair"->arm==2?2:0;
                    default->1;
                };
                if(seats==0||available<seats)return 0;
                spent[0]+=seats;wins.merge(station,1,Integer::sum);
                return seats;
            });
            check(spent[0]==4,"ordinary ready, no idle budget");
            if(!mergeReady){check(wins.getOrDefault("merge",0)==before,"unready merge consumed seats");lastMerge=-1;}
            else if(wins.getOrDefault("merge",0)>before){check(lastMerge==-1||tick-lastMerge<=6,"merge starved");lastMerge=tick;}
        }
        check(wins.getOrDefault("merge",0)>9&&wins.getOrDefault("pair",0)>9&&wins.getOrDefault("ordinary",0)>9,"group starvation: "+wins);
        try{rot.runGroups((station,arm,available)->available+1);throw new AssertionError("over-budget claim accepted");}
        catch(IllegalStateException expected){check(true,"oversized claim rejected");}
    }
    public static void main(String[] args){
        for(int n:new int[]{0,1,4,5,8,12})boundedLiveness(n);
        unequalOwners();gatesAndRosterChanges();schedulerPlusLedger();weightedGroups();
        System.out.println("PASS orbit seat rotation: "+checks+" assertions; four-slot budget, owner/station/arm fairness, blocked work and roster changes");
    }
}
