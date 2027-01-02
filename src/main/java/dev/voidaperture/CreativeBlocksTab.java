package dev.voidaperture;

import java.util.TreeMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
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
                .displayItems((params,output)->populate(output))
                .build());
    }

    // Keep related devices together. New entries without a position still appear at the end.
    private static final String[] ORDER=("""
        portable_aperture power_aperture feed_aperture anchor_key wormhole_upgrade wormhole_portable wormhole_vial
        goggles black_hole_compass hollow_journal crystal stable_shard assimilated_shard
        warp_station_prism field_crystal warp_foot warp_conduit warp_repeater warp_prism warp_focus warp_crown
        rift_iron_block truss winding optic heat_sink register_bank seed_tube
        orbit_printer_core orbit_controller orbit_beacon orbit_lens
        warehouse_controller relay_controller critical_ring_controller singularity_core reality_frame reality_port
        route_observation_port route_stop_interlock
        fold_generator fold_fuel_chip fold_energy_pedestal fold_energy_box fold_energy_tower fold_energy_cell
        manual_press roller_crusher vacuum_furnace coil_winder wafer_cutter precision_assembler continuous_conditioner
        basic_projector assimilation_component terminal_spatial_matter
        rift_iron_ore deepslate_rift_iron_ore raw_rift_iron rift_iron_dust rift_iron_ingot
        phase_tungsten_ore raw_phase_tungsten phase_tungsten_dust phase_tungsten_ingot
        refraction_ore deepslate_refraction_ore raw_refraction refraction_wafer field_stabilizer
        rift_rivet rift_plate drive_shaft simple_coil precision_coil gravity_coil basic_chassis reinforced_chassis
        phase_alloy_ingot phase_alloy_plate conditioned_substrate control_board spatial_board optic_module focusing_lens
        """).strip().split("\\s+");

    private static void populate(CreativeModeTab.Output output){
        var entries=new TreeMap<String,Item>();
        for(var entry:ForgeRegistries.ITEMS.getEntries()){
            var id=entry.getKey().location();
            if(!id.getNamespace().equals(VoidAperture.ID))continue;
            // A functional terminal must be issued by the server with its ledger signature.
            if(id.getPath().equals("crystal")||id.getPath().startsWith("wormhole_")||id.getPath().equals("phase_tungsten_ore")||id.getPath().equals("raw_phase_tungsten")||id.getPath().equals("terminal_projector"))continue;
            Item item=entry.getValue();
            if(ProcessControls.hiddenInCreative(item)||FoldEnergy.hiddenInCreative(item))continue;
            entries.put(id.getPath(),item);
        }
        for(String name:ORDER){
            Item item=entries.remove(name);
            if(item!=null)output.accept(item);
        }
        entries.values().forEach(item->output.accept(item));
    }
    static void register(IEventBus bus){TABS.register(bus);}
}
