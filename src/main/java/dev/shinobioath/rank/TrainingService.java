package dev.shinobioath.rank;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.PlayerData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Тренировки: метание, тайдзюцу, контроль чакры и бег. У каждой шесть ступеней. */
public final class TrainingService {
    public enum Drill {
        THROW("Метание", "поражайте мишени издали"), TAIJUTSU("Тайдзюцу", "бейте столб"),
        CHAKRA("Чакра", "держите концентрацию"), RUN("Бег", "пройдите все отметки");

        public final String title, goal;

        Drill(String title, String goal) {
            this.title = title;
            this.goal = goal;
        }
    }

    public static final int MAX_LEVEL = 6;

    public static final class Session {
        public final Drill drill;
        public final int level, need;
        public int progress, ticks;
        private final int limit;
        private long lastHit = -100;
        private final Vec3 start;
        private final List<TargetPost> posts = new ArrayList<>();
        public final List<Vec3> points = new ArrayList<>();
        private final ServerBossEvent bar;
        private boolean over;

        private Session(Drill drill, int level, Vec3 start) {
            this.drill = drill;
            this.level = level;
            this.start = start;
            need = switch (drill) {
                case THROW -> 3 + level;
                case TAIJUTSU -> 10 + 4 * level;
                case CHAKRA -> 10 + 4 * level;
                case RUN -> 5 + level;
            };
            limit = 20 * switch (drill) {
                case THROW -> 45;
                case TAIJUTSU -> 12 + need;
                case CHAKRA -> need + 20;
                case RUN -> need * 5;
            };
            bar = new ServerBossEvent(Component.literal(drill.title), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    public static Session of(ServerPlayer p) { return SESSIONS.get(p.getUUID()); }

    public static void reset() {
        SESSIONS.values().forEach(TrainingService::clear);
        SESSIONS.clear();
    }

    public static void stop(ServerPlayer p) {
        Session session = SESSIONS.remove(p.getUUID());
        if (session != null) clear(session);
    }

    private static void clear(Session session) {
        session.over = true;
        session.bar.removeAllPlayers();
        session.posts.forEach(TargetPost::discard);
    }

    public static boolean start(ServerPlayer p, int ordinal) {
        if (ordinal < 0 || ordinal >= Drill.values().length) return false;
        Drill drill = Drill.values()[ordinal];
        PlayerData d = PlayerData.get(p);
        String why = !d.created ? "Сначала создайте своего шиноби (Мой шиноби)"
                : p.level().dimension() != Level.OVERWORLD ? "Тренируются в обычном мире"
                : ExamService.testing(p.getUUID()) ? "Сначала закончите экзамен"
                : dev.shinobioath.raid.RaidService.of(p) != null ? "Сначала закончите рейд"
                : drill == Drill.CHAKRA && !p.onGround() ? "Встаньте на землю" : null;
        if (why != null) {
            say(p, why);
            return false;
        }
        stop(p);
        Session session = new Session(drill, Math.min(MAX_LEVEL, d.drills[ordinal] + 1), p.position());
        SESSIONS.put(p.getUUID(), session);
        ServerLevel level = p.serverLevel();
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        if (drill == Drill.THROW) {
            for (int i = -1; i <= 1; i++) {
                Vec3 at = p.position().add(look.scale(9)).add(new Vec3(-look.z, 0, look.x).scale(i * 4));
                post(p, session, ground(level, at, p.getY()));
            }
            supply(p, session.need + 6);
        } else if (drill == Drill.TAIJUTSU) {
            post(p, session, ground(level, p.position().add(look.scale(2.2)), p.getY()));
        } else if (drill == Drill.RUN) {
            double turn = level.random.nextDouble() * Math.PI * 2;
            for (int i = 1; i <= session.need; i++) {
                double a = turn + i * Math.PI * 2 / session.need;
                session.points.add(ground(level, p.position().add(Math.cos(a) * 14, 0, Math.sin(a) * 14), p.getY()));
            }
        }
        session.bar.addPlayer(p);
        bar(session);
        p.sendSystemMessage(Component.literal("§aТренировка «" + drill.title + "», ступень " + session.level + ": " + drill.goal
                + " (" + session.need + (drill == Drill.CHAKRA ? " секунд)" : ")")));
        return true;
    }

    /** Довести запас сюрикенов до нужного. */
    public static void supply(ServerPlayer p, int amount) {
        int have = p.getInventory().countItem(Oath.SHURIKEN.get());
        if (have < amount && !p.getInventory().add(new ItemStack(Oath.SHURIKEN.get(), amount - have))) {
            p.drop(new ItemStack(Oath.SHURIKEN.get(), amount - have), false);
        }
    }

    private static Vec3 ground(ServerLevel level, Vec3 at, double fallback) {
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at.x, 0, at.z));
        double y = Math.abs(top.getY() - fallback) > 5 ? fallback : top.getY();
        return new Vec3(at.x, y, at.z);
    }

    private static void post(ServerPlayer p, Session session, Vec3 at) {
        TargetPost post = TargetPost.create(p.serverLevel());
        if (post == null) return;
        Vec3 face = p.position().subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-face.x, face.z));
        post.moveTo(at.x, at.y, at.z, yaw, 0);
        post.yBodyRot = yaw;
        post.yHeadRot = yaw;
        post.setup(p.getUUID(), () -> !session.over, (hit, ranged) -> hit(p, session, hit, ranged));
        p.serverLevel().addFreshEntity(post);
        session.posts.add(post);
    }

    private static void hit(ServerPlayer p, Session session, TargetPost post, boolean ranged) {
        if (session.over) return;
        long now = p.level().getGameTime();
        if (session.drill == Drill.THROW) {
            if (!ranged) {
                say(p, "Мишень поражают издали: сюрикен, кунай или техника");
                return;
            }
            // пораженная мишень переезжает
            Vec3 away = post.position().subtract(session.start);
            double a = Math.atan2(away.z, away.x) + (p.getRandom().nextDouble() - 0.5) * 0.9, r = 7 + p.getRandom().nextInt(6);
            Vec3 at = ground(p.serverLevel(), session.start.add(Math.cos(a) * r, 0, Math.sin(a) * r), session.start.y);
            post.moveTo(at.x, at.y, at.z, post.getYRot(), 0);
        } else if (ranged || now - session.lastHit < 6) {
            return;
        }
        session.lastHit = now;
        session.progress++;
        check(p, session);
    }

    public static void tick(MinecraftServer server) {
        for (var entry : new ArrayList<>(SESSIONS.entrySet())) {
            Session session = entry.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
            if (p == null || !p.isAlive() || p.level().dimension() != Level.OVERWORLD || p.position().distanceTo(session.start) > 45) {
                SESSIONS.remove(entry.getKey());
                clear(session);
                if (p != null) say(p, "Тренировка прервана");
                continue;
            }
            session.ticks++;
            if (session.drill == Drill.CHAKRA) {
                if (session.ticks % 20 == 0) {
                    if (ChakraService.concentrating(p)) session.progress++;
                    else session.progress = 0;
                    check(p, session);
                }
            } else if (session.drill == Drill.RUN && session.progress < session.points.size()) {
                Vec3 next = session.points.get(session.progress);
                double dx = p.getX() - next.x, dz = p.getZ() - next.z;
                if (dx * dx + dz * dz < 6.25 && Math.abs(p.getY() - next.y) < 5) {
                    session.progress++;
                    p.level().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.8f, 1.4f);
                    check(p, session);
                } else if (session.ticks % 5 == 0) {
                    p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, true, next.x, next.y + 1.2, next.z, 6, 0.15, 1.0, 0.15, 0.0);
                }
            }
            if (session.over) continue;
            if (session.ticks >= session.limit) {
                SESSIONS.remove(entry.getKey());
                clear(session);
                p.sendSystemMessage(Component.literal("§cВремя вышло: тренировку можно повторить."));
            } else if (session.ticks % 10 == 0) {
                bar(session);
            }
        }
    }

    private static void bar(Session session) {
        session.bar.setName(Component.literal(session.drill.title + ", ступень " + session.level + ": " + session.progress + "/" + session.need
                + "  ·  " + Math.max(0, (session.limit - session.ticks) / 20) + " с"));
        session.bar.setProgress(Math.min(1.0f, (float) session.progress / session.need));
    }

    private static void check(ServerPlayer p, Session session) {
        bar(session);
        if (session.progress < session.need) return;
        SESSIONS.remove(p.getUUID());
        clear(session);
        PlayerData d = PlayerData.get(p);
        int i = session.drill.ordinal();
        boolean better = session.level > d.drills[i];
        d.drills[i] = Math.max(d.drills[i], session.level);
        d.save(p);
        ChakraService.addXp(p, better ? 15 + 5 * session.level : 5);
        p.sendSystemMessage(Component.literal("§aТренировка «" + session.drill.title + "» пройдена"
                + (better ? ": ступень " + session.level + " из " + MAX_LEVEL : "")));
        p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8f, 1.4f);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private TrainingService() {}
}
