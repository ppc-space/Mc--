package dev.voidaperture.orbit;

import java.util.*;

/** Pure preflight. Apply only on the server thread after rechecking the original snapshot. */
public final class OrbitPresetSwap {
    private OrbitPresetSwap() {}
    private static final String BUCKET = "minecraft:bucket";
    public enum Error { INVALID, BLOCKED, PARTIAL_FLUID, MISSING_SAMPLE, NO_SPACE, NONE }
    public record Slot(String key, int count, int max) {
        public Slot {
            Objects.requireNonNull(key);
            if(max<1||max>64||count<0||count>max||key.isEmpty()!=(count==0))
                throw new IllegalArgumentException("invalid stack");
        }
        public static Slot empty(){return new Slot("",0,64);}
    }
    public record Tower(OrbitProduction.Sample sample,int buffer,boolean blocked) {
        public Tower {
            if(buffer<0||sample==null&&buffer!=0||sample!=null&&buffer>sample.capacity())
                throw new IllegalArgumentException("invalid buffer");
        }
    }
    public record Snapshot(long revision,List<Slot> inventory,List<Tower> towers) {
        public Snapshot {
            inventory=List.copyOf(inventory);
            towers=List.copyOf(towers);
            if(revision<0||towers.size()!=4)throw new IllegalArgumentException("invalid station snapshot");
        }
    }
    public record Result(Snapshot next,Error error){public boolean ok(){return error==Error.NONE;}}

    /** A missing map key means keep that tower; a null value means remove its sample. */
    public static Result plan(Snapshot base,Map<Integer,OrbitProduction.Sample> desired) {
        var slots=new ArrayList<>(base.inventory);
        var towers=new ArrayList<>(base.towers);
        var deliveries=new ArrayList<Slot>();
        if(base.revision==Long.MAX_VALUE)return new Result(base,Error.INVALID);
        for(Integer arm:desired.keySet())
            if(arm==null||arm<0||arm>=4)return new Result(base,Error.INVALID);
        boolean changed=false;
        for(int arm=0;arm<4;arm++){
            if(!desired.containsKey(arm))continue;
            var old=base.towers.get(arm);
            var next=desired.get(arm);
            if(Objects.equals(old.sample,next))continue;
            changed=true;
            if(old.blocked)return new Result(base,Error.BLOCKED);
            if(!supported(old.sample)||!supported(next))return new Result(base,Error.INVALID);
            if(old.sample!=null){
                if(isFluid(old.sample)){
                    if(old.buffer%OrbitProduction.BUCKET!=0)return new Result(base,Error.PARTIAL_FLUID);
                    int buckets=1+old.buffer/OrbitProduction.BUCKET;
                    if(!take(slots,BUCKET,buckets))return new Result(base,Error.MISSING_SAMPLE);
                    for(int i=0;i<buckets;i++)deliveries.add(new Slot(key(old.sample),1,1));
                }else{
                    int count=old.buffer+1,cap=old.sample.stackCap();
                    for(;count>0;count-=cap)deliveries.add(new Slot(key(old.sample),Math.min(count,cap),cap));
                }
            }
            // Only materials present in the original inventory may supply new sample slots.
            if(next!=null){
                if(!take(slots,key(next),1))return new Result(base,Error.MISSING_SAMPLE);
                if(isFluid(next))deliveries.add(new Slot(BUCKET,1,16));
            }
            towers.set(arm,new Tower(next,0,false));
        }
        for(var item:deliveries)if(!give(slots,item))return new Result(base,Error.NO_SPACE);
        return new Result(changed?new Snapshot(base.revision+1,slots,towers):base,Error.NONE);
    }
    private static boolean isFluid(OrbitProduction.Sample s){return s.medium()==OrbitProduction.Medium.FLUID;}
    private static boolean supported(OrbitProduction.Sample s){
        return s==null||!isFluid(s)||s.key().equals("minecraft:water")||s.key().equals("minecraft:lava");
    }
    private static String key(OrbitProduction.Sample s){return isFluid(s)?s.key()+"_bucket":s.key();}
    private static boolean take(List<Slot> slots,String key,int n){
        for(int i=0;i<slots.size()&&n>0;i++){
            var s=slots.get(i);if(!s.key.equals(key))continue;
            int k=Math.min(s.count,n);n-=k;
            slots.set(i,k==s.count?Slot.empty():new Slot(key,s.count-k,s.max));
        }
        return n==0;
    }
    private static boolean give(List<Slot> slots,Slot item){
        int n=item.count;
        for(int i=0;i<slots.size()&&n>0;i++){
            var s=slots.get(i);if(!s.key.equals(item.key)||s.max!=item.max)continue;
            int k=Math.min(s.max-s.count,n);n-=k;
            slots.set(i,new Slot(s.key,s.count+k,s.max));
        }
        for(int i=0;i<slots.size()&&n>0;i++){
            if(slots.get(i).count!=0)continue;
            int k=Math.min(item.max,n);n-=k;
            slots.set(i,new Slot(item.key,k,item.max));
        }
        return n==0;
    }
}
