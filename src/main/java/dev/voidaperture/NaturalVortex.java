package dev.voidaperture;

/** Wall-local coordinates. PixelFX arcane/portal is 72 frames with its center at (76,72). */
final class NaturalVortex {
    static final HorizonAnimation.Uv[] UV=HorizonAnimation.grid(9,8,152,116);
    static final int COUNT=14, TAIL=4;
    static final double PERIOD=96;
    static final float X=1f/38, Y=1f/35;
    private static final double TURN=2*Math.PI;
    private NaturalVortex(){}

    static double time(long tick,float partial,long position){
        long seed=position^(position>>>17)^(position>>>33);
        return (Math.floorMod(tick,96)+Math.floorMod(seed,96)+Math.max(0,Math.min(1,(double)partial)))%PERIOD;
    }

    static int frame(double time){
        return (int)(time*1.5)%UV.length;
    }

    record Spark(float x,float y,float depth,float radius,int red,int green,int blue){}
    static Spark spark(double time,int i,int tail){
        // Three inclined lanes. Accelerate as each mote leaves the orbit and spirals into the well.
        int lane=i%3;
        double phase=(time-tail*.44)/PERIOD*(lane==2?2:1)+i*.61803398875;
        double age=phase-Math.floor(phase);
        double fall=Math.max(0,(age-.76)/.24);
        double scale=1-.91*fall*fall;
        double a=i*2.40-TURN*(age*(lane==2?1:2)+fall*fall*.56);
        double sin=Math.sin(a),cos=Math.cos(a);
        double x=((.61+.116*lane)*cos+(.15-.15*lane)*sin)*scale;
        double y=(.87+.058*lane)*sin*scale;
        double depth=.022+(.15+.135*Math.sin(a+i*1.81))*scale;
        double pulse=.77+.23*Math.sin(3*a+i);
        double fade=Math.min(1,Math.min(age*12,(1-age)*12));
        double power=fade*pulse*(1-tail*.21);
        float radius=(float)((.144+.045*pulse+.03*(i%2))*(1-tail*.135));
        boolean hot=tail==0&&(lane==1||fall>.16);
        return new Spark((float)x,(float)y,(float)depth,radius,
            (int)((hot?248:171)*power),(int)((hot?224:102)*power),(int)(255*power));
    }
}
