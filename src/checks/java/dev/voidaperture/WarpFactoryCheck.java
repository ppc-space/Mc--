package dev.voidaperture;

import java.util.Set;

/** Compare against the existing five-block construction catalog without starting a world. */
public final class WarpFactoryCheck {
    public static void verify(Set<String> devices){
        if(!devices.equals(FactoryBeacon.CORES))throw new AssertionError("Factory/Warp catalog mismatch "+devices);
    }
}
