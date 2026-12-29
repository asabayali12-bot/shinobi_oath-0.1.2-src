package dev.shinobioath.data;

import dev.shinobioath.mission.MissionService;
import dev.shinobioath.net.Net;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

public class PlayerData {
    public String clan = "none";
    public String element = "fire";
    public String copied = "";
    public boolean elementChosen;
    public int eyeStage, jp, battleXp, duelWins, chapter, completed, spirit, cloak, trial;
    public int chakra = 100;
    /** Миссия, шаг (0 — не принята), счётчик и точка назначения. */
    public int quest, step, count, targetX, targetZ;
    public float control = 50.0f;

    public static PlayerData get(ServerPlayer p) {
        return read(p.getPersistentData().getCompound("shinobi_oath"));
    }

    public static PlayerData read(CompoundTag t) {
        PlayerData d = new PlayerData();
        if (!t.contains("element")) return d;
        d.clan = t.getString("clan");
        d.element = t.getString("element");
        d.copied = t.getString("copied");
        d.elementChosen = t.getBoolean("elementChosen");
        d.eyeStage = t.getInt("eye");
        d.jp = t.getInt("jp");
        d.battleXp = t.getInt("xp");
        d.duelWins = t.getInt("duels");
        d.chakra = t.getInt("chakra");
        d.chapter = t.getInt("chapter");
        d.completed = t.getInt("completed");
        d.spirit = t.getInt("spirit");
        d.cloak = t.getInt("cloak");
        d.trial = t.getInt("trial");
        d.control = t.getFloat("control");
        d.quest = t.getInt("quest");
        d.step = t.getInt("step");
        d.count = t.getInt("count");
        d.targetX = t.getInt("targetX");
        d.targetZ = t.getInt("targetZ");
        return d;
    }

    public CompoundTag write() {
        CompoundTag t = new CompoundTag();
        t.putString("clan", clan);
        t.putString("element", element);
        t.putString("copied", copied);
        t.putBoolean("elementChosen", elementChosen);
        t.putInt("eye", eyeStage);
        t.putInt("jp", jp);
        t.putInt("xp", battleXp);
        t.putInt("duels", duelWins);
        t.putInt("chakra", chakra);
        t.putInt("chapter", chapter);
        t.putInt("completed", completed);
        t.putInt("spirit", spirit);
        t.putInt("cloak", cloak);
        t.putInt("trial", trial);
        t.putFloat("control", control);
        t.putInt("quest", quest);
        t.putInt("step", step);
        t.putInt("count", count);
        t.putInt("targetX", targetX);
        t.putInt("targetZ", targetZ);
        return t;
    }

    public void save(ServerPlayer p) {
        CompoundTag t = write();
        p.getPersistentData().put("shinobi_oath", t);
        CompoundTag sent = t.copy();
        MissionService.journal(this, sent);
        Net.sync(p, sent);
    }

    public int maxChakra() { return clan.equals("ember") ? 200 : 100; }

    public int regen() { return clan.equals("tide") ? 4 : 2; }

    public boolean spend(int cost) {
        if (chakra < cost) return false;
        chakra -= cost;
        return true;
    }
}
