package dev.voidaperture;

import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/** The dimension manual shares the block purposes used by JEI and Jade. */
final class HollowHandbook {
    private static final String PREFIX = "journal.void_aperture.handbook.";

    record Section(String key, List<Article> articles) {}

    record Article(String key, List<String> blocks) {
        Component title() {
            return text("page." + key + ".title");
        }

        List<Component> paragraphs() {
            if (blocks.isEmpty()) {
                return Arrays.stream(text("page." + key + ".text").getString().split("\n\n"))
                        .<Component>map(Component::literal)
                        .toList();
            }
            return blocks.stream().<Component>map(block ->
                    Component.empty()
                            .append(Component.translatable("block.void_aperture." + block).withStyle(ChatFormatting.AQUA))
                            .append("  ")
                            .append(Component.translatable("guide.void_aperture.block." + block))
            ).toList();
        }
    }

    static final List<Section> SECTIONS = List.of(
            prose("travel", "overview", "entry", "return", "erosion"),
            prose("landmarks", "basin", "ship", "city_ruin", "ring", "regions"),
            prose("vaults", "tracking", "broken_dock", "windward_port", "mirror_sanctum", "prism_observatory",
                    "deep_crucible", "geoforge", "collections"),
            prose("outposts", "tramway", "prism_chamber", "pump_house"),
            prose("research", "blueprint", "archive_sites", "ruin_anchor", "restore_services", "eye"),
            prose("city", "city_build", "city_phases", "city_styles", "city_power", "city_orbit", "city_repair"),
            prose("equipment", "ores", "worksite", "light_line", "material_line", "core_line", "black_hole", "storage"),
            new Section("blocks", List.of(
                    blocks("travel_blocks", "light_seeker", "hollow_exit", "hollow_relic", "broken_monument",
                            "drifter_cache", "ruin_anchor"),
                    blocks("archive_blocks", "resonance_archive", "annealing_archive", "navigation_archive",
                            "eye_lens", "abyss_eye"),
                    blocks("vault_blocks", "frontier_vault_0", "grand_vault_0", "frontier_vault_1",
                            "grand_vault_1", "frontier_vault_2", "grand_vault_2"),
                    blocks("outpost_blocks", "survey_0", "survey_1", "survey_2"),
                    blocks("city_common_blocks", "civic_8", "civic_0", "civic_1", "civic_2", "civic_3",
                            "civic_4", "civic_5", "civic_6", "civic_7"),
                    blocks("city_style_blocks", "civic_9", "civic_10", "civic_11", "civic_12", "civic_13",
                            "civic_14", "civic_15", "civic_16"),
                    blocks("mineral_blocks", "rift_iron_ore", "deepslate_rift_iron_ore", "refraction_ore",
                            "deepslate_refraction_ore", "rift_iron_block"),
                    blocks("equipment_parts", "truss", "winding", "optic", "heat_sink",
                            "register_bank", "seed_tube")))
    );

    private HollowHandbook() {}

    private static Section prose(String section, String... pages) {
        return new Section(section, Arrays.stream(pages).map(page -> new Article(page, List.of())).toList());
    }

    private static Article blocks(String title, String... blocks) {
        return new Article(title, List.of(blocks));
    }

    static Component text(String key, Object... args) {
        return Component.translatable(PREFIX + key, args);
    }
}

