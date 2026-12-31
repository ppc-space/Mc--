package dev.voidaperture;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

/** Never reuse an ID, even if the same block and face are placed again. */
final class Anchor {
    final UUID id, owner;
    final Surface wall;
    final String host, upper;
    final Rules.Roll roll;
    SimpleContainer buffer;
    WormTank tank; // Non-null only for upgraded anchors; authoritative state lives with the server network.
    WormTier tier() { return WormTier.of(buffer.getContainerSize()); }
    boolean worm() { return tank != null; }
    boolean stocked() { return !buffer.isEmpty() || worm() && tank.amount() > 0; }
    UUID link, peer, remote;
    String dimension="";
    int channel;
    boolean source, paused, broken;
    long revision;
    int lastTransfer; // Live HUD sample, resets on reload/relink.
    SupplyMode mode = SupplyMode.BUFFER;
    long lastDelivery = Long.MIN_VALUE;
    boolean powerFlow;
    int delivered;

    private Anchor(UUID id, UUID owner, Surface wall, String host, String upper, Rules.Roll roll) {
        this.id = id;
        this.owner = owner;
        this.wall = wall;
        this.host = host;
        this.upper = upper;
        this.roll = roll;
        buffer = new SimpleContainer(owner == null ? 0 : 9);
    }

    static Anchor failedDrops(Anchor consumed, UUID recipient) {
        return new Anchor(consumed.link, recipient, consumed.wall, consumed.host, "", consumed.roll);
    }

    static Anchor create(ServerLevel level, Surface wall, UUID owner, Rules.Roll roll) {
        return new Anchor(UUID.randomUUID(), owner, wall, block(level, wall),
                owner == null ? block(level, wall.upper()) : "", roll);
    }

    private static String block(ServerLevel level, Surface s) {
        Block block = level.getBlockState(s.pos()).getBlock();
        return ForgeRegistries.BLOCKS.getKey(block).toString();
    }

    static SupplyMode portableMode(ItemStack stack){
        if(stack.is(VoidAperture.PORTABLE.get()))return SupplyMode.BUFFER;
        if(stack.is(VoidAperture.POWER_APERTURE.get()))return SupplyMode.POWER;
        if(stack.is(VoidAperture.FEED_APERTURE.get()))return SupplyMode.FEED;
        return null;
    }
    ItemStack portableItem(){
        return new ItemStack(switch(mode){
            case BUFFER,EXPRESS->VoidAperture.PORTABLE.get();
            case POWER->VoidAperture.POWER_APERTURE.get();
            case FEED->VoidAperture.FEED_APERTURE.get();
        });
    }
    boolean natural() { return owner == null; }
    boolean valid(ServerLevel level) {
        // The saved host IDs of a natural pair describe the generation site only.
        if (natural()) {
            var lower = wall.pos();
            return level.dimension() == net.minecraft.world.level.Level.OVERWORLD
                    && wall.face().getAxis().isHorizontal() && wall.loaded(level)
                    && !level.isOutsideBuildHeight(lower) && !level.isOutsideBuildHeight(lower.above())
                    && level.getWorldBorder().isWithinBounds(lower)
                    && MachineBoundary.permits(level, lower) && MachineBoundary.permits(level, lower.above());
        }
        return wall.mountable(level,!worm()) && host.equals(block(level, wall));
    }

    CompoundTag save() {
        var t = new CompoundTag();
        t.putUUID("Id", id);
        if (owner != null) t.putUUID("Owner", owner);
        t.putLong("Pos", wall.pos().asLong());
        t.putString("Face", wall.face().getName());
        t.putString("Host", host);
        t.putString("Upper", upper);
        t.putString("Roll", roll.name());
        // Preserve the old paired format. Detached specialty apertures retain their hardware.
        if (mode != SupplyMode.BUFFER) t.putString(peer==null?"PortableKind":"Supply", mode.name());
        t.putLong("Revision", revision);
        if (worm()) {
            t.put("Tank", tank.save());
            t.putInt("Slots", buffer.getContainerSize());
        }
        if (peer != null) {
            t.putUUID("Peer", peer);
            t.putUUID("Link", link);
        }
        if(channel!=0){
            t.putInt("FactoryChannel",channel);t.putUUID("FactoryPeer",remote);t.putString("FactoryWorld",dimension);
        }
        t.putBoolean("Source", source);
        t.putBoolean("Paused", paused);
        t.putBoolean("Broken", broken);
        for (int i = 0; i < buffer.getContainerSize(); i++)
            if (!buffer.getItem(i).isEmpty()) t.put("Slot" + i, buffer.getItem(i).save(new CompoundTag()));
        return t;
    }

    static Anchor read(CompoundTag t) {
        Surface wall = new Surface(BlockPos.of(t.getLong("Pos")), Direction.valueOf(t.getString("Face").toUpperCase(java.util.Locale.ROOT)));
        Anchor a = new Anchor(t.getUUID("Id"), t.hasUUID("Owner") ? t.getUUID("Owner") : null, wall,
                t.getString("Host"), t.getString("Upper"), Rules.Roll.valueOf(t.getString("Roll")));
        a.revision = t.getLong("Revision");
        if (t.contains("Tank")) {
            int slots = t.getInt("Slots");
            WormTier.of(slots);
            if (a.natural() || t.hasUUID("Peer"))
                throw new IllegalStateException("Invalid wormhole endpoint " + a.id);
            a.buffer = new SimpleContainer(slots);
            a.tank = WormTank.read(t.getCompound("Tank"));
        }
        if (t.hasUUID("Peer")) {
            a.peer = t.getUUID("Peer");
            a.link = t.getUUID("Link");
        }
        if(t.contains("FactoryChannel")){
            a.channel=t.getInt("FactoryChannel");a.remote=t.getUUID("FactoryPeer");a.dimension=t.getString("FactoryWorld");
            if(a.channel<1||a.channel>3||a.natural()||a.peer!=null||a.worm())throw new IllegalStateException("Invalid factory endpoint");
        }
        a.source = t.getBoolean("Source");
        if(t.contains("PortableKind")){
            a.mode=SupplyMode.valueOf(t.getString("PortableKind"));
            if(a.mode.freight()||a.peer!=null||a.natural()||a.worm())throw new IllegalStateException("Invalid aperture kind");
        }
        if (t.contains("Supply")) {
            a.mode = SupplyMode.valueOf(t.getString("Supply"));
            if (a.worm() || a.natural() || a.peer == null) throw new IllegalStateException("Invalid supply link");
        }
        a.paused = t.getBoolean("Paused");
        a.broken = t.getBoolean("Broken");
        for (int i = 0; i < a.buffer.getContainerSize(); i++) {
            String key = "Slot" + i;
            if (t.contains(key)) {
                ItemStack stack = ItemStack.of(t.getCompound(key));
                if (stack.isEmpty() || stack.getCount() > Math.min(stack.getMaxStackSize(), 64)) throw new IllegalStateException("Unknown saved item: " + a.id);
                a.buffer.setItem(i, stack);
            }
        }
        if (!a.save().equals(t)) throw new IllegalStateException("Cannot losslessly read anchor " + a.id);
        return a;
    }
}
