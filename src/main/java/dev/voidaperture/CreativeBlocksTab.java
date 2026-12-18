package dev.voidaperture;

import java.util.Comparator;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

final class CreativeBlocksTab {
    private CreativeBlocksTab() {}
    private static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,VoidAperture.ID);
    static {
        TABS.register("blocks",()->CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.void_aperture.blocks"))
                .icon(()->new ItemStack(WarehouseBlocks.FRAME.get()))
                .displayItems((params,output)->ForgeRegistries.ITEMS.getEntries().stream()
                        .filter(e->e.getKey().location().getNamespace().equals(VoidAperture.ID))
                        // The terminal device needs a ledger-signed item; Creative must not issue one.
                        .filter(e->!e.getKey().location().getPath().equals("terminal_projector"))
                        .filter(e->e.getValue() instanceof BlockItem b && b.getBlock().asItem()==b)
                        .filter(e->!ProcessControls.hiddenInCreative(e.getValue()) && !FoldEnergy.hiddenInCreative(e.getValue()))
                        .sorted(Comparator.comparing(e->e.getKey().location().getPath()))
                        .forEach(e->output.accept(e.getValue())))
                .build());
    }
    static void register(IEventBus bus){TABS.register(bus);}
}
