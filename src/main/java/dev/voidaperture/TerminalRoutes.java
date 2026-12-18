package dev.voidaperture;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import java.util.UUID;

/** Immutable transport identity, never a capability or shared inventory. */
public final class TerminalRoutes {
    private TerminalRoutes() {}
    public record Target(UUID route, UUID local, UUID remote, ResourceKey<Level> level, BlockPos host) {}
    public static Target authorized(ServerPlayer player, BlockPos terminal, UUID route) {
        return Wormholes.get(player.serverLevel().getServer()).terminalTarget(player,terminal,route);
    }
}
