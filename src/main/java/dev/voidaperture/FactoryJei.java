package dev.voidaperture;

import java.util.*;
import mezz.jei.api.*;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.*;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Optional client entry point. Recipe slots describe actual batches, never grant receipt NBT. */
@JeiPlugin
public final class FactoryJei implements IModPlugin {
    private static ResourceLocation id(String path){return ResourceLocation.fromNamespaceAndPath(VoidAperture.ID,path);}
    @Override public ResourceLocation getPluginUid(){return id("factory_jei");}
    private record Batch(String mode,R2Device.Work work,int count,int ticks,int rate,String second,String hint){}
    private final Map<String,List<Batch>> pages=new LinkedHashMap<>();
    private static ItemStack stack(String key){return new ItemStack(R2.item(key));}
    private static RecipeType<Batch> type(String key){return RecipeType.create(VoidAperture.ID,"factory/"+key,Batch.class);}

    public FactoryJei(){
        for(int i=0;i<Production.SIZE.length;i++){
            int n=Production.SIZE[i];
            pages.put("energy"+i+"2",List.of(new Batch("glass",R2Device.WORK.get("basic"),n,Production.TIME[i],
                R2Device.COST[i],null,"满批 "+n+" 件，尾批按比例缩短时间，向上取整。")));
        }
        for(String key:List.of("well","grow","forge","kettle","anneal","logic","abyss","spectrum")){
            var work=R2Device.WORK.get(key);
            String hint=switch(key){
                case "anneal"->"仅限空腔。第二格接收有效间隙物质，可在空腔内自动配送，强行退火会损毁原料。";
                case "logic"->"仅限空腔。按左侧顺序投入三种材料。";
                case "abyss"->"点火后在折光空腔内保护半径 64 格，另耗 2 LE/t。其他维度不扣保护费。范围吸收需另放下界之星并确认。";
                case "spectrum"->"空腔制件。与锁光井同高，光口相向，距离 ≤32 格。井另耗 0.02 LE/t。";
                default->"按折跃站分层图搭建，核心下方供电。副产物槽堵塞会停机。";
            };
            var list=new ArrayList<Batch>();
            list.add(new Batch("process",work,1,work.ticks(),work.price(),Production.extra(key),hint));
            if(key.equals("spectrum")){
                var scan=Production.SCAN;
                for(boolean found:List.of(true,false))list.add(new Batch(found?"scan_matter":"scan_diamond",scan,1,scan.ticks(),
                    scan.price(),found?"terminal_spatial_matter":"minecraft:diamond",
                    "空腔扫描，需锁光井对光。放置者"+(found?"已领过碑奖，副产有效间隙物质。":"未领过碑奖，副产钻石。")));
            }
            pages.put(key,list);
        }
    }
    @Override public void registerCategories(IRecipeCategoryRegistration r){
        for(var key:pages.keySet())r.addRecipeCategories(new Category(key,r.getJeiHelpers().getGuiHelper()));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        for(var key:pages.keySet())r.addRecipeCatalyst(stack(key),type(key));
    }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration r){
        r.addGuiContainerHandler(FactoryScreen.class,new IGuiContainerHandler<FactoryScreen>(){
            @Override public Collection<IGuiClickableArea> getGuiClickableAreas(FactoryScreen screen,double x,double y){
                String key=screen.id();
                return pages.containsKey(key)?List.of(IGuiClickableArea.createBasic(9,68,161,8,type(key))):List.of();
            }
        });
    }
    private static void info(IRecipeRegistration r,String keys,String text){
        for(String key:keys.split(" "))r.addItemStackInfo(stack(key),Component.literal(text));
    }
    @Override public void registerRecipes(IRecipeRegistration r){
        pages.forEach((key,list)->r.addRecipes(type(key),list));
        for(var id:FactoryPlan.ids()){
            var plan=FactoryPlan.of(id);
            info(r,id,plan.name+" · 宽深高 "+plan.size()+"。"+plan.materials()+"。折跃站目录按 Shift 预览，点击逐层查看。正面留作操作，核心上方留空、下方供电。");
        }
        info(r,"scope virtual stable_shard","在主世界新区块用示波器找裂隙。穿一件防御或韧性超过同部位钻石甲的护甲，从正面走入。崩塌会造成伤害，掉落 5 或 7 枚修饰碎片、1 枚虚拟稳定碎片和 3 块粗隙铁。");
        info(r,"latitude portable_aperture","准备两张纬图。用第一张与修饰容器、虚拟稳定碎片锻造 4 枚经洞。留一枚取笔记，另一枚配合第二张纬图制星图。");
        info(r,"notes","主手持经洞，潜行右击隙铁块顶面。消耗一枚经洞，隙铁块保留。右击寻光台激活一次即可共用。");
        info(r,"chart","把经洞挂在普通完整方块上。持纬图潜行右击自己未配对、空置的经洞。消耗纬图与经洞，掉落星图。");
        info(r,"guide light_seeker broken_monument","新生成的断环盆地沿东侧金线可达遗失碑，领取后潜行右击首碑可回入口。每人每碑可领取一次间隙物质和破碎暗淡碑。光导器跳过已领目标。放置破碎暗淡碑后右击返程。无保护时限 8 分钟。主手持 2 枚折光晶体右击遗迹空间锚，修复后半径 16 格内共享保护。");
        info(r,"field_stabilizer raw_refraction","空间锚用 2 枚折光晶体修复，潜行持 4 枚再右击扩至 24 格。空腔黑洞在同维度共享 64 格球形保护。临时稳定器每趟可用一次，右击暂停个人侵蚀 60 秒，共享保护期间保留余量。");
        info(r,"scope","空腔内手持示波器追踪。对空右击切换自动、漂流、结晶、裂谷；潜行右击切换全部主遗迹、新式主遗迹、区域分站、六景补全。自动优先补齐缺少的地区。到达入口后按指引领取。");
        info(r,"scope","逐风空港、棱镜天文台、地脉铸城与各自地区的旧式遗迹共享轮次。每三轮另奖控制板，每五轮另奖光学组件。漂流缆车站、分光晶室、裂谷泵房独立计轮，主遗迹与分站各完成一轮可额外获得折能燃料芯片。");
        info(r,"scope","六景图鉴按建筑分别累计。断舰坞、镜晶圣殿、深层熔井、逐风空港、棱镜天文台、地脉铸城各收录一座可获相钨合金锭 ×3。重复建筑留给下一册。示波器的六景补全只追踪本册缺少的建筑。");
        info(r,"scope plan","三地宝库每轮建材可建一座前哨，后续各期按期数消耗对应套数。每人每座领取一次，每凑齐三类另奖临时稳定器、隙铁锭与折光晶片。多余同类计入后续轮次。");
        info(r,"plan scope","空手潜行右击空间锚进城，潜行空手右击主控台返锚。主控台普通右击查看总览。二期后建造者用红石粉右击切换同主电池集中供能，五期持光导器右击可前往本人其他已加载枢纽。");
        info(r,"plan scope","同一座空间锚的三项设施修复后，集齐三图纸的玩家可用物质蓝图右击锚预览，30 秒内潜行右击逐期施工。示波器右击锚读取已加载的工业设备。缺损时蓝图可原址补修。");
        info(r,"logic spectrum anneal","工业城五期服务半径 16/24/36/48/72 格，每期节能 5%，四期起轨道在线额外节能 10%，重叠取最高。退火工坊原有 25% 节能保留，扫描仍受谐振塔加速。");
        info(r,"guide","光导器右击本人穹轨控制器，再右击四期基地锚绑定。已启动四臂免扣，其余每秒消耗 2 折能。选定后 30 秒内潜行右击控制器，可从相邻同主储能设备预充最多 120 秒备用。");
        info(r,"plan raw_refraction","集齐三张遗迹图纸后，在空腔手持物质蓝图寻找空腔之眼。从天衡遗城北阶下行，东、西、北透镜各需一枚折光晶体。90 秒内完成三镜，再于 45 秒内右击中央核心。超时不退还晶体。");
        info(r,"plan guide","右击档案终端收录个人图纸。手持物质蓝图对空右击查看图鉴，旧首区可在舰桥、档案室物资舱原位或东接驳站空间锚旁补录。已点亮的空间锚可修复三项设施，空手右击查询。导航阵列范围内持光导器潜行右击空气可回盆地入口。");
        info(r,"plan","新地形中，从首碑向东走到岔口。沿青线登上研究船，沿金线北上前往天衡遗城。采集物资舱可取得物质蓝图。");
        info(r,"anti basic_projector","操作基础物质投影仪的虚拟区块，累计 4096 次变化后投影过载，设备失效并掉落湮虚子。");
        info(r,"parallel","前四格放无附加数据且允许复制的矿石方块。校准耗 100 LE，每 1200 刻复制一轮。换样前暂停，清空四个产物槽并解除校准。");
        info(r,"harvester","紧贴自身发光等级至少 10 的光源，每刻收集 0.02 LE。最低档玻璃首件需 80 LE。");
        info(r,"polar freq","偏振微格每枚频基释放 1600 LE，峰值 8 LE/t。");
        for(int i=0;i<4;i++){
            info(r,"energy"+i+"0","燃烧值至少 200，每 40 点释放 1 LE。每块煤 40 LE。本机峰值 "+R2Device.le(R2Device.RATE[i])+" LE/t，内储 "+R2Device.le(R2Device.CAP[i])+" LE。");
            info(r,"energy"+i+"1","容量 "+R2Device.le(R2Device.BANK[i])+" LE。放在加工核心下方。电池不互充。");
        }
        info(r,"startup","依次右击同维度的折距货栈、满电高贵电池、完整四臂穹轨主控。消耗凭证和 64000 LE。");
        info(r,"vault tab","从统储中枢发起统储配对。用基维片右击中枢绑定，使用后远程访问。节点需加载，跨维打开和切换到异维节点各耗 1 LE。");
    }

    private static final class Category implements IRecipeCategory<Batch>{
        final String key;
        final IDrawable icon,background;
        Category(String key,IGuiHelper helper){
            this.key=key;icon=helper.createDrawableItemStack(stack(key));background=helper.createBlankDrawable(164,91);
        }
        public RecipeType<Batch> getRecipeType(){return type(key);}
        public Component getTitle(){return stack(key).getHoverName();}
        public IDrawable getBackground(){return background;}
        public IDrawable getIcon(){return icon;}
        public ResourceLocation getRegistryName(Batch b){return id("factory/"+key+"/"+b.mode());}
        public void setRecipe(IRecipeLayoutBuilder layout,Batch b,IFocusGroup focus){
            int x=4;
            for(var item:b.work().inputs()){
                layout.addSlot(RecipeIngredientRole.INPUT,x,16).setStandardSlotBackground().addItemStack(stack(item).copyWithCount(b.count()));
                x+=20;
            }
            layout.addSlot(RecipeIngredientRole.OUTPUT,115,16).setStandardSlotBackground().addItemStack(stack(b.work().output()).copyWithCount(b.count()));
            if(b.second()!=null)layout.addSlot(RecipeIngredientRole.OUTPUT,141,16).setStandardSlotBackground().addItemStack(stack(b.second()));
        }
        public void draw(Batch b,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
            var font=Minecraft.getInstance().font;
            int ink=0x243a43;
            g.drawString(font,b.mode().startsWith("scan")?"扫描输入":"投入",3,2,ink,false);
            g.drawString(font,b.second()==null?"产物":"主产  副产",114,2,ink,false);
            g.drawString(font,"→",80,20,0x157064,false);
            g.drawString(font,b.ticks()+" t   "+R2Device.le(b.rate())+" LE/t   "+R2Device.le(b.ticks()*b.rate())+" LE",3,39,ink,false);
            int y=53;
            for(var line:font.split(Component.literal(b.hint()),158)){
                g.drawString(font,line,3,y,0x375866,false);y+=11;
            }
        }
    }
}
