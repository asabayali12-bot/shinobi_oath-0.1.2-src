package dev.shinobioath.data;

import dev.shinobioath.mission.MissionService;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.Skill;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

public class PlayerData {
    public String clan = "none";
    public String element = "fire";
    public String copied = "";
    public boolean elementChosen;
    public int eyeStage, jp, battleXp, duelWins, chapter, completed, spirit, cloak, trial;
    public int chakra = 100;
    public int skills;
    public boolean scrollGiven;
    /** Что назначено на клавиши Z X C V: 0 — пусто, 1 — стихия, 2–4 — способности клана. */
    public int[] slots = {1, 2, 0, 0};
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
        d.skills = t.getInt("skills");
        d.scrollGiven = t.getBoolean("scrollGiven");
        if (t.contains("slot0")) for (int i = 0; i < 4; i++) d.slots[i] = t.getInt("slot" + i);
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
        t.putInt("skills", skills);
        t.putBoolean("scrollGiven", scrollGiven);
        for (int i = 0; i < 4; i++) t.putInt("slot" + i, slots[i]);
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
        AbilityService.cooldowns(p, sent);
        Net.sync(p, sent);
    }

    public boolean learned(int ability) {
        if (ability == 1) return true;
        if (Clan.byId(clan) == null) return false;
        return ability == 2 || ability == 3 && Skill.ABILITY_2.owned(skills) || ability == 4 && Skill.ABILITY_3.owned(skills);
    }

    public int clanRank() { return (Skill.CLAN_1.owned(skills) ? 1 : 0) + (Skill.CLAN_2.owned(skills) ? 1 : 0); }

    public int maxChakra() {
        return 100 + (Skill.CHAKRA_1.owned(skills) ? 25 : 0) + (Skill.CHAKRA_3.owned(skills) ? 50 : 0)
                + (clan.equals("ember") ? 100 + clanRank() * 25 : 0);
    }

    public int regen() {
        return 2 + (Skill.CHAKRA_2.owned(skills) ? 1 : 0) + (Skill.CHAKRA_4.owned(skills) ? 2 : 0)
                + (clan.equals("tide") ? 2 + clanRank() : 0);
    }

    public int jutsuCost(int base) {
        int percent = 100 - (Skill.JUTSU_1.owned(skills) ? 10 : 0) - (Skill.JUTSU_3.owned(skills) ? 15 : 0);
        return base * percent / 100;
    }

    public float jutsuPower() {
        return 1.0f + (Skill.JUTSU_2.owned(skills) ? 0.25f : 0) + (Skill.JUTSU_4.owned(skills) ? 0.35f : 0);
    }

    public boolean spend(int cost) {
        if (chakra < cost) return false;
        chakra -= cost;
        return true;
    }
}
