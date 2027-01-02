package dev.shinobioath.quest;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.character.Choices;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.raid.RaidService;
import dev.shinobioath.rank.ExamNinja;
import dev.shinobioath.rank.ExamService;
import dev.shinobioath.village.VillageData;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.Role;
import dev.shinobioath.war.WarService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.*;
import java.util.function.IntConsumer;

/** Ход заданий: шаги, противники, разговоры и кат-сцены. Всё решается на сервере. */
public final class QuestService {
    public enum Track {
        SAGA("saga", "§6★"), SIDE("side", "§b◆"), JOB("job", "§a●");

        public final String key, mark;

        Track(String key, String mark) {
            this.key = key;
            this.mark = mark;
        }
    }

    /** То, что существует в мире ради текущего шага. Не сохраняется: после входа появляется заново. */
    public static final class Run {
        public final List<ExamNinja> foes = new ArrayList<>();
        public ExamNinja ward, ally;
        private boolean over, waveUp;
        private int pause, phase;
        private ServerBossEvent bar;
    }

    private static final class Talk {
        final List<Step.Line> lines;
        final List<String> options;
        final IntConsumer after;
        int line;

        Talk(List<Step.Line> lines, List<String> options, IntConsumer after) {
            this.lines = lines;
            this.options = options;
            this.after = after;
        }
    }

    private static final class Scene {
        long until;
        final List<ExamNinja> actors = new ArrayList<>();
        Runnable after;
        boolean over;
    }

    public record Offer(long seed, long until) {}

    private static final Map<String, Run> RUNS = new HashMap<>();
    private static final Map<UUID, Talk> TALKS = new HashMap<>();
    private static final Map<UUID, Scene> SCENES = new HashMap<>();
    private static final Map<UUID, Offer> RANDOM = new HashMap<>();
    private static final Map<UUID, Long> WARNED = new HashMap<>();

    private static final int SPAWN_RANGE = 24, LOSE_RANGE = 96, DAILY_BONUS = 60, REROLL_JP = 10;

    public static Run run(ServerPlayer p, Track t) { return RUNS.get(p.getUUID() + t.key); }

    public static boolean inScene(ServerPlayer p) { return SCENES.containsKey(p.getUUID()); }

    public static boolean talking(ServerPlayer p) { return TALKS.containsKey(p.getUUID()); }

    /** Сколько вариантов ответа у текущей реплики. */
    public static int choices(ServerPlayer p) {
        Talk talk = TALKS.get(p.getUUID());
        return talk == null || talk.line < talk.lines.size() - 1 ? 0 : talk.options.size();
    }

    public static Offer offer(ServerPlayer p) { return RANDOM.get(p.getUUID()); }

    public static void reset() {
        RUNS.clear();
        TALKS.clear();
        SCENES.clear();
        RANDOM.clear();
        WARNED.clear();
    }

    public static void logout(ServerPlayer p) {
        for (Track t : Track.values()) drop(p.getUUID(), t);
        TALKS.remove(p.getUUID());
        Scene scene = SCENES.remove(p.getUUID());
        if (scene != null) end(scene);
        RANDOM.remove(p.getUUID());
    }

    // ---------- состояние в данных игрока ----------

    public static CompoundTag state(PlayerData d, Track t) {
        if (!d.quests.contains(t.key)) d.quests.put(t.key, new CompoundTag());
        return d.quests.getCompound(t.key);
    }

    public static boolean active(PlayerData d, Track t) { return d.quests.getCompound(t.key).getBoolean("on"); }

    public static int chapters(PlayerData d) { return d.quests.getInt("sagaDone"); }

    public static int flags(PlayerData d) { return d.quests.getInt("flags"); }

    public static Set<String> sideDone(PlayerData d) {
        Set<String> out = new HashSet<>();
        d.quests.getList("sideDone", Tag.TAG_STRING).forEach(x -> out.add(x.getAsString()));
        return out;
    }

    public static Plan plan(Track t, CompoundTag s) {
        switch (t) {
            case SAGA -> {
                int chapter = s.getInt("id");
                return chapter >= 0 && chapter < Saga.CHAPTERS.size() ? Saga.CHAPTERS.get(chapter).plan() : null;
            }
            case SIDE -> {
                Side.Quest q = Side.of(s.getString("key"));
                return q == null ? null : q.plan();
            }
            default -> {
                Generator.Kind kind = Generator.Kind.values()[s.getInt("kind")];
                if (kind == Generator.Kind.CRIMINAL) return Generator.criminal(s.getString("name"), s.getInt("tier"), s.getInt("bounty"));
                if (kind == Generator.Kind.DEFENSE) return Generator.defense(s.getInt("tier"), s.getInt("threat"));
                return Generator.make(kind, s.getLong("seed"), s.getInt("tier"), s.contains("tpl") ? s.getInt("tpl") : -1);
            }
        }
    }

    public static Step step(PlayerData d, Track t) {
        if (!active(d, t)) return null;
        CompoundTag s = d.quests.getCompound(t.key);
        Plan plan = plan(t, s);
        return plan == null || s.getInt("step") >= plan.steps().size() ? null : plan.steps().get(s.getInt("step"));
    }

    /** Строки для экрана: что делать и куда идти. */
    public static void journal(PlayerData d, CompoundTag out) {
        ListTag list = new ListTag();
        for (Track t : Track.values()) {
            Step step = step(d, t);
            if (step == null) continue;
            CompoundTag s = d.quests.getCompound(t.key), line = new CompoundTag();
            Plan plan = plan(t, s);
            line.putString("title", t.mark + " " + (t == Track.SAGA ? "Глава " + (s.getInt("id") + 1) + ": " : "") + plan.title());
            line.putString("goal", progress(step, s));
            if (marked(step.type())) {
                line.putInt("x", s.getInt("x"));
                line.putInt("z", s.getInt("z"));
            }
            list.add(line);
        }
        out.put("trackers", list);
    }

    public static String progress(Step step, CompoundTag s) {
        int count = s.getInt("count");
        return step.text() + switch (step.type()) {
            case HUNT, FIGHT, SURVEY -> " " + count + "/" + step.count();
            case DEFEND -> " — волна " + Math.min(step.count(), count + 1) + "/" + step.count();
            case BRING -> " (" + step.count() + " шт.)";
            default -> "";
        };
    }

    private static boolean marked(Step.Type type) {
        return switch (type) {
            case GO, HOME, SURVEY, ESCORT, FIGHT, BOSS, DEFEND -> true;
            default -> false;
        };
    }

    // ---------- сюжет ----------

    public static String sagaBlocked(PlayerData d) {
        if (!d.created) return "Сначала создайте своего шиноби (Мой шиноби)";
        int next = chapters(d);
        if (next >= Saga.CHAPTERS.size()) return "Сказание о Расколотой печати завершено";
        var rank = Saga.CHAPTERS.get(next).rank();
        return d.rank().ordinal() < rank.ordinal() ? "Глава откроется с ранга «" + rank.title + "»" : null;
    }

    public static void startSaga(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (active(d, Track.SAGA)) {
            talkAgain(p, Track.SAGA);
            return;
        }
        String why = sagaBlocked(d);
        if (why == null) why = unsafe(p);
        if (why != null) {
            say(p, why);
            return;
        }
        int chapter = chapters(d);
        CompoundTag s = new CompoundTag();
        s.putInt("id", chapter);
        title(p, "Глава " + (chapter + 1), Saga.CHAPTERS.get(chapter).title());
        start(p, d, Track.SAGA, s);
    }

    private static String unsafe(ServerPlayer p) {
        if (p.level().dimension() != Level.OVERWORLD) return "Задания берут в обычном мире";
        if (p.level().getDifficulty() == Difficulty.PEACEFUL) return "На мирной сложности противники не появляются";
        return null;
    }

    private static void start(ServerPlayer p, PlayerData d, Track t, CompoundTag s) {
        drop(p.getUUID(), t);
        TALKS.remove(p.getUUID());
        s.putBoolean("on", true);
        s.putInt("step", 0);
        s.putInt("hx", p.getBlockX());
        s.putInt("hz", p.getBlockZ());
        d.quests.put(t.key, s);
        enter(p, d, t);
    }

    /** Начало шага: новая точка, разговор или подсказка. */
    private static void enter(ServerPlayer p, PlayerData d, Track t) {
        CompoundTag s = state(d, t);
        Step step = step(d, t);
        if (step == null) return;
        s.putInt("count", 0);
        s.remove("ambush");
        switch (step.type()) {
            case GO, SURVEY -> {
                point(p, s, step.distance());
                s.putBoolean("placed", true);
            }
            case ESCORT -> {
                point(p, s, step.distance());
                s.putInt("total", step.distance());
                s.putBoolean("placed", false);
            }
            case HOME -> {
                s.putInt("x", s.getInt("hx"));
                s.putInt("z", s.getInt("hz"));
                s.putBoolean("placed", false);
            }
            case FIGHT, BOSS, DEFEND -> {
                if (!s.getBoolean("placed")) {
                    s.putInt("x", p.getBlockX());
                    s.putInt("z", p.getBlockZ());
                    s.putBoolean("placed", true);
                }
            }
            default -> {}
        }
        d.save(p);
        if (step.type() == Step.Type.TALK) talkStep(p, t);
        else if (step.type() != Step.Type.SCENE) p.sendSystemMessage(Component.literal("§e▸ " + progress(step, s)
                + (marked(step.type()) && (step.type() == Step.Type.GO || step.type() == Step.Type.SURVEY || step.type() == Step.Type.HOME
                || step.type() == Step.Type.ESCORT) ? " (X " + s.getInt("x") + ", Z " + s.getInt("z") + ")" : "")));
    }

    private static void point(ServerPlayer p, CompoundTag s, int distance) {
        double angle = p.getRandom().nextDouble() * Math.PI * 2;
        s.putInt("x", p.getBlockX() + (int) (Math.cos(angle) * distance));
        s.putInt("z", p.getBlockZ() + (int) (Math.sin(angle) * distance));
    }

    public static void advance(ServerPlayer p, Track t) {
        PlayerData d = PlayerData.get(p);
        if (!active(d, t)) return;
        CompoundTag s = state(d, t);
        Plan plan = plan(t, s);
        drop(p.getUUID(), t);
        s.putInt("step", s.getInt("step") + 1);
        if (plan == null || s.getInt("step") >= plan.steps().size()) {
            if (plan != null) complete(p, d, t, plan, s);
            return;
        }
        enter(p, d, t);
    }

    private static void complete(ServerPlayer p, PlayerData d, Track t, Plan plan, CompoundTag s) {
        s.putBoolean("on", false);
        WorldState world = WorldState.get(p.server);
        String name = p.getGameProfile().getName();
        int jp = plan.jp();
        List<Step.Line> farewell = null;
        switch (t) {
            case SAGA -> {
                int chapter = s.getInt("id");
                d.quests.putInt("sagaDone", chapter + 1);
                boolean last = chapter + 1 >= Saga.CHAPTERS.size();
                if (last) world.sagaFinished(name, (flags(d) & Saga.BROKEN) != 0);
                title(p, last ? "Конец саги" : "Глава пройдена", Saga.CHAPTERS.get(chapter).title());
                if (last) p.sendSystemMessage(Component.literal("§6Мир живёт дальше: следите за хроникой, розыском и угрозой Легиона."));
            }
            case SIDE -> {
                ListTag done = d.quests.getList("sideDone", Tag.TAG_STRING);
                done.add(StringTag.valueOf(s.getString("key")));
                d.quests.put("sideDone", done);
                Side.Quest q = Side.of(s.getString("key"));
                if (q != null) farewell = q.done();
            }
            case JOB -> {
                Generator.Kind kind = Generator.Kind.values()[s.getInt("kind")];
                d.quests.putInt("jobs", d.quests.getInt("jobs") + 1);
                if (kind == Generator.Kind.DAILY) {
                    refreshDaily(p, d);
                    int bits = d.quests.getInt("dailyDone") | 1 << s.getInt("idx");
                    if (s.getLong("day") == today(p.server)) {
                        d.quests.putInt("dailyDone", bits);
                        if (bits == 7) {
                            jp += DAILY_BONUS;
                            p.sendSystemMessage(Component.literal("§6Все задания дня выполнены: ещё +" + DAILY_BONUS + " JP"));
                        }
                    }
                } else if (kind == Generator.Kind.BOARD) {
                    long[] board = board(p, d);
                    board[s.getInt("idx")] = p.getRandom().nextLong();
                    d.quests.putLongArray("board", board);
                } else if (kind == Generator.Kind.CRIMINAL) {
                    int i = s.getInt("idx");
                    if (i < world.criminals.size() && world.criminals.get(i).name.equals(s.getString("name"))) world.caught(i, name);
                } else if (kind == Generator.Kind.DEFENSE) {
                    world.threat = Math.max(0, world.threat - 30);
                    world.report(name + " отбил нападение на деревню.");
                }
            }
        }
        // в неспокойном мире за работу платят больше
        if (t == Track.JOB) jp = jp * (200 + world.threat) / 200;
        world.helped(t == Track.JOB ? 3 : 2);
        d.jp += jp;
        if (d.created) WarService.reputation(d, WarService.village(d), t == Track.SAGA ? 4 : 1);
        d.save(p);
        ChakraService.addXp(p, plan.xp());
        p.sendSystemMessage(Component.literal("§aВыполнено: " + plan.title() + " — " + jp + " JP, " + plan.xp() + " опыта"));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9f, 1.1f);
        if (farewell != null) talk(p, farewell, List.of(), choice -> {});
    }

    private static void fail(ServerPlayer p, Track t, String why) {
        PlayerData d = PlayerData.get(p);
        CompoundTag s = state(d, t);
        drop(p.getUUID(), t);
        if (t == Track.JOB) {
            s.putBoolean("on", false);
            p.sendSystemMessage(Component.literal("§cПоручение провалено: " + why));
        } else {
            s.putInt("count", 0);
            s.remove("ambush");
            s.putLong("wait", p.server.overworld().getGameTime() + 200);
            p.sendSystemMessage(Component.literal("§cНеудача: " + why + ". Этот шаг начнётся заново через 10 секунд."));
        }
        d.save(p);
    }

    public static void abandon(ServerPlayer p, int ordinal) {
        if (ordinal < 0 || ordinal >= Track.values().length) return;
        Track t = Track.values()[ordinal];
        PlayerData d = PlayerData.get(p);
        if (!active(d, t)) return;
        state(d, t).putBoolean("on", false);
        drop(p.getUUID(), t);
        TALKS.remove(p.getUUID());
        d.save(p);
        say(p, t == Track.SAGA ? "Глава отложена: её можно начать заново" : "Поручение отменено");
    }

    // ---------- жители и побочные задания ----------

    public static void visit(ServerPlayer p, Side.Giver giver) {
        PlayerData d = PlayerData.get(p);
        if (active(d, Track.SIDE)) {
            Side.Quest q = Side.of(state(d, Track.SIDE).getString("key"));
            Step step = step(d, Track.SIDE);
            if (q == null || step == null) {
                abandon(p, Track.SIDE.ordinal());
            } else if (q.giver() != giver) {
                speak(p, giver, "Сначала закончи дело, за которое взялся: «" + q.plan().title() + "».");
            } else if (step.type() == Step.Type.BRING) {
                handIn(p, Track.SIDE);
            } else if (step.type() == Step.Type.HOME) {
                advance(p, Track.SIDE);
            } else if (step.type() == Step.Type.TALK) {
                talkStep(p, Track.SIDE);
            } else {
                speak(p, giver, "Как успехи? Осталось: " + progress(step, state(d, Track.SIDE)) + ".");
            }
            return;
        }
        if (giver == Side.Giver.KEEPER && dev.shinobioath.skill.Clan.byId(d.clan) == null) {
            speak(p, giver, "Сначала узнай свой род: открой свиток судьбы.");
            return;
        }
        Side.Quest q = Side.next(giver, d.clan, sideDone(d));
        if (q == null) {
            speak(p, giver, "Пока дел для тебя нет. Спасибо за всё.");
            return;
        }
        talk(p, q.offer(), List.of("Берусь", "Не сейчас"), choice -> {
            if (choice != 0) return;
            PlayerData now = PlayerData.get(p);
            String why = unsafe(p);
            if (active(now, Track.SIDE) || sideDone(now).contains(q.key()) || why != null) {
                if (why != null) say(p, why);
                return;
            }
            CompoundTag s = new CompoundTag();
            s.putString("key", q.key());
            start(p, now, Track.SIDE, s);
        });
    }

    private static void speak(ServerPlayer p, Side.Giver giver, String text) {
        talk(p, List.of(Step.line(giver.title, text)), List.of(), choice -> {});
    }

    /** Позвать жителя: подойдёт стоящий неподалёку или появится новый. */
    public static void call(ServerPlayer p, int index) {
        Side.Giver giver = Side.Giver.of(index);
        if (giver == null || p.level().dimension() != Level.OVERWORLD) return;
        ServerLevel level = p.serverLevel();
        Vec3 at = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(2.5));
        var near = level.getEntitiesOfClass(QuestNpc.class, p.getBoundingBox().inflate(64), n -> n.giver() == giver);
        QuestNpc npc = near.isEmpty() ? QuestNpc.create(level, giver) : near.get(0);
        if (npc == null) return;
        npc.moveTo(at.x, at.y, at.z, p.getYRot() + 180, 0);
        npc.yHeadRot = p.getYRot() + 180;
        npc.yBodyRot = p.getYRot() + 180;
        if (near.isEmpty()) level.addFreshEntity(npc);
        else npc.teleportTo(at.x, at.y, at.z);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 1, at.z, 20, 0.3, 0.7, 0.3, 0.02);
        say(p, giver.title + " здесь. Нажмите на него правой кнопкой.");
    }

    /** Жители поселяются в построенной деревне. */
    public static void settle(ServerLevel level, BlockPos center) {
        int[][] spots = {{-6, -6}, {6, -6}, {-7, 3}, {7, 3}, {0, -8}};
        for (Side.Giver giver : Side.Giver.values()) {
            QuestNpc npc = QuestNpc.create(level, giver);
            if (npc == null) continue;
            int[] spot = spots[giver.ordinal()];
            npc.moveTo(center.getX() + 0.5 + spot[0], center.getY() + 1, center.getZ() + 0.5 + spot[1], 0, 0);
            level.addFreshEntity(npc);
        }
    }

    // ---------- бесконечные задания ----------

    public static long today(MinecraftServer server) { return server.overworld().getDayTime() / 24000L + 1; }

    private static void refreshDaily(ServerPlayer p, PlayerData d) {
        long day = today(p.server);
        if (d.quests.getLong("dailyDay") != day) {
            d.quests.putLong("dailyDay", day);
            d.quests.putInt("dailyDone", 0);
        }
    }

    public static long dailySeed(ServerPlayer p, int index) {
        return new Random(today(p.server) * 31 + p.getUUID().getLeastSignificantBits()).nextLong() + index * 7919L;
    }

    /** Три разных вида поручений на день. */
    public static int dailyTemplate(ServerPlayer p, int index) {
        int first = Math.floorMod(new Random(dailySeed(p, 0)).nextInt(), Generator.TEMPLATES);
        return (first + index * 3) % Generator.TEMPLATES;
    }

    public static int tier(ServerPlayer p, PlayerData d) { return Generator.tier(d.rank(), WorldState.get(p.server).threat); }

    public static long[] board(ServerPlayer p, PlayerData d) {
        long[] board = d.quests.getLongArray("board");
        if (board.length != 3) {
            board = new long[]{p.getRandom().nextLong(), p.getRandom().nextLong(), p.getRandom().nextLong()};
        }
        // три поручения на доске всегда разного вида
        for (int i = 1; i < board.length; i++) {
            while (Generator.template(board[i]) == Generator.template(board[0]) || i == 2 && Generator.template(board[i]) == Generator.template(board[1])) {
                board[i] = p.getRandom().nextLong();
            }
        }
        d.quests.putLongArray("board", board);
        return board;
    }

    private static boolean canTake(ServerPlayer p, PlayerData d) {
        String why = !d.created ? "Сначала создайте своего шиноби (Мой шиноби)"
                : active(d, Track.JOB) ? "Сначала выполните или отмените текущее поручение" : unsafe(p);
        if (why != null) say(p, why);
        return why == null;
    }

    private static CompoundTag job(Generator.Kind kind, int tier, long seed, int index) {
        CompoundTag s = new CompoundTag();
        s.putInt("kind", kind.ordinal());
        s.putInt("tier", tier);
        s.putLong("seed", seed);
        s.putInt("idx", index);
        return s;
    }

    public static void takeDaily(ServerPlayer p, int index) {
        PlayerData d = PlayerData.get(p);
        if (index < 0 || index > 2 || !canTake(p, d)) return;
        refreshDaily(p, d);
        if ((d.quests.getInt("dailyDone") & 1 << index) != 0) {
            say(p, "Это задание дня уже выполнено");
            return;
        }
        CompoundTag s = job(Generator.Kind.DAILY, tier(p, d), dailySeed(p, index), index);
        s.putInt("tpl", dailyTemplate(p, index));
        s.putLong("day", today(p.server));
        start(p, d, Track.JOB, s);
    }

    public static void takeBoard(ServerPlayer p, int index) {
        PlayerData d = PlayerData.get(p);
        if (index < 0 || index > 2 || !canTake(p, d)) return;
        start(p, d, Track.JOB, job(Generator.Kind.BOARD, tier(p, d), board(p, d)[index], index));
    }

    public static void reroll(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (active(d, Track.JOB)) {
            say(p, "Сначала закончите текущее поручение");
            return;
        }
        if (d.jp < REROLL_JP) {
            say(p, "Нужно " + REROLL_JP + " JP");
            return;
        }
        d.jp -= REROLL_JP;
        d.quests.remove("board");
        board(p, d);
        d.save(p);
    }

    public static void takeCriminal(ServerPlayer p, int index) {
        PlayerData d = PlayerData.get(p);
        WorldState world = WorldState.get(p.server);
        if (index < 0 || index >= world.criminals.size() || !canTake(p, d)) return;
        WorldState.Criminal c = world.criminals.get(index);
        CompoundTag s = job(Generator.Kind.CRIMINAL, c.tier, 0, index);
        s.putString("name", c.name);
        s.putInt("bounty", c.bounty);
        start(p, d, Track.JOB, s);
    }

    public static void takeDefense(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!canTake(p, d)) return;
        BlockPos village = VillageData.get(p.serverLevel()).center();
        if (village != null && village.distSqr(p.blockPosition()) > 64 * 64) {
            say(p, "Защищать деревню нужно на месте: X " + village.getX() + ", Z " + village.getZ());
            return;
        }
        CompoundTag s = job(Generator.Kind.DEFENSE, tier(p, d), 0, 0);
        s.putInt("threat", WorldState.get(p.server).threat);
        if (village != null) {
            s.putInt("x", village.getX());
            s.putInt("z", village.getZ());
            s.putBoolean("placed", true);
        }
        start(p, d, Track.JOB, s);
    }

    public static void acceptRandom(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        Offer offer = RANDOM.get(p.getUUID());
        if (offer == null) {
            say(p, "Сейчас никто не просит о помощи");
            return;
        }
        if (!canTake(p, d)) return;
        RANDOM.remove(p.getUUID());
        start(p, d, Track.JOB, job(Generator.Kind.RANDOM, tier(p, d), offer.seed(), 0));
    }

    /** Случайная просьба о помощи: держится три минуты. */
    public static void offerRandom(ServerPlayer p, long seed) {
        RANDOM.put(p.getUUID(), new Offer(seed, p.server.overworld().getGameTime() + 3600));
        Plan plan = Generator.make(Generator.Kind.RANDOM, seed, tier(p, PlayerData.get(p)), -1);
        p.sendSystemMessage(Component.literal("§d[Случайная миссия] " + plan.title() + ": " + plan.about()
                + " §7Примите её в меню «Задания» (3 минуты)."));
        p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0f, 1.2f);
    }

    /** Сдать предметы. */
    public static void handIn(ServerPlayer p, Track t) {
        PlayerData d = PlayerData.get(p);
        Step step = step(d, t);
        if (step == null || step.type() != Step.Type.BRING) return;
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(step.item()));
        int have = p.getInventory().countItem(item);
        if (have < step.count()) {
            say(p, "Нужно " + step.count() + ": " + new ItemStack(item).getHoverName().getString() + " (есть " + have + ")");
            return;
        }
        int left = step.count();
        for (int i = 0; i < p.getInventory().getContainerSize() && left > 0; i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!stack.is(item)) continue;
            int take = Math.min(left, stack.getCount());
            stack.shrink(take);
            left -= take;
        }
        advance(p, t);
    }

    // ---------- ход заданий ----------

    /** Раз в секунду для каждого игрока. */
    public static void tick(ServerPlayer p) {
        if (inScene(p) || p.isSpectator() || !p.isAlive() || p.level().dimension() != Level.OVERWORLD
                || RaidService.of(p) != null || ExamService.testing(p.getUUID()) || ChallengeService.busy(p.getUUID())) return;
        for (Track t : Track.values()) tick(p, t);
        random(p);
    }

    private static void random(ServerPlayer p) {
        long now = p.server.overworld().getGameTime();
        Offer offer = RANDOM.get(p.getUUID());
        if (offer != null) {
            if (now > offer.until()) RANDOM.remove(p.getUUID());
            return;
        }
        PlayerData d = PlayerData.get(p);
        if (!d.created || active(d, Track.JOB) || p.level().getDifficulty() == Difficulty.PEACEFUL) return;
        // в среднем раз в десять минут
        if (p.getRandom().nextInt(600) == 0) offerRandom(p, p.getRandom().nextLong());
        WorldState world = WorldState.get(p.server);
        if (world.threat >= WorldState.CRISIS && WARNED.getOrDefault(p.getUUID(), -1L) != world.day) {
            WARNED.put(p.getUUID(), world.day);
            p.sendSystemMessage(Component.literal("§cУгроза Легиона высока (" + world.threat + "/100). Возьмите «Защиту деревни» в меню «Задания»."));
        }
    }

    private static void tick(ServerPlayer p, Track t) {
        PlayerData d = PlayerData.get(p);
        Step step = step(d, t);
        if (step == null) {
            drop(p.getUUID(), t);
            return;
        }
        CompoundTag s = state(d, t);
        ServerLevel level = p.serverLevel();
        if (s.getLong("wait") > level.getGameTime()) return;
        double dx = s.getInt("x") + 0.5 - p.getX(), dz = s.getInt("z") + 0.5 - p.getZ(), distance = Math.sqrt(dx * dx + dz * dz);
        if (marked(step.type()) && p.tickCount % 40 == 0 && distance > 8) {
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(s.getInt("x"), 0, s.getInt("z")));
            level.sendParticles(p, ParticleTypes.END_ROD, true, top.getX() + 0.5, top.getY() + 3.0, top.getZ() + 0.5, 24, 0.2, 3.0, 0.2, 0.0);
        }
        boolean hostile = level.getDifficulty() != Difficulty.PEACEFUL;
        switch (step.type()) {
            case GO, HOME -> {
                if (distance < 6) advance(p, t);
            }
            case SURVEY -> {
                if (distance >= 6) return;
                s.putInt("count", s.getInt("count") + 1);
                if (s.getInt("count") >= step.count()) {
                    advance(p, t);
                    return;
                }
                point(p, s, step.distance());
                d.save(p);
                say(p, "Место осмотрено: " + s.getInt("count") + "/" + step.count() + ". Идите дальше.");
            }
            case SCENE -> {
                if (!talking(p)) scene(p, step, () -> advance(p, t));
            }
            case TALK -> {
                if (!talking(p) && p.tickCount % 600 == 0) say(p, "Откройте «Задания», чтобы продолжить разговор");
            }
            case FIGHT -> {
                if (hostile) band(p, t, step, s, distance);
            }
            case BOSS -> {
                if (hostile) boss(p, t, step, s, distance);
            }
            case DEFEND -> {
                if (hostile) defend(p, t, step, d, s, distance);
            }
            case ESCORT -> escort(p, t, step, d, s, distance);
            case BRING, HUNT -> {}
        }
    }

    private static Run make(ServerPlayer p, Track t) { return RUNS.computeIfAbsent(p.getUUID() + t.key, k -> new Run()); }

    private static void drop(UUID id, Track t) {
        Run run = RUNS.remove(id + t.key);
        if (run == null) return;
        run.over = true;
        run.foes.forEach(ExamNinja::discard);
        if (run.ward != null) run.ward.discard();
        if (run.ally != null) run.ally.discard();
        if (run.bar != null) run.bar.removeAllPlayers();
    }

    private static Vec3 ground(ServerPlayer p, double x, double z) {
        BlockPos at = p.serverLevel().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(x, 0, z));
        // под крышей или под землёй бойцы появляются на уровне игрока
        if (Math.abs(at.getY() - p.getBlockY()) > 8) return new Vec3(x, p.getY(), z);
        return new Vec3(x, at.getY(), z);
    }

    private static ExamNinja spawn(ServerPlayer p, Run run, ExamNinja.Mode mode, int tier, double health, String name, double radius) {
        ServerLevel level = p.serverLevel();
        ExamNinja ninja = ExamNinja.create(level);
        if (ninja == null) return null;
        ninja.setup(mode, tier, p.getUUID(), health, () -> !run.over && p.isAlive() && !p.hasDisconnected(), name);
        double a = p.getRandom().nextDouble() * Math.PI * 2;
        Vec3 at = ground(p, p.getX() + Math.cos(a) * radius, p.getZ() + Math.sin(a) * radius);
        ninja.moveTo(at.x, at.y, at.z, 0, 0);
        level.addFreshEntity(ninja);
        return ninja;
    }

    private static ExamNinja rogue(ServerPlayer p, Run run, int tier, Role role, String name) {
        ExamNinja ninja = spawn(p, run, ExamNinja.Mode.FIGHTER, tier, 1.0, name, 9 + p.getRandom().nextInt(4));
        if (ninja == null) return null;
        ninja.preview(Faction.ROGUES, role);
        ninja.setPrey(p);
        run.foes.add(ninja);
        return ninja;
    }

    private static void rogues(ServerPlayer p, Run run, int amount, int tier) {
        for (int i = 0; i < amount; i++) rogue(p, run, tier, i % 3 == 2 ? Role.SCOUT : Role.GENIN, "Легионер");
    }

    /** Пропавшие из мира без боя бойцы убираются из списка и появятся снова. */
    private static void prune(Run run) { run.foes.removeIf(n -> n.isRemoved()); }

    private static void band(ServerPlayer p, Track t, Step step, CompoundTag s, double distance) {
        Run run = make(p, t);
        if (distance > LOSE_RANGE) {
            drop(p.getUUID(), t);
            return;
        }
        prune(run);
        if (run.foes.isEmpty() && distance < SPAWN_RANGE) {
            rogues(p, run, step.count() - s.getInt("count"), step.tier());
            p.level().playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.0f, 1.3f);
        }
    }

    private static void boss(ServerPlayer p, Track t, Step step, CompoundTag s, double distance) {
        Run run = make(p, t);
        if (distance > LOSE_RANGE) {
            drop(p.getUUID(), t);
            return;
        }
        prune(run);
        ExamNinja boss = run.ward;
        if (boss == null || boss.isRemoved()) {
            if (distance >= SPAWN_RANGE) return;
            boss = spawn(p, run, ExamNinja.Mode.FIGHTER, step.tier(), step.health(), step.name(), 10);
            if (boss == null) return;
            boss.preview(Faction.ROGUES, Role.COMMANDER);
            boss.story(step.skin(), size(step.skin()));
            boss.setPrey(p);
            run.ward = boss;
            run.phase = 0;
            if (run.bar != null) run.bar.removeAllPlayers();
            run.bar = new ServerBossEvent(Component.literal(step.name()), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
            run.bar.addPlayer(p);
            // отпущенный Иссэй приходит на помощь в последней главе
            if (t == Track.SAGA && s.getInt("id") == Saga.CHAPTERS.size() - 1 && (flags(PlayerData.get(p)) & Saga.SPARED) != 0) {
                ExamNinja ally = spawn(p, run, ExamNinja.Mode.ALLY, 4, 2.0, "Иссэй", 3);
                if (ally != null) {
                    ally.preview(WarService.village(PlayerData.get(p)), Role.JONIN);
                    ally.story("issei", 1.0f);
                    run.ally = ally;
                }
            }
        }
        float left = boss.getHealth() / boss.getMaxHealth();
        run.bar.setProgress(left);
        // на двух третях и трети здоровья главарь зовёт подмогу
        if (run.phase < 2 && left < (run.phase == 0 ? 0.66f : 0.33f)) {
            run.phase++;
            rogues(p, run, 2, Math.max(0, step.tier() - 2));
            p.sendSystemMessage(Component.literal("§c" + step.name() + ": " + (run.phase == 1 ? "Ко мне!" : "Это ещё не конец!")));
        }
    }

    private static float size(String skin) {
        return switch (skin) {
            case "kurohai" -> 1.45f;
            case "mokuren" -> 1.35f;
            case "dzendo", "ancestor" -> 1.3f;
            default -> 1.1f;
        };
    }

    private static void defend(ServerPlayer p, Track t, Step step, PlayerData d, CompoundTag s, double distance) {
        Run run = make(p, t);
        if (distance > LOSE_RANGE) {
            drop(p.getUUID(), t);
            return;
        }
        if (run.ward != null && run.ward.isDeadOrDying()) {
            fail(p, t, "староста погиб");
            return;
        }
        if (run.ward == null || run.ward.isRemoved()) {
            if (distance >= SPAWN_RANGE) return;
            run.ward = spawn(p, run, ExamNinja.Mode.STUDENT, step.tier(), 5.0, "Староста Тогэ", 2);
            if (run.ward == null) return;
            run.ward.preview(WarService.village(d), Role.MEDIC);
            run.ward.story("elder", 1.0f);
            run.pause = 3;
            // староста пропал вместе с волной (игрок погиб или ушёл) — волна начнётся заново
            run.foes.forEach(ExamNinja::discard);
            run.foes.clear();
            run.waveUp = false;
        }
        prune(run);
        if (run.foes.stream().anyMatch(ExamNinja::isAlive)) return;
        if (run.waveUp) {
            run.waveUp = false;
            run.pause = 4;
            s.putInt("count", s.getInt("count") + 1);
            if (s.getInt("count") >= step.count()) {
                advance(p, t);
                return;
            }
            d.save(p);
        }
        if (--run.pause > 0) return;
        run.foes.clear();
        int amount = 2 + Math.min(3, s.getInt("count")) + step.tier() / 3;
        for (int i = 0; i < amount; i++) {
            ExamNinja foe = rogue(p, run, Math.max(0, step.tier() - (i == 0 ? 0 : 1)), i == 0 ? Role.JONIN : Role.GENIN, "Легионер");
            if (foe != null && i % 2 == 1) foe.setPrey(run.ward);
        }
        run.waveUp = true;
        say(p, "Волна " + (s.getInt("count") + 1) + " из " + step.count());
        p.level().playSound(null, p.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1.0f, 1.2f);
    }

    private static void escort(ServerPlayer p, Track t, Step step, PlayerData d, CompoundTag s, double distance) {
        Run run = make(p, t);
        if (run.ward != null && run.ward.isDeadOrDying()) {
            fail(p, t, "подопечный погиб");
            return;
        }
        if (run.ward == null || run.ward.isRemoved()) {
            run.ward = spawn(p, run, ExamNinja.Mode.FOLLOWER, step.tier(), 4.0, step.name(), 2);
            if (run.ward == null) return;
            run.ward.preview(WarService.village(d), Role.MEDIC);
            run.ward.story(step.skin(), step.skin().equals("kid") ? 0.7f : 1.0f);
        }
        prune(run);
        // на полпути засада
        if (!s.getBoolean("ambush") && distance < s.getInt("total") * 0.55 && p.serverLevel().getDifficulty() != Difficulty.PEACEFUL) {
            s.putBoolean("ambush", true);
            d.save(p);
            for (int i = 0; i < 2 + step.tier() / 2; i++) {
                ExamNinja foe = rogue(p, run, Math.max(0, step.tier() - 1), Role.GENIN, "Разбойник");
                if (foe != null && i == 0) foe.setPrey(run.ward);
            }
            p.sendSystemMessage(Component.literal("§cЗасада!"));
        }
        if (distance < 8 && run.ward.distanceTo(p) < 14) advance(p, t);
    }

    public static void onKill(ExamNinja dead) {
        if (dead.owner() == null || !(dead.level() instanceof ServerLevel level)) return;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(dead.owner());
        if (p == null) return;
        for (Track t : Track.values()) {
            Run run = run(p, t);
            if (run == null) continue;
            PlayerData d = PlayerData.get(p);
            Step step = step(d, t);
            if (step == null) continue;
            if (step.type() == Step.Type.BOSS && run.ward == dead) {
                run.ward = null;
                share(p, t);
                advance(p, t);
                return;
            }
            if (run.foes.remove(dead) && step.type() == Step.Type.FIGHT) {
                CompoundTag s = state(d, t);
                s.putInt("count", s.getInt("count") + 1);
                if (s.getInt("count") >= step.count()) {
                    share(p, t);
                    advance(p, t);
                } else {
                    d.save(p);
                }
                return;
            }
        }
    }

    /** Победа в сюжете засчитывается соратникам рядом, идущим по тому же шагу. */
    private static void share(ServerPlayer p, Track t) {
        if (t != Track.SAGA) return;
        CompoundTag mine = state(PlayerData.get(p), t);
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other == p || other.distanceTo(p) > 48) continue;
            PlayerData d = PlayerData.get(other);
            if (!active(d, t)) continue;
            CompoundTag s = state(d, t);
            if (s.getInt("id") == mine.getInt("id") && s.getInt("step") == mine.getInt("step")) advance(other, t);
        }
    }

    /** Убитое игроком чудовище. */
    public static void onMonster(ServerPlayer p) {
        for (Track t : Track.values()) {
            PlayerData d = PlayerData.get(p);
            Step step = step(d, t);
            if (step == null || step.type() != Step.Type.HUNT) continue;
            CompoundTag s = state(d, t);
            s.putInt("count", s.getInt("count") + 1);
            if (s.getInt("count") >= step.count()) {
                advance(p, t);
            } else {
                d.save(p);
                say(p, progress(step, s));
            }
        }
    }

    // ---------- разговоры ----------

    public static void talk(ServerPlayer p, List<Step.Line> lines, List<String> options, IntConsumer after) {
        Talk talk = new Talk(lines, options, after);
        TALKS.put(p.getUUID(), talk);
        send(p, talk);
    }

    private static void send(ServerPlayer p, Talk talk) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("talk", true);
        Step.Line line = talk.lines.get(talk.line);
        t.putString("who", line.who());
        t.putString("text", line.text());
        ListTag options = new ListTag();
        if (talk.line == talk.lines.size() - 1) talk.options.forEach(o -> options.add(StringTag.valueOf(o)));
        if (options.isEmpty()) options.add(StringTag.valueOf("Далее"));
        t.put("options", options);
        Net.panel(p, t);
    }

    public static void answer(ServerPlayer p, int option) {
        Talk talk = TALKS.get(p.getUUID());
        if (talk == null) {
            closeTalk(p);
            return;
        }
        if (talk.line < talk.lines.size() - 1) {
            talk.line++;
            send(p, talk);
            return;
        }
        if (option < 0 || option >= Math.max(1, talk.options.size())) return;
        TALKS.remove(p.getUUID());
        closeTalk(p);
        talk.after.accept(option);
    }

    /** Игрок закрыл окно или погиб: разговор начнётся заново по кнопке или у жителя. */
    public static void dismiss(ServerPlayer p) { TALKS.remove(p.getUUID()); }

    private static void closeTalk(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.putBoolean("talk", true);
        t.putBoolean("done", true);
        Net.panel(p, t);
    }

    /** Повторить разговор, если окно закрыли. */
    public static void talkAgain(ServerPlayer p, Track t) {
        Talk talk = TALKS.get(p.getUUID());
        if (talk != null) {
            send(p, talk);
            return;
        }
        Step step = step(PlayerData.get(p), t);
        if (step != null && step.type() == Step.Type.TALK) talkStep(p, t);
        else if (step != null) say(p, progress(step, state(PlayerData.get(p), t)));
    }

    private static void talkStep(ServerPlayer p, Track t) {
        PlayerData d = PlayerData.get(p);
        Step step = step(d, t);
        if (step == null) return;
        int index = state(d, t).getInt("step");
        talk(p, step.lines(), step.options(), option -> {
            PlayerData now = PlayerData.get(p);
            if (!active(now, t) || state(now, t).getInt("step") != index) return;
            if (step.options().isEmpty()) {
                advance(p, t);
                return;
            }
            if (t == Track.SAGA) decide(p, now, state(now, t).getInt("id"), option);
            Step.Line reply = Step.line(step.lines().get(step.lines().size() - 1).who(), step.replies().get(option));
            talk(p, List.of(reply), List.of(), ignored -> {
                PlayerData then = PlayerData.get(p);
                if (active(then, t) && state(then, t).getInt("step") == index) advance(p, t);
            });
        });
    }

    /** Выборы, от которых зависит продолжение. */
    private static void decide(ServerPlayer p, PlayerData d, int chapter, int option) {
        int flags = flags(d);
        if (chapter == 2) flags = option == 0 ? flags | Saga.SPARED : flags & ~Saga.SPARED;
        else if (chapter == Saga.CHAPTERS.size() - 1) flags = option == 1 ? flags | Saga.BROKEN : flags & ~Saga.BROKEN;
        else return;
        d.quests.putInt("flags", flags);
        d.save(p);
    }

    // ---------- кат-сцены ----------

    /** Камера и актёры; игрок на это время неуязвим. */
    public static void scene(ServerPlayer p, Step step, Runnable after) {
        if (inScene(p)) return;
        ServerLevel level = p.serverLevel();
        Scene scene = new Scene();
        scene.after = after;
        float yaw = p.getYRot();
        double rad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(rad), 0, Math.cos(rad)), right = new Vec3(-Math.cos(rad), 0, -Math.sin(rad));
        Map<String, Vec3> places = new HashMap<>();
        Map<String, Float> heights = new HashMap<>();
        for (Step.Actor actor : step.actors()) {
            ExamNinja ninja = ExamNinja.create(level);
            if (ninja == null) continue;
            ninja.setup(ExamNinja.Mode.ACTOR, 0, p.getUUID(), 1.0, () -> !scene.over, actor.name());
            boolean villain = size(actor.skin()) > 1.1f || actor.skin().equals("saya");
            ninja.preview(villain ? Faction.ROGUES : WarService.village(PlayerData.get(p)), Role.JONIN);
            ninja.story(actor.skin(), actor.skin().equals("kurohai") || actor.skin().equals("mokuren") || actor.skin().equals("dzendo")
                    ? size(actor.skin()) : 1.0f);
            Vec3 want = p.position().add(right.scale(actor.x())).add(forward.scale(actor.z()));
            Vec3 at = ground(p, want.x, want.z);
            ninja.moveTo(at.x, at.y, at.z, yaw + 180, 0);
            ninja.yHeadRot = ninja.yBodyRot = yaw + 180;
            level.addFreshEntity(ninja);
            level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 1, at.z, 16, 0.3, 0.7, 0.3, 0.02);
            scene.actors.add(ninja);
            places.put(actor.name(), at);
            heights.put(actor.name(), ninja.size());
        }
        CompoundTag t = new CompoundTag();
        t.putBoolean("scene", true);
        t.putDouble("x", p.getX());
        t.putDouble("y", p.getY());
        t.putDouble("z", p.getZ());
        t.putFloat("yaw", yaw);
        ListTag shots = new ListTag();
        int total = 0;
        for (int i = 0; i < step.lines().size(); i++) {
            Step.Line line = step.lines().get(i);
            CompoundTag shot = new CompoundTag();
            shot.putString("who", line.who());
            shot.putString("text", line.text());
            int ticks = Math.max(70, Math.min(140, 40 + line.text().length()));
            shot.putInt("t", ticks);
            total += ticks;
            Vec3 focus = places.get(line.who());
            shot.putBoolean("close", i > 0 && focus != null);
            shot.putFloat("size", heights.getOrDefault(line.who(), 1.0f));
            if (focus == null) {
                focus = places.isEmpty() ? p.position() : p.position().add(places.values().iterator().next()).scale(0.5);
            }
            shot.putDouble("fx", focus.x);
            shot.putDouble("fy", focus.y);
            shot.putDouble("fz", focus.z);
            shots.add(shot);
        }
        t.put("shots", shots);
        scene.until = level.getServer().overworld().getGameTime() + total + 60;
        SCENES.put(p.getUUID(), scene);
        Net.panel(p, t);
    }

    public static void sceneDone(ServerPlayer p) {
        Scene scene = SCENES.remove(p.getUUID());
        if (scene == null) return;
        end(scene);
        scene.after.run();
    }

    private static void end(Scene scene) {
        scene.over = true;
        scene.actors.forEach(ExamNinja::discard);
    }

    /** Каждый тик: сцена не зависнет, даже если клиент не ответил; раз в секунду меняется мир. */
    public static void serverTick(MinecraftServer server) {
        long now = server.overworld().getGameTime();
        for (var entry : new ArrayList<>(SCENES.entrySet())) {
            if (now < entry.getValue().until) continue;
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p != null) sceneDone(p);
            else end(SCENES.remove(entry.getKey()));
        }
        if (now % 20 == 0) WorldState.tick(server);
    }

    // ---------- мелочи ----------

    public static void title(ServerPlayer p, String text, String under) {
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(under)));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text)));
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private QuestService() {}
}
