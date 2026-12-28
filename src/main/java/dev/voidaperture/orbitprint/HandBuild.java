package dev.voidaperture.orbitprint;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;

/** Only the nearest projected cell in front of the first physical hit can be placed. */
@Mod.EventBusSubscriber(modid=OrbitPrint.ID)
public final class HandBuild {
    static final Set<Printer> loaded=Collections.newSetFromMap(new WeakHashMap<>());
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void block(PlayerInteractEvent.RightClickBlock e){attempt(e);}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void air(PlayerInteractEvent.RightClickItem e){attempt(e);}
    private static void attempt(PlayerInteractEvent event){
        if(event.getHand()!=InteractionHand.MAIN_HAND||!(event.getEntity() instanceof ServerPlayer player)
                ||!player.isShiftKeyDown()||player.isSpectator()||!player.mayBuild())return;
        var held=player.getMainHandItem();
        if(held.isEmpty()||Arrays.stream(Blueprint.Material.values()).noneMatch(m->held.is(Printer.item(m))))return;
        var from=player.getEyePosition();
        var to=player.pick(Math.min(6,player.getBlockReach()),1,false).getLocation();
        double best=Double.POSITIVE_INFINITY;
        Printer chosen=null;
        int slot=-1;
        for(var printer:loaded){
            if(printer.isRemoved()||printer.getLevel()!=player.level()||printer.prism==null||printer.isWarp()
                    ||printer.getBlockPos().distToCenterSqr(from)>52*52
                    ||printer.phase!=Printer.Phase.PREVIEW&&printer.phase!=Printer.Phase.PAUSED)continue;
            for(int i=printer.built.nextClearBit(0);i<printer.required();i=printer.built.nextClearBit(i+1)){
                var at=printer.target(i);
                if(at.distToCenterSqr(from)>49)continue;
                var hit=new AABB(at).deflate(.025).clip(from,to);
                if(hit.isEmpty())continue;
                double d=from.distanceToSqr(hit.get());
                if(d<best){chosen=printer;slot=i;best=d;}
            }
        }
        if(chosen==null)return;
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
        chosen.handBuild(player,slot);
    }
}