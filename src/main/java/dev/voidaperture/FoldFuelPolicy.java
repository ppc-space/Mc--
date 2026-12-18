package dev.voidaperture;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackResources;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** Read-only recovery preflight. A successful graph audit is not yet permission to synthesize fuel. */
@Mod.EventBusSubscriber(modid=VoidAperture.ID)
public final class FoldFuelPolicy {
    private FoldFuelPolicy() {}
    private static final WeakHashMap<MinecraftServer,Checked> CHECKS=new WeakHashMap<>();
    public enum Status { OFF, EXTRA_MOD, EXTRA_PACK, RECIPE_GRAPH, AUDITED_WITHOUT_METERING }
    public record Result(Status status,String reason) {}
    private record Checked(RecipeManager manager,Set<String> packs,Result result) {}
    public static Result status(ServerLevel level) {
        if(level==null || !level.getServer().isSameThread() || !FoldEnergy.processingEnabled(level)
                || !FoldWorldProfile.requested(level,FoldWorldProfile.SURVIVAL)) return new Result(Status.OFF,"feature_not_requested");
        var server=level.getServer();
        var selected=new HashSet<>(server.getPackRepository().getSelectedIds());
        server.getResourceManager().listPacks().map(PackResources::packId).forEach(selected::add);
        var manager=server.getRecipeManager();
        var entry=CHECKS.get(server);
        if(entry==null || entry.manager()!=manager || !entry.packs().equals(selected)){
            var newResult=inspect(server,manager,selected);
            CHECKS.put(server,new Checked(manager,Set.copyOf(selected),newResult));
            VoidAperture.LOG.info("Fold Fuel recovery preflight: {} ({})",newResult.status(),newResult.reason());
            return newResult;
        }
        return entry.result();
    }
    private static Result inspect(MinecraftServer server, RecipeManager recipes, Set<String> packs) {
        var mods=ModList.get().getMods().stream().map(info->info.getModId()).collect(Collectors.toSet());
        if(!FoldFuelGraph.mods(mods)) return new Result(Status.EXTRA_MOD,"non_reviewed_mod_set");
        if(!FoldFuelGraph.packs(packs)) return new Result(Status.EXTRA_PACK,"non_reviewed_datapack_set");
        try {
            List<FoldFuelGraph.Entry> actual=new ArrayList<>();
            for(Recipe<?> recipe:recipes.getRecipes()) {
                var out=recipe.getResultItem(server.registryAccess());
                var outKey=key(out);
                var slots=new ArrayList<String>();
                boolean plain=!out.hasTag()&&!out.isEmpty();
                if(FoldFuelGraph.watched(outKey) || recipe.getId().getNamespace().equals("minecraft")) {
                    for(var ingredient:recipe.getIngredients()){
                        ItemStack[] alternatives=ingredient.getItems();
                        if(alternatives.length!=1 || alternatives[0].getCount()!=1 || alternatives[0].hasTag()){
                            slots.add("!alternatives");plain=false;
                        } else slots.add(key(alternatives[0]));
                    }
                }
                var type=BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.getSerializer());
                actual.add(new FoldFuelGraph.Entry(recipe.getId().toString(),new FoldFuelGraph.Recipe(
                        type==null?"!unknown":type.toString(),outKey,out.getCount(),List.copyOf(slots),plain)));
            }
            String mismatch=FoldFuelGraph.reject(actual);
            return mismatch==null ? new Result(Status.AUDITED_WITHOUT_METERING,"structure_cost_hooks_not_connected")
                    : new Result(Status.RECIPE_GRAPH,mismatch);
        } catch(RuntimeException ex){
            VoidAperture.LOG.warn("Fold fuel recipe graph is not safely readable",ex);
            return new Result(Status.RECIPE_GRAPH,"unreadable_recipe");
        }
    }
    private static String key(ItemStack stack){
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
    public static int coalFloor(String registryName,int normalCost){
        return FoldFuelGraph.floor(registryName,normalCost);
    }
    @SubscribeEvent public static void packSync(OnDatapackSyncEvent e) {
        if(e.getPlayer()==null) CHECKS.remove(e.getPlayerList().getServer());
    }
    @SubscribeEvent public static void shutdown(ServerStoppedEvent e) {
        CHECKS.remove(e.getServer());
    }
}
