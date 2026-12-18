package dev.voidaperture;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.Random;
import static dev.voidaperture.FoldFuelGraph.*;

public final class FoldFuelGraphCheck {
    private static int checks;
    private static void check(boolean ok) {
        if(!ok)throw new AssertionError("Failed check "+checks);
        checks++;
    }
    private static Entry rule(String id,String type,String out,int count,List<String> in,boolean plain) {
        return new Entry(id,new Recipe(type,out,count,in,plain));
    }
    public static void main(String[] args) {
        var rules=new ArrayList<Entry>();
        rules.add(rule("minecraft:coal","minecraft:crafting_shapeless",COAL,9,List.of(BLOCK),true));
        rules.add(rule("minecraft:coal_block","minecraft:crafting_shaped",BLOCK,1,Collections.nCopies(9,COAL),true));
        for(String type:List.of("blasting","smelting")) for(String ore:List.of(ORE,DEEP_ORE))
            rules.add(rule("minecraft:coal_from_"+type+"_"+ore.split(":")[1],"minecraft:"+type,COAL,1,List.of(ore),true));
        check(reject(rules)==null);
        var rand=new Random(19);
        for(int i=0;i<256;i++){ Collections.shuffle(rules,rand); check(reject(rules)==null); }
        for(int i=0;i<6;i++){
            var a=new ArrayList<>(rules);
            var old=a.remove(i);
            check(reject(a).startsWith("missing:"));
            a.add(old);
            a.add(old); check(old.id().equals(reject(a)));
            a.remove(a.size()-1);a.remove(a.size()-1);
            var r=old.recipe();
            a.add(new Entry(old.id(),new Recipe(r.type(),r.output(),r.count()+1,r.slots(),true)));
            check(old.id().equals(reject(a)));
            a.remove(a.size()-1);
            a.add(new Entry(old.id(),new Recipe(r.type(),r.output(),r.count(),r.slots(),false)));
            check(old.id().equals(reject(a)));
            a.remove(a.size()-1);
            a.add(new Entry(old.id(),new Recipe(r.type(),r.output(),r.count(),List.of("!alternatives"),true)));
            check(old.id().equals(reject(a)));
        }
        for(String x:List.of(COAL,BLOCK,ORE,DEEP_ORE,SUBSTRATE,FUEL)) {
            var a=new ArrayList<>(rules); a.add(rule("user:cheap","minecraft:crafting_shapeless",x,1,List.of("minecraft:dirt"),true));
            check("user:cheap".equals(reject(a)));
        }
        var unrelated=new ArrayList<>(rules);
        unrelated.add(rule("recipe:unrelated","minecraft:smelting","minecraft:iron_ingot",1,List.of("minecraft:raw_iron"),true));
        check(reject(unrelated)==null);
        check(mods(Set.of("minecraft","forge","void_aperture")));
        check(mods(Set.of("minecraft","forge","void_aperture","jei")));
        check(!mods(Set.of("minecraft","forge","void_aperture","jei","unknown")));
        check(!mods(Set.of("forge","void_aperture")));
        check(packs(Set.of("vanilla","mod_resources")));
        check(packs(Set.of("vanilla","mod_resources","mod:forge","mod:void_aperture","mod:jei")));
        check(!packs(Set.of("vanilla","mod_resources","file/coal.zip")));
        check(!packs(Set.of("mod_resources")));
        check(floor(COAL,0)==12&&floor(BLOCK,0)==108&&floor(ORE,0)==48&&floor(DEEP_ORE,0)==48);
        check(floor(BLOCK,21)==189&&floor("minecraft:iron_ingot",32)==0&&floor(null,20)==0);
        check(floor(BLOCK,Integer.MAX_VALUE)==Integer.MAX_VALUE);
        check(minimumChipCostI()==436&&minimumChipCostI()-YIELD==36);
        System.out.println("Fuel conversion graph and conservative tariff logic: "+checks+" checks");
    }
}
