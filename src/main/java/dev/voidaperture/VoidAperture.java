package dev.voidaperture;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.slf4j.Logger;

@Mod(VoidAperture.ID)
public final class VoidAperture {
    public static final String ID = "void_aperture";
    static final Logger LOG = LogUtils.getLogger();
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final RegistryObject<Item> STABLE = ITEMS.register("stable_shard", () -> new Item(new Item.Properties()));
    static final RegistryObject<Item> ASSIMILATED = ITEMS.register("assimilated_shard", () -> new Item(new Item.Properties()));
    static final RegistryObject<Item> CRYSTAL = ITEMS.register("crystal", CrystalItem::new);
    static final RegistryObject<Item> GOGGLES = ITEMS.register("goggles", GogglesItem::new);
    static final RegistryObject<Item> PORTABLE = ITEMS.register("portable_aperture", () -> new Item(new Item.Properties()));
    static final RegistryObject<Item> WORM_UPGRADE = ITEMS.register("wormhole_upgrade", () -> new Item(new Item.Properties()));
    static final RegistryObject<Item> WORM_PORTABLE = ITEMS.register("wormhole_portable", () -> new Item(new Item.Properties().stacksTo(1)));
    static final RegistryObject<Item> WORM_VIAL = ITEMS.register("wormhole_vial", () -> new Item(new Item.Properties().stacksTo(1)));
    static final RegistryObject<Item> KEY = ITEMS.register("anchor_key", () -> new Item(new Item.Properties().stacksTo(1)));

    static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);
    static final RegistryObject<MenuType<CrystalMenu>> SMITHING = MENUS.register("crystal_smithing",
            () -> new MenuType<>(CrystalMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<MenuType<AnchorMenu>> BUFFER = MENUS.register("anchor",
            () -> new MenuType<>(AnchorMenu::new, FeatureFlags.DEFAULT_FLAGS));

    static final RegistryObject<MenuType<WormMenu>> WORM_MENU = MENUS.register("wormhole",
            () -> new MenuType<>(WormMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<MenuType<SingularityMenu>> SINGULARITY_MENU = MENUS.register("singularity",
            () -> new MenuType<>(SingularityMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<MenuType<RelayMenu>> RELAY_MENU = MENUS.register("relay",
            () -> new MenuType<>(RelayMenu::new, FeatureFlags.DEFAULT_FLAGS));
    static final RegistryObject<MenuType<WarehouseMenu>> WAREHOUSE_MENU = MENUS.register("warehouse",
            () -> new MenuType<>(WarehouseMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public VoidAperture(FMLJavaModLoadingContext context) {
        var bus = context.getModEventBus();
        WarehouseBlocks.register(bus);
        ProcessControls.register(bus);
        FoldEnergy.register(bus);
        Industry.register(bus);
        dev.voidaperture.projection.ProjectionModule.register(bus);
        SingularityBlocks.register(bus,context);
        CriticalRing.register(bus);
        OrbitMachine.register(bus);
        OrbitMachine.setAdditionalClaim((level,pos) ->
                CriticalRing.claimed(level,pos) || Singularity.claimed(level,pos));
        BlackHoleCompass.register(bus);
        CreativeBlocksTab.register(bus);
        ITEMS.register(bus);
        LayerBlueprintMenu.register();
        DeviceOptions.register();
        MENUS.register(bus);
        context.registerConfig(net.minecraftforge.fml.config.ModConfig.Type.SERVER, NaturalPairs.SPEC);
        Visuals.register();
        dev.voidaperture.orbitprint.WarpReturn.register();
        bus.addListener(VoidAperture::creative);
    }

    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            ITEMS.getEntries().stream().map(RegistryObject::get)
                    .filter(i -> !(i instanceof BlockItem) && !ProcessControls.hiddenInCreative(i) && !FoldEnergy.hiddenInCreative(i))
                    .forEach(event::accept);
        }
    }
}
