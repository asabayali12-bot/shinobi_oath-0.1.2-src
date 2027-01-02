package dev.shinobioath.quest;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.raid.BossKind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static dev.shinobioath.quest.QuestService.Track;

/** Всё, что показывает меню «Задания», и награда за босса дня. */
public final class QuestPanel {
    /** Босс дня: все, кроме последнего, по очереди. */
    public static BossKind bossOfDay(long day) { return BossKind.values()[(int) Math.floorMod(day, (long) BossKind.values().length - 1)]; }

    public static void raidReward(ServerPlayer p, BossKind kind) {
        long day = QuestService.today(p.server);
        PlayerData d = PlayerData.get(p);
        if (kind != bossOfDay(day) || d.quests.getLong("raidDay") == day) return;
        d.quests.putLong("raidDay", day);
        int bonus = kind.jp / 2;
        d.jp += bonus;
        d.save(p);
        WorldState.get(p.server).helped(5);
        p.sendSystemMessage(Component.literal("§6Босс дня повержен: ещё +" + bonus + " JP"));
    }

    public static CompoundTag build(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        WorldState world = WorldState.get(p.server);
        CompoundTag t = new CompoundTag();
        t.putBoolean("questMenu", true);

        int done = QuestService.chapters(d);
        boolean saga = QuestService.active(d, Track.SAGA);
        t.putInt("chapters", done);
        t.putInt("total", Saga.CHAPTERS.size());
        if (done < Saga.CHAPTERS.size()) {
            Saga.Chapter chapter = Saga.CHAPTERS.get(done);
            t.putString("chapterTitle", "Глава " + (done + 1) + ": " + chapter.title());
            t.putString("chapterAbout", chapter.plan().about());
            t.putInt("chapterJp", chapter.plan().jp());
            t.putInt("chapterXp", chapter.plan().xp());
        } else {
            t.putString("chapterTitle", "Сказание о Расколотой печати завершено");
            t.putString("chapterAbout", (QuestService.flags(d) & Saga.BROKEN) != 0 ? "Печать разбита." : "Печать заперта заново.");
        }
        t.putBoolean("sagaActive", saga);
        Step told = QuestService.step(d, Track.SAGA);
        t.putBoolean("sagaTalk", told != null && told.type() == Step.Type.TALK);
        String why = saga ? null : QuestService.sagaBlocked(d);
        if (why != null) t.putString("sagaWhy", why);
        goal(d, t, Track.SAGA, "sagaGoal");

        ListTag givers = new ListTag();
        Side.Quest current = QuestService.active(d, Track.SIDE) ? Side.of(QuestService.state(d, Track.SIDE).getString("key")) : null;
        for (Side.Giver giver : Side.Giver.values()) {
            Side.Quest next = Side.next(giver, d.clan, QuestService.sideDone(d));
            CompoundTag g = new CompoundTag();
            g.putString("name", giver.title);
            g.putString("about", giver.about);
            g.putString("next", current != null && current.giver() == giver ? "Взято: " + current.plan().title()
                    : next != null ? next.plan().title() : "Нет новых дел");
            givers.add(g);
        }
        t.put("givers", givers);
        t.putInt("sideDone", QuestService.sideDone(d).size());
        goal(d, t, Track.SIDE, "sideGoal");

        long day = QuestService.today(p.server);
        int bits = d.quests.getLong("dailyDay") == day ? d.quests.getInt("dailyDone") : 0;
        int tier = QuestService.tier(p, d);
        ListTag daily = new ListTag();
        for (int i = 0; i < 3; i++) {
            CompoundTag o = offer(Generator.make(Generator.Kind.DAILY, QuestService.dailySeed(p, i), tier, QuestService.dailyTemplate(p, i)));
            o.putBoolean("done", (bits & 1 << i) != 0);
            daily.add(o);
        }
        t.put("daily", daily);
        long[] seeds = QuestService.board(p, d);
        // доска запоминается, чтобы поручения не менялись при каждом открытии
        p.getPersistentData().getCompound("shinobi_oath").put("quests", d.quests.copy());
        ListTag board = new ListTag();
        for (long seed : seeds) board.add(offer(Generator.make(Generator.Kind.BOARD, seed, tier, -1)));
        t.put("board", board);
        goal(d, t, Track.JOB, "jobGoal");
        var step = QuestService.step(d, Track.JOB);
        t.putBoolean("jobBring", step != null && step.type() == Step.Type.BRING);
        t.putInt("jobs", d.quests.getInt("jobs"));
        QuestService.Offer random = QuestService.offer(p);
        if (random != null) {
            CompoundTag o = offer(Generator.make(Generator.Kind.RANDOM, random.seed(), tier, -1));
            t.put("random", o);
        }

        ListTag wanted = new ListTag();
        for (WorldState.Criminal c : world.criminals) {
            CompoundTag o = new CompoundTag();
            o.putString("name", c.name);
            o.putInt("tier", c.tier);
            o.putInt("bounty", c.bounty);
            wanted.add(o);
        }
        t.put("wanted", wanted);
        BossKind boss = bossOfDay(day);
        t.putString("boss", boss.title);
        t.putInt("bossBonus", boss.jp / 2);
        t.putBoolean("bossClaimed", d.quests.getLong("raidDay") == day);
        t.putInt("trialsBest", d.quests.getInt("trialsBest"));
        t.putInt("tourWins", d.quests.getInt("tourWins"));
        t.putInt("lobby", ChallengeService.lobby());
        t.putBoolean("joined", ChallengeService.joined(p.getUUID()));
        t.putBoolean("tournament", ChallengeService.running());
        t.putBoolean("inChallenge", ChallengeService.busy(p.getUUID()));

        t.putInt("threat", world.threat);
        t.putInt("prosperity", world.prosperity);
        ListTag news = new ListTag();
        world.news.forEach(n -> news.add(StringTag.valueOf(n)));
        t.put("news", news);
        return t;
    }

    private static void goal(PlayerData d, CompoundTag t, Track track, String key) {
        Step step = QuestService.step(d, track);
        if (step == null) return;
        CompoundTag s = QuestService.state(d, track);
        String goal = QuestService.progress(step, s);
        switch (step.type()) {
            case GO, HOME, SURVEY, ESCORT, FIGHT, BOSS, DEFEND -> goal += " (X " + s.getInt("x") + ", Z " + s.getInt("z") + ")";
            default -> {}
        }
        t.putString(key, goal);
        t.putString(key + "Title", QuestService.plan(track, s).title());
    }

    private static CompoundTag offer(Plan plan) {
        CompoundTag o = new CompoundTag();
        o.putString("title", plan.title());
        o.putString("about", plan.about());
        o.putInt("jp", plan.jp());
        o.putInt("xp", plan.xp());
        return o;
    }

    public static void send(ServerPlayer p) { Net.panel(p, build(p)); }

    private QuestPanel() {}
}
