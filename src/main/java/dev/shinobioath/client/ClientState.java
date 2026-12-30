package dev.shinobioath.client;

import dev.shinobioath.data.PlayerData;
import net.minecraft.nbt.CompoundTag;

public final class ClientState {
    public static PlayerData data = new PlayerData();

    public static String title = "", goal = "";
    public static boolean marker;

    public static final int[] cooldown = new int[128];
    public static final int ANIMATION_TICKS = 14;
    /** id игрока -> {вид анимации, тик начала}. */
    public static final java.util.Map<Integer, int[]> animations = new java.util.HashMap<>();
    public static int ticks;

    public record Look(boolean created, String name, int village, int hair, int hairColor, int eye, int form, int gate, int vessel, boolean shape) {}

    public static boolean cloaked;
    /** Биты существ, которые сейчас призваны. */
    public static int summoned;
    public static int beastsTaken;

    /** Форма своего игрока, -1 — обычный вид. */
    public static int activeForm = -1;

    public static boolean eyesActive;

    public static final java.util.Map<java.util.UUID, Look> looks = new java.util.HashMap<>();
    /** Выбор на экране создания, пока он открыт. */
    public static Look preview;
    public static boolean openCreator;

    public static void look(java.util.UUID player, CompoundTag t) {
        looks.put(player, new Look(t.getBoolean("created"), t.getString("name"), t.getInt("village"), t.getInt("hair"), t.getInt("hairColor"), t.getInt("eye"), t.getInt("form"), t.getInt("gate"), t.getInt("vessel"), t.getBoolean("shape")));
        var level = net.minecraft.client.Minecraft.getInstance().level;
        var entity = level == null ? null : level.getPlayerByUUID(player);
        if (entity != null) entity.refreshDisplayName();
    }

    public static void animate(int entity, int animation) {
        if (animation >= 0 && animation < 6 || animation >= dev.shinobioath.net.Net.JUTSU_ANIMATION
                && animation < dev.shinobioath.net.Net.JUTSU_ANIMATION + dev.shinobioath.jutsu.Technique.values().length) animations.put(entity, new int[]{animation, ticks});
    }

    public static void accept(CompoundTag tag) {
        for (int i = 1; i < 128; i++) cooldown[i] = tag.getInt("cd" + i);
        data = PlayerData.read(tag);
        cloaked = tag.getBoolean("vessel");
        summoned = tag.getInt("summoned");
        beastsTaken = tag.getInt("beastsTaken");
        activeForm = tag.contains("formActive") ? tag.getInt("formActive") : -1;
        eyesActive = tag.getBoolean("eyesActive");
        if (tag.getBoolean("openCreator")) openCreator = true;
        title = tag.getString("journalTitle");
        goal = tag.getString("journalGoal");
        marker = tag.getBoolean("journalMarker");
    }
}
