package dev.voidaperture;

/** Horizontal yaw codes follow vanilla: 0=south, 4=west, 8=north, 12=east. */
final class CompassMath {
    static final int NONE = -1, VERTICAL = 16;
    private CompassMath() {}
    static int yaw(double degrees) { return (int)Math.floor(degrees/22.5 + .5) & 15; }
    static int angle(double dx,double dz) {
        return Math.hypot(dx,dz)<.25 ? VERTICAL : yaw(Math.toDegrees(Math.atan2(-dx,dz)));
    }
    static int relative(int world,float facing) { return (world-yaw(facing))&15; }
    static double radians(int bearing){return Math.toRadians(bearing*22.5);}
    static boolean nearer(double candidate,int comparison,double best) {
        return candidate<best || candidate==best && comparison<0;
    }
}
