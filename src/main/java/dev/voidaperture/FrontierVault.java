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
    private static final String[] NAMES={"漂流带","结晶区","裂谷区"};
    private static final String[] KEYS={"Docks","Temples","Wells"};
    private static final List<RegistryObject<Block>> BLOCKS=List.of(
        R2.BLOCKS.register("frontier_vault_0",()->new FrontierVault(0)),
        R2.BLOCKS.register("frontier_vault_1",()->new FrontierVault(1)),
        R2.BLOCKS.register("frontier_vault_2",()->new FrontierVault(2)));
    private static final List<RegistryObject<Block>> GRAND=List.of(
        R2.BLOCKS.register("grand_vault_0",()->new FrontierVault(0)),
        R2.BLOCKS.register("grand_vault_1",()->new FrontierVault(1)),
        R2.BLOCKS.register("grand_vault_2",()->new FrontierVault(2)));
    public static Block grand(int kind){return GRAND.get(kind).get();}
    static void register(){}
    public static Block block(int kind){return BLOCKS.get(kind).get();}
    private final int kind;
    private final boolean survey;
    private FrontierVault(int kind){this(kind,false);}
    FrontierVault(int kind,boolean survey){
        super(Properties.of().strength(-1,3600000).noLootTable().noOcclusion().sound(SoundType.AMETHYST)
            .lightLevel(s->14).pushReaction(PushReaction.BLOCK));
        this.kind=kind;this.survey=survey;
    }

    private static final class Log {
        final List<Set<Long>> visits=List.of(new HashSet<>(),new HashSet<>(),new HashSet<>());
        boolean has(long key){return visits.get(0).contains(key)||visits.get(1).contains(key)||visits.get(2).contains(key);}
        // Existing R7.7 visits are all classic. Store only the new-style subset.
        final int[] grand=new int[3];
        int styleCount(int style){
            int k=style%3;
            return style<3?visits.get(k).size()-grand[k]:grand[k];
        }
        int collections(){
            int n=Integer.MAX_VALUE;
            for(int i=0;i<6;i++)n=Math.min(n,styleCount(i));
            return n;
        }
        int styles(){
            int n=collections(),mask=0;
            for(int i=0;i<6;i++)if(styleCount(i)>n)mask|=1<<i;
            return mask;
        }
        int rounds(){return Math.min(visits.get(0).size(),Math.min(visits.get(1).size(),visits.get(2).size()));}
        int mask(){
            int done=rounds(),bits=0;
            for(int i=0;i<3;i++)if(visits.get(i).size()>done)bits|=1<<i;
            return bits;
        }
    }
    private static final class Ledger extends SavedData {
        final Map<UUID,Log> accounts=new HashMap<>();
        static Ledger get(ServerPlayer p,boolean survey){
            return p.serverLevel().getServer().overworld().getDataStorage().computeIfAbsent(
                Ledger::read,Ledger::new,survey?"void_aperture_survey_78":"void_aperture_frontier_salvage");
        }
        static Ledger read(CompoundTag root){
            var ledger=new Ledger();
            for(var t:root.getList("Surveys",Tag.TAG_COMPOUND)){
                var row=(CompoundTag)t;
                if(!row.hasUUID("Player"))continue;
                var log=ledger.accounts.computeIfAbsent(row.getUUID("Player"),id->new Log());
                for(int i=0;i<3;i++)for(long key:row.getLongArray(KEYS[i]))
                    if(!log.has(key))log.visits.get(i).add(key);
                var counts=row.getIntArray("GrandCounts");
                for(int i=0;i<Math.min(3,counts.length);i++)
                    log.grand[i]=Math.min(log.visits.get(i).size(),Math.max(0,counts[i]));
            }
            return ledger;
        }
        @Override public CompoundTag save(CompoundTag root){
            var rows=new ListTag();
            accounts.forEach((id,log)->{
                var row=new CompoundTag();
                row.putUUID("Player",id);
                row.putIntArray("GrandCounts",log.grand);
                for(int i=0;i<3;i++)row.putLongArray(KEYS[i],log.visits.get(i).stream().mapToLong(Long::longValue).toArray());
                rows.add(row);
            });
            root.put("Surveys",rows);
            return root;
        }
    }
    private static Log read(ServerPlayer p,boolean survey){
        return Ledger.get(p,survey).accounts.get(p.getUUID());
    }
    public static boolean claimed(ServerPlayer p,BlockPos at){return claimed(p,at,false);}
    static boolean claimed(ServerPlayer p,BlockPos at,boolean survey){
        var log=read(p,survey);
        return log!=null&&log.has(at.asLong());
    }
    public static int styles(ServerPlayer p){
        var log=read(p,false);
        return log==null?0:log.styles();
    }
    static int collections(ServerPlayer p){
        var log=read(p,false);
        return log==null?0:log.collections();
    }
    public static int mask(ServerPlayer p){return mask(p,false);}
    static int mask(ServerPlayer p,boolean survey){
        var log=read(p,survey);
        return log==null?0:log.mask();
    }
    static int rounds(ServerPlayer p,boolean survey){
        var log=read(p,survey);
        return log==null?0:log.rounds();
    }
    private void report(ServerPlayer p,Log log){
        var missing=new StringJoiner("、");
        int mask=log.mask();
        for(int i=0;i<3;i++)if((mask&(1<<i))==0)missing.add(survey?Survey78.NAMES[i]:NAMES[i]);
        p.sendSystemMessage(Component.literal("§b"+Survey78.progress(p)));
        p.sendSystemMessage(Component.literal("§f"+(survey?"分站":"主遗迹")+"下一轮还缺 "+missing+"。§7同类多余发现自动留给下轮，两条路线各完成一轮再获折能燃料芯片 ×2。"));
    }
    private List<ItemStack> salvage(boolean bonus){
        List<ItemStack> drops=new ArrayList<>();
        if(survey){
            Survey78.supplies(drops,kind,bonus);
            return drops;
        }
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
            ||!(survey?Frontier77.validSurvey(p.serverLevel(),at,kind):Frontier77.valid(p.serverLevel(),at,kind)))return InteractionResult.FAIL;
        String name=survey?Survey78.NAMES[kind]:Frontier77.title(p.serverLevel(),at,kind);
        var ledger=Ledger.get(p,survey);
        var log=ledger.accounts.computeIfAbsent(p.getUUID(),id->new Log());
        if(log.has(at.asLong())){
            p.sendSystemMessage(Component.literal("§7你已领取这座"+name+"的物资。其他玩家可独立领取。"));
            report(p,log);
            return InteractionResult.CONSUME;
        }
        boolean bonus=(log.mask()|(1<<kind))==7;
        var drops=salvage(bonus);
        boolean modern=!survey&&this==grand(kind);
        boolean collection=false;
        if(!survey){
            int style=kind+(modern?3:0);
            collection=(log.styles()|(1<<style))==63;
            String part=switch(style){
                case 0->"rift_rivet";case 1->"simple_coil";case 2->"rift_plate";
                case 3->"drive_shaft";case 4->"precision_coil";default->"raw_phase_tungsten";
            };
            drops.add(new ItemStack(R2.item(part),switch(style){case 0->6;case 1,2,5->2;default->1;}));
            if(collection)drops.add(new ItemStack(R2.item("phase_alloy_ingot"),3));
        }
        // The number of paid paired circuits is min(major, minor). Only the
        // lagging ledger can raise it, including when upgrading a 7.7 save.
        int next=log.rounds()+1;
        boolean paired=bonus&&rounds(p,!survey)>=next;
        boolean third=bonus&&!survey&&next%3==0,fifth=bonus&&!survey&&next%5==0;
        if(third)drops.add(new ItemStack(R2.item("control_board"),2));
        if(fifth)drops.add(new ItemStack(R2.item("optic_module")));
        if(paired)drops.add(new ItemStack(R2.item("fold_fuel_chip"),2));
        if(!fits(p,drops)){
            p.sendSystemMessage(Component.literal("§e背包空间不足，请腾出 "+drops.size()+" 个空位后重试。物资仍在宝库中。"));
            return InteractionResult.CONSUME;
        }
        log.visits.get(kind).add(at.asLong());
        if(modern)log.grand[kind]++;
        ledger.setDirty();
        var message=Component.literal("§b"+name+" · 第 "+log.visits.get(kind).size()+" 座 §f");
        for(var stack:drops){
            message.append(stack.getHoverName()).append(" ×"+stack.getCount()+"  ");
            p.getInventory().placeItemBackInInventory(stack);
        }
        p.sendSystemMessage(message);
        if(collection)p.sendSystemMessage(Component.literal("§6六景图鉴第 "+log.collections()+" 册完成 · 相钨合金锭 ×3。下一册已开启。"));
        if(bonus&&survey)p.sendSystemMessage(Component.literal("§d三座分站物资已集齐 · 含额外奖励 临时稳定器 ×1。"));
        if(third||fifth)p.sendSystemMessage(Component.literal("§6主遗迹第 "+next+" 轮里程碑 · "+(third?"控制板 ×2 ":"")+(fifth?"光学组件 ×1":"")));
        if(paired)p.sendSystemMessage(Component.literal("§a两路远征第 "+next+" 轮已完成 · 折能燃料芯片 ×2。"));
        if(bonus&&!survey)p.sendSystemMessage(Component.literal("§d三地物资已集齐 · 含额外奖励 临时稳定器 ×1、隙铁锭 ×4、折光晶片 ×2。本轮建材可用于一期前哨，或积攒用于后续扩建。"));
        report(p,log);
        p.playNotifySound(bonus?SoundEvents.PLAYER_LEVELUP:SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.PLAYERS,.6f,1.15f);
        p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,at.getX()+.5,at.getY()+1.2,at.getZ()+.5,bonus?32:12,.35,.3,.35,.045);
        return InteractionResult.CONSUME;
    }
}
