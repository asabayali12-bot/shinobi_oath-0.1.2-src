package dev.shinobioath.quest;

import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.raid.RaidService;
import dev.shinobioath.rank.ExamGround;
import dev.shinobioath.rank.ExamNinja;
import dev.shinobioath.rank.ExamService;
import dev.shinobioath.rank.TrainingService;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.Role;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Башня испытаний и турниры: бои на отдельных площадках, смерть там не настоящая. */
public final class ChallengeService {
    private static final String RETURN = "shinobi_challenge_return";
    public static final int LOBBY_TICKS = 600, MATCH_TICKS = 3600, MAX_PLAYERS = 8;

    private static final class Trial {
        int slot, floor, pause, ticks;
        final List<ExamNinja> foes = new ArrayList<>();
        final ServerBossEvent bar = new ServerBossEvent(Component.literal("Башня"), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        boolean over;
    }

    /** Участник турнира: игрок или боец (id == null). */
    private record Entrant(UUID id, String name, int tier) {}

    private static final class Match {
        Entrant a, b, winner;
        ExamNinja npc;
        int slot = -1, ticks;
        boolean over;
    }

    public static final class Tournament {
        private List<Entrant> alive = new ArrayList<>();
        private final List<Match> matches = new ArrayList<>();
        private int round, pause, players;
    }

    private static final Map<UUID, Trial> TRIALS = new HashMap<>();
    private static final LinkedHashSet<UUID> LOBBY = new LinkedHashSet<>();
    private static long lobbyStart;
    private static Tournament tournament;

    public static boolean busy(UUID id) {
        if (id == null) return false;
        if (TRIALS.containsKey(id)) return true;
        if (tournament == null) return false;
        // проигравший свой бой свободен сразу, не дожидаясь конца круга
        for (Match m : tournament.matches) {
            if (id.equals(m.a.id()) || id.equals(m.b.id())) return !m.over || id.equals(m.winner.id());
        }
        return tournament.alive.stream().anyMatch(e -> id.equals(e.id()));
    }

    public static int lobby() { return LOBBY.size(); }

    public static boolean joined(UUID id) { return LOBBY.contains(id); }

    public static boolean running() { return tournament != null; }

    public static int floor(ServerPlayer p) {
        Trial t = TRIALS.get(p.getUUID());
        return t == null ? 0 : t.floor;
    }

    public static void reset() {
        TRIALS.values().forEach(ChallengeService::clear);
        TRIALS.clear();
        LOBBY.clear();
        if (tournament != null) tournament.matches.forEach(ChallengeService::clear);
        tournament = null;
    }

    private static boolean free(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        String why = !d.created ? "Сначала создайте своего шиноби (Мой шиноби)"
                : p.level().dimension() != Level.OVERWORLD ? "Состязания проводят в обычном мире"
                : p.level().getDifficulty() == Difficulty.PEACEFUL ? "На мирной сложности противники не появляются"
                : busy(p.getUUID()) ? "Вы уже участвуете в состязании"
                : ExamService.testing(p.getUUID()) ? "Сначала закончите экзамен"
                : RaidService.of(p) != null ? "Сначала закончите рейд" : null;
        if (why != null) p.displayClientMessage(Component.literal(why), true);
        return why == null;
    }

    private static int slot() {
        Set<Integer> taken = new HashSet<>();
        TRIALS.values().forEach(t -> taken.add(t.slot));
        if (tournament != null) tournament.matches.forEach(m -> {
            if (!m.over) taken.add(m.slot);
        });
        int slot = ExamGround.SLOTS;
        while (taken.contains(slot) && slot < ExamGround.SLOTS * 2 - 1) slot++;
        return slot;
    }

    private static void enter(ServerPlayer p, int slot, double z, float yaw) {
        ServerLevel level = p.server.overworld();
        ExamGround.build(level, slot);
        remember(p);
        p.stopRiding();
        Vec3 at = ExamGround.at(slot, 0, z);
        p.teleportTo(level, at.x, at.y, at.z, yaw, 8.0f);
        heal(p);
    }

    private static void heal(ServerPlayer p) {
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.removeAllEffects();
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }

    private static void remember(ServerPlayer p) {
        if (p.getPersistentData().contains(RETURN)) return;
        CompoundTag t = new CompoundTag();
        t.putString("dim", p.level().dimension().location().toString());
        t.putDouble("x", p.getX());
        t.putDouble("y", p.getY());
        t.putDouble("z", p.getZ());
        t.putFloat("yaw", p.getYRot());
        p.getPersistentData().put(RETURN, t);
    }

    private static void restore(ServerPlayer p) {
        if (!p.getPersistentData().contains(RETURN)) return;
        CompoundTag t = p.getPersistentData().getCompound(RETURN);
        ServerLevel level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, new ResourceLocation(t.getString("dim"))));
        if (level == null) level = p.server.overworld();
        p.teleportTo(level, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yaw"), 0.0f);
        p.fallDistance = 0;
        p.getPersistentData().remove(RETURN);
    }

    private static ExamNinja fighter(ServerLevel level, ServerPlayer p, int slot, int tier, double health, Role role, String name, double x, double z,
                                     java.util.function.BooleanSupplier active) {
        ExamNinja ninja = ExamNinja.create(level);
        if (ninja == null) return null;
        ninja.setup(ExamNinja.Mode.FIGHTER, tier, p.getUUID(), health, active, name);
        ninja.preview(Faction.ROGUES, role);
        Vec3 at = ExamGround.at(slot, x, z);
        ninja.moveTo(at.x, at.y, at.z, 0, 0);
        ninja.setPrey(p);
        level.addFreshEntity(ninja);
        return ninja;
    }

    // ---------- башня ----------

    public static void startTrials(ServerPlayer p) {
        if (!free(p)) return;
        TrainingService.stop(p);
        Trial t = new Trial();
        t.slot = slot();
        // начинают чуть ниже лучшего этажа
        t.floor = Math.max(1, PlayerData.get(p).quests.getInt("trialsBest") - 2);
        TRIALS.put(p.getUUID(), t);
        enter(p, t.slot, 14, 180);
        t.bar.addPlayer(p);
        t.pause = 40;
        t.bar.setName(Component.literal("Башня испытаний — этаж " + t.floor));
    }

    private static void floor(ServerPlayer p, Trial t) {
        boolean boss = t.floor % 5 == 0;
        int count = boss ? 1 : 1 + (t.floor - 1) % 3 + Math.min(2, t.floor / 10);
        int tier = Math.min(6, (t.floor - 1) / 2 + (boss ? 1 : 0));
        double health = (boss ? 2.0 : 1.0) + t.floor * 0.04;
        for (int i = 0; i < count; i++) {
            ExamNinja foe = fighter(p.serverLevel(), p, t.slot, tier, health, boss ? Role.COMMANDER : i % 3 == 2 ? Role.SCOUT : Role.GENIN,
                    boss ? "Хранитель этажа " + t.floor : "Противник", (i - (count - 1) / 2.0) * 4, -12, () -> !t.over);
            if (foe != null) t.foes.add(foe);
        }
        p.level().playSound(null, p.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1.0f, 0.8f);
    }

    private static void tick(ServerPlayer p, Trial t) {
        if (p.level() != p.server.overworld() || p.position().distanceTo(ExamGround.at(t.slot, 0, 0)) > 40) {
            endTrial(p, "вы покинули площадку");
            return;
        }
        if (t.pause > 0) {
            if (--t.pause == 0) floor(p, t);
            return;
        }
        if (++t.ticks % 10 != 0 || t.foes.stream().anyMatch(ExamNinja::isAlive)) return;
        t.foes.clear();
        PlayerData d = PlayerData.get(p);
        int jp = 5 + t.floor * 2;
        d.jp += jp;
        d.quests.putInt("trialsBest", Math.max(d.quests.getInt("trialsBest"), t.floor));
        d.save(p);
        ChakraService.addXp(p, 10 + t.floor * 4);
        p.sendSystemMessage(Component.literal("§dЭтаж " + t.floor + " пройден: +" + jp + " JP"));
        t.floor++;
        t.pause = 60;
        p.heal(p.getMaxHealth() / 2);
        t.bar.setName(Component.literal("Башня испытаний — этаж " + t.floor));
    }

    private static void endTrial(ServerPlayer p, String why) {
        Trial t = TRIALS.remove(p.getUUID());
        if (t == null) return;
        clear(t);
        restore(p);
        p.sendSystemMessage(Component.literal("§7Башня: " + why + ". Лучший этаж: " + PlayerData.get(p).quests.getInt("trialsBest")));
    }

    private static void clear(Trial t) {
        t.over = true;
        t.foes.forEach(ExamNinja::discard);
        t.bar.removeAllPlayers();
    }

    // ---------- турнир ----------

    /** Записаться или выйти из записи. */
    public static void join(ServerPlayer p) {
        if (LOBBY.remove(p.getUUID())) {
            p.displayClientMessage(Component.literal("Вы больше не записаны на турнир"), true);
            return;
        }
        if (tournament != null) {
            p.displayClientMessage(Component.literal("Турнир уже идёт — дождитесь следующего"), true);
            return;
        }
        if (!free(p) || LOBBY.size() >= MAX_PLAYERS) return;
        if (LOBBY.isEmpty()) {
            lobbyStart = p.server.overworld().getGameTime() + LOBBY_TICKS;
            p.server.getPlayerList().broadcastSystemMessage(Component.literal("§6" + p.getGameProfile().getName()
                    + " объявляет турнир! Начало через " + LOBBY_TICKS / 20 + " секунд — запись в меню «Задания»."), false);
        }
        LOBBY.add(p.getUUID());
        p.sendSystemMessage(Component.literal("§eВы записаны на турнир"));
    }

    private static void open(MinecraftServer server) {
        Tournament t = new Tournament();
        int tier = 0;
        for (UUID id : LOBBY) {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null || busy(id) || ExamService.testing(id) || RaidService.of(p) != null || p.level() != server.overworld()) continue;
            TrainingService.stop(p);
            int rank = PlayerData.get(p).rank().ordinal();
            tier = Math.max(tier, Math.min(5, rank));
            t.alive.add(new Entrant(id, p.getGameProfile().getName(), rank));
        }
        LOBBY.clear();
        t.players = t.alive.size();
        if (t.players == 0) return;
        int size = t.players <= 4 ? 4 : 8;
        String[] names = {"Рэн из Кузниц", "Аяко Быстрая", "Мукуро Молчун", "Санта Два Клинка", "Юра Росомаха", "Токи Листопад", "Гоэмон Стена"};
        for (int i = 0; t.alive.size() < size; i++) t.alive.add(new Entrant(null, names[i % names.length], Math.max(0, tier - 1 + i % 2)));
        Collections.shuffle(t.alive);
        tournament = t;
        round(server, t);
    }

    private static void round(MinecraftServer server, Tournament t) {
        t.round++;
        t.matches.clear();
        for (int i = 0; i + 1 < t.alive.size(); i += 2) {
            Match m = new Match();
            m.a = t.alive.get(i);
            m.b = t.alive.get(i + 1);
            // игрок всегда первый в паре
            if (m.a.id() == null) {
                Entrant swap = m.a;
                m.a = m.b;
                m.b = swap;
            }
            t.matches.add(m);
            if (m.a.id() == null) {
                m.winner = new Random().nextInt(m.a.tier() + m.b.tier() + 2) <= m.a.tier() ? m.a : m.b;
                m.over = true;
                continue;
            }
            ServerPlayer a = server.getPlayerList().getPlayer(m.a.id());
            ServerPlayer b = m.b.id() == null ? null : server.getPlayerList().getPlayer(m.b.id());
            if (a == null || m.b.id() != null && b == null) {
                m.winner = a == null ? m.b : m.a;
                m.over = true;
                continue;
            }
            m.slot = slot();
            enter(a, m.slot, 12, 180);
            a.sendSystemMessage(Component.literal("§6Турнир, круг " + t.round + ": ваш соперник — " + m.b.name()));
            if (b != null) {
                enter(b, m.slot, -12, 0);
                b.sendSystemMessage(Component.literal("§6Турнир, круг " + t.round + ": ваш соперник — " + m.a.name()));
            } else {
                Match match = m;
                int tier = Math.min(6, m.b.tier() + t.round - 1);
                m.npc = fighter(server.overworld(), a, m.slot, tier, 1.0 + 0.2 * t.round,
                        t.round > 1 ? Role.JONIN : Role.GENIN, m.b.name(), 0, -12, () -> !match.over);
            }
        }
    }

    private static void finish(MinecraftServer server, Match m, Entrant winner) {
        if (m.over) return;
        m.over = true;
        m.winner = winner;
        clear(m);
        for (Entrant e : List.of(m.a, m.b)) {
            ServerPlayer p = e.id() == null ? null : server.getPlayerList().getPlayer(e.id());
            if (p == null) continue;
            heal(p);
            if (e != winner) {
                restore(p);
                p.sendSystemMessage(Component.literal("§7Вы выбыли из турнира в круге " + tournament.round));
            } else {
                p.sendSystemMessage(Component.literal("§aБой выигран!"));
            }
        }
    }

    private static void clear(Match m) {
        m.over = true;
        if (m.npc != null) m.npc.discard();
    }

    private static void tick(MinecraftServer server, Tournament t) {
        boolean waiting = false;
        for (Match m : t.matches) {
            if (m.over) continue;
            waiting = true;
            ServerPlayer a = server.getPlayerList().getPlayer(m.a.id());
            ServerPlayer b = m.b.id() == null ? null : server.getPlayerList().getPlayer(m.b.id());
            Vec3 middle = ExamGround.at(m.slot, 0, 0);
            if (a == null || a.position().distanceTo(middle) > 40) finish(server, m, m.b);
            else if (m.b.id() != null && (b == null || b.position().distanceTo(middle) > 40)) finish(server, m, m.a);
            else if (m.b.id() == null && (m.npc == null || !m.npc.isAlive())) finish(server, m, m.a);
            else if (++m.ticks > MATCH_TICKS) {
                finish(server, m, b != null && b.getHealth() / b.getMaxHealth() > a.getHealth() / a.getMaxHealth() ? m.b
                        : m.b.id() == null ? m.b : m.a);
            }
        }
        if (waiting) {
            t.pause = 60;
            return;
        }
        if (--t.pause > 0) return;
        t.alive = new ArrayList<>(t.matches.stream().map(m -> m.winner).toList());
        // без живых игроков турнир дальше не идёт
        if (t.alive.stream().allMatch(e -> e.id() == null)) {
            tournament = null;
        } else if (t.alive.size() == 1) {
            champion(server, t, t.alive.get(0));
        } else {
            round(server, t);
        }
    }

    private static void champion(MinecraftServer server, Tournament t, Entrant winner) {
        tournament = null;
        ServerPlayer p = server.getPlayerList().getPlayer(winner.id());
        if (p == null) return;
        restore(p);
        PlayerData d = PlayerData.get(p);
        int jp = 100 + 50 * t.players;
        d.jp += jp;
        d.quests.putInt("tourWins", d.quests.getInt("tourWins") + 1);
        d.save(p);
        ChakraService.addXp(p, 200);
        server.getPlayerList().broadcastSystemMessage(Component.literal("§6" + winner.name() + " побеждает в турнире! Награда " + jp + " JP"), false);
        WorldState world = WorldState.get(server);
        world.report(winner.name() + " выиграл турнир шиноби.");
        p.level().playSound(null, p.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1.0f, 1.0f);
    }

    // ---------- общее ----------

    public static void serverTick(MinecraftServer server) {
        for (var entry : new ArrayList<>(TRIALS.entrySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p != null) tick(p, entry.getValue());
        }
        if (!LOBBY.isEmpty() && server.overworld().getGameTime() >= lobbyStart) open(server);
        if (tournament != null) tick(server, tournament);
    }

    public static void leave(ServerPlayer p) {
        LOBBY.remove(p.getUUID());
        if (TRIALS.containsKey(p.getUUID())) {
            endTrial(p, "вы вышли");
            return;
        }
        if (tournament == null) return;
        for (Match m : tournament.matches) {
            if (m.over || !p.getUUID().equals(m.a.id()) && !p.getUUID().equals(m.b.id())) continue;
            finish(p.server, m, p.getUUID().equals(m.a.id()) ? m.b : m.a);
            return;
        }
        // между кругами
        tournament.matches.stream().filter(m -> m.winner != null && p.getUUID().equals(m.winner.id())).forEach(m -> {
            m.winner = new Entrant(null, "Замена", m.winner.tier());
            restore(p);
        });
    }

    /** Смерть на площадке не настоящая: бой просто проигран. */
    public static boolean lethal(ServerPlayer p) {
        if (!busy(p.getUUID())) return false;
        heal(p);
        leave(p);
        return true;
    }

    public static void logout(ServerPlayer p) {
        LOBBY.remove(p.getUUID());
        Trial t = TRIALS.remove(p.getUUID());
        if (t != null) clear(t);
        if (tournament == null) return;
        for (Match m : tournament.matches) {
            if (!m.over && (p.getUUID().equals(m.a.id()) || p.getUUID().equals(m.b.id()))) {
                finish(p.server, m, p.getUUID().equals(m.a.id()) ? m.b : m.a);
            } else if (m.winner != null && p.getUUID().equals(m.winner.id())) {
                m.winner = new Entrant(null, "Замена", m.winner.tier());
            }
        }
    }

    public static void login(ServerPlayer p) {
        if (!busy(p.getUUID())) restore(p);
    }

    private ChallengeService() {}
}
