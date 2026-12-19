package dev.voidaperture;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Coal-equivalent floor and vanilla recipe graph. The metered assembly step is audited in FoldFuelPolicy. */
final class FoldFuelGraph {
    private FoldFuelGraph() {}
    static final String COAL="minecraft:coal", BLOCK="minecraft:coal_block", ORE="minecraft:coal_ore",
            DEEP_ORE="minecraft:deepslate_coal_ore", SUBSTRATE="void_aperture:conditioned_substrate",
            FUEL="void_aperture:fold_fuel_chip";
    static final int COAL_FLOOR=12, COAL_BLOCKS_PER_CHIP=2, SUBSTRATE_COST_I=100, CHIP_ENERGY=120, YIELD=400;
    private static final Set<String> BASE_MODS=Set.of("minecraft","forge","void_aperture");
    private static final Set<String> MODS=Set.of("minecraft","forge","void_aperture","jei");
    private static final Set<String> PACKS=Set.of("vanilla","mod_resources","mod:forge","mod:void_aperture","mod:jei");
    record Recipe(String type,String output,int count,List<String> slots,boolean plain) {}
    record Entry(String id,Recipe recipe) {}
    private static final Map<String,Recipe> REVIEWED=Map.of(
            "minecraft:coal", new Recipe("minecraft:crafting_shapeless",COAL,9,List.of(BLOCK),true),
            "minecraft:coal_block",new Recipe("minecraft:crafting_shaped",BLOCK,1,Collections.nCopies(9,COAL),true),
            "minecraft:coal_from_blasting_coal_ore",cooking("blasting",ORE),
            "minecraft:coal_from_blasting_deepslate_coal_ore",cooking("blasting",DEEP_ORE),
            "minecraft:coal_from_smelting_coal_ore",cooking("smelting",ORE),
            "minecraft:coal_from_smelting_deepslate_coal_ore",cooking("smelting",DEEP_ORE));
    private static Recipe cooking(String type,String input) {
        return new Recipe("minecraft:"+type,COAL,1,List.of(input),true);
    }
    static boolean packs(Set<String> active) { return active.contains("vanilla") && PACKS.containsAll(active); }
    static boolean mods(Set<String> active) { return active.containsAll(BASE_MODS) && MODS.containsAll(active); }
    static boolean watched(String item) {
        return item!=null && (SUBSTRATE.equals(item) || FUEL.equals(item) || units(item)>0);
    }
    static int units(String item) {
        if(item==null)return 0;
        return switch(item){case COAL->1;case BLOCK->9;case ORE,DEEP_ORE->4;default->0;};
    }
    static int floor(String item,int assessed){
        long n=(long)units(item)*Math.max(COAL_FLOOR,assessed);
        return (int)Math.min(Integer.MAX_VALUE,n);
    }
    /** All watched output routes must be exactly the six reviewed recipes, including tagged/foreign duplicates. */
    static String reject(Collection<Entry> actual) {
        var seen=new HashSet<String>();
        for(var e:actual) {
            if(e==null || e.recipe()==null)return "unreadable_recipe";
            if(!watched(e.recipe().output()) && !REVIEWED.containsKey(e.id())) continue;
            var wanted=REVIEWED.get(e.id());
            if(wanted==null || !wanted.equals(e.recipe()) || !seen.add(e.id())) return e.id();
        }
        if(!seen.equals(REVIEWED.keySet())){
            var missing=new ArrayList<>(REVIEWED.keySet());
            missing.removeAll(seen);Collections.sort(missing);
            return "missing:"+missing.get(0);
        }
        return null;
    }
    static int minimumChipCostI(){
        return COAL_BLOCKS_PER_CHIP*floor(BLOCK,0)+SUBSTRATE_COST_I+CHIP_ENERGY;
    }
}
