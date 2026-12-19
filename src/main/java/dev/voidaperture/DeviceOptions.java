package dev.voidaperture;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.RegistryObject;

/** A short-lived, server-authored list. Only a button index ever travels back. */
public final class DeviceOptions extends AbstractContainerMenu {
    static final RegistryObject<MenuType<DeviceOptions>> TYPE=VoidAperture.MENUS.register("device_options",
        ()->IForgeMenuType.create(DeviceOptions::new));
    static void register(){}
    final Component info;
    final List<String> options;
    private final IntConsumer action;
    private final ServerPlayer owner;
    private final ServerLevel world;
    private final BlockPos pos;
    private final Block block;
    private boolean used;

    private DeviceOptions(int id,Inventory inv,FriendlyByteBuf buf){
        this(id,null,null,buf.readComponent(),buf.readList(b->b.readUtf(80)),null);
    }
    private DeviceOptions(int id,ServerPlayer owner,BlockPos pos,Component info,List<String> options,IntConsumer action){
        super(TYPE.get(),id);
        this.owner=owner;world=owner==null?null:owner.serverLevel();this.pos=pos;
        block=world==null?null:world.getBlockState(pos).getBlock();
        this.info=info;this.options=List.copyOf(options);this.action=action;
    }
    public static void open(ServerPlayer p,BlockPos pos,String title,Component info,IntConsumer action,String... labels){
        if(labels.length==0||labels.length>6||!valid(p,p.serverLevel(),pos))return;
        var choices=List.of(labels);
        NetworkHooks.openScreen(p,new SimpleMenuProvider((id,inv,v)->
            new DeviceOptions(id,p,pos.immutable(),info,choices,action),Component.literal(title)),
            buf->{buf.writeComponent(info);buf.writeCollection(choices,(b,s)->b.writeUtf(s,80));});
    }
    private static boolean valid(ServerPlayer p,ServerLevel level,BlockPos at){
        return p.serverLevel()==level&&level.getServer().isSameThread()&&p.isAlive()&&!p.isSpectator()&&p.mayBuild()
            &&!(p instanceof net.minecraftforge.common.util.FakePlayer)&&level.hasChunkAt(at)
            &&at.distToCenterSqr(p.position())<=36&&level.getWorldBorder().isWithinBounds(at)&&level.mayInteract(p,at);
    }
    @Override public boolean stillValid(Player p){
        return owner==null?p.level().isClientSide:p==owner&&!used&&valid(owner,world,pos)&&world.getBlockState(pos).is(block);
    }
    @Override public boolean clickMenuButton(Player viewer,int id){
        if(owner==null||viewer.containerMenu!=this||id<0||id>=options.size()||!getCarried().isEmpty()||!stillValid(viewer))return false;
        used=true;owner.closeContainer();
        if(valid(owner,world,pos)&&world.getBlockState(pos).is(block))action.accept(id);
        return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
