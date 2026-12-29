package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import net.minecraft.nbt.CompoundTag;

public final class ClientState {
    public static PlayerData data = new PlayerData();

    public static String title = "", goal = "";
    public static boolean marker;

    public static final int[] cooldown = new int[5];

    public static void accept(CompoundTag tag) {
        for (int i = 1; i <= 4; i++) cooldown[i] = tag.getInt("cd" + i);
        data = PlayerData.read(tag);
        title = tag.getString("journalTitle");
        goal = tag.getString("journalGoal");
        marker = tag.getBoolean("journalMarker");
    }
}
