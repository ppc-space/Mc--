package dev.voidaperture;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import static java.lang.Math.*;
import static dev.voidaperture.ApertureArt.*;
import static dev.voidaperture.ApertureShell.*;

/** Orthographic proof of the source mesh, including the side walls and the inset. */
public final class ApertureProof {
    static final int BG=0x0a0e19, PAPER=0x111929, WHITE=0xe8effa, SOFT=0x94a6c5, MINT=0x74eee2;
    static final BufferedImage page=new BufferedImage(1320,880,BufferedImage.TYPE_INT_RGB);
    static final Graphics2D g=page.createGraphics();
    static final BufferedImage[] items=new BufferedImage[4];
    static BufferedImage atlas,block;
    static void fill(int x,int y,int w,int h,int color){g.setColor(new Color(color));g.fillRect(x,y,w,h);}
    static void label(String text,int x,int y,int size,int color,boolean center){
        boolean mono=text.chars().allMatch(c->c<128);
        g.setFont(new Font(mono?"Consolas":"Microsoft YaHei",size>=25?1:0,size));g.setColor(new Color(color));
        g.drawString(text,x-(center?g.getFontMetrics().stringWidth(text)/2:0),y);
    }
    static void sprite(BufferedImage img,int x,int y,int w){g.drawImage(img,x-w/2,y-w/2,w,w,null);}
    static int shade(int rgb,int k){
        int c=0;
        for(int j=0;j<24;j+=8)c|=(((rgb>>j)&255)*k/255)<<j;
        return c;
    }
    static void render(int cx,int cy,double scale,double yaw,double pitch,boolean mounted){
        double a=toRadians(yaw),b=toRadians(pitch);
        double i=cos(a)*scale,j=sin(a)*sin(b)*scale,k=cos(b)*scale,l=-sin(a)*scale,m=cos(a)*sin(b)*scale;
        double x0=cx-16*i+(mounted?16:0)*l,y0=cy-16*(j+k)+(mounted?16:0)*m;
        int radius=(int)(scale*(mounted?26:19));
        for(int y=cy-radius;y<=cy+radius;y++)for(int x=cx-radius;x<=cx+radius;x++){
            double u=(x+.5-x0)/i,v=(y+.5-y0-j*u)/k,du=-l/i,dv=-(m+j*du)/k;
            int color=0;
            if(mounted){
                double z=min(0,min((32-u)/du,v/-dv));
                double sx=u+z*du,sy=v+z*dv;
                if(z>=-32&&sx>=0&&sy<=32){
                    int col=z==0?230:sx>31.999?150:255;
                    double tx=sx,ty=sy;
                    if(z<0){if(sx>31.999)tx=-z;else ty=z+32;}
                    color=shade(block.getRGB(min(15,max(0,(int)(tx/2))),min(15,max(0,(int)(ty/2)))),col)|0xff000000;
                }
            }
            // Trace from the mount to the viewer, comparing each depth transition.
            for(int z=0;z<=5;z++){
                double p=u+du*z,q=v+dv*z;
                int ix=(int)floor(p),iy=(int)floor(q);
                if(z>0&&depth(ix,iy)==z)color=items[0].getRGB(ix,iy);
                if(z<5){
                    double xCross=(ix+1-p)/du,yCross=(iy-q)/dv;
                    for(int hit=0;hit<2;hit++){
                        boolean horizontal=xCross<yCross;
                        if(min(xCross,yCross)>1)break;
                        if(depth(ix,iy)>z){
                            if(horizontal&&depth(ix+1,iy)<=z)color=shade(items[0].getRGB(14,2),75)|0xff000000;
                            if(!horizontal&&depth(ix,iy-1)<=z)color=shade(items[0].getRGB(14,2),170)|0xff000000;
                        }
                        if(horizontal){ix++;xCross=2;}else{iy--;yCross=2;}
                    }
                }
            }
            if(color!=0)page.setRGB(x,y,color);
        }
    }
    static void verify(){
        int[][] occupied=new int[32][32];
        for(var b:BOXES)for(int y=b.y();y<b.y()+b.h();y++)for(int x=b.x();x<b.x()+b.w();x++){
            if(occupied[y][x]!=0)throw new AssertionError("overlap");
            occupied[y][x]=b.depth();
        }
        int area=0,wall=0;
        for(var e:EDGES)wall+=(abs(e.x()-e.endX())+abs(e.y()-e.endY()))*(e.high()-e.low());
        for(int y=0;y<=32;y++)for(int x=0;x<=32;x++){
            area+=abs(depth(x,y)-depth(x-1,y))+abs(depth(x,y)-depth(x,y-1));
            if(x==32||y==32)continue;
            if(occupied[y][x]!=depth(x,y))throw new AssertionError("gap");
            for(int f=0;f<4;f++)for(int s=0;s<4;s++){
                int rgba=atlas.getRGB(s*32+x,f*32+y);
                if((rgba>>>24)!=(depth(x,y)==0?0:255))throw new AssertionError("mask "+x+" "+y);
                if(s==1 && items[f].getRGB(x,y)!=rgba)throw new AssertionError("item UV");
            }
        }
        if(area!=wall)throw new AssertionError("wall area");
        System.out.println("Verified 16 states, 4 items, "+BOXES.size()+" face tiles and "+EDGES.size()+" wall segments.");
    }
    public static void main(String[] args)throws Exception{
        Files.createDirectories(OUT);
        for(int f=0;f<4;f++)items[f]=ImageIO.read(ASSETS.resolve("textures/item/"+ITEMS[f]+".png").toFile());
        atlas=ImageIO.read(ASSETS.resolve("textures/aperture/shell.png").toFile());
        var models=ASSETS.resolve("models/item");
        if(!Files.readString(models.resolve("aperture_frame.json")).replace("\r\n","\n").equals(model()))
            throw new AssertionError("Item geometry differs from mounted shell. Rebuild with ApertureArt.");
        if(atlas.getWidth()!=128||atlas.getHeight()!=128)throw new AssertionError("Invalid shell atlas size");
        for(int i=0;i<ITEMS.length;i++){
            String name=ITEMS[i];
            String json=Files.readString(models.resolve(name+".json")).replaceAll("\\s+","");
            if(!json.contains("\"parent\":\"void_aperture:item/aperture_frame\"")
                    ||!json.contains("\"face\":\"void_aperture:item/"+name+"\"")
                    ||items[i].getWidth()!=32||items[i].getHeight()!=32)
                throw new AssertionError("Invalid item binding: "+name);
        }
        verify();
        if(args.length>0 && args[0].equals("--check"))return;
        block=ImageIO.read(ASSETS.resolve("textures/block/rift_iron_block.png").toFile());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        fill(0,0,1320,880,BG);
        label("虚空孔隙   /   便携式洞",45,66,34,WHITE,false);
        label("VOID APERTURE   /   R4",1042,62,19,MINT,false);
        fill(44,100,590,516,PAPER);
        for(int x=71;x<620;x+=25)for(int y=125;y<610;y+=25)fill(x,y,2,2,0x263449);
        label("隙铁块挂载",68,142,19,SOFT,false);
        render(346,359,10.65,30,19,true);
        fill(658,100,618,247,PAPER);
        label("经洞模型",682,139,21,WHITE,false);
        var old=OUT.resolve("old.png");
        if(Files.exists(old)){
            sprite(ImageIO.read(old.toFile()),768,225,144);
            label("R3 物品",768,320,18,SOFT,true);
        }
        sprite(items[0],960,225,144);
        label("新版正面",960,320,18,SOFT,true);
        render(1162,222,4.5,44,15,false);
        label("挂载侧视",1162,320,18,SOFT,true);
        fill(658,369,618,247,PAPER);
        label("连接状态",682,411,21,WHITE,false);
        for(int s=0;s<4;s++){
            int cx=745+s*148;
            sprite(atlas.getSubimage(32*s,0,32,32),cx,494,128);
            label(STATUS[s],cx,588,18,SOFT,true);
        }
        for(int f=0;f<4;f++){
            int px=44+f*312;
            fill(px,642,296,158,PAPER);fill(px,642,296,3,PAINT[f]);
            sprite(items[f],px+78,721,128);
            label(NAMES[f],px+153,716,22,WHITE,false);
            label(new String[]{"APERTURE","WORMHOLE","FEED","POWER"}[f],px+154,749,16,HOT[f],false);
        }
        label("离线模型预览     /     物品材质 32 × 32     /     挂载外壳 3 层",46,849,18,SOFT,false);
        g.dispose();
        ImageIO.write(page,"png",OUT.resolve("R4.png").toFile());
    }
}
