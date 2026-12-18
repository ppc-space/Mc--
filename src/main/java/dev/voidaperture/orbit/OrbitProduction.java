package dev.voidaperture.orbit;

import java.util.Objects;
import java.util.UUID;

/** One authoritative server-side state per arm. The machine adapter must store both sample and buffer
 * in the same dirty SavedData transaction instead of mirroring them into a block entity. */
public final class OrbitProduction {
    private OrbitProduction(){}
    public static final int PERIOD=10, FLUID_BUFFER=4000, FLUID_BATCH=250, BUCKET=1000, ITEM_SLOTS=9;
    public enum Medium { ITEM, FLUID }
    public enum Gate { READY, UNFORMED, UNLOADED, UNAUTHORIZED, SAMPLE_INVALID, PAUSED, WAITING_BUDGET }
    public enum State { PRODUCED, ADVANCED, DUPLICATE, BLOCKED, FULL, NO_SAMPLE, INVALID_TIME }
    /** Registry ID + ordinary stack cap. Caller must vet the real backing sample and reject virtual,
     * special, non-stack-equivalent or unverified resources before constructing this descriptor. */
    public record Sample(Medium medium,String key,int stackCap) {
        public Sample {
            Objects.requireNonNull(medium);
            if(key==null||!key.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")||stackCap<1
                ||(medium==Medium.ITEM&&stackCap>64)||(medium==Medium.FLUID&&stackCap!=1))
                throw new IllegalArgumentException("invalid orbit sample");
        }
        public int capacity(){return medium==Medium.FLUID?FLUID_BUFFER:ITEM_SLOTS*stackCap;}
        public int batch(){return medium==Medium.FLUID?FLUID_BATCH:1;}
        public int backingUnits(){return medium==Medium.FLUID?BUCKET:1;}
    }
    public record Identity(UUID structure,OrbitShape.Arm arm,long version) {
        public Identity {if(structure==null||arm==null||version<0)throw new IllegalArgumentException();}
    }
    public record Job(Identity port,long order){}
    /** Persist as a whole. The last logical tick is monotonic world game-time, not wall time. */
    public record Ledger(Identity port,Sample sample,int buffer,int progress,long lastTick,long completed) {
        public Ledger {
            Objects.requireNonNull(port);
            if(buffer<0||progress<0||progress>=PERIOD||lastTick< -1||completed<0
                ||(sample==null&&(buffer!=0||progress!=0))
                ||(sample!=null&&buffer>sample.capacity()))
                throw new IllegalArgumentException("invalid orbit ledger");
        }
        public static Ledger fresh(Identity identity){return new Ledger(identity,null,0,0,-1,0);}
        /** Call only after exchanging an authenticated backing sample atomically. No mixing. */
        public Ledger configure(Sample next){
            if(buffer!=0||progress!=0||port.version==Long.MAX_VALUE)throw new IllegalStateException();
            return new Ledger(new Identity(port.structure,port.arm,port.version+1),next,0,0,lastTick,0);
        }
        /** Refuse until finished goods are removed. Commit next and delivery of the real backing
         * sample together; the returned descriptor is not an authorization to mint a fresh sample. */
        public Release retireSample(Identity expected,Gate access) {
            if(!port.equals(expected)||access!=Gate.READY||buffer!=0||sample==null||port.version==Long.MAX_VALUE)
                return new Release(this,null,0);
            var freshPort=new Identity(port.structure,port.arm,port.version+1);
            return new Release(new Ledger(freshPort,null,0,0,lastTick,0),sample,sample.backingUnits());
        }
        /** Withdraw once through an authorized face / player; a stale port cannot read this budget. */
        public Take withdraw(Identity expected,Gate access,int requested,boolean wholeBucket) {
            if(!port.equals(expected)||access!=Gate.READY||sample==null||requested<=0
                ||(wholeBucket&&(sample.medium!=Medium.FLUID||requested!=BUCKET||buffer<BUCKET)))
                return new Take(this,0);
            int accepted=Math.min(requested,buffer);
            return new Take(new Ledger(port,sample,buffer-accepted,progress,lastTick,completed),accepted);
        }
        public Advance tick(Identity expected,Gate gate,long gameTime) {
            if(!port.equals(expected)) return new Advance(this,State.BLOCKED,null,0);
            if(gameTime<0||gameTime<lastTick) return new Advance(this,State.INVALID_TIME,null,0);
            if(gameTime==lastTick) return new Advance(this,State.DUPLICATE,null,0);
            Ledger next=new Ledger(port,sample,buffer,progress,gameTime,completed);
            if(gate!=Gate.READY) return new Advance(next,State.BLOCKED,null,0);
            if(sample==null) return new Advance(next,State.NO_SAMPLE,null,0);
            if(sample.capacity()-buffer<sample.batch())return new Advance(next,State.FULL,null,0);
            if(progress+1<PERIOD)
                return new Advance(new Ledger(port,sample,buffer,progress+1,gameTime,completed),State.ADVANCED,null,0);
            if(completed==Long.MAX_VALUE)return new Advance(next,State.BLOCKED,null,0);
            return new Advance(new Ledger(port,sample,buffer+sample.batch(),0,gameTime,completed+1),
                State.PRODUCED,new Job(port,completed+1),sample.batch());
        }
    }
    public record Advance(Ledger next,State state,Job committed,int added){}
    public record Take(Ledger next,int removed){}
    public record Release(Ledger next,Sample backing,int units){}
}
