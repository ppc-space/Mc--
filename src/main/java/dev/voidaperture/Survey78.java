package dev.voidaperture;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.RegistryObject;

/** Regional stops have a separate ledger; their order never gates a vault. */
public final class Survey78 {
    private Survey78(){}
    static final String[] NAMES={"漂流缆车站","分光晶室","裂谷泵房"};
    private static final List<RegistryObject<Block>> BLOCKS=List.of(
        R2.BLOCKS.register("survey_0",()->new FrontierVault(0,true)),
        R2.BLOCKS.register("survey_1",()->new FrontierVault(1,true)),
        R2.BLOCKS.register("survey_2",()->new FrontierVault(2,true)));
    public static void register(){}
    public static Block block(int kind){return BLOCKS.get(kind).get();}
    public static boolean claimed(ServerPlayer p,BlockPos at){return FrontierVault.claimed(p,at,true);}
    public static int mask(ServerPlayer p){return FrontierVault.mask(p,true);}
    public static String progress(ServerPlayer p){
        int major=FrontierVault.rounds(p,false),minor=FrontierVault.rounds(p,true);
        int third=3-major%3,fifth=5-major%5;
        String next=third==fifth?"控制板和光学组件":third<fifth?"控制板":"光学组件";
        return "主遗迹 "+major+" 轮 · 分站 "+minor+" 轮 · 六景 "+FrontierVault.collections(p)+" 册 "+Integer.bitCount(FrontierVault.styles(p))+"/6 · 主遗迹再 "+Math.min(third,fifth)+" 轮获"+next;
    }
    static void supplies(List<ItemStack> drops,int kind,boolean bonus){
        switch(kind){
            case 0->{
                drops.add(new ItemStack(Items.COPPER_INGOT,6));
                drops.add(new ItemStack(R2.item("rift_iron_ingot"),2));
            }
            case 1->{
                drops.add(new ItemStack(Items.AMETHYST_SHARD,4));
                drops.add(new ItemStack(R2.item("refraction_wafer"),2));
            }
            case 2->{
                drops.add(new ItemStack(Items.REDSTONE,8));
                drops.add(new ItemStack(R2.item("raw_refraction"),4));
            }
        }
        if(bonus)drops.add(new ItemStack(R2.item("field_stabilizer")));
    }
}
