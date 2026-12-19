package dev.voidaperture.projection;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.network.chat.Component;

/** The observer cannot advance a round, issue a receipt, alter inventory or clear isolation. */
public final class RingAccess {
    public record Reading(UUID id, long epoch, long revision, int size, int load, int streak,
                          boolean isolated, boolean settling, int pending) {}
    private RingAccess() {}
    public static boolean vacant(ServerLevel l,BlockPos pos){
        var data=ProjectionData.get(l);
        return data.at(pos)==null&&data.claim(pos)==null;
    }
    public static boolean removable(ServerLevel l,BlockPos pos,UUID owner){
        var data=ProjectionData.get(l);var plan=data.at(pos);
        return plan!=null&&owner.equals(plan.owner)&&data.online(l,plan)&&plan.removable()&&data.conditioning(plan)==null;
    }
    public static Reading read(ServerLevel l, BlockPos pos, UUID owner) {
        var data = ProjectionData.get(l);
        var plan = data.at(pos);
        if (plan == null || !owner.equals(plan.owner) || !data.online(l,plan)) return null;
        int pending = 0;
        for (var type : ProjectionPlan.Goods.values()) pending += plan.pending(type);
        return new Reading(plan.id, plan.epoch(), plan.revision(), plan.size(), plan.load(), plan.streak(),
                plan.isolated(), plan.mode() == ProjectionPlan.Mode.SETTLE, pending);
    }

    public static boolean isolate(ServerPlayer p, BlockPos pos, UUID id, long epoch, long revision) {
        var l = p.serverLevel();
        var d = ProjectionData.get(l);
        var plan = d.at(pos);
        if (!l.getServer().isSameThread() || !p.isAlive() || p.isSpectator() || !p.mayBuild()
                || plan == null || !plan.id.equals(id) || plan.epoch() != epoch || plan.revision() != revision
                || !d.online(l,plan) || !l.mayInteract(p,pos) || plan.isolated()
                || plan.mode() == ProjectionPlan.Mode.SETTLE || !plan.isolate(p.getUUID(), true)) return false;
        d.setDirty();
        return true;
    }

    /** Open the genuine instrument from within its own reach. No proxy permissions. */
    public static boolean inspect(ServerPlayer p, BlockPos pos, UUID id, long epoch) {
        var plan=ProjectionBridge.open(p,pos);
        if (plan==null || !plan.id.equals(id) || plan.epoch()!=epoch) {
            ProjectionBridge.note(p,"请靠近环中央的投影仪再查看");
            return false;
        }
        p.openMenu(new SimpleMenuProvider((n,inv,who)->new ProjectionMenu(n, inv,p.serverLevel(),pos),
                Component.literal("基础物质投影仪")));
        return true;
    }
}
