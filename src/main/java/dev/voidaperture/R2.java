package dev.voidaperture;

import dev.voidaperture.hollow.HollowGate;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;
import java.util.*;
import java.util.function.Supplier;

/** Content outside the warp-station module. */
public final class R2 {
    static final DeferredRegister<Block> BLOCKS=DeferredRegister.create(ForgeRegistries.BLOCKS,VoidAperture.ID);
    static final DeferredRegister<BlockEntityType<?>> TYPES=DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES,VoidAperture.ID);
    static final List<RegistryObject<Block>> DEVICES=new ArrayList<>();
    static RegistryObject<Block> block(String name,Supplier<Block> supplier){
        var entry=BLOCKS.register(name,supplier);
        VoidAperture.ITEMS.register(name,()->new BlockItem(entry.get(),new Item.Properties()));
        return entry;
    }
    public static final RegistryObject<Block> SEEK=block("light_seeker",Seeker::new);
    static final RegistryObject<BlockEntityType<MapEntity>> MAP=TYPES.register("star_map",()->BlockEntityType.Builder.of(MapEntity::new,SEEK.get()).build(null));
    static final RegistryObject<net.minecraft.world.inventory.MenuType<R2Vault>> VAULT=VoidAperture.MENUS.register("vault_browser",()->new net.minecraft.world.inventory.MenuType<>(R2Vault::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<net.minecraft.world.inventory.MenuType<R2Grid>> GRID=VoidAperture.MENUS.register("virtual_chunk",()->new net.minecraft.world.inventory.MenuType<>(R2Grid::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<net.minecraft.world.inventory.MenuType<FactoryMenu>> FACTORY=VoidAperture.MENUS.register("factory",()->new net.minecraft.world.inventory.MenuType<>(FactoryMenu::new,net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));
    static final class MapEntity extends BlockEntity {
        @Override public net.minecraft.world.phys.AABB getRenderBoundingBox(){return new net.minecraft.world.phys.AABB(worldPosition).expandTowards(0,1.4,0);}
        MapEntity(BlockPos pos,BlockState s){super(MAP.get(),pos,s);}
    }
    static final RegistryObject<Block> IRON=block("rift_iron_block",()->new Block(Block.Properties.copy(Blocks.IRON_BLOCK)));
    public static final RegistryObject<Block> BROKEN=block("broken_monument",Broken::new);
    public static final RegistryObject<Block> CACHE=block("drifter_cache",()->new Block(Block.Properties.copy(Blocks.COPPER_BLOCK).lightLevel(s->8)));
    static final RegistryObject<BlockEntityType<R2Device>> TYPE=TYPES.register("lightfold_device",()->
        BlockEntityType.Builder.of(R2Device::new,DEVICES.stream().map(RegistryObject::get).toArray(Block[]::new)).build(null));
    static final String NODES="modified_case harvester polar well merge parallel grow forge kettle abyss anneal logic spectrum depot vault";
    public static Item item(String name){return Industry.item(name);}
    public static boolean blackHoleRunning(ServerLevel w){return R2Device.protectedWorld(w);}
    static void register(IEventBus bus){
        for(String id:("scope virtual latitude notes chart guide plan anti real matrix anchor gap_shard blank prism slice carrier base guidebase freq tab mode signal startup fluid").split(" ")){
            VoidAperture.ITEMS.register(id,()->new Item(new Item.Properties().stacksTo(Set.of("scope","guide","mode","tab","signal","startup").contains(id)?1:64)){
                @Override public void appendHoverText(ItemStack stack,Level level,List<Component> out,TooltipFlag flag){
                    if(id.equals("scope"))out.add(Component.literal("§d空腔内对空右击选区域 · 潜行右击切换主遗迹、新式遗迹、分站、六景补全"));
                    if(id.equals("scope"))out.add(Component.literal("§b右击已点亮的空间锚查看工业基地总览"));
                    if(id.equals("plan"))out.add(Component.literal("§d右击三项设施齐全的锚预览工业城 · 30 秒内潜行右击施工"));
                    if(id.equals("guide"))out.add(Component.literal("§d右击本人穹轨选定 · 右击四期基地锚联动"));
                    if(id.equals("plan"))out.add(Component.literal("§b空腔内手持追踪首区图纸 · 对空右击查看图鉴"));
                    if(id.equals("guide"))out.add(Component.literal("§b已修复导航阵列 32 格内 · 潜行右击空气回到盆地"));
                }
                @Override public boolean isFoil(ItemStack s){return id.equals("virtual")||super.isFoil(s);}
                @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand){
                    var stack=p.getItemInHand(hand);
                    if(id.equals("scope")&&w.dimension()==HollowGate.KEY){
                        if(p instanceof ServerPlayer sp&&!sp.getCooldowns().isOnCooldown(this)){
                            sp.getCooldowns().addCooldown(this,10);
                            sp.sendSystemMessage(Component.literal(dev.voidaperture.hollow.Frontier77.cycle(sp)));
                            sp.sendSystemMessage(Component.literal(Survey78.progress(sp)));
                        }
                        return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
                    }
                    if(id.equals("plan")){
                        if(p instanceof ServerPlayer sp){
                            dev.voidaperture.hollow.ShardGenerator.recoverArchive(sp);
                            Archive74.journal(sp);
                        }
                        return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
                    }
                    if(id.equals("guide")&&w.dimension()==HollowGate.KEY&&p.isShiftKeyDown()){
                        if(p instanceof ServerPlayer sp)Gate.note(sp,HollowGate.navigate(sp));
                        return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
                    }
                    if(!id.equals("mode")&&!id.equals("tab"))return InteractionResultHolder.pass(stack);
                    if(p instanceof ServerPlayer sp)R2Device.remote(sp,stack,id.equals("mode"));
                    return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
                }
            });
        }
        for(var part:FactoryPlan.Part.values())if(part.ordinal()>=2)
            block(part.id,()->new WorkshopPart(part));
        for(String id:NODES.split(" "))device(id);
        for(int i=0;i<4;i++)for(int j=0;j<3;j++)device("energy"+i+j);
        tools("iron",RIFT_TIER,ArmorMaterials.IRON);
        tools("light",Tiers.DIAMOND,null);
        tools("alloy",Tiers.NETHERITE,ArmorMaterials.NETHERITE);
        ArchiveTerminal.register();
        FrontierVault.register();
        Survey78.register();
        EyeCore.register();
        Panels79.register();
        Base77.register();
        BLOCKS.register(bus);TYPES.register(bus);
    }
    static void device(String id){DEVICES.add(block(id,()->new R2Device.Housing(id)));}
    private static final Tier RIFT_TIER=new Tier(){
        public int getUses(){return 350;}
        public float getSpeed(){return Tiers.IRON.getSpeed();}
        public float getAttackDamageBonus(){return Tiers.IRON.getAttackDamageBonus();}
        public int getLevel(){return Tiers.IRON.getLevel();}
        public int getEnchantmentValue(){return Tiers.IRON.getEnchantmentValue();}
        public net.minecraft.world.item.crafting.Ingredient getRepairIngredient(){return net.minecraft.world.item.crafting.Ingredient.of(item("rift_iron_ingot"));}
        public net.minecraft.tags.TagKey<Block> getTag(){return net.minecraft.tags.BlockTags.NEEDS_IRON_TOOL;}
    };
    static void tools(String prefix,Tier tier,ArmorMaterial armor){
        for(int j=0;j<(armor==null?5:9);j++){
            int i=j;
            VoidAperture.ITEMS.register(prefix+i,()->{
                Item.Properties props=new Item.Properties();
                if(tier==Tiers.NETHERITE)props.fireResistant();
                if(i>=5)return new ArmorItem(armor,ArmorItem.Type.values()[i-5],props){
                    @Override public String getArmorTexture(ItemStack stack, net.minecraft.world.entity.Entity entity,
                                                           net.minecraft.world.entity.EquipmentSlot slot, String type){
                        String layer=slot==net.minecraft.world.entity.EquipmentSlot.LEGS?"_2":"_1";
                        return VoidAperture.ID+":textures/models/armor/"+prefix+layer+".png";
                    }
                };
                return switch(i){
                    case 0->new SwordItem(tier,3,-2.4f,props);
                    case 1->new PickaxeItem(tier,1,-2.8f,props);
                    case 2->new AxeItem(tier,tier==RIFT_TIER?6:5,-3.1f,props);
                    case 3->new ShovelItem(tier,1.5f,-3,props);
                    default->new HoeItem(tier,-(int)tier.getAttackDamageBonus(),-1,props);
                };
            });
        }
    }
    public static void openGrid(ServerPlayer p,BlockPos pos){R2Grid.open(p,pos);}
    public static void forgetGrid(ServerLevel w,BlockPos pos){R2Grid.forget(w,pos);}
    static boolean interact(ServerPlayer p,Surface s,Anchor a,ApertureManager data,ItemStack hand){
        var w=p.serverLevel();
        if(!p.mayBuild()||!w.mayInteract(p,s.pos())||data.locked())return false;
        if((hand.is(VoidAperture.PORTABLE.get())&&s.face()==Direction.UP&&w.getBlockState(s.pos()).is(IRON.get())&&a==null||
            hand.is(item("latitude"))&&a!=null&&a.channel==0&&a.peer==null&&!a.natural()&&!a.worm()&&p.getUUID().equals(a.owner)&&!a.stocked())&&!p.isShiftKeyDown()){
            Gate.note(p,hand.is(item("latitude"))?"消耗经洞与纬图获得星图 · 潜行右击确认":"消耗经洞获得研究笔记 · 潜行右击确认");return true;
        }
        if(hand.is(VoidAperture.PORTABLE.get())&&s.face()==Direction.UP&&w.getBlockState(s.pos()).is(IRON.get())&&a==null){
            if(!p.isCreative())hand.shrink(1);
            Block.popResource(w,s.pos().above(),new ItemStack(item("notes")));
        }else if(hand.is(item("latitude"))&&a!=null&&!a.natural()&&!a.worm()&&a.peer==null&&a.channel==0&&p.getUUID().equals(a.owner)&&!a.stocked()&&data.ready(w,a)){
            data.detach(a);
            if(!p.isCreative())hand.shrink(1);
            Block.popResource(w,s.pos().relative(s.face()),new ItemStack(item("chart")));
        }else if(hand.is(item("tab"))&&w.getBlockEntity(s.pos()) instanceof R2Device d&&d.id().equals("vault")){
            R2Device.bind(p,hand,d);
        }else return false;
        w.sendParticles(ParticleTypes.END_ROD,s.pos().getX()+.5,s.pos().getY()+1,s.pos().getZ()+.5,18,.23,.25,.23,.04);
        return true;
    }
    public static boolean active(Level w,BlockPos pos){
        var state=w.getBlockState(pos);
        return state.is(SEEK.get())&&state.getValue(BlockStateProperties.LIT);
    }
    static final class Seeker extends Block implements EntityBlock {
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new MapEntity(pos,state);}
        Seeker(){super(Properties.copy(Blocks.ENCHANTING_TABLE).lightLevel(s->s.getValue(BlockStateProperties.LIT)?12:0));
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.LIT,false));}
        @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState s,BlockGetter w,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext c){
            return s.getValue(BlockStateProperties.LIT)?net.minecraft.world.phys.shapes.Shapes.or(net.minecraft.world.phys.shapes.Shapes.block(),Block.box(2,16,2,14,26,14)):net.minecraft.world.phys.shapes.Shapes.block();
        }
        @Override public net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext c){
            return net.minecraft.world.phys.shapes.Shapes.block();
        }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(BlockStateProperties.LIT);}
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player user,InteractionHand h,BlockHitResult hit){
            if(user instanceof ServerPlayer p&&w.mayInteract(p,pos)&&!p.isSpectator()){
                var held=p.getItemInHand(h);
                if(s.getValue(BlockStateProperties.LIT))Gate.note(p,HollowGate.enter(p,pos));
                else if(held.is(item("notes"))&&p.mayBuild()){
                    if(w.setBlock(pos,s.setValue(BlockStateProperties.LIT,true),3)&&!p.isCreative())held.shrink(1);
                }else Gate.note(p,"需要前人的研究笔记");
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
    static final class Broken extends Block {
        Broken(){super(Properties.copy(Blocks.OBSIDIAN).noLootTable());}
        @Override public InteractionResult use(BlockState s,Level w,BlockPos pos,Player user,InteractionHand h,BlockHitResult hit){
            if(user instanceof ServerPlayer p&&w.mayInteract(p,pos)&&p.mayBuild()&&HollowGate.broken(p,pos))w.removeBlock(pos,false);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
