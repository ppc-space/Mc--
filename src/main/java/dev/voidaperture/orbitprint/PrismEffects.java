package dev.voidaperture.orbitprint;

import static java.lang.Math.*;

/** World geometry and animated trajectories, independent of the game and its render thread. */
final class PrismEffects {
    record V(double x,double y,double z) {}
    enum Tile { STRIP, FLARE, HORIZON }
    interface Sink {
        void quad(Tile tile,V a,V b,V c,V d,int rgb,double intensity);
    }
    private static final double T=2*PI;
    private static final int ice=0x79faff, blue=0x288aff, purple=0x9751ff, pink=0xff49cc,
        gold=0xff9837, white=0xfff2ce, mint=0x16ffb6;
    private final Sink sink;
    private final V right,down;
    // t is the phase of the 80-tick loop. Scale converts the 640px design to world units.
    private final double t,scale,widthScale;
    private final int detail;

    PrismEffects(Sink sink,V right,V down,double seconds,double distance,int rank){
        this.sink=sink;
        this.right=right;
        this.down=down;
        t=T*((seconds%4)/4);
        scale=640/(rank==5?8.7:7.56);
        detail=distance<22?1:distance<42?2:4;
        widthScale=max(1,min(3.5,distance/13));
    }

    void render(int rank){
        switch(rank){
            case 1 -> seed();
            case 2 -> fountain();
            case 3 -> gyro();
            case 4 -> portal();
            case 5 -> eclipse();
        }
    }

    private static V p(double x,double y,double z){return new V(x,y,z);}
    private static V polar(double a,double radius,double y){return p(cos(a)*radius,y,sin(a)*radius);}
    private static double frac(double x){return x-floor(x);}
    private static double wave(double a){return .5+.5*cos(a);}
    private V off(V v,double x,double y){
        return p(v.x+(x*right.x+y*down.x)/scale,v.y+(x*right.y+y*down.y)/scale,v.z+(x*right.z+y*down.z)/scale);
    }
    private void line(V a,V b,double width,int color,double power){
        // Expand the centreline perpendicular to its projection, retaining both endpoint depths.
        if(power<.007)return;
        double x=b.x-a.x,y=b.y-a.y,z=b.z-a.z;
        double dx=x*right.x+y*right.y+z*right.z,dy=x*down.x+y*down.y+z*down.z;
        double length=sqrt(dx*dx+dy*dy);
        if(length<1e-6)return;
        double f=width*4.25*widthScale/length;
        double u=-dy*f,v=dx*f;
        sink.quad(Tile.STRIP,off(a,u,v),off(b,u,v),off(b,-u,-v),off(a,-u,-v),color,power*1.17);
    }
    private void dot(V a,double r,int color,double power){
        if(power<.007)return;
        r*=1.13*max(1,min(6/r,sqrt(widthScale)));
        sink.quad(Tile.FLARE,off(a,-r,-r),off(a,r,-r),off(a,r,r),off(a,-r,r),color,power*1.17);
    }
    private void disc(V c,double r){
        // Draw the dark horizon between the far and near arcs of the accretion disc.
        sink.quad(Tile.HORIZON,off(c,-r,-r),off(c,r,-r),off(c,r,r),off(c,-r,r),0x08091a,1);
    }

    private void star(V a,double s,int c,double f){
        dot(a,s*2.8,c,f*.35);dot(a,s*.61,c,f*2.2);
        for(int j=0;j<4;j++){
            double u=cos(j*T/4)*s,v=sin(j*T/4)*s*1.28;
            line(a,off(a,u,v),.85,c,f*.8);line(a,off(a,u*.45,v*.45),1.5,0xf9ffff,f*.7);
        }
    }

    private interface Path3{V at(double k);}

    private void trace(Path3 path,int n,double size,int col,double bright,boolean tail){
        n=max(3,n/detail);
        V last=path.at(0);
        for(int j=1;j<=n;j++){double s=(double)j/n;V next=path.at(s);double m=tail?s*s:1;
            line(last,next,size*(.26+.74*m),col,bright*(tail?.04+.96*m:1));last=next;}
    }

    private void ring(double y,double radius,double a,double len,double width,int c,double f){
        trace(k->polar(a+len*k,radius,y),max(3,(int)(abs(len)*radius*16)),width,c,f,false);
    }

    private void gem(double y,double radius,double height,double a,int col){
        V top=p(0,y+height,0),low=p(0,y-height,0),ctr=p(0,y,0);
        dot(ctr,radius*145,col,.32);dot(ctr,radius*70,ice,.35);
        for(int j=0;j<4;j++){
            V v=polar(a+j*PI/2,radius,y),u=polar(a+(j+1)*PI/2,radius,y);
            double power=.49+.48*wave(a+j*PI/2);
            line(v,u,1,col,power);line(v,top,1.5,col,power);line(v,low,1.4,col,power);
            for(int i=1;i<15;i++){double k=i/15.;V m=polar(a+j*PI/2,radius*k,y);
                line(m,top,.9,col,.022);line(m,low,.8,col,.021);}
        }
        star(ctr,radius*23,0xeeffff,.96);
    }

    private void seed(){
        double y=1.21+.09*sin(2*t);gem(y,.24,.38,t,mint);
        for(int j=0;j<2;j++){double k=frac(t/T*2+j*.5);ring(.99,.38+1.62*k,0,T,1.55,mint,.8*sin(PI*k));}
        for(int j=0;j<4;j++){
            double a=j*PI/2,s=frac(2*t/T);V m=polar(a,1.93-1.57*s,.68);
            line(polar(a,1.98,.68),polar(a,.32,.68),1,ice,.25);star(m,4,ice,sin(PI*s));
            ring(1.02,.54,t+a,1.04,1.4,mint,.65);
        }
        line(p(0,.43,0),p(0,y-.37,0),1.2,ice,.86);
    }

    private void fountain(){
        double y=2.32+.11*sin(t*2);
        for(int j=0;j<8;j++){
            double a=atan2((j%2==0?1:-1),2)+j/2*PI/2;
            Path3 arch=k->polar(a+.68*k,2.22*(1-k)+.07,1.9+(y-1.9)*k+.46*sin(k*PI));
            trace(arch,46,1,blue,.39,false);
            double u=frac(t*2/T+j*.25);
            trace(k->arch.at(u*(.45+.55*k)),30,2.2,j%2==0?ice:blue,sin(PI*u),true);star(arch.at(u),5,ice,sin(PI*u));
            star(arch.at(0),5,ice,.55+.32*cos(t*2+j*PI/2));
        }
        for(int j=0;j<2;j++){
            double a=j*PI+t*2;
            trace(k->polar(a+k*4.5,.13+.47*sin(PI*k),.55+(y-.55)*k),68,2,j==0?blue:ice,.83,false);
            trace(k->polar(a-1.85+1.85*k,.86,y),36,2.6,ice,.93,true);star(polar(a,.86,y),5,ice,1);
        }
        dot(p(0,y,0),39,blue,.64);star(p(0,y,0),12,ice,1);
    }

    private void gyro(){
        double y=3.48+.09*cos(2*t);
        gem(y,.38,.62,-t,pink);
        for(int j=0;j<3;j++){
            double a=t+j*T/3,tilt=.83+.21*cos(2*t+j*T/3),radius=1.18+j*.09;
            int col=j==0?ice:j==1?purple:pink;
            Path3 orbit=k->{double x=cos(k)*radius,z=sin(k)*radius*cos(tilt);
                return p(x*cos(a)-z*sin(a),y+radius*sin(k)*sin(tilt),z*cos(a)+x*sin(a));};
            trace(k->orbit.at(k*T),132,1.1,col,.64,false);
            for(int m=0;m<2;m++){double b=t*2+m*PI+j*T/3;
                trace(k->orbit.at(b-1.65*(1-k)),38,3,col,1.07,true);star(orbit.at(b),7,col,1);}
        }
        for(int j=0;j<8;j++){
            double a=atan2(j%2==0?1:-1,2)+j/2*PI/2;
            double k=frac(2*t/T+j*.37);
            trace(u->polar(a,2.236,2.98+.63*u),9,1.1,purple,.37,false);
            star(polar(a,2.236,3+.63*k),4.5,pink,sin(PI*k));
        }
    }

    private V sky(V c,double a,double r){return off(c,r*cos(a),r*sin(a));}

    private void portal(){
        V c=p(0,5.45+.065*cos(t*2),0);
        double radius=scale*1.28;
        dot(c,radius*1.32,purple,.32);
        dot(c,radius*.61,pink,.39);
        for(int j=0;j<4;j++){
            double r=radius*(1-j*.09),q=(j%2==0?t:-t)+.45*j;
            int col=j%2==0?purple:pink;
            for(int m=0;m<8;m++){
                double a=q+m*T/8;
                trace(k->sky(c,a+.68*k,r),19,j==1?2.65:1.1,col,j==2?.51:.92,false);
                if(j==0){V b=sky(c,a,r*1.04);
                    for(int i=0;i<4;i++)line(sky(b,a+i*PI/2,i%2==0?7:4),sky(b,a+(i+1)*PI/2,i%2==0?4:7),1.4,ice,.94);
                    star(b,4,ice,.9);}
            }
        }
        for(int j=0;j<72;j+=detail){double a=j*T/72-t;
            line(sky(c,a,radius*.944),sky(c,a,radius*(j%3==0?.992:.97)),1.1,ice,.87);}
        for(int j=0;j<7;j++){
            double a=j*T/7-t*2;
            trace(k->sky(c,a+k*3.7,radius*(.7-.68*k)),78,1.8,j%2==0?purple:pink,.85,true);}
        for(int j=0;j<120;j+=detail){
            double m=frac(j*.618+t/T),a=j*5.323+t*2+m*4;
            dot(sky(c,a,radius*(.74-.69*m)),1.2+(j%4)*.55,j%3==0?ice:pink,sin(PI*m)*1.5);}
        star(c,13,white,.85);
        for(int j=0;j<8;j++){
            double a=atan2(j%2==0?1:-1,2)+j/2*PI/2,k=frac(t*2/T+j*.3);
            Path3 stream=u->polar(a+.63*u,2.23-.94*u,4.02+1.5*u);
            trace(stream,36,1,purple,.43,false);trace(u->stream.at(k*(.45+.55*u)),21,1.8,pink,sin(k*PI),true);
            star(stream.at(k),4,ice,sin(k*PI));star(stream.at(0),6,pink,.64);
        }
        for(int j=0;j<6;j++)ring(4.12,2.54,t+j*T/6,.75,1.6,purple,.75);
    }

    private void eclipse(){
        V c=p(0,7.32+.052*sin(2*t),0);double s=scale,r=.76*s;
        dot(c,2.8*r,gold,.48);dot(c,1.6*r,pink,.72);
        for(int j=0;j<2;j++){
            double a=t+j*PI;
            trace(k->sky(c,a+k*2.7,r*(1.53+.095*sin(k*PI))),88,1.4,gold,.93,true);
            star(sky(c,a+2.7,1.53*r),6,white,1);
        }
        for(int j=0;j<72;j+=detail){
            double a=j*T/72+t*.5;double len=(j%6==0?.35:.085)+.075*wave(6*a-t*3);
            line(sky(c,a,1.16*r),sky(c,a,(1.16+len)*r),1.25,gold,.36+.43*wave(6*a-t*3));
        }
        // Keep both halves separate so the rear arc disappears behind the opaque centre.
        for(int side=0;side<2;side++){
            for(int j=0;j<19;j+=detail){
                double rr=(1.06+j*.087)*r,angle=-.19+.074*sin(t),a=t*(2+j%3)+j*2.21;
                Path3 disk=u->{double xx=cos(u)*rr,yy=sin(u)*rr*(.23+.03*sin(2*t))+.87*sin(3*u+t);
                    return off(c,xx*cos(angle)-yy*sin(angle),xx*sin(angle)+yy*cos(angle));};
                int col=j<4?white:j<11?gold:0xff5375;
                double phase=side==0?PI:0;
                for(int k=0;k<72;k+=detail){double m=phase+k*PI/72;
                    line(disk.at(m),disk.at(m+detail*PI/72),1.44*sqrt(detail),col,(1-j/22.)*(.17+.87*pow(wave(m*3-a),3)));}
            }
            if(side==0){
                disc(c,r);
                trace(k->sky(c,k*T,r),144,6,gold,.68,false);
                trace(k->sky(c,k*T,r),180,2.4,white,1.3,false);
                for(int j=0;j<6;j++){double a=j*T/6+t*2;
                    trace(k->sky(c,a+.8*k,r*(1.06+.035*sin(PI*k))),25,2.2,gold,1.2,true);}
            }
        }
        for(int j=0;j<8;j++){
            double a=atan2(j%2==0?1:-1,2)+j/2*PI/2;
            int col=j%2==0?pink:gold;
            Path3 flow=k->polar(a+1.38*k+.16*sin(t*2+PI*k)*sin(k*PI),2.235*(1-k)+.15*k+.32*sin(k*PI),4.02+2.42*k);
            trace(flow,68,1.1,col,.44,false);
            double m=frac(2*t/T+j*.25);
            trace(k->flow.at(m*(.62+.38*k)),32,2.1,col,sin(m*PI)*1.13,true);
            star(flow.at(m),5,white,sin(m*PI));star(flow.at(0),6,col,.83);
        }
        for(int j=0;j<3;j++){
            double a=j*T/3-t;
            trace(k->polar(a+k*6.4,.28+.22*sin(k*PI),.56+5.39*k),140,1.8,j==1?gold:pink,.9,false);
        }
        for(int j=0;j<100;j+=detail){
            double a=j*2.401+t,k=frac(j*.638+t/T);
            V v=polar(a,2.53+.35*cos(j*17.),.42+7.22*k);
            if(j%8==0)star(v,3.6,gold,.97*sin(k*PI));else dot(v,1.4+j%3,gold,1.35*sin(k*PI));
        }
        for(int j=0;j<8;j++){
            double a=j*T/8+t;
            ring(.41,3.015,a,.64,1.6,gold,.87);star(polar(a,3.015,.41),4,gold,.78);}
        star(p(0,6.02,0),12+3*sin(t*3),gold,1);
    }
}
