package com.fox.client;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class MultiLayerClientCache {

    private static volatile double shield;
    private static volatile double cap;

    private MultiLayerClientCache() {
    }

    public static void setShield(float value) {
        shield = value;
    }

    public static double getShield() {
        return shield;
    }

    public static void setCap(float value) {
        cap = value;
    }

    public static double getCap() {
        return cap;
    }
}