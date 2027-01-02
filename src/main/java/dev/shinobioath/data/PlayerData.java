package dev.shinobioath.data;

import dev.shinobioath.mission.MissionService;
import dev.shinobioath.eye.Doujutsu;
import dev.shinobioath.form.TransformService;
import dev.shinobioath.beast.BeastKind;
import dev.shinobioath.pact.Creature;
import dev.shinobioath.pact.Pact;
import dev.shinobioath.pact.PactService;
import dev.shinobioath.beast.BeastService;
import dev.shinobioath.eye.EyeAbility;
import dev.shinobioath.eye.EyeKind;
import dev.shinobioath.jutsu.Technique;
import dev.shinobioath.jutsu.TechniqueService;
import dev.shinobioath.character.Choices;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.Skill;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

public class PlayerData {
    public String clan = "none";
    public String name = "";
    public int ninjaXp, practice;
    public int stamina = 100;
    /** Номер ранга в Rank. */
    public int rankIndex;
    /** Ступени тренировок, выполненные миссии по классам D–S и пройденные испытания (биты по рангу). */
    public int[] drills = new int[4], contracts = new int[5];
    public int trials;
    /** Взятая миссия (-1 — нет), её шаг, счётчик, точка назначения и место выдачи. */
    public int contract = -1, contractStep, contractCount, contractX, contractZ, homeX, homeZ;
    /** Сколько раз побеждён каждый легендарный босс. */
    public int[] bossKills = new int[dev.shinobioath.raid.BossKind.values().length];
    /** Репутация у пяти деревень, -100..100. */
    public int[] reputation = new int[dev.shinobioath.war.Faction.VILLAGES];
    /** Военное задание (-1 — нет), его ход и цель разведки; число побед в сражениях. */
    public int warMission = -1, warProgress, warX, warZ, warWins;
    /** Выбранный глаз (-1 — нет), ступени и опыт всех глаз. */
    public int dojutsu = -1;
    /** Открытые формы (биты) и выбранная (-1 — нет). */
    public int forms, form = -1;
    /** Запечатанный зверь (-1 — нет), связь с ним 0–100 и биты одолённых зверей. */
    public int beast = -1, bond, conquered;
    /** Контракты призыва (биты), отношения и задания по семействам, уровни существ. */
    public int pacts;
    public int[] pactBond = new int[Pact.values().length], pactStage = new int[Pact.values().length], pactCount = new int[Pact.values().length];
    public int[] creatureLevel = new int[Creature.values().length];
    public int[] eyeStages = new int[EyeKind.values().length], eyeXp = new int[EyeKind.values().length];
    /** Применения и улучшения техник библиотеки. */
    public int[] uses = new int[Technique.values().length], upgrades = new int[Technique.values().length];
    public boolean created;
    public int village, hair, hairColor, style, spec;
    public String element = "fire";
    public String copied = "";
    public boolean elementChosen;
    public int eyeStage, jp, battleXp, duelWins, chapter, completed, spirit, cloak, trial;
    public int chakra = 100;
    public int skills;
    public boolean scrollGiven, bountyActive;
    public int bountyCount;
    public long bountyDay, companionDownUntil;
    public int companionLevel, companionXp;
    public String companionId = "";
    /** Что стоит в семи слотах, номера из Ability; 0 — пусто. */
    public int[] slots = {1, 2, 0, 0, 0, 0, 0};
    /** Миссия, шаг (0 — не принята), счётчик и точка назначения. */
    public int quest, step, count, targetX, targetZ;
    public float control = 50.0f;
    /** Сюжет, побочные и бесконечные задания — см. QuestService. */
    public CompoundTag quests = new CompoundTag();

    public static PlayerData get(ServerPlayer p) {
        return read(p.getPersistentData().getCompound("shinobi_oath"));
    }

    public static PlayerData read(CompoundTag t) {
        PlayerData d = new PlayerData();
        if (!t.contains("element")) return d;
        d.clan = t.getString("clan");
        d.name = t.getString("name");
        d.ninjaXp = t.getInt("ninjaXp");
        d.rankIndex = t.contains("rank") ? t.getInt("rank") : Rank.legacy(d.ninjaXp).ordinal();
        copy(t.getIntArray("drills"), d.drills);
        copy(t.getIntArray("contracts"), d.contracts);
        d.trials = t.getInt("trials");
        d.contract = t.contains("contract") ? t.getInt("contract") : -1;
        d.contractStep = t.getInt("contractStep");
        d.contractCount = t.getInt("contractCount");
        d.contractX = t.getInt("contractX");
        d.contractZ = t.getInt("contractZ");
        d.homeX = t.getInt("homeX");
        d.homeZ = t.getInt("homeZ");
        copy(t.getIntArray("uses"), d.uses);
        copy(t.getIntArray("upgrades"), d.upgrades);
        d.dojutsu = t.contains("dojutsu") ? t.getInt("dojutsu") : -1;
        d.forms = t.getInt("forms");
        d.beast = t.contains("beast") ? t.getInt("beast") : -1;
        d.bond = t.getInt("bond");
        d.conquered = t.getInt("conquered");
        d.pacts = t.getInt("pacts");
        copy(t.getIntArray("pactBond"), d.pactBond);
        copy(t.getIntArray("pactStage"), d.pactStage);
        copy(t.getIntArray("pactCount"), d.pactCount);
        copy(t.getIntArray("creatureLevel"), d.creatureLevel);
        d.form = t.contains("form") ? t.getInt("form") : -1;
        copy(t.getIntArray("eyeStages"), d.eyeStages);
        copy(t.getIntArray("eyeXp"), d.eyeXp);
        d.practice = t.getInt("practice");
        d.stamina = t.contains("stamina") ? t.getInt("stamina") : 100;
        d.created = t.getBoolean("created");
        d.village = t.getInt("village");
        d.hair = t.getInt("hair");
        d.hairColor = t.getInt("hairColor");
        d.style = t.getInt("style");
        d.spec = t.getInt("spec");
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
        d.bountyActive = t.getBoolean("bountyActive");
        d.bountyCount = t.getInt("bountyCount");
        d.bountyDay = t.getLong("bountyDay");
        copy(t.getIntArray("bossKills"), d.bossKills);
        copy(t.getIntArray("reputation"), d.reputation);
        d.warMission = t.contains("warMission") ? t.getInt("warMission") : -1;
        d.warProgress = t.getInt("warProgress");
        d.warX = t.getInt("warX");
        d.warZ = t.getInt("warZ");
        d.warWins = t.getInt("warWins");
        d.companionLevel = t.getInt("companionLevel");
        d.companionXp = t.getInt("companionXp");
        d.companionId = t.getString("companionId");
        d.companionDownUntil = t.getLong("companionDown");
        if (t.contains("slot0")) for (int i = 0; i < 7; i++) d.slots[i] = t.getInt("slot" + i);
        d.quest = t.getInt("quest");
        d.step = t.getInt("step");
        d.count = t.getInt("count");
        d.targetX = t.getInt("targetX");
        d.targetZ = t.getInt("targetZ");
        d.quests = t.getCompound("quests").copy();
        return d;
    }

    public CompoundTag write() {
        CompoundTag t = new CompoundTag();
        t.putString("clan", clan);
        t.putString("name", name);
        t.putInt("ninjaXp", ninjaXp);
        t.putInt("rank", rankIndex);
        t.putIntArray("drills", drills.clone());
        t.putIntArray("contracts", contracts.clone());
        t.putInt("trials", trials);
        t.putInt("contract", contract);
        t.putInt("contractStep", contractStep);
        t.putInt("contractCount", contractCount);
        t.putInt("contractX", contractX);
        t.putInt("contractZ", contractZ);
        t.putInt("homeX", homeX);
        t.putInt("homeZ", homeZ);
        t.putIntArray("uses", uses.clone());
        t.putIntArray("upgrades", upgrades.clone());
        t.putInt("dojutsu", dojutsu);
        t.putInt("forms", forms);
        t.putInt("beast", beast);
        t.putInt("bond", bond);
        t.putInt("conquered", conquered);
        t.putInt("pacts", pacts);
        t.putIntArray("pactBond", pactBond.clone());
        t.putIntArray("pactStage", pactStage.clone());
        t.putIntArray("pactCount", pactCount.clone());
        t.putIntArray("creatureLevel", creatureLevel.clone());
        t.putInt("form", form);
        t.putIntArray("eyeStages", eyeStages.clone());
        t.putIntArray("eyeXp", eyeXp.clone());
        t.putInt("practice", practice);
        t.putInt("stamina", stamina);
        t.putBoolean("created", created);
        t.putInt("village", village);
        t.putInt("hair", hair);
        t.putInt("hairColor", hairColor);
        t.putInt("style", style);
        t.putInt("spec", spec);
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
        t.putBoolean("bountyActive", bountyActive);
        t.putInt("bountyCount", bountyCount);
        t.putLong("bountyDay", bountyDay);
        t.putIntArray("bossKills", bossKills.clone());
        t.putIntArray("reputation", reputation.clone());
        t.putInt("warMission", warMission);
        t.putInt("warProgress", warProgress);
        t.putInt("warX", warX);
        t.putInt("warZ", warZ);
        t.putInt("warWins", warWins);
        t.putInt("companionLevel", companionLevel);
        t.putInt("companionXp", companionXp);
        t.putString("companionId", companionId);
        t.putLong("companionDown", companionDownUntil);
        for (int i = 0; i < 7; i++) t.putInt("slot" + i, slots[i]);
        t.putInt("quest", quest);
        t.putInt("step", step);
        t.putInt("count", count);
        t.putInt("targetX", targetX);
        t.putInt("targetZ", targetZ);
        t.put("quests", quests.copy());
        return t;
    }

    private static void copy(int[] from, int[] to) {
        System.arraycopy(from, 0, to, 0, Math.min(from.length, to.length));
    }

    public void save(ServerPlayer p) {
        CompoundTag t = write();
        p.getPersistentData().put("shinobi_oath", t);
        CompoundTag sent = t.copy();
        MissionService.journal(this, sent);
        dev.shinobioath.quest.QuestService.journal(this, sent);
        AbilityService.cooldowns(p, sent);
        TechniqueService.cooldowns(p, sent);
        Doujutsu.cooldowns(p, sent);
        TransformService.cooldowns(p, sent);
        BeastService.cooldowns(p, sent);
        PactService.cooldowns(p, sent);
        Net.sync(p, sent);
    }

    public boolean learned(int ability) {
        boolean hasClan = Clan.byId(clan) != null;
        if (ability >= Technique.BASE && ability < Technique.BASE + Technique.values().length) {
            return rank().ordinal() >= Technique.values()[ability - Technique.BASE].rank.ordinal();
        }
        Creature creature = Creature.of(ability);
        if (creature != null) return PactService.unlocked(this, creature);
        BeastKind kind = BeastKind.ofAbility(ability);
        if (kind != null) return beast == kind.ordinal() && (!BeastKind.secondAbility(ability) || bond >= BeastService.SECOND_BOND);
        EyeAbility eye = EyeAbility.of(ability);
        if (eye != null) return dojutsu == eye.eye.ordinal() && eyeStages[eye.eye.ordinal()] >= eye.stage;
        return switch (ability) {
            case 1 -> true;
            case 2 -> hasClan;
            case 3 -> hasClan && Skill.ABILITY_2.owned(skills);
            case 4 -> hasClan && Skill.ABILITY_3.owned(skills);
            case 5, 8 -> eyeStage >= 3;
            case 6, 7, 9 -> eyeStage >= 4;
            case 10, 11 -> spirit > 0;
            case 12 -> true;
            case 13 -> rank().ordinal() >= Rank.GENIN.ordinal();
            case 14 -> rank().ordinal() >= Rank.CHUNIN.ordinal();
            case 15 -> rank().ordinal() >= Rank.JONIN.ordinal();
            default -> false;
        };
    }

    public int clanRank() { return (Skill.CLAN_1.owned(skills) ? 1 : 0) + (Skill.CLAN_2.owned(skills) ? 1 : 0); }

    public Rank rank() { return Rank.of(rankIndex); }

    public void setRank(Rank rank) { rankIndex = rank.ordinal(); }

    /** Контроль чакры 0–100: растёт с рангом и практикой, удешевляет техники. */
    public int chakraControl() { return Math.min(100, (int) (rank().power * 10) + practice / 5); }

    public int maxStamina() { return 100 + (int) (rank().power * 20); }

    public int maxChakra() {
        return 100 + (int) (rank().power * 25) + (Skill.CHAKRA_1.owned(skills) ? 25 : 0) + (Skill.CHAKRA_3.owned(skills) ? 50 : 0)
                + (clan.equals("ember") ? 100 + clanRank() * 25 : 0) + (int) (clanData().chakra * clanScale())
                + (created && spec == 3 ? 40 : 0);
    }

    public int regen() {
        return 2 + (Skill.CHAKRA_2.owned(skills) ? 1 : 0) + (Skill.CHAKRA_4.owned(skills) ? 2 : 0)
                + (clan.equals("tide") ? 2 + clanRank() : 0) + (int) (clanData().regen * clanScale())
                + (created ? Choices.VILLAGES[Choices.index(village, Choices.VILLAGES.length)].regen() + (spec == 3 ? 1 : 0) : 0);
    }

    public int jutsuCost(int base) {
        int percent = 100 - (Skill.JUTSU_1.owned(skills) ? 10 : 0) - (Skill.JUTSU_3.owned(skills) ? 15 : 0)
                - chakraControl() / 4 - (rank() == Rank.SPECIAL_JONIN || rank().ordinal() > Rank.SPECIAL_JONIN.ordinal() ? 10 : 0);
        return base * percent / 100;
    }

    public float jutsuPower() {
        return 1.0f + (Skill.JUTSU_2.owned(skills) ? 0.25f : 0) + (Skill.JUTSU_4.owned(skills) ? 0.35f : 0)
                + clanData().power * clanScale() + (created && style == 1 ? 0.15f : 0);
    }

    /** Клан с числовыми бонусами; у кланов из свитка они нулевые и считаются отдельно. */
    public Clan clanData() {
        Clan c = Clan.byId(clan);
        return c == null ? Clan.EMBER : c;
    }

    public float clanScale() { return 1.0f + 0.5f * clanRank(); }

    public boolean spend(int cost) {
        if (chakra < cost) return false;
        chakra -= cost;
        return true;
    }
}
