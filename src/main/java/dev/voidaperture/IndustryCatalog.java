package dev.voidaperture;

import java.util.List;
import static dev.voidaperture.Industry.*;

/** Machine bills of materials. The server and the recipe viewer use the same immutable list. */
final class IndustryCatalog {
    private IndustryCatalog() {}
    static final List<String> ORES=List.of("rift_iron_ore", "deepslate_rift_iron_ore", "refraction_ore", "deepslate_refraction_ore", "phase_tungsten_ore");
    static final List<String> MACHINES=List.of("manual_press", "roller_crusher", "coil_winder", "wafer_cutter", "vacuum_furnace", "precision_assembler", "continuous_conditioner", "fold_generator");
    static final List<String> PARTS=List.of("raw_rift_iron", "rift_iron_dust", "rift_iron_ingot", "raw_phase_tungsten", "phase_tungsten_dust", "phase_tungsten_ingot", "raw_refraction", "rift_rivet", "rift_plate", "simple_coil", "drive_shaft", "basic_chassis", "precision_coil", "refraction_wafer", "control_board", "phase_alloy_ingot", "phase_alloy_plate", "reinforced_chassis", "optic_module", "gravity_coil", "spatial_board", "fold_fuel_chip");
    static final List<Job> JOBS=List.of(
        new Job("precision_assembler", new Part("void_aperture:continuous_conditioner", 1), 160, 160, List.of(new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:reinforced_chassis", 1), new Part("void_aperture:basic_projector", 1), new Part("void_aperture:control_board", 2), new Part("void_aperture:conditioned_substrate", 2))),
        new Job("precision_assembler", new Part("void_aperture:fold_generator", 1), 160, 160, List.of(new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:reinforced_chassis", 1), new Part("void_aperture:precision_coil", 4), new Part("void_aperture:control_board", 2), new Part("void_aperture:conditioned_substrate", 2))),
        new Job("manual_press", new Part("void_aperture:rift_plate", 2), 20, 0, List.of(new Part("void_aperture:rift_iron_ingot", 1))),
        new Job("coil_winder", new Part("void_aperture:precision_coil", 2), 40, 20, List.of(new Part("void_aperture:simple_coil", 2), new Part("void_aperture:rift_plate", 1), new Part("minecraft:gold_ingot", 1), new Part("minecraft:redstone", 2))),
        new Job("wafer_cutter", new Part("void_aperture:refraction_wafer", 4), 40, 16, List.of(new Part("void_aperture:raw_refraction", 1))),
        new Job("vacuum_furnace", new Part("void_aperture:phase_alloy_ingot", 4), 100, 60, List.of(new Part("void_aperture:phase_tungsten_ingot", 2), new Part("void_aperture:rift_iron_ingot", 2), new Part("minecraft:quartz", 1))),
        new Job("manual_press", new Part("void_aperture:phase_alloy_plate", 2), 40, 0, List.of(new Part("void_aperture:phase_alloy_ingot", 1))),
        new Job("wafer_cutter", new Part("void_aperture:optic_module", 4), 60, 32, List.of(new Part("void_aperture:refraction_wafer", 4), new Part("minecraft:glass", 4), new Part("minecraft:amethyst_shard", 2))),
        new Job("coil_winder", new Part("void_aperture:gravity_coil", 2), 80, 60, List.of(new Part("void_aperture:precision_coil", 2), new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:refraction_wafer", 2))),
        new Job("precision_assembler", new Part("void_aperture:spatial_board", 2), 80, 80, List.of(new Part("void_aperture:control_board", 2), new Part("void_aperture:conditioned_substrate", 2), new Part("void_aperture:refraction_wafer", 2), new Part("void_aperture:gravity_coil", 1))),
        new Job("precision_assembler", new Part("void_aperture:fold_fuel_chip", 1), 40, 120, List.of(new Part("minecraft:coal_block", 2), new Part("void_aperture:conditioned_substrate", 1))),
        new Job("precision_assembler", new Part("void_aperture:relay_controller", 1), 100, 100, List.of(new Part("void_aperture:reinforced_chassis", 1), new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:control_board", 2), new Part("void_aperture:gravity_coil", 1), new Part("minecraft:ender_eye", 2), new Part("void_aperture:assimilated_shard", 2))),
        new Job("precision_assembler", new Part("void_aperture:fold_energy_tower", 1), 200, 200, List.of(new Part("void_aperture:fold_energy_box", 2), new Part("void_aperture:phase_alloy_plate", 4), new Part("void_aperture:gravity_coil", 2), new Part("void_aperture:control_board", 2), new Part("void_aperture:conditioned_substrate", 4))),
        new Job("precision_assembler", new Part("void_aperture:critical_ring_controller", 1), 120, 120, List.of(new Part("void_aperture:reinforced_chassis", 1), new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:control_board", 2), new Part("void_aperture:optic_module", 2), new Part("void_aperture:stable_shard", 2), new Part("minecraft:obsidian", 2))),
        new Job("wafer_cutter", new Part("void_aperture:focusing_lens", 2), 80, 80, List.of(new Part("void_aperture:refraction_wafer", 2), new Part("void_aperture:optic_module", 2), new Part("minecraft:obsidian", 2), new Part("minecraft:ender_eye", 2), new Part("void_aperture:assimilated_shard", 2))),
        new Job("precision_assembler", new Part("void_aperture:orbit_lens", 4), 80, 60, List.of(new Part("void_aperture:refraction_wafer", 4), new Part("void_aperture:optic_module", 4), new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:reality_frame", 4), new Part("minecraft:amethyst_block", 1))),
        new Job("precision_assembler", new Part("void_aperture:orbit_beacon", 1), 120, 120, List.of(new Part("void_aperture:reinforced_chassis", 1), new Part("void_aperture:phase_alloy_plate", 2), new Part("void_aperture:gravity_coil", 2), new Part("void_aperture:optic_module", 2), new Part("minecraft:beacon", 1))),
        new Job("precision_assembler", new Part("void_aperture:orbit_controller", 1), 240, 240, List.of(new Part("void_aperture:reinforced_chassis", 1), new Part("void_aperture:phase_alloy_plate", 4), new Part("void_aperture:spatial_board", 2), new Part("void_aperture:gravity_coil", 4), new Part("minecraft:lodestone", 1), new Part("void_aperture:conditioned_substrate", 4))),
        new Job("precision_assembler", new Part("void_aperture:orbit_printer_core", 1), 160, 160, List.of(new Part("void_aperture:orbit_controller", 1), new Part("void_aperture:refraction_wafer", 4), new Part("void_aperture:spatial_board", 2), new Part("void_aperture:optic_module", 4), new Part("minecraft:comparator", 1))),
        new Job("roller_crusher", new Part("void_aperture:rift_iron_dust", 2), 40, 12, List.of(new Part("void_aperture:raw_rift_iron", 1))),
        new Job("roller_crusher", new Part("void_aperture:phase_tungsten_dust", 2), 40, 12, List.of(new Part("void_aperture:raw_phase_tungsten", 1))),
        new Job("coil_winder", new Part("void_aperture:simple_coil", 4), 60, 24, List.of(new Part("minecraft:copper_ingot", 6), new Part("void_aperture:rift_rivet", 4))),
        new Job("continuous_conditioner", new Part("void_aperture:conditioned_substrate", 8), 400, 800, List.of(new Part("minecraft:copper_ingot", 8), new Part("minecraft:polished_deepslate", 4)))
    );
}
