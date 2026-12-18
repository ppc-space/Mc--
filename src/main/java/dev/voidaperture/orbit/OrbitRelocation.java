package dev.voidaperture.orbit;

import java.util.Objects;
import java.util.UUID;

/** Immutable world-owned authorization. Persist by station UUID; the item carries only a hint. */
public record OrbitRelocation(UUID world,UUID owner,UUID station,long generation,Site active,UUID nonce) {
    public record Site(String dimension,long packedPos) {
        public Site {if(dimension==null||dimension.isBlank())throw new IllegalArgumentException("dimension");}
    }
    public record Token(UUID world,UUID owner,UUID station,long generation,UUID nonce) {}
    public OrbitRelocation {
        Objects.requireNonNull(world);Objects.requireNonNull(owner);Objects.requireNonNull(station);
        if(generation<0||(active==null)==(nonce==null))throw new IllegalArgumentException("invalid authorization state");
    }
    public static OrbitRelocation initial(UUID world,UUID owner,UUID station,Site site){
        return new OrbitRelocation(world,owner,station,0,Objects.requireNonNull(site),null);
    }
    public OrbitRelocation seal(UUID actor,Site origin,UUID freshNonce,boolean drainedAndQuiescent){
        if(!owner.equals(actor)||active==null||!active.equals(origin)||freshNonce==null
            ||generation==Long.MAX_VALUE||!drainedAndQuiescent)return this;
        return new OrbitRelocation(world,owner,station,generation+1,null,freshNonce);
    }
    public Token token(){return nonce==null?null:new Token(world,owner,station,generation,nonce);}
    /** Caller checks world, ownership, assembly and conflicting claims, then compare-and-replaces the authoritative record. */
    public OrbitRelocation redeem(UUID inWorld,UUID actor,Token token,Site target,boolean siteReady){
        if(!siteReady||target==null||!world.equals(inWorld)||!owner.equals(actor)
            ||nonce==null||!token().equals(token))return this;
        return new OrbitRelocation(world,owner,station,generation,target,null);
    }
}
