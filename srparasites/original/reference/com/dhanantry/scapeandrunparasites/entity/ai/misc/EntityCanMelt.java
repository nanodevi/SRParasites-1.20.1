/*
 * Decompiled with CFR 0.152.
 */
package com.dhanantry.scapeandrunparasites.entity.ai.misc;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public interface EntityCanMelt {
    public void melt();

    public boolean isMelting();

    public void melting();

    public float getTHeigh();

    public void setTHeigh(float var1);

    public float getaSize();

    public void setaSize(float var1);

    @SideOnly(value=Side.CLIENT)
    public float getSelfeFlashIntensity2();
}

