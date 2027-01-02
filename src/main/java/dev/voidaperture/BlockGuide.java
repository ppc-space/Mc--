package dev.voidaperture;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

/** Shared translations for inventory tooltips, Jade and JEI. */
public final class BlockGuide {
    private static final String PREFIX = "guide." + VoidAperture.ID + ".";

    private BlockGuide() {}

    public static Component purpose(Block block) {
        var id = ForgeRegistries.BLOCKS.getKey(block);
        return id != null && VoidAperture.ID.equals(id.getNamespace())
                ? Component.translatable(PREFIX + "block." + id.getPath())
                : null;
    }

    public static Component overview() {
        return Component.translatable(PREFIX + "overview");
    }
}

