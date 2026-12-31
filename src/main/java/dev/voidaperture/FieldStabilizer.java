package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

final class FieldStabilizer extends Item {
    // Missing = unused this visit, zero = exhausted. The normal persistent player
    // compound survives relogging. R2Player clears this marker after leaving.
    static final String KEY="VAFieldStabilizerTicks";
    FieldStabilizer(){super(new Properties().stacksTo(16));}
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> out,TooltipFlag flag){
        out.add(Component.translatable("hint.void_aperture.field_stabilizer"));
        out.add(Component.translatable("hint.void_aperture.field_reserve"));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        var stack=player.getItemInHand(hand);
        if(level.isClientSide)return InteractionResultHolder.success(stack);
        if(!(player instanceof ServerPlayer p)||p instanceof net.minecraftforge.common.util.FakePlayer
                ||p.isSpectator()||!p.isAlive())return InteractionResultHolder.fail(stack);
        var tag=p.getPersistentData();
        if(level.dimension()!=HollowGate.KEY||player.isCreative()){
            Gate.note(p,"仅在折光空腔的生存或冒险模式下使用");
            return InteractionResultHolder.fail(stack);
        }
        if(tag.contains(KEY)){
            int t=tag.getInt(KEY);
            Gate.note(p,t>0?"个人保护尚余 "+((t+19)/20)+" 秒":"本次远征已用过稳定器，返程后可再次使用");
            return InteractionResultHolder.fail(stack);
        }
        tag.putInt(KEY,1200);
        stack.shrink(1);
        level.playSound(null,p.blockPosition(),SoundEvents.BEACON_ACTIVATE,SoundSource.PLAYERS,.55f,1.55f);
        p.sendSystemMessage(Component.literal("个人稳定器已启动 · 60 秒。共享保护区内不消耗个人额度。"));
        return InteractionResultHolder.consume(stack);
    }
}
