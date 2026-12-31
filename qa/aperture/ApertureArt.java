package dev.voidaperture;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.util.StringJoiner;
import static java.lang.Math.*;
import static dev.voidaperture.ApertureShell.*;

/** Run from the project root with the JDK. All coordinates are authored for the 32px shell. */
public final class ApertureArt {
    static final Path ASSETS = Path.of("src/main/resources/assets/void_aperture");
    static final Path OUT = Path.of("build/aperture");
    static final String[] ITEMS = {"portable_aperture","wormhole_portable","feed_aperture","power_aperture"};
    static final String[] NAMES = {"经洞","便携式虫洞","供料洞","能量洞"};
    static final String[] STATUS = {"未配对","已连接","暂停 / 等待","连接失效"};
    static final int[] STEEL = {0x080913,0x141527,0x24283e,0x38435d,0x53647b,0x8295aa,0xbbcddc,0xeffaff};
    static final int[] RIM = {0x16122b,0x402957,0x604597,0x8864d4,0xbb99ff,0xf0dfff};
    static final int[] PAINT = {0x8d72ff,0x4bf2ca,0xff9843,0x46bcff};
    static final int[] HOT = {0x7af5ff,0x9affee,0xffdb82,0x8bedff};
    static final int[] SIGNAL = {0x7156b4,0x18dccc,0xf7a53d,0xff415d};
    static int mix(int a,int b,double f){
        f=max(0,min(1,f));
        int out=0;
        for(int k=0;k<=16;k+=8)out|=(int)round(((a>>k)&255)*(1-f)+((b>>k)&255)*f)<<k;
        return out;
    }
    static void pixel(BufferedImage im,int x,int y,int color){im.setRGB(x,y,0xff000000|color);}
    static void ink(BufferedImage im,int x,int y,int[] palette,String... rows){
        for(int v=0;v<rows.length;v++)for(int u=0;u<rows[v].length();u++){
            char c=rows[v].charAt(u);
            if(c!='.')pixel(im,x+u,y+v,palette[c-'0']);
        }
    }
    static int metal(int x,int y){
        double a=x-15.5,b=y-15.5,r=hypot(a,b);
        double light=-(a+b*.86)/r;
        boolean top=light>.25;
        int t=light>.8?5:top?4:light>-.35?3:2;
        if(depth(x-1,y)==0 || depth(x,y-1)==0)return STEEL[top?1:0];
        if(depth(x+1,y)==0 || depth(x,y+1)==0)return STEEL[0];
        if(r<11.1)return STEEL[0];
        if(r<12.1)return RIM[top?1:2];
        if(r>13.25)return STEEL[min(6,t+1)];
        return STEEL[t];
    }
    static int lens(int x,int y,int f,int state){
        double u=x-15.5,v=y-15.5,r=hypot(u,v),a=atan2(v,u);
        int hue=PAINT[f],hot=HOT[f];
        double swirl=sin(a*2+1.1*r+.25), flare=cos(a*2+1.64);
        int tint=mix(hue,hot, (.5+.5*cos(a+2))*(f==0?1:.7));
        int c=0x070611;
        if(r>8.9)c=mix(tint,0xffffff,flare>.66?.62:0);
        else if(r>8)c=mix(0x130b35,tint,.30+.29*flare);
        else if(r>4.4){
            double q=(r-4.4)/3.6;
            c=mix(0x0e0923,hue,q*(.23+.19*swirl));
            if(swirl>.83 && r>5.8)c=mix(c,tint,.31);
        }
        if(f==0){
            // Twin lensed arcs and a quiet central shadow.
            double s=v+.39*u, t=hypot(u*.91,s*2.05);
            if(t<8.3 && t>6.2 && (s>0 || r>5))c=mix(c,tint,.75);
            if(t<7.7 && t>6.55 && (s>0 || r>5))c=mix(hot,0xf2eaff,.46);
            if(r<3.5 && s<2.7)c=0x04030d;
        }
        if(f==1){
            double s=v+.52*u;
            for(int h:new int[]{-2,2}){
                double ring=hypot(u,(s-h)*2);
                if(ring>5.1 && ring<7)c=(s-h>0)==(h>0)?0xabfff2:0x3985ba;
            }
        }
        if(state==0)c=mix(c,0x17132c,.54);
        if(state==2)c=mix(c,0x0a0816,.58);
        if(state==3)c=mix(c,0x1e0a16,.67);
        return c;
    }
    static BufferedImage draw(int f,int state){
        var im=new BufferedImage(32,32,BufferedImage.TYPE_INT_ARGB);
        int hue=PAINT[f],hot=HOT[f],sig=SIGNAL[state];
        for(int y=0;y<32;y++)for(int x=0;x<32;x++){
            int z=depth(x,y);
            if(z>0)pixel(im,x,y,z==1?lens(x,y,f,state):metal(x,y));
        }
        // Four titanium corner jaws, gold locking studs, and a recessed prism seam.
        for(int i=0;i<4;i++){
            boolean right=(i&1)>0, down=(i&2)>0;
            int light=(right?0:1)+(down?0:1);
            int[] ramp={STEEL[0],STEEL[1],STEEL[2],STEEL[3+light],STEEL[4+light],STEEL[5+light],
                0xac6938,0xffdb91,mix(hue,0x0e0a25,.48),hue};
            String[] jaw={".......01",".....0154","....15443","...154321","..1543018",".15430189",".1430199.",".14218...",".1318...."};
            for(int j=0;j<jaw.length;j++)for(int k=0;k<jaw[j].length();k++){
                int x=k+3,y=j+3;
                if(right)x=31-x;
                if(down)y=31-y;
                char c=jaw[j].charAt(k);
                if(c!='.'&&depth(x,y)==3)pixel(im,x,y,ramp[c-'0']);
            }
            int x=right?25:6,y=down?25:6;
            pixel(im,x,y,0x171328);pixel(im,x+(right?-1:1),y,0xffce77);
            pixel(im,x,y+(down?-1:1),0xcd8a45);
        }
        // Opposing clamps have two independent light wells.
        for(int side=0;side<4;side++){
            int l=side==0?2:side==3?1:0;
            int[] p={STEEL[0],STEEL[1],STEEL[2],STEEL[2+l],STEEL[3+l],STEEL[4+l],
                mix(sig,0x080710,.5),sig,mix(sig,0xffffff,.52),0x100e1c};
            String[] rail=switch(state){
                case 0->new String[]{"00000000","05444430","14000031","03066220"};
                case 1->new String[]{"00000000","05444430","14000031","03877720"};
                case 2->new String[]{"00000000","05444430","14700731","03800720"};
                default->new String[]{"00000000","05477430","14000031","03788720"};
            };
            if(side%2==1)rail=new String[]{"00000000","05444430","13011031","02788720"};
            for(int j=0;j<4;j++)for(int k=0;k<8;k++){
                int x=12+k,y=1+j;
                for(int r=0;r<side;r++){int a=x;x=31-y;y=a;}
                pixel(im,x,y,p[rail[j].charAt(k)-'0']);
            }
        }
        int[] glyph={0x140c27,mix(hue,0x080710,.52),hue,hot,0xfff9d9};
        if(f==2)ink(im,11,10,glyph,
                "0033333300","0332222230","0022222200","...1221...","30..11..03",
                "430....034","2430..0342","1243003421",".12433421.","..124421..","...1221...");
        if(f==3)ink(im,11,9,glyph,
                "......34..",".....344..","....3442..","...3442...","..3443....",".344444430",
                "344444430.","12223430..","...3430...","..3430....","..430.....",".43.......",".3........");
        if(state==3)ink(im,14,10,new int[]{0x290916,0xff4c62,0xffcfbd},
                "0110","1221","1221","1221","1221","0110","0110","0000","....","0110","1221","0110");
        if(state==2)ink(im,13,12,new int[]{0xec9740,0xffda83},
                "11..11","11..11","11..11","11..11","11..11","11..11","00..00","00..00");
        if(f==0 && state==1){
            for(int[] s:new int[][]{{11,12},{19,10},{20,19},{14,22},{9,16}})
                pixel(im,s[0],s[1],0xe5eaff);
            pixel(im,11,11,0x8c82fa);pixel(im,12,12,0x8c82fa);
        }
        return im;
    }

    static String face(String dir,double u,double v,double r,double b){
        return "\""+dir+"\":{\"texture\":\"#face\",\"uv\":["+u+","+v+","+r+","+b+"]}";
    }
    static String model(){
        var elements=new StringJoiner(",\n");
        for(var tile:BOXES){
            double x=tile.x()/2.,y=tile.y()/2.,r=x+tile.w()/2.,b=y+tile.h()/2.,z=tile.depth()/4.;
            var faces=new StringJoiner(",");
            faces.add(face("south",x,y,r,b)).add(face("north",16-r,y,16-x,b));
            for(String name:new String[]{"west","east","up","down"}){
                boolean exposed=false;
                int i=tile.x(),j=tile.y();
                if(name.equals("east"))i+=tile.w();
                if(name.equals("west"))i--;
                if(name.equals("down"))j+=tile.h();
                if(name.equals("up"))j--;
                boolean side=name.equals("east")||name.equals("west");
                for(int t=0;t<(side?tile.h():tile.w());t++){
                    if(depth(i+(side?0:t),j+(side?t:0))<tile.depth())exposed=true;
                }
                if(exposed)faces.add(face(name,6.56,1.56,6.94,1.94));
            }
            elements.add("    {\"from\":["+x+","+(16-b)+","+(8-z)+"],\"to\":["+r+","+(16-y)+","+(8+z)+"],\"faces\":{"+faces+"}}");
        }
        return """
            {
              "gui_light":"front",
              "textures":{"particle":"#face"},
              "display":{
                "thirdperson_righthand":{"rotation":[0,-15,0],"translation":[0,3,1],"scale":[0.55,0.55,0.55]},
                "thirdperson_lefthand":{"rotation":[0,15,0],"translation":[0,3,1],"scale":[0.55,0.55,0.55]},
                "firstperson_righthand":{"rotation":[0,-28,6],"translation":[1,3,1],"scale":[0.68,0.68,0.68]},
                "firstperson_lefthand":{"rotation":[0,28,-6],"translation":[1,3,1],"scale":[0.68,0.68,0.68]},
                "ground":{"translation":[0,3,0],"scale":[0.46,0.46,0.46]},
                "fixed":{"rotation":[0,180,0]}
              },
              "elements":[
            """+elements+"\n  ]\n}\n";
    }
    static void bake()throws Exception{
        Files.createDirectories(OUT);
        var models=ASSETS.resolve("models/item");
        Files.writeString(models.resolve("aperture_frame.json"),model());
        var atlas=new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        var g=atlas.createGraphics();
        for(int f=0;f<4;f++){
            String name=ITEMS[f];
            Files.writeString(models.resolve(name+".json"),"""
                {
                  "parent":"void_aperture:item/aperture_frame",
                  "textures":{"face":"void_aperture:item/%s"}
                }
                """.formatted(name));
            ImageIO.write(draw(f,1),"png",ASSETS.resolve("textures/item/"+name+".png").toFile());
            for(int s=0;s<4;s++)g.drawImage(draw(f,s),s*32,f*32,null);
        }
        g.dispose();
        ImageIO.write(atlas,"png",ASSETS.resolve("textures/aperture/shell.png").toFile());
        System.out.println(BOXES.size()+" tiles, "+EDGES.size()+" walls");
    }
    public static void main(String[] args)throws Exception{bake();}
}
