/*
 * Decompiled with CFR 0.152.
 */
package com.dhanantry.scapeandrunparasites.util.handlers;

import com.dhanantry.scapeandrunparasites.util.handlers.SRPEventHandlerBus;
import com.dhanantry.scapeandrunparasites.util.handlers.SRPEventHandlerTerrainGen;
import com.dhanantry.scapeandrunparasites.util.handlers.SRPRenderHandler;
import com.dhanantry.scapeandrunparasites.world.gen.WorldGenCustomStructures;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.registry.GameRegistry;

public class SRPRegistryHandlers {
    public static void initRenders() {
        SRPRenderHandler.registryEntityRenders();
    }

    public static void initEvents() {
        MinecraftForge.EVENT_BUS.register((Object)new SRPEventHandlerBus());
        MinecraftForge.TERRAIN_GEN_BUS.register((Object)new SRPEventHandlerTerrainGen());
        GameRegistry.registerWorldGenerator((IWorldGenerator)new WorldGenCustomStructures(), (int)0);
    }
}

