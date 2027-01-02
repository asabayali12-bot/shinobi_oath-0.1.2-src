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

    /** id игрока -> {приём, тик начала}. */
    public static final java.util.Map<Integer, int[]> combat = new java.util.HashMap<>();
    /** Шкала ультимейта, серия попаданий и окно контратаки своего игрока. */
    public static int gauge, hits, counter, cine, cineTicks;
    public static boolean blocking;
    public static float shake;
    /** Только что начатые приёмы: камера забирает свой. */
    public static final java.util.Map<Integer, Integer> fresh = new java.util.HashMap<>();

    /** Список рейдов и свои победы — присылается по запросу меню. */
    public static CompoundTag raids = new CompoundTag();

    /** То же для меню войны. */
    public static CompoundTag war = new CompoundTag();

    /** Меню ранга, текущий вопрос экзамена и кабинет Каге. */
    public static CompoundTag rankMenu = new CompoundTag(), quiz = new CompoundTag(), kage = new CompoundTag();
    public static boolean openQuiz;

    /** Меню заданий, текущая реплика и кат-сцена, ждущая начала. */
    public static CompoundTag quests = new CompoundTag(), talk = new CompoundTag(), scene;
    public static boolean openTalk;
    /** Строки активных заданий для экрана. */
    public static net.minecraft.nbt.ListTag trackers = new net.minecraft.nbt.ListTag();

    public static void panel(CompoundTag t) {
        if (t.getBoolean("questMenu")) quests = t;
        else if (t.getBoolean("talk")) {
            talk = t;
            openTalk = !t.getBoolean("done");
        } else if (t.getBoolean("scene")) scene = t;
        else if (t.getBoolean("war")) war = t;
        else if (t.getBoolean("rankMenu")) rankMenu = t;
        else if (t.getBoolean("kageMenu")) kage = t;
        else if (t.getBoolean("quiz")) {
            quiz = t;
            openQuiz = !t.getBoolean("done");
        } else raids = t;
    }

    public static void combat(CompoundTag t) {
        gauge = t.getInt("gauge");
        hits = t.getInt("hits");
        counter = t.getInt("counter");
        blocking = t.getBoolean("block");
        shake = Math.max(shake, t.getFloat("shake"));
        if (t.getInt("cine") > 0) {
            cine = t.getInt("cine");
            cineTicks = t.getInt("cineTicks");
        }
    }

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
        if (animation == dev.shinobioath.net.Net.COMBAT_STOP) {
            combat.remove(entity);
            return;
        }
        int move = animation - dev.shinobioath.net.Net.COMBAT_ANIMATION;
        if (move >= 0 && move < dev.shinobioath.combat.Move.values().length) {
            animations.remove(entity);
            combat.put(entity, new int[]{move, ticks});
            fresh.put(entity, move);
            return;
        }
        // техника обрывает позу удара
        combat.remove(entity);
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
        trackers = tag.getList("trackers", net.minecraft.nbt.Tag.TAG_COMPOUND);
    }
}
