package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import net.minecraft.nbt.CompoundTag;

public final class ClientState {
    public static PlayerData data = new PlayerData();

    public static void accept(CompoundTag tag) { data = PlayerData.read(tag); }
}
