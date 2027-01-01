package dev.voidaperture;

/** The north-west yards are independent of the south arrival deck and of the
 * control consoles. Local u runs east, v runs north from the arrival edge.
 * Compose overlapping members here before submitting a single paid cell. */
final class Landmarks79 {
    private static final int ARMOR=0, DECK=1, SILVER=2, TRIM=3, LAMP=4, GLASS=5, PIPE=6, GEM=7;
    private static final int[] X0={0,-8,-15,-24,-32,-48};
    private static final int[] WIDTH={0,4,7,9,21,36}, DEPTH={0,4,7,9,8,16},
        HEIGHT={0,11,19,27,47,71}, EDGE={0,-5,-9,-16,-25,-33};
    private final int phase,w,d,h,left,right,mid;
    private final byte[] parts;

    private Landmarks79(int n){
        phase=n;w=WIDTH[n];d=DEPTH[n];h=HEIGHT[n];
        left=-w/2;right=left+w-1;mid=d/2;
        parts=new byte[w*h*d];
    }
    static void design(int phase,int theme,Campus79.Sink s){
        if(phase<1||phase>5)return;
        var yard=new Landmarks79(phase);
        switch(theme){
            case 0 -> yard.harbor();
            case 1 -> yard.optics();
            case 2 -> yard.foundry();
            case 3 -> yard.hangar();
            case 4 -> yard.gravity();
            default -> throw new IllegalArgumentException("Unknown district "+theme);
        }
        int i=0;
        for(int y=1;y<=yard.h;y++)for(int v=0;v<yard.d;v++)for(int x=0;x<yard.w;x++){
            int part=yard.parts[i++]-1;
            if(part>=0)s.put(X0[phase]+x,y,EDGE[phase]-v,part);
        }
    }

    private void put(int u,int y,int v,int material){
        if(u<left||u>right||y<1||y>h||v<0||v>=d)return;
        // Keep the centre walk-through and the transverse phase IV/V access.
        if(y<=4&&((Math.abs(u)<=(phase==1?0:1)&&v<=mid)||(phase>=4&&v==0)))return;
        parts[((y-1)*d+v)*w+u-left]=(byte)(material+1);
    }
    private void line(int x,int y,int z,int X,int Y,int Z,int mat){
        int n=Math.max(1,Math.max(Math.abs(X-x),Math.max(Math.abs(Y-y),Math.abs(Z-z))));
        for(int i=0;i<=n;i++){
            double t=(double)i/n;
            put(x+(int)Math.round((X-x)*t),y+(int)Math.round((Y-y)*t),z+(int)Math.round((Z-z)*t),mat);
        }
    }
    private void mast(int x,int z,int top,int trim){
        for(int y=1;y<=top;y++)put(x,y,z,y==top||y%11==0?LAMP:y<3?ARMOR:y%5==0?trim:PIPE);
    }
    private void frame(int x,int y,int z,int radius,int mat){
        for(int i=-radius;i<=radius;i++)for(int a=-1;a<=1;a+=2){
            put(x+i,y,z+a*radius,mat);put(x+a*radius,y,z+i,mat);
        }
    }

    // A cargo derrick becomes a paired shipyard crane with a moored cutter.
    private void harbor(){
        int base=left+1,boom=h-h/5,tip=right-1;
        mast(base,mid,h,TRIM);
        if(phase>=2){
            mast(base+1,mid,h-3,SILVER);
            for(int y=2;y<boom-4;y+=6){
                line(base,y,mid-1,base+1,y+3,mid-1,TRIM);
                line(base+1,y+3,mid-1,base,y+6,mid-1,SILVER);
            }
        }
        for(int x=left;x<=right;x++){
            put(x,boom,mid,x%4==0?LAMP:TRIM);
            if(phase>=2)put(x,boom+1,mid,ARMOR);
        }
        line(base,h-1,mid,tip,boom+1,mid,SILVER);
        line(base,h-1,mid,0,boom+1,mid,PIPE);
        if(phase<4){
            int hook=phase==1?1:tip;
            line(hook,boom-1,mid,hook,boom/2,mid,PIPE);
            put(hook,boom/2,mid,GEM);
            if(phase!=1){
                for(int x=hook-1;x<=hook+1;x++)for(int v=mid-1;v<=mid+1;v++)
                    for(int y=boom/2-3;y<boom/2;y++)put(x,y,v,y==boom/2-2?TRIM:ARMOR);
                line(left,boom-4,mid,left,boom-1,mid,DECK);
                put(base,boom-2,mid-1,GLASS);
            }
            return;
        }
        int y0=phase==4?15:24,span=right-3;
        mast(right-1,mid+2,boom+1,TRIM);
        line(right-1,boom,mid+2,right-1,boom,mid,ARMOR);
        for(int a=-1;a<=1;a+=2){
            int rig=a*(span/2);
            for(int j=-1;j<=1;j+=2){
                line(rig,boom,mid,rig,y0+6,mid+2*j,PIPE);
                line(rig,y0+6,mid+2*j,rig,y0+2,mid+j,SILVER);
            }
            for(int y=3;y<boom-4;y+=7){
                int u=a<0?base:right-1;
                line(u,y,mid,u,y+5,mid+2,ARMOR);
                line(u,y+5,mid+2,u,y+6,mid,SILVER);
            }
        }
        // Pointed bow, sloping keel, bridge glass and twin lift pods.
        for(int u=-span;u<=span;u++){
            int r=Math.min(phase==4?2:4,1+(span-u)/3);
            for(int j=-r;j<=r;j++){
                int keel=y0-2+Math.abs(j)/2;
                put(u,keel,mid+j,DECK);
                put(u,y0+1,mid+j,Math.abs(j)==r?SILVER:ARMOR);
                if(Math.abs(j)==r||u==-span||u==span){
                    put(u,y0,mid+j,u%5==0?LAMP:TRIM);
                    put(u,y0-1,mid+j,ARMOR);
                }
                if(u>=0&&u<span/2&&Math.abs(j)<=1){
                    put(u,y0+2,mid+j,GLASS);put(u,y0+3,mid+j,SILVER);
                }
            }
        }
        for(int i=-1;i<=1;i+=2){
            int v=mid+i*(phase==4?3:6);
            line(-span+2,y0,mid,-span+2,y0,v,SILVER);
            line(-span,y0,v,-span/3,y0,v,PIPE);
            line(-span+1,y0+1,v,-span/3,y0+1,v,TRIM);
            put(-span,y0,v,GEM);
        }
    }

    private void prism(int x,int y,int z,int r,int half,int skin){
        for(int j=-half;j<=half;j++){
            int k=(r*(half-Math.abs(j))+half/2)/half;
            for(int u=-k;u<=k;u++){
                int depth=k-Math.abs(u);
                int mat=j==0?LAMP:u==0||depth==0?GEM:skin;
                put(x+u,y+j,z+depth,mat);put(x+u,y+j,z-depth,mat);
            }
        }
    }

    // A split-beam laboratory. Triangular collectors become a three-way
    // collimator, with open optical paths over the working floor.
    private void optics(){
        int focus=h*3/5,r=phase==1?1:phase==4?2:phase==5?5:2;
        int reach=phase==1?2:phase==5?12:phase*2;
        line(0,1,mid+1,0,focus-reach-1,mid+1,SILVER);
        frame(0,focus-reach-1,mid,Math.min(r,2),TRIM);
        prism(0,focus,mid,r,reach,GLASS);
        for(int a=-1;a<=1;a+=2){
            int x=a*right;
            mast(x,mid,h/3,TRIM);
            line(x,h/3,mid,0,h,mid,SILVER);
            line(x,h/3,mid,0,h/3,mid,TRIM);
            if(phase<3)continue;
            line(x,h/3,mid+1,0,h,mid+1,TRIM);
            line(x,h/3,mid-1,0,h,mid-1,GLASS);
            if(phase<4)continue;
            int node=a*(right-2);
            mast(node,mid-2,focus-5,SILVER);
            prism(node,focus,mid-2,1,4,GLASS);
            for(int u=2;u<right-3;u++)if(u%4!=0)put(u*a,focus,mid-2,LAMP);
            line(node,focus+4,mid-2,0,h-1,mid,GLASS);
            for(int k=0;k<3;k++){
                int z=phase==4?1:2+3*k;
                int xx=a*(right-2-k*2),top=9+k*3;
                mast(xx,z,top,TRIM);
                line(xx,top,z,0,focus-reach-1,mid,SILVER);
                if(phase==4)break;
                frame(xx,top,z,1,GEM);
                prism(xx,top+4,z,1,3,GLASS);
            }
        }
        put(0,h,mid,LAMP);
    }

    private void boiler(int x,int z,int r,int top){
        for(int y=1;y<=top;y++){
            int shell=y<3||y>top-3?Math.max(1,r-1):r;
            for(int i=-shell;i<=shell;i++)for(int j=-shell;j<=shell;j++){
                int u=Math.abs(i),v=Math.abs(j);
                if(Math.max(u,v)!=shell||shell>=2&&u+v==shell*2)continue;
                int mat=y%6==0?TRIM:y==top||y==2?SILVER:ARMOR;
                if(y>=3&&y<=6&&j==-shell&&i==0)mat=y==6?LAMP:GEM;
                put(x+i,y,z+j,mat);
            }
        }
        for(int y=top;y<=top+2;y++)put(x,y,z,PIPE);
        frame(x,top,z,1,TRIM);
    }
    private void foundry(){
        int top=phase<4?phase*3+3:phase==4?13:19;
        if(phase<4){
            boiler(0,mid,phase==1?1:2,top);
            mast(-1,mid+1,h,TRIM);
            line(-1,top,mid+1,right,top,mid+1,SILVER);
            if(phase>1)mast(right,mid+1,h-3,TRIM);
            return;
        }
        int reach=right-5;
        for(int a=-1;a<=1;a+=2){
            int x=a*reach,high=a<0?h:h-8;
            boiler(x,mid,phase==4?2:3,top);
            for(int y=top+1;y<=high;y++){
                int mat=y>high-2?GEM:y%7==0?TRIM:PIPE;
                put(x,y,mid,mat);put(x-1,y,mid,mat);put(x,y,mid+1,mat);
                if(y%12==0||y==high)frame(x,y,mid,1,y==high?SILVER:TRIM);
            }
            for(int j=0;j<3;j++){
                int v=mid-2+j*2;
                int u=x+4*a,y=top+j*4;
                mast(u,v,y,TRIM);
                line(u,y,v,x,y,mid,j==1?SILVER:TRIM);
                line(x,y,mid,0,y,v,j==1?TRIM:PIPE);
            }
            line(x,high-9,mid,0,top+12,mid,SILVER);
        }
        for(int y=1;y<top+13;y++)put(0,y,mid+1,y%5==0?LAMP:PIPE);
        if(phase==5){
            boiler(0,mid+2,3,14);
            for(int x=-reach;x<=reach;x++){
                put(x,top+9,mid-2,x%6==0?LAMP:DECK);
                put(x,top+11,mid-2,TRIM);
            }
        }
    }

    // Integer rasterised hoops. Closely spaced samples keep the rim
    // continuous at shallow slopes without filling the aperture.
    private void loop(int y,int rx,int ry,int z,int tilt,int mat,int gap){
        int steps=8*Math.max(rx,ry);
        for(int i=0;i<steps;i++){
            if(i<gap)continue;
            double t=2*Math.PI*i/steps;
            int u=(int)Math.round(rx*Math.cos(t));
            int v=(int)Math.round(ry*Math.sin(t));
            put(u,y+v,z+(int)Math.round(tilt*Math.cos(t)),i%(steps/4)==0?LAMP:mat);
        }
    }
    private void hangar(){
        int r=right,center=phase==1?7:phase==2?13:phase==3?18:h*2/3;
        int ry=phase==1?2:phase==2?4:phase==3?7:r;
        int keel=center-ry;
        for(int a=-1;a<=1;a+=2){
            int u=a*Math.max(1,r/2);
            mast(u,mid,keel+ry/4,TRIM);
            line(u,keel,mid,0,keel,mid,SILVER);
        }
        loop(center,r,ry,mid,0,SILVER,0);
        loop(center,r,ry,mid-1,0,TRIM,0);
        if(phase<3)return;
        loop(center,r-1,ry-1,mid,0,PIPE,0);
        for(int v=1;v<d;v++){
            for(int u=-r/2;u<=r/2;u++)put(u,keel+1,v,u==0&&v%2==0?LAMP:DECK);
        }
        if(phase<4)return;
        loop(center,r,ry,mid+2,0,ARMOR,0);
        loop(center,r-1,ry-1,mid+2,0,GEM,0);
        for(int i=0;i<12;i++){
            double t=Math.PI*i/6;
            int x=(int)Math.round(r*Math.cos(t)),y=center+(int)Math.round(ry*Math.sin(t));
            line(x,y,mid-1,x,y,mid+2,i%3==0?LAMP:PIPE);
        }
        for(int a=-1;a<=1;a+=2){
            int x=a*(r-2);
            mast(x,mid+2,center,SILVER);
            line(x,center,mid+2,x,center+2,mid+2,GEM);
            int v=mid+a*2;
            line(0,center+2,v,a*r/2,center-2,mid,SILVER);
            line(a*r/2,center-2,mid,a*r/2,center-2,mid+2,TRIM);
        }
        int len=phase==4?3:6;
        for(int j=-len;j<=len;j++){
            int y=center-2+Math.max(0,j)/3;
            put(0,y,mid+j,GLASS);put(0,y-1,mid+j,ARMOR);
            if(j>0)for(int x=-j;x<=j;x++)put(x,y-1,mid+j,Math.abs(x)==j?GEM:SILVER);
        }
        line(0,center+ry,mid,0,h,mid,PIPE);put(0,h,mid,LAMP);
    }

    // A dark suspended nucleus inside two contrary inclinations. The pale
    // equator, staggered vanes and broken restraint distinguish it from a dock.
    private void gravity(){
        int center=h/2+1,r=right,ry=Math.max(3,h/3);
        int tilt=Math.min(mid-1,phase+1);
        loop(center,r,ry,mid,tilt,TRIM,0);
        loop(center,r,ry,mid,-tilt,SILVER,ry);
        prism(0,center,mid,Math.max(1,phase-1),Math.max(1,ry/3),PIPE);
        put(0,center,mid-1,GEM);
        if(phase>=3)loop(center,r-1,ry-1,mid,tilt,PIPE,0);
        for(int a=-1;a<=1;a+=2){
            int u=a*r;
            mast(u,mid,center-ry/2,TRIM);
            line(u,center-ry/2,mid,0,center-ry,mid,ARMOR);
            line(u,center+ry/2,mid,0,center+ry,mid,ARMOR);
            if(phase<4)continue;
            line(u,center+ry/2,mid,u,center+ry/4,mid,GEM);
            line(u,center-ry/2,mid,u,center-ry/4,mid,GEM);
            for(int j=0;j<3;j++){
                int x=a*(r/2+j*2),y=center-5-j*4;
                line(x,y,mid-2,x,y+7,mid-2,j==1?GEM:TRIM);
                line(x,y+7,mid-2,x-a*2,y+9,mid-2,SILVER);
            }
        }
        line(0,center+ry,mid,0,h,mid,PIPE);
        put(0,h,mid,LAMP);
        if(phase==5){
            for(int i=0;i<128;i++){
                double t=i*Math.PI/64;
                int x=(int)Math.round(15*Math.cos(t)),v=(int)Math.round(7*Math.sin(t));
                put(x,center+x/3,mid+v,i%16==0?LAMP:TRIM);
                put(x,center+x/3-1,mid+v,PIPE);
            }
        }
    }
}

