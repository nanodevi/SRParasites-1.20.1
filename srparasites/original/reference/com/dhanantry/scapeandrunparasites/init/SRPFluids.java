/*
 * Decompiled with CFR 0.152.
 */
package com.dhanantry.scapeandrunparasites.init;

import com.dhanantry.scapeandrunparasites.fluid.DeadBloodFluid;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

public class SRPFluids {
    public static final DeadBloodFluid DEADBLOOD_FLUID = new DeadBloodFluid("deadblood", "srparasites:blocks/deadblood_still", "srparasites:blocks/deadblood_flowing");

    public static void init() {
        SRPFluids.registerFluid(DEADBLOOD_FLUID);
    }

    public static void registerFluid(Fluid fluid) {
        FluidRegistry.registerFluid((Fluid)fluid);
        FluidRegistry.addBucketForFluid((Fluid)fluid);
    }
}

