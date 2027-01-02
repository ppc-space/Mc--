package dev.voidaperture.compat.jei;

import dev.voidaperture.StructureGuide;
import dev.voidaperture.StructureGuide.Cell;
import dev.voidaperture.StructureGuide.Plan;
import dev.voidaperture.StructureGuide.Role;
import dev.voidaperture.VoidAperture;
import dev.voidaperture.BlockGuide;
import dev.voidaperture.Industry;
import dev.voidaperture.Industry.Job;
import java.util.*;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;

/** Only JEI loads this class. No common mod initialization or server code refers to its API. */
@JeiPlugin
public final class VoidApertureJei implements IModPlugin {
    private static final String ID=VoidAperture.ID;
    private static final String KEY="jei."+ID;
    private static final RecipeType<Job> WORK=RecipeType.create(ID,"workshop",Job.class);
    private List<Plan> plans;
    private List<Plan> plans(){
        if(plans==null){
            plans=new ArrayList<>(StructureGuide.plans());
            for(var plan:StructureGuide.stationPlans())
                if(dev.voidaperture.FactoryPlan.of(plan.path())!=null)plans.add(plan);
        }
        return plans;
    }
    private static ResourceLocation id(String path){return new ResourceLocation(ID,path);}
    private static Component tr(String suffix,Object... args){return Component.translatable(KEY+"."+suffix,args);}
    private static RecipeType<Layer> type(Plan plan){return RecipeType.create(ID,"structure_"+plan.path(),Layer.class);}

    @Override public void onRuntimeAvailable(mezz.jei.api.runtime.IJeiRuntime runtime){
        var level=Minecraft.getInstance().level;
        if(level==null)return;
        var wrong=level.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)
            .stream().filter(recipe->Industry.wrongBook(recipe,Industry.clientActive())).toList();
        runtime.getRecipeManager().hideRecipes(mezz.jei.api.constants.RecipeTypes.CRAFTING,wrong);
    }
    @Override public ResourceLocation getPluginUid(){return id("compat_jei");}
    @Override public void registerCategories(IRecipeCategoryRegistration registration) {
        var helper=registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new WorkCategory(helper));
        for(var plan:plans())registration.addRecipeCategories(new LayerCategory(plan,helper));
    }
    @Override public void registerRecipes(IRecipeRegistration registration) {
        for(var plan:plans()) {
            var rows=new ArrayList<Layer>(plan.height());
            for(int y=0;y<plan.height();y++) {
                var cells=new ArrayList<Cell>();
                for(var c:plan.cells())if(c.pos().getY()==y)cells.add(c);
                rows.add(new Layer(y,List.copyOf(cells)));
            }
            registration.addRecipes(type(plan),rows);
        }
        // No invented ItemStack outputs or transfer handler; true shaped/shapeless recipes are picked up by JEI itself.
        if(Industry.clientActive()){
            registration.addRecipes(WORK,Industry.jobs());
            registration.addItemStackInfo(new ItemStack(Industry.item("fold_generator")),
                Component.literal("折能燃料芯片每片 400 点，每刻向相邻储能设备输送最多 8 点。"));
        }
        registerBlockInfo(registration);
        var scope = ForgeRegistries.ITEMS.getValue(id("scope"));
        if (scope != null) registration.addItemStackInfo(new ItemStack(scope), BlockGuide.overview());
        var journal = ForgeRegistries.ITEMS.getValue(id("hollow_journal"));
        if (journal != null)
            registration.addItemStackInfo(new ItemStack(journal),
                    Component.translatable("journal.void_aperture.item_hint"));
        info(registration,"terminal_spatial_matter","exploration_only");
        info(registration,"singularity_core","collapse_assembly");
        info(registration,"orbit_controller","orbit_authorization");
        info(registration,"terminal_projector","terminal_assembly");
    }
    private static void registerBlockInfo(IRecipeRegistration registration) {
        var generated = new LinkedHashMap<String, List<Component>>();
        for (var key : ForgeRegistries.BLOCKS.getKeys()) {
            if (!ID.equals(key.getNamespace())) continue;
            var block = ForgeRegistries.BLOCKS.getValue(key);
            if (block == null) continue;
            var purpose = BlockGuide.purpose(block);
            if (purpose == null) continue;
            var stack = new ItemStack(block);
            if (!stack.isEmpty()) {
                registration.addItemStackInfo(stack, purpose);
            } else {
                String entry = generatedBlockEntry(key.getPath());
                generated.computeIfAbsent(entry, ignored -> new ArrayList<>())
                    .add(block.getName().copy().append(" · ").append(purpose));
            }
        }
        generated.forEach((entry, lines) -> {
            var item = ForgeRegistries.ITEMS.getValue(id(entry));
            if (item != null) registration.addItemStackInfo(new ItemStack(item), lines.toArray(Component[]::new));
        });
    }

    private static String generatedBlockEntry(String path) {
        if (path.startsWith("civic_")) return "plan";
        if (path.startsWith("orbit_")) return "orbit_printer_core";
        return switch (path) {
            case "projection_image" -> "basic_projector";
            case "terminal_image" -> "terminal_projector";
            default -> "scope";
        };
    }

    private static void info(IRecipeRegistration registration,String path,String text) {
        var item=ForgeRegistries.ITEMS.getValue(id(path));
        if(item!=null)registration.addItemStackInfo(new ItemStack(item),tr(text));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if(Industry.clientActive())Industry.jobs().stream().map(Job::station).distinct()
            .forEach(station->registration.addRecipeCatalyst(new ItemStack(Industry.item(station)),WORK));
        for(var plan:plans())registration.addRecipeCatalyst(new ItemStack(plan.core()),type(plan));
    }

    private static final class WorkCategory implements IRecipeCategory<Job>{
        private final IDrawable icon,background;
        WorkCategory(IGuiHelper helper){
            icon=helper.createDrawableItemStack(new ItemStack(Industry.item("precision_assembler")));
            background=helper.createBlankDrawable(158,68);
        }
        @Override public IDrawable getIcon(){return icon;}
        @Override public IDrawable getBackground(){return background;}
        @Override public Component getTitle(){return Component.literal("虚空孔隙 · 工业加工");}
        @Override public RecipeType<Job> getRecipeType(){return WORK;}
        @Override public ResourceLocation getRegistryName(Job job){return id("workshop/"+job.station()+"/"+job.output().id().split(":")[1]);}
        @Override public void setRecipe(IRecipeLayoutBuilder builder,Job job,IFocusGroup focuses){
            builder.addSlot(RecipeIngredientRole.CATALYST,2,1).addItemStack(new ItemStack(Industry.item(job.station())));
            for(int i=0;i<job.inputs().size();i++)
                builder.addSlot(RecipeIngredientRole.INPUT,2+19*i,24).setStandardSlotBackground().addItemStack(job.inputs().get(i).stack());
            builder.addSlot(RecipeIngredientRole.OUTPUT,138,24).setStandardSlotBackground().addItemStack(job.output().stack());
        }
        @Override public void draw(Job j,IRecipeSlotsView views,GuiGraphics g,double x,double y){
            var font=Minecraft.getInstance().font;
            g.drawString(font,new ItemStack(Industry.item(j.station())).getHoverName(),22,5,0x273d45,false);
            g.drawString(font,"→",119,28,0x273d45,false);
            g.drawString(font,j.ticks()+" 刻  /  "+j.energy()+" 折能",3,50,0x273d45,false);
        }
    }
    private record Layer(int y,List<Cell> cells) {}

    private static final class LayerCategory implements IRecipeCategory<Layer> {
        private static final int INK=0x252a2e;
        private final Plan plan;
        private final RecipeType<Layer> type;
        private final IDrawable icon,background;
        private final StructureGuidePanel panel;
        LayerCategory(Plan plan,IGuiHelper helper){
            this.plan=plan;
            type=type(plan);
            icon=helper.createDrawableItemStack(new ItemStack(plan.core()));
            background=helper.createBlankDrawable(StructureGuidePanel.WIDTH,StructureGuidePanel.HEIGHT);
            panel=new StructureGuidePanel(plan.width(),plan.depth(),plan.minX(),plan.minZ(),plan.materials().size());
        }
        @Override public IDrawable getBackground(){return background;}
        @Override public RecipeType<Layer> getRecipeType(){return type;}
        @Override public Component getTitle(){return dev.voidaperture.FactoryPlan.of(plan.path())==null?tr("plan."+plan.path()):plan.core().getName();}
        @Override public IDrawable getIcon(){return icon;}
        @Override public ResourceLocation getRegistryName(Layer layer){return id("structure/"+plan.path()+"/"+layer.y());}
        @Override public void setRecipe(IRecipeLayoutBuilder builder,Layer layer,IFocusGroup focuses) {
            int idx=0;
            for(var e:plan.materials().entrySet()){
                Block block=e.getKey();
                int total=e.getValue();
                long count=layer.cells().stream().filter(c->c.block()==block).count();
                builder.addSlot(RecipeIngredientRole.INPUT,panel.materialX(idx),panel.materialY(idx)).setStandardSlotBackground()
                    .addItemStack(new ItemStack(block))
                    .addRichTooltipCallback((slot,tooltip)->tooltip.add(tr("counts",total,count)));
                idx++;
            }
        }
        private int x(Cell cell){return panel.pixelX(cell.pos().getX());}
        private int y(Cell cell){return panel.pixelY(cell.pos().getZ());}
        @Override public void draw(Layer layer,IRecipeSlotsView views,GuiGraphics g,double mx,double my) {
            var font=Minecraft.getInstance().font;
            g.drawString(font,tr("layer",layer.y(),plan.height()-1),2,2,INK,false);
            g.drawString(font,tr("totals",plan.solid(),plan.keepClear()),2,12,INK,false);
            g.drawString(font,tr("materials"),98,25,INK,false);
            int step=panel.step;
            g.fill(StructureGuidePanel.MAP_X,StructureGuidePanel.MAP_Y,
                StructureGuidePanel.MAP_X+StructureGuidePanel.MAP_SIZE,StructureGuidePanel.MAP_Y+StructureGuidePanel.MAP_SIZE,0xffd3e3eb);
            for(var cell:layer.cells()){
                int x=x(cell), y=y(cell), edge=step>=6?1:0;
                if(cell.role()==Role.CLEAR){
                    g.fill(x,y,x+step-edge,y+step-edge,cell.role().color);
                    if(step>=4)g.fill(x+1,y+1,x+step-1,y+step-1,0xffd3e3eb);
                    else if(step==2)g.fill(x,y,x+1,y+1,0xff427787);
                    if(step>=12)g.drawString(font,"×",x+(step-6)/2,y+(step-7)/2,0xff284c60,false);
                } else {
                    g.fill(x,y,x+step-edge,y+step-edge,cell.role().color);
                    if(dev.voidaperture.FactoryPlan.of(plan.path())!=null){
                        g.pose().pushPose();
                        g.pose().translate(x,y,0);
                        float scale=(step-edge)/16f;
                        g.pose().scale(scale,scale,1);
                        g.renderItem(new ItemStack(cell.block()),0,0);
                        g.pose().popPose();
                    }else if(step>=12){
                        String symbol=cell.role()==Role.CORE?"◆":cell.face()!=null?arrow(cell.face()):"·";
                        g.drawString(font,symbol,x+(step-font.width(symbol))/2,y+(step-7)/2,0xff101722,false);
                    }
                }
            }
            int i=0;
            for(int count:plan.materials().values()){
                var number=Integer.toString(count);
                g.drawString(font,number,panel.materialX(i)+36-font.width(number),panel.materialY(i)+5,INK,false);
                i++;
            }
            g.drawString(font,tr("legend_compact"),2,107,INK,false);
            if(layer.cells().isEmpty())g.drawCenteredString(font,tr("empty_compact"),44,60,0xff19394b);
        }

        @Override public void getTooltip(ITooltipBuilder tooltip,Layer layer,IRecipeSlotsView views,double mx,double my) {
            if(!panel.inside(mx,my))return;
            int px=panel.cellX(mx),pz=panel.cellZ(my);
            for(var cell:layer.cells()){
                if(cell.pos().getX()!=px||cell.pos().getZ()!=pz)continue;
                tooltip.add(tr("role."+cell.role().name().toLowerCase(Locale.ROOT)));
                if(cell.block()!=null&&cell.block()!=Blocks.AIR)tooltip.add(cell.block().getName());
                if(cell.face()!=null)tooltip.add(tr("face",tr("dir."+cell.face().getName())));
                tooltip.add(tr("relative",px,layer.y(),pz));
                return;
            }
        }

        private static String arrow(net.minecraft.core.Direction direction) {
            return switch(direction){case NORTH->"↑";case SOUTH->"↓";case EAST->"→";case WEST->"←";default->"·";};
        }
    }
}
