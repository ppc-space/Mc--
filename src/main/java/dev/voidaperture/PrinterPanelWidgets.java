package dev.voidaperture;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Shared client-only widget with no direct block or inventory access. */
final class PrinterPanelWidgets {
    private final PrinterPanelData data;
    private final Button tab;
    private final Button[] actions = new Button[3];
    private final int kind;
    private boolean selected, initialized, building;

    PrinterPanelWidgets(PrinterPanelData data, int kind, IntConsumer send, Consumer<Button> add,
                         int tabX,int tabY,int x,int y,int width) {
        this.data=data;this.kind=kind;
        tab=dev.voidaperture.DaylightButton.make(Component.literal("施工蓝图"),b->selected=!selected).bounds(tabX,tabY,70,18).build();
        add.accept(tab);
        for(int i=0;i<actions.length;i++){
            int id=PrinterPanelData.PREVIEW+i;
            int spacing=width/3;
            actions[i]=dev.voidaperture.DaylightButton.make(Component.empty(),b->{if(data.suggests(id))send.accept(id);})
                    .bounds(x+i*spacing,y,spacing-3,18).build();
            add.accept(actions[i]);
        }
        sync();
    }
    boolean showing(){return selected && data.available();}
    void sync(){
        if(data.available()&&!initialized){
            initialized=true;
            selected=switch(data.status()){
                case READY, RUNNING, PAUSED, NEED_MATERIALS -> true;
                default -> false;
            };
        }
        if(building&&data.status()==BuildPrinter.Status.DONE)selected=false;
        building=data.status()==BuildPrinter.Status.RUNNING||data.status()==BuildPrinter.Status.PAUSED;
        tab.visible=data.available();
        tab.setMessage(Component.literal(showing()?"返回控制":"施工蓝图"));
        actions[0].setMessage(Component.literal(data.get(4)!=0?"关闭预览":"开启预览"));
        actions[1].setMessage(Component.literal(switch(data.status()){
            case RUNNING -> "暂停施工";
            case PAUSED -> "继续施工";
            default -> "逐格打印";
        }));
        ((DaylightButton)actions[1]).selected(data.status()==BuildPrinter.Status.READY||data.status()==BuildPrinter.Status.PAUSED);
        actions[2].setMessage(Component.literal("取消施工"));
        for(int i=0;i<actions.length;i++){
            actions[i].visible=showing()&&(i!=2||data.suggests(PrinterPanelData.CANCEL));
            actions[i].active=showing()&&data.suggests(PrinterPanelData.PREVIEW+i);
        }
    }
    private static void line(GuiGraphics graphics, Font font,int x,int y,int width,String s,int color){
        graphics.drawString(font,font.plainSubstrByWidth(s,width),x,y,color,false);
    }
    boolean draw(GuiGraphics g,Font f,int x,int y,int w,int ink,int dim){
        if(!showing())return false;
        String state=switch(data.status()){
            case READY -> "齐料，可以施工";
            case NEED_MATERIALS -> "背包材料不足";
            case BLOCKED -> "位置受阻或需现有仪器";
            case NOT_LOADED -> "等待区块自然加载";
            case DENIED -> "未通过权限或范围校验";
            case RUNNING -> "正在逐格施工";
            case PAUSED -> "已暂停";
            case DONE -> "所有实体格齐全";
            case FROZEN -> "旧施工账需要复核";
            case BUSY -> "已有另一项施工任务";
            case OFF -> "施工功能关闭";
        };
        line(g,f,x,y,w,state+" · 已有 "+data.get(1)+" · 待补 "+data.get(2),ink);
        line(g,f,x,y+15,w,"背包/缺格：实相框架 "+data.get(5)+"/"+data.get(6)
                +(kind==2?" · 紫水晶块 "+data.get(9)+"/"+data.get(10):" · 实相端口 "+data.get(7)+"/"+data.get(8)),ink);
        String note=switch(data.status()){
            case BLOCKED, DENIED, NOT_LOADED -> "首个问题位置  "+data.coordinates();
            default -> kind==2?"中央基础投影仪需手动安装，打印不会自动隔离。":"完成后返回，手动检查成型；不会自动绑定或启机。";
        };
        line(g,f,x,y+30,w,note,dim);
        return true;
    }
}
