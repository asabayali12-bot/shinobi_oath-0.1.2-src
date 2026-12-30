package dev.shinobioath.summon;

import net.minecraft.server.level.ServerPlayer;

/** Существо, чьи победы засчитываются хозяину и которое не задевают его техники. */
public interface Ally {
    ServerPlayer ownerPlayer();
}
