package dev.voidaperture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid=VoidAperture.ID,bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class OrbitScreen extends AbstractContainerScreen<OrbitMenu> {
    private Button layers,orderPage;
    private final Button[] orderControls=new Button[15];
    private final EditBox[] orderInput=new EditBox[4];
    private boolean orders,lend,guarantee,confirmPreset;
    private int preset, strategy;
    private static final String[] INPUT_LABELS={"目标量","折能预算","补库低位","补库高位"};
    private static final String[] INPUT_DEFAULTS={"6","180","0","0"};
    private int chosen;
    private final String[][] draft=new String[4][];
    private String sampleName(int arm){
        int id=menu.orderValue(49+arm)&65535;
        return id==0?"":font.plainSubstrByWidth(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Item.byId(id)).getHoverName().getString(),48);
    }
    private void choose(int id){
        draft[chosen]=java.util.Arrays.stream(orderInput).map(EditBox::getValue).toArray(String[]::new);
        chosen=id;
        int flags=menu.orderValue(31+4*id);
        lend=(flags&1)!=0;guarantee=(flags&2)!=0;
        for(int i=0;i<4;i++)orderInput[i].setValue(draft[id]==null?INPUT_DEFAULTS[i]:draft[id][i]);
        confirmPreset=false;updateButtons();
    }
    private final Button[] eject=new Button[4];
    private final Button[] operations=new Button[7];
    private static final String[] NAMES={"东臂","北臂","西臂","南臂","投入样本","领取产物","退回样本"};
    private final Button[] controls=new Button[16];
    private static final String[] ARMS={"E","N","W","S"};
    OrbitScreen(OrbitMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=258;imageHeight=236;}
    @SubscribeEvent public static void register(FMLClientSetupEvent e){e.enqueueWork(()->MenuScreens.register(OrbitMenu.TYPE.get(),OrbitScreen::new));}
    @Override protected void init(){
        super.init();for(int i=0;i<8;i++){
            int id=i;controls[i]=addRenderableWidget(OrbitButton.make(Component.translatable(i<4?"orbit.va.assemble":"orbit.va.pause"),b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+(i<4?138:194),topPos+28+(i%4)*20,52,18).build());
        }
        for(int i=8;i<16;i++){
            int id=i;int j=i-8;
            var label=i<12?Component.literal(ARMS[j]):Component.translatable("orbit.va.printer."+i);
            controls[i]=addRenderableWidget(OrbitButton.make(label,b->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
            }).bounds(leftPos+8+(j%4)*61,topPos+151+(j/4)*20,58,18).build());
        }
        layers=addRenderableWidget(OrbitButton.make(LayerBlueprintScreen.label("open"),b->{
            if(minecraft.gameMode!=null&&menu.layers())minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LayerBlueprintMenu.OPEN);
        }).bounds(leftPos+182,topPos+188,67,18).build());
        for(int i=0;i<7;i++){
            int id=i;
            operations[i]=addRenderableWidget(OrbitButton.make(Component.literal(NAMES[i]),b->{
                if(id<4)choose(id);
                else if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,32+4*(id-4)+chosen);
            }).bounds(leftPos+8+(i<4?i*61:(i-4)*81),topPos+(i<4?151:175),i<4?58:78,19).build());
        }
        for(int i=0;i<4;i++){
            int id=i;
            eject[i]=action("弹出",8+61*i,210,58,()->{
                if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,44+(menu.command()?chosen:id));
            });
        }
        orderPage=action("工单管理",8,196,78,()->{orders=!orders;confirmPreset=false;if(orders)choose(chosen);else updateButtons();});
        for(int i=0;i<4;i++){
            int j=i;
            var box=new EditBox(font,leftPos+8+j*61,topPos+160,57,15,Component.literal(INPUT_LABELS[j]));
            box.setMaxLength(j==1?7:5);box.setFilter(v->v.matches("[0-9]*"));
            box.setValue(INPUT_DEFAULTS[j]);orderInput[j]=addRenderableWidget(box);
        }
        orderControls[0]=action("开通工单",8,178,58,()->sendOrder(menu.orderValue(25)==0?1:14));
        orderControls[1]=action("提交／修改",69,178,58,()->sendOrder(0));
        orderControls[2]=action("取消订单",130,178,58,()->sendOrder(6));
        orderControls[3]=action("地面出货",191,178,58,()->sendOrder(2));
        orderControls[4]=action("让轨",89,196,48,()->{lend=!lend;updateButtons();});
        orderControls[5]=action("保底",140,196,48,()->{guarantee=!guarantee;updateButtons();});
        orderControls[6]=action("放入基片",191,196,58,()->sendOrder(3));
        orderControls[7]=action("预设 1",8,214,58,()->{preset=(preset+1)%4;confirmPreset=false;updateButtons();});
        orderControls[8]=action("保存预设",69,214,58,()->sendOrder(4));
        orderControls[9]=action("换样预览",130,214,58,()->{sendOrder(confirmPreset?13:5);confirmPreset=!confirmPreset;updateButtons();});
        orderControls[10]=action("返回基片",191,214,58,()->sendOrder(8));
        orderControls[11]=action("封存拆迁",167,109,82,()->sendOrder(7));
        orderControls[12]=action("同时开工",8,130,78,()->{strategy=(strategy+1)%3;updateButtons();});
        orderControls[13]=action("应用排程",90,130,78,()->sendOrder(strategy==0?11:strategy==1?9:10));
        orderControls[14]=action("分批供货",171,130,78,()->sendOrder(12));
        updateButtons();
    }
    private Button action(String label,int x,int y,int w,Runnable action){
        return addRenderableWidget(OrbitButton.make(Component.literal(label),b->action.run()).bounds(leftPos+x,topPos+y,w,16).build());
    }
    private int input(int i){
        try{return Integer.parseInt(orderInput[i].getValue());}
        catch(NumberFormatException bad){return 0;}
    }
    private void sendOrder(int op){
        int quantity=(op==4||op==5||op==13)?preset:input(0);
        OrbitOrdersWire.send(new OrbitOrdersWire.Edit(menu.containerId,op,chosen,quantity,input(1),input(2),input(3),
            (lend?1:0)|(guarantee?2:0)));
    }
    private void updateButtons(){
        for(int i=0;i<7;i++){
            ((OrbitButton)operations[i]).selected(i<4&&i==chosen);
            operations[i].visible=menu.command()&&(i<4||!orders);
            boolean live=menu.status()==1&&menu.value(chosen,0)>0;
            operations[i].active=i<4?i!=chosen:live&&switch(i){
                case 4->menu.value(chosen,2)==0;
                case 5->menu.value(chosen,1)>0;
                default->menu.value(chosen,0)==2&&menu.value(chosen,2)!=0&&menu.value(chosen,1)==0;
            };
            if(i<4){
                // On the order page the arm selector doubles as its live status row.
                var arm=operations[i];
                arm.setX(leftPos+(orders?8:8+i*61));
                arm.setY(topPos+(orders?28+i*20:151));
                arm.setWidth(orders?125:58);
                var label=Component.literal((i==chosen?"◆ ":"")+NAMES[i]);
                if(orders){
                    label.append("  ").append(Component.translatable("orbit.va.arm."+menu.value(i,0)));
                    int kind=menu.value(i,2);
                    if(kind!=0)label.append(" "+sampleName(i)+" "+menu.value(i,1)+(kind==2?"mB":""));
                }
                arm.setMessage(label);
            }
        }
        orderPage.visible=menu.command()&&menu.status()==1;
        orderPage.setMessage(Component.literal(orders?"返回手动操作":"工单与自动化"));
        for(int i=0;i<4;i++){
            int arm=menu.command()?chosen:i;
            var b=eject[i];
            b.visible=menu.status()==1&&(!menu.command()||i==0&&!orders);
            boolean granted=!menu.command()||(menu.orderValue(27)&(1<<arm))!=0;
            b.active=granted&&menu.value(arm,0)>0;
            b.setX(leftPos+(menu.command()?89:8+61*i));
            b.setY(topPos+(menu.command()?196:210));
            b.setWidth(menu.command()?159:58);
            String state=(menu.orderValue(57)&(1<<arm))!=0?"开":"关";
            b.setMessage(Component.literal(menu.command()?granted?NAMES[arm]+"自动弹出 · "+state:"请先在工单页授权出货":ARMS[i]+"弹出 "+state));
        }
        boolean owner=orders&&orderPage.visible,enabled=menu.orderValue(25)!=0;
        for(var box:orderInput){box.setVisible(owner);box.setEditable(owner);}
        for(var b:orderControls){b.visible=owner;b.active=owner;}
        orderControls[0].setMessage(Component.literal(enabled?"再做一单":"开通工单"));
        orderControls[0].active=owner&&(!enabled||menu.orderValue(53+chosen)!=0);
        orderControls[1].active=owner&&enabled&&menu.value(chosen,0)>0;
        orderControls[2].active=owner&&enabled;
        orderControls[3].setMessage(Component.literal((menu.orderValue(27)&(1<<chosen))!=0?"撤回出货":"授权出货"));
        orderControls[4].setMessage(Component.literal(lend?"让轨✓":"让轨×"));
        orderControls[5].setMessage(Component.literal(guarantee?"保底✓":"保底×"));
        orderControls[7].setMessage(Component.literal("预设 "+(preset+1)));
        orderControls[9].setMessage(Component.literal(confirmPreset?"确认换样":"换样预览"));
        orderControls[9].active=owner&&(menu.orderValue(47)&(1<<preset))!=0;
        orderControls[12].setMessage(Component.literal(new String[]{"同时开工","首批优先","本臂先做完整单"}[strategy]));
        orderControls[13].active=owner&&enabled;
        orderControls[14].setMessage(Component.literal((menu.orderValue(31+4*chosen)&4)!=0?"分批供货✓":"分批供货×"));
        orderControls[11].setMessage(Component.literal(menu.orderValue(66)!=0?"确认清空并拆迁":"封存拆迁"));
        layers.visible=menu.layers();layers.active=menu.layers();
        for(int i=8;i<16;i++){
            controls[i].visible=menu.printing();
            controls[i].active=menu.printing()&&(i<12?menu.status()<2:i==15?menu.registration():menu.printStatus()!=0);
            if(i<12)controls[i].setMessage(Component.literal((i-8==menu.selection()?"* ":"")+ARMS[i-8]));
        }
        for(int i=0;i<4;i++){
            controls[i].setMessage(menu.command()?Component.literal(menu.value(i,0)>0?"已接入":menu.status()==0&&i==0?"投产":"接入"):Component.translatable("orbit.va.assemble"));
            controls[i].active=(menu.status()==1||menu.status()==0&&i==0)&&menu.value(i,0)==0;
            controls[i+4].active=menu.status()==1&&menu.value(i,0)>0;
            controls[i+4].setMessage(Component.translatable(menu.value(i,0)==2?"orbit.va.resume":"orbit.va.pause"));
        }
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override protected void renderBg(GuiGraphics g,float delta,int mx,int my){
        int x=leftPos,y=topPos;
        g.fill(x+3,y-2,x+255,y+238,0xff58657d);
        g.fill(x-2,y+3,x+260,y+233,0xff58657d);
        g.fill(x,y,x+258,y+236,0xff100d1b);
        g.fill(x+3,y+2,x+255,y+26,0xff222339);
        g.fill(x+3,y+2,x+5,y+25,0xffd4af6a);
        for(int i=0;i<11;i++)
            g.fill(x+207+i*4,y+5,x+209+i*4,y+(i%5==0?11:8),i%5==0?0xffd4af6a:0xff65708b);
        for(int i=0;i<4;i++){
            int row=y+28+i*20;
            boolean selected=menu.command()&&chosen==i;
            int lamp=switch(menu.value(i,0)){
                case 1 -> menu.health(i)==0?0xff22d3ee:0xfff87171;
                case 2 -> 0xffd4af6a;
                case 3,4 -> 0xfff87171;
                default -> 0xff475569;
            };
            g.fill(x+8,row,x+133,row+18,selected?0xff342951:0xff1c1e31);
            g.fill(x+4,row+4,x+6,row+14,lamp);
            if(selected)g.fill(x+8,row,x+10,row+18,0xffa78bfa);
        }
        if(!orders){
            g.fill(x+8,y+121,x+249,y+148,0xff090913);
            g.fill(x+4,y+121,x+6,y+148,0xff59617b);
            if(menu.command()){
                g.fill(x+8,y+220,x+249,y+221,0xff333952);
                g.fill(x+8+61*chosen,y+220,x+66+61*chosen,y+222,0xffa78bfa);
            }
        }
    }
    private void fitted(GuiGraphics g,String text,int x,int y,int width,int ink){
        float scale=Math.min(1f,(float)width/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x,y+4,0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,-4,ink,false);
        g.pose().popPose();
    }
    @Override protected void renderLabels(GuiGraphics g,int mx,int my){
        g.drawString(font,title,8,5,0xffecf2ff,false);
        g.drawString(font,Component.translatable("orbit.va.status."+menu.status()),8,16,0xffb4a3ff,false);
        if(menu.command()&&menu.status()==1){
            String supply="折能 "+(menu.orderValue(48)&65535)+"  基片 "+menu.orderValue(26)+"/64";
            g.drawString(font,supply,248-font.width(supply),16,0xff67e8f9,false);
        }
        for(int i=0;i<4;i++){
            if(menu.command()&&orders)break;
            var state=menu.value(i,0);var kind=menu.value(i,2);
            var label=Component.literal(ARMS[i]+"  ").append(Component.translatable("orbit.va.arm."+state));
            if(menu.status()==1&&state!=0&&menu.health(i)!=0)label.append(" !");
            if(kind!=0)label.append(" "+sampleName(i)+" "+menu.value(i,1)+(kind==2?"mB":""));
            fitted(g,label.getString(),12,33+i*20,118,0xffecf2ff);
        }
        if(menu.command()){
            if(orders&&menu.status()==1){
                int index=28+4*chosen;
                fitted(g,"未交付 "+menu.orderValue(index)+"  批次 "+menu.orderValue(index+1)+"/"+menu.orderValue(index+2),9,108,154,0xffb4a3ff);
                int budget=menu.orderValue(58+chosen*2)|(menu.orderValue(59+chosen*2)<<15);
                boolean empty=budget==0&&menu.orderValue(index)>0;
                String note=empty?"预算已用完，请修改工单":"余预算 "+budget+" · 物品按件，流体按桶";
                fitted(g,note,9,119,154,empty?0xffff8989:0xffabbad1);
                for(int i=0;i<4;i++)g.drawString(font,INPUT_LABELS[i],8+61*i,149,0xffabbad1,false);
                return;
            }
            String hint=menu.status()==0?(menu.warped()?"五级折跃授权 · 空手点击投产":"主手持终极空间物质，点投产消耗 1 件"):"先选一臂，主手持样本或水桶、熔岩桶";
            g.drawString(font,hint,9,124,0xffb4a3ff,false);
            g.drawString(font,"空手取物，空桶取液。暂停并清仓可退样。",9,137,0xffabbad1,false);
            return;
        }
        g.drawString(font,Component.translatable("orbit.va.hint1"),8,126,0xff67e8f9,false);
        g.drawString(font,Component.translatable("orbit.va.hint2"),8,138,0xff67e8f9,false);
        if(menu.printing())g.drawString(font,font.plainSubstrByWidth(Component.translatable("orbit.va.printer.state",menu.missing(),
            Component.translatable("orbit.va.printer.status."+menu.printStatus())).getString(),169),8,192,0xffb4a3ff,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){renderBackground(g);super.render(g,mx,my,partial);renderTooltip(g,mx,my);}
}
