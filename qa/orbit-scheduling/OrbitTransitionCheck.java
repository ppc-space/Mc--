import dev.voidaperture.orbit.OrbitPresetSwap;
import dev.voidaperture.orbit.OrbitPresetSwap.*;
import dev.voidaperture.orbit.OrbitPresetSwap.Error;
import dev.voidaperture.orbit.OrbitRelocation;
import dev.voidaperture.orbit.OrbitProduction.*;
import java.util.*;

public class OrbitTransitionCheck {
    private static int checks;
    private static void check(boolean ok,String message) {
        checks++;
        if(!ok)throw new AssertionError(message);
    }
    private static Sample item(String id){return new Sample(Medium.ITEM,"minecraft:"+id,64);}
    private static Sample fluid(String id){return new Sample(Medium.FLUID,"minecraft:"+id,1);}
    private static Slot slot(String id,int count,int max){return new Slot("minecraft:"+id,count,max);}
    private static Snapshot station(List<Slot> inv,Tower first,Tower second) {
        return new Snapshot(7,inv,List.of(first,second,new Tower(null,0,false),new Tower(null,0,false)));
    }
    private static void reject(Snapshot base,Map<Integer,Sample> change,Error expect) {
        var result=OrbitPresetSwap.plan(base,change);
        check(!result.ok()&&result.error()==expect&&result.next()==base,"rollback on "+expect+": "+result);
    }
    public static void main(String[] args) {
        var iron=item("iron_ingot");var copper=item("copper_ingot");var gold=item("gold_ingot");
        var before=station(List.of(slot("copper_ingot",1,64),slot("gold_ingot",1,64)),
            new Tower(iron,4,false),new Tower(copper,3,false));
        var changed=Map.of(0,copper,1,gold);
        var proposed=OrbitPresetSwap.plan(before,changed);
        check(proposed.ok()&&proposed.next().revision()==8,"whole preset advances once");
        check(proposed.next().inventory().equals(List.of(slot("iron_ingot",5,64),slot("copper_ingot",4,64))),"returns only existing samples and products");
        check(proposed.next().towers().get(0).equals(new Tower(copper,0,false))
            &&proposed.next().towers().get(1).equals(new Tower(gold,0,false)),"consumes one new physical sample per tower");
        check(before.inventory().get(0).equals(slot("copper_ingot",1,64))&&before.towers().get(0).buffer()==4,"old snapshot immutable");
        check(OrbitPresetSwap.plan(before,Map.of(0,iron)).next()==before,"no-op does not change revision");
        reject(before,Map.of(0,copper,1,item("diamond")),Error.MISSING_SAMPLE);
        reject(station(List.of(slot("copper_ingot",2,64)),new Tower(iron,4,false),new Tower(null,0,false)),
            Map.of(0,copper),Error.NO_SPACE);
        reject(station(before.inventory(),before.towers().get(0),new Tower(copper,3,true)),changed,Error.BLOCKED);
        reject(station(List.of(slot("bucket",2,16)),new Tower(fluid("water"),999,false),new Tower(null,0,false)),
            Map.of(0,iron),Error.PARTIAL_FLUID);
        var water=station(List.of(slot("bucket",2,16),slot("iron_ingot",1,64)),
            new Tower(fluid("water"),1000,false),new Tower(null,0,false));
        var buckets=OrbitPresetSwap.plan(water,Map.of(0,iron));
        check(buckets.ok()&&buckets.next().inventory().equals(List.of(slot("water_bucket",1,1),slot("water_bucket",1,1))),
            "returns precisely water sample + whole stored bucket");
        var world=new UUID(1,1); var owner=new UUID(2,2);var station=new UUID(3,3);
        var other=new UUID(4,4);var nonce=new UUID(5,5);var nextNonce=new UUID(6,6);
        var here=new OrbitRelocation.Site("minecraft:overworld",11L);
        var there=new OrbitRelocation.Site("minecraft:the_nether",11L);
        var active=OrbitRelocation.initial(world,owner,station,here);
        check(active.seal(other,here,nonce,true)==active,"non-owner cannot seal");
        check(active.seal(owner,there,nonce,true)==active,"wrong dimension cannot seal at same position");
        check(active.seal(owner,here,nonce,false)==active,"buffered/active station cannot seal");
        var sealed=active.seal(owner,here,nonce,true);var token=sealed.token();
        check(sealed.active()==null&&token!=null&&token.generation()==1,"seal deactivates old site");
        check(sealed.redeem(other,owner,token,there,true)==sealed,"wrong world");
        check(sealed.redeem(world,other,token,there,true)==sealed,"non-owner");
        check(sealed.redeem(world,owner,token,there,false)==sealed,"incomplete destination");
        var moved=sealed.redeem(world,owner,token,there,true);
        check(there.equals(moved.active())&&moved.token()==null,"destination only");
        check(moved.redeem(world,owner,token,here,true)==moved,"duplicate copy cannot redeem");
        var sealedAgain=moved.seal(owner,there,nextNonce,true);
        check(sealedAgain.token().generation()==2&&sealedAgain.redeem(world,owner,token,here,true)==sealedAgain,"old generation remains invalid");
        System.out.println("Preset and relocation checks: "+checks);
    }
}
