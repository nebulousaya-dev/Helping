package com.claudex;

import java.util.EnumSet;

public final class Config {
    public static final EnumSet<Target> enabled = EnumSet.of(Target.WOOD, Target.FOOD, Target.COAL, Target.IRON, Target.DIAMOND);
    public static boolean esp = true;
    public static boolean hud = true;
    public static int radius = 20;
    public static volatile boolean openRequested = false;

    public static void cycleRadius() {
        radius = switch (radius) { case 12 -> 20; case 20 -> 32; default -> 12; };
    }
    private Config() {}
}
