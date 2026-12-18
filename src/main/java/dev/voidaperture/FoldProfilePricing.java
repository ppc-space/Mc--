package dev.voidaperture;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Set;

/** Pure checked schema and migration decisions: never inspects or mutates a world. */
final class FoldProfilePricing {
    static final int DEFAULT_PRICE=30, MAX_PRICE=800, FLAG_MASK=31;
    private static final Set<String> KEYS=Set.of("version","mode","flags","orbitFluidBatch");
    enum Mode { FORMAL,LEGACY,TRIAL }
    enum Origin { PROVED_FRESH,EXISTING_OR_AMBIGUOUS }
    enum Action { KEEP, ADD_MISSING_PRICE, INITIALIZE_FORMAL, KEEP_LEGACY, PROTECTED }
    record Profile(Mode mode,int flags,int price) {
        Profile {
            if (mode==null || (flags&~FLAG_MASK)!=0 || price<0 || price>MAX_PRICE)
                throw new IllegalArgumentException("invalid profile field");
        }
    }
    record Decision(Action action,Profile profile) {}
    private FoldProfilePricing() {}
    static Decision decide(byte[] raw,boolean knownFile,Origin origin,int formalFlags) {
        if(knownFile || raw!=null){
            try { return decode(raw); }
            catch(IllegalArgumentException invalid){ return new Decision(Action.PROTECTED,null); }
        }
        return origin==Origin.PROVED_FRESH ? formal(formalFlags,DEFAULT_PRICE) : new Decision(Action.KEEP_LEGACY,null);
    }
    static Decision decideInstalled(byte[] raw,boolean knownFile,boolean sealed,boolean validSeal){
        if(sealed&&(!knownFile||!validSeal)) return new Decision(Action.PROTECTED,null);
        return decide(raw,knownFile,Origin.EXISTING_OR_AMBIGUOUS,0);
    }
    static Decision explicitUpgrade(Decision existing,boolean confirmed,int formalFlags) {
        if(!confirmed || existing==null || existing.action()==Action.PROTECTED)return existing;
        if(existing.action()==Action.KEEP_LEGACY)return formal(formalFlags,DEFAULT_PRICE);
        var p=existing.profile();
        return p!=null&&p.mode()==Mode.LEGACY?formal(formalFlags,p.price()):existing;
    }
    private static Decision formal(int flags,int price){
        return new Decision(Action.INITIALIZE_FORMAL,new Profile(Mode.FORMAL,flags,price));
    }
    private static Decision decode(byte[] raw) {
        if (raw==null || raw.length==0 || raw.length>4096) throw new IllegalArgumentException("invalid profile length");
        final String text;
        try { text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString(); }
        catch(CharacterCodingException invalid){ throw new IllegalArgumentException("invalid UTF-8",invalid); }
        var map=new HashMap<String,String>();
        for(String line:text.split("\\R")){
            String t=line.strip();
            if(t.isEmpty()||t.startsWith("#")||t.startsWith("!"))continue;
            int sep=t.indexOf('=');
            if(sep<1||sep==t.length()-1)throw new IllegalArgumentException("invalid profile entry");
            var k=t.substring(0,sep).strip();
            if(!KEYS.contains(k)||map.putIfAbsent(k,t.substring(sep+1).strip())!=null)
                throw new IllegalArgumentException("unknown/repeated entry");
        }
        if(!"1".equals(map.get("version")))throw new IllegalArgumentException("unrecognized version");
        var mode=switch(map.getOrDefault("mode","")){
            case "formal"->Mode.FORMAL;case "legacy"->Mode.LEGACY;case "trial"->Mode.TRIAL;
            default->throw new IllegalArgumentException("unrecognized mode");
        };
        boolean missing=!map.containsKey("orbitFluidBatch");
        return new Decision(missing?Action.ADD_MISSING_PRICE:Action.KEEP,
                new Profile(mode,natural(map.get("flags"),FLAG_MASK),
                        missing?DEFAULT_PRICE:natural(map.get("orbitFluidBatch"),MAX_PRICE)));
    }
    private static int natural(String token,int max) {
        if(token==null || !token.matches("0|[1-9][0-9]{0,2}"))throw new IllegalArgumentException("invalid number");
        int n=Integer.parseInt(token);
        if(n>max)throw new IllegalArgumentException("number out of range");
        return n;
    }
    static byte[] encode(Profile p) {
        return ("version=1\nmode="+p.mode().name().toLowerCase(Locale.ROOT)+"\nflags="+p.flags()+
                "\norbitFluidBatch="+p.price()+"\n").getBytes(StandardCharsets.UTF_8);
    }
    static boolean mayCommitFluid(int price,int energy,int roomMb) {
        return price>0 && price<=MAX_PRICE && energy>=price && roomMb>=250;
    }
}
