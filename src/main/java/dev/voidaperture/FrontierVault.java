package dev.voidaperture;

import dev.voidaperture.hollow.Frontier77;
import dev.voidaperture.hollow.HollowGate;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.registries.RegistryObject;

/** Public terminals, personal salvage. A circuit is the minimum of the three
 * distinct site counts, so surplus discoveries carry into the next circuit. */
public final class FrontierVault extends Block {
    private static final String[] NAMES={"断舰坞","镜晶圣殿","深层熔井"};
    private static final String[] KEYS={"Docks","Temples","Wells"};
    private static final List<RegistryObject<Block>> BLOCKS=List.of(
        R2.BLOCKS.register("frontier_vault_0",()->new FrontierVault(0)),
        R2.BLOCKS.register("frontier_vault_1",()->new FrontierVault(1)),
        R2.BLOCKS.register("frontier_vault_2",()->new FrontierVault(2)));
    static void register(){}
    public static Block block(int kind){return BLOCKS.get(kind).get();}
    private final int kind;
    private FrontierVault(int kind){
        super(Properties.of().strength(-1,3600000).noLootTable().noOcclusion().sound(SoundType.AMETHYST)
            .lightLevel(s->14).pushReaction(PushReaction.BLOCK));
        this.kind=kind;
    }

    private static final class Log {
        final List<Set<Long>> visits=List.of(new HashSet<>(),new HashSet<>(),new HashSet<>());
        boolean has(long key){return visits.get(0).contains(key)||visits.get(1).contains(key)||visits.get(2).contains(key);}
        int rounds(){return Math.min(visits.get(0).size(),Math.min(visits.get(1).size(),visits.get(2).size()));}
        int mask(){
            int done=rounds(),bits=0;
            for(int i=0;i<3;i++)if(visits.get(i).size()>done)bits|=1<<i;
            return bits;
        }
    }
    private static final class Ledger extends SavedData {
        final Map<UUID,Log> accounts=new HashMap<>();
        static Ledger get(ServerPlayer p){
            return p.serverLevel().getServer().overworld().getDataStorage().computeIfAbsent(
                Ledger::read,Ledger::new,"void_aperture_frontier_salvage");
        }
        static Ledger read(CompoundTag root){
            var ledger=new Ledger();
            for(var t:root.getList("Surveys",Tag.TAG_COMPOUND)){
                var row=(CompoundTag)t;
                if(!row.hasUUID("Player"))continue;
                var log=ledger.accounts.computeIfAbsent(row.getUUID("Player"),id->new Log());
                for(int i=0;i<3;i++)for(long key:row.getLongArray(KEYS[i]))
                    if(!log.has(key))log.visits.get(i).add(key);
            }
            return ledger;
        }
        @Override public CompoundTag save(CompoundTag root){
            var rows=new ListTag();
            accounts.forEach((id,log)->{
                var row=new CompoundTag();
                row.putUUID("Player",id);
                for(int i=0;i<3;i++)row.putLongArray(KEYS[i],log.visits.get(i).stream().mapToLong(Long::longValue).toArray());
                rows.add(row);
            });
            root.put("Surveys",rows);
            return root;
        }
    }
    public static boolean claimed(ServerPlayer p,BlockPos at){
        var log=Ledger.get(p).accounts.get(p.getUUID());
        return log!=null&&log.has(at.asLong());
    }
    public static int mask(ServerPlayer p){
        var log=Ledger.get(p).accounts.get(p.getUUID());
        return log==null?0:log.mask();
    }
    private static void report(ServerPlayer p,Log log){
        var missing=new StringJoiner("、");
        int mask=log.mask();
        for(int i=0;i<3;i++)if((mask&(1<<i))==0)missing.add(NAMES[i]);
        p.sendSystemMessage(Component.literal("§b已集齐 "+log.rounds()+" 套 · 下一套还缺 "+missing+"。§7重复类型留到后续套组，手持示波器追踪，对空右击切换类型。"));
    }
    private List<ItemStack> salvage(boolean bonus){
        List<ItemStack> drops=new ArrayList<>();
        switch(kind){
            case 0->{
                drops.add(new ItemStack(Items.WAXED_CUT_COPPER,9));
                drops.add(new ItemStack(R2.item("rift_iron_ingot"),4));
            }
            case 1->{
                drops.add(new ItemStack(Items.SEA_LANTERN,3));
                drops.add(new ItemStack(Items.AMETHYST_BLOCK,2));
                drops.add(new ItemStack(R2.item("refraction_wafer"),2));
            }
            case 2->{
                drops.add(new ItemStack(Items.POLISHED_DEEPSLATE,21));
                drops.add(new ItemStack(R2.item("raw_refraction"),4));
            }
        }
        if(bonus){
            drops.add(new ItemStack(R2.item("field_stabilizer")));
            if(kind==0)drops.get(1).grow(4);else drops.add(new ItemStack(R2.item("rift_iron_ingot"),4));
            if(kind==1)drops.get(2).grow(2);else drops.add(new ItemStack(R2.item("refraction_wafer"),2));
        }
        return drops;
    }
    // Each entry is a different item and fits one slot. Leave the claim available
    // if the complete payout cannot fit in the player's main inventory.
    private static boolean fits(ServerPlayer p,List<ItemStack> drops){
        int empty=0;
        for(var s:p.getInventory().items)if(s.isEmpty())empty++;
        for(var stack:drops){
            int count=stack.getCount();
            for(var s:p.getInventory().items)if(ItemStack.isSameItemSameTags(s,stack))
                count-=Math.max(0,s.getMaxStackSize()-s.getCount());
            if(count>0&&--empty<0)return false;
        }
        return true;
    }

    @Override public InteractionResult use(BlockState state,Level w,BlockPos at,Player player,InteractionHand hand,BlockHitResult hit){
        if(w.isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer p)||p instanceof FakePlayer||p.isSpectator()||!p.isAlive()
            ||hand!=InteractionHand.MAIN_HAND||w!=p.serverLevel()||w.dimension()!=HollowGate.KEY
            ||!at.closerToCenterThan(p.getEyePosition(),6)||!w.mayInteract(p,at)||!w.getBlockState(at).is(this)
            ||!Frontier77.valid(p.serverLevel(),at,kind))return InteractionResult.FAIL;
        var ledger=Ledger.get(p);
        var log=ledger.accounts.computeIfAbsent(p.getUUID(),id->new Log());
        if(log.has(at.asLong())){
            p.sendSystemMessage(Component.literal("§7你已领取这座"+NAMES[kind]+"的物资。其他玩家可独立领取。"));
            report(p,log);
            return InteractionResult.CONSUME;
        }
        boolean bonus=(log.mask()|(1<<kind))==7;
        var drops=salvage(bonus);
        if(!fits(p,drops)){
            p.sendSystemMessage(Component.literal("§e背包空间不足，请腾出 "+drops.size()+" 个空位后重试。物资仍在宝库中。"));
            return InteractionResult.CONSUME;
        }
        log.visits.get(kind).add(at.asLong());
        ledger.setDirty();
        var message=Component.literal("§b"+NAMES[kind]+" · 第 "+log.visits.get(kind).size()+" 座 §f");
        for(var stack:drops){
            message.append(stack.getHoverName()).append(" ×"+stack.getCount()+"  ");
            p.getInventory().placeItemBackInInventory(stack);
        }
        p.sendSystemMessage(message);
        if(bonus)p.sendSystemMessage(Component.literal("§d三地物资已集齐 · 含额外奖励 临时稳定器 ×1、隙铁锭 ×4、折光晶片 ×2。三地建材可用于空间锚的三期重建。"));
        report(p,log);
        p.playNotifySound(bonus?SoundEvents.PLAYER_LEVELUP:SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.6f,1.15f);
        p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,at.getX()+.5,at.getY()+1.2,at.getZ()+.5,bonus?32:12,.35,.3,.35,.045);
        return InteractionResult.CONSUME;
    }
}
