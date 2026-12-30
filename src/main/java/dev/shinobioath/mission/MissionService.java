package dev.shinobioath.mission;

import dev.shinobioath.Oath;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.StormEye;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.registries.ForgeRegistries;

public final class MissionService {
    private static final String TAG = "shinobi_oath_mission";
    private static final double TEAM = 48.0;

    /** Текущая цель или null, если миссия не принята либо пора возвращаться к наставнику. */
    private static Missions.Objective objective(PlayerData d) {
        if (d.quest >= Missions.all().size() || d.step < 1) return null;
        var list = Missions.all().get(d.quest).objectives();
        return d.step <= list.size() ? list.get(d.step - 1) : null;
    }

    public static void journal(PlayerData d, CompoundTag out) {
        if (d.quest >= Missions.all().size() || d.step < 1) return;
        var mission = Missions.all().get(d.quest);
        var o = objective(d);
        String goal = "Вернитесь к наставнику";
        if (o != null) {
            goal = o.text();
            if (o.type().equals("kill")) goal += " " + d.count + "/" + o.count();
            if (o.type().equals("bring")) goal += " (" + o.count() + " шт., отдайте наставнику)";
        }
        out.putString("journalTitle", "Миссия " + (d.quest + 1) + ": " + mission.title());
        out.putString("journalGoal", goal);
        out.putBoolean("journalMarker", o != null && (o.type().equals("reach") || o.type().equals("escort")));
    }

    public static void callMentor(ServerPlayer p) {
        var found = p.serverLevel().getEntitiesOfClass(Mentor.class, p.getBoundingBox().inflate(64.0));
        BlockPos at = p.blockPosition().relative(p.getDirection(), 2);
        if (!p.serverLevel().getBlockState(at).getCollisionShape(p.serverLevel(), at).isEmpty()) at = p.blockPosition();
        if (found.isEmpty()) Oath.MENTOR.get().spawn(p.serverLevel(), at, MobSpawnType.EVENT);
        else found.get(0).teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        say(p, "Нажмите на наставника правой кнопкой мыши");
    }

    /** Разговор с наставником: принять миссию, сдать предметы или получить награду. */
    public static void talk(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.quest >= Missions.all().size()) {
            speak(p, "Пока всё, генин. Скоро начнутся новые задания.");
            return;
        }
        var mission = Missions.all().get(d.quest);
        if (d.step == 0) {
            if (p.serverLevel().dimension() != Level.OVERWORLD || p.serverLevel().getDifficulty() == Difficulty.PEACEFUL) {
                speak(p, "Задания выдаются в обычном мире и не на мирной сложности.");
                return;
            }
            mission.start().forEach(line -> speak(p, line));
            d.step = 1;
            enter(p, d);
            d.save(p);
            return;
        }
        var o = objective(d);
        if (o != null) {
            if (o.type().equals("bring")) {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(o.target()));
                if (p.getInventory().countItem(item) >= o.count()) {
                    ContainerHelper.clearOrCountMatchingItems(p.getInventory(), s -> s.is(item), o.count(), false);
                    advance(p, d);
                    talk(p);
                    return;
                }
            }
            speak(p, "Задание ещё не выполнено: " + o.text());
            return;
        }
        if (mission.together() && p.server.getPlayerCount() > 1
                && p.serverLevel().players().stream().noneMatch(x -> x != p && x.distanceTo(p) <= TEAM)) {
            speak(p, "Это командное задание. Дождись напарника.");
            return;
        }
        mission.end().forEach(line -> speak(p, line));
        d.quest++;
        d.step = 0;
        d.count = 0;
        d.jp += mission.jp();
        d.ninjaXp += 50;
        d.save(p);
        StormEye.addXp(p, mission.xp());
    }

    /** Подготовка новой цели. Напарники на том же шаге получают общую точку. */
    private static void enter(ServerPlayer p, PlayerData d) {
        d.count = 0;
        var o = objective(d);
        if (o == null || !(o.type().equals("reach") || o.type().equals("escort"))) return;
        for (ServerPlayer other : p.serverLevel().players()) {
            PlayerData x = PlayerData.get(other);
            if (other != p && x.quest == d.quest && x.step == d.step) {
                d.targetX = x.targetX;
                d.targetZ = x.targetZ;
                return;
            }
        }
        double angle = p.getRandom().nextDouble() * Math.PI * 2;
        d.targetX = p.getBlockX() + (int) (Math.cos(angle) * o.distance());
        d.targetZ = p.getBlockZ() + (int) (Math.sin(angle) * o.distance());
    }

    private static void advance(ServerPlayer p, PlayerData d) {
        d.step++;
        enter(p, d);
        d.save(p);
        var o = objective(d);
        say(p, o == null ? "Цель выполнена. Вернитесь к наставнику" : "Новая цель: " + o.text());
    }

    /** Вызывается раз в секунду. */
    public static void tick(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        var o = objective(d);
        if (o == null || p.serverLevel().dimension() != Level.OVERWORLD) return;
        if (o.type().equals("reach") || o.type().equals("escort")) {
            ServerLevel level = p.serverLevel();
            double dx = d.targetX + 0.5 - p.getX(), dz = d.targetZ + 0.5 - p.getZ();
            boolean night = !o.night() || level.getDayTime() % 24000L >= 13000L;
            Scholar scholar = o.type().equals("escort") ? scholar(p) : null;
            boolean arrived = scholar == null || scholar.distanceToSqr(d.targetX + 0.5, scholar.getY(), d.targetZ + 0.5) <= 100.0;
            if (dx * dx + dz * dz <= 36.0 && !arrived) {
                say(p, "Дождитесь учёного");
            } else if (dx * dx + dz * dz <= 36.0) {
                if (night && scholar != null) scholar.discard();
                if (night) advance(p, d);
                else say(p, "Дождитесь ночи");
            } else if (dx * dx + dz * dz < 4096.0) {
                BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, new BlockPos(d.targetX, 0, d.targetZ));
                level.sendParticles(p, ParticleTypes.END_ROD, true, d.targetX + 0.5, top.getY() + 3.0, d.targetZ + 0.5, 30, 0.2, 3.0, 0.2, 0.0);
            }
        } else if (o.type().equals("kill") && p.serverLevel().getDifficulty() != Difficulty.PEACEFUL) {
            String id = Missions.all().get(d.quest).id();
            boolean alive = !p.serverLevel().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64.0),
                    m -> m.isAlive() && id.equals(m.getPersistentData().getString(TAG))).isEmpty();
            if (!alive) spawn(p, id, o, o.count() - d.count);
        }
    }

    /** Ближайший учёный; если его нет, появляется рядом с игроком. */
    private static Scholar scholar(ServerPlayer p) {
        var found = p.serverLevel().getEntitiesOfClass(Scholar.class, p.getBoundingBox().inflate(128.0));
        return found.isEmpty() ? Oath.SCHOLAR.get().spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.EVENT) : found.get(0);
    }

    private static void spawn(ServerPlayer p, String id, Missions.Objective o, int amount) {
        ServerLevel level = p.serverLevel();
        EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(o.target()));
        for (int i = 0; i < amount; i++) {
            double angle = p.getRandom().nextDouble() * Math.PI * 2;
            BlockPos at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    p.blockPosition().offset((int) (Math.cos(angle) * 8), 0, (int) (Math.sin(angle) * 8)));
            // под землёй или в здании противники появляются рядом с игроком
            if (Math.abs(at.getY() - p.getBlockY()) > 6) at = p.blockPosition();
            Entity e = type.spawn(level, at, MobSpawnType.EVENT);
            if (e instanceof Mob mob) {
                mob.getPersistentData().putString(TAG, id);
                mob.setCustomName(Component.literal(o.name()));
                mob.setPersistenceRequired();
                mob.setTarget(p);
            }
        }
    }

    /** Победа засчитывается всем напарникам поблизости с той же целью. */
    public static void onDeath(LivingEntity dead, DamageSource source) {
        String id = dead.getPersistentData().getString(TAG);
        if (id.isEmpty() || !(dead.level() instanceof ServerLevel level)) return;
        LivingEntity killer = Companion.credit(source.getEntity()) instanceof LivingEntity l ? l : dead.getKillCredit();
        if (!(killer instanceof ServerPlayer)) return;
        for (ServerPlayer p : level.players()) {
            if (p.distanceTo(dead) > TEAM) continue;
            PlayerData d = PlayerData.get(p);
            var o = objective(d);
            if (o == null || !o.type().equals("kill") || !Missions.all().get(d.quest).id().equals(id)) continue;
            d.count++;
            if (d.count >= o.count()) advance(p, d);
            else d.save(p);
        }
    }

    private static void speak(ServerPlayer p, String line) {
        p.sendSystemMessage(Component.literal("§6Наставник:§r " + line));
    }

    private static void say(ServerPlayer p, String line) {
        p.displayClientMessage(Component.literal(line), true);
    }
}
