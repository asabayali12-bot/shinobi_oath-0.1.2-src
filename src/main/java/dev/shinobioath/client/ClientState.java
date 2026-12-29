package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import net.minecraft.nbt.CompoundTag;

public final class ClientState {
    public static PlayerData data = new PlayerData();

    public static String title = "", goal = "";
    public static boolean marker;

    public static final int[] cooldown = new int[5];
    public static final int ANIMATION_TICKS = 14;
    /** id игрока -> {вид анимации, тик начала}. */
    public static final java.util.Map<Integer, int[]> animations = new java.util.HashMap<>();
    public static int ticks;

    public static void animate(int entity, int animation) {
        if (animation >= 0 && animation < 4) animations.put(entity, new int[]{animation, ticks});
    }

    public static void accept(CompoundTag tag) {
        for (int i = 1; i <= 4; i++) cooldown[i] = tag.getInt("cd" + i);
        data = PlayerData.read(tag);
        title = tag.getString("journalTitle");
        goal = tag.getString("journalGoal");
        marker = tag.getBoolean("journalMarker");
    }
}
