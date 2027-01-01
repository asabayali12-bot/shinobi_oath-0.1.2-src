package dev.shinobioath.combat;

import dev.shinobioath.ability.ClanAbility;
import dev.shinobioath.beast.BeastEntity;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.mission.Mentor;
import dev.shinobioath.mission.Scholar;
import dev.shinobioath.net.Net;
import dev.shinobioath.summon.Ally;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;

import java.util.*;

/** Ближний бой: цепочки ударов, блок, уклонение, контратака, воздух, добивания и ультимейты. Всё решает сервер. */
public final class CombatService {
    /** Сколько тиков от начала блока удар отражается идеально. */
    public static final int PERFECT_TICKS = 8;
    public static final int COUNTER_TICKS = 30, COMBO_GAP = 14, GAUGE_FULL = 100;
    /** Коды ввода из Net.Input. */
    public static final int LOCK = 30, LIGHT = 31, HEAVY = 32, GUARD = 33, DODGE = 34, ULTIMATE = 35;

    public static final class State {
        ServerPlayer player;
        String chain = "";
        long lockUntil, comboUntil, blockSince = -1, safeUntil, dodgeUntil, dodgeReady, counterUntil, cancelUntil, hitsUntil, slamSince = -1;
        int buffered, counterTarget = -1, hits, lockId = -1;
        public float gauge;
        Move pending;
        long pendingAt;
        boolean airDashed, cine;

        public int hits() { return hits; }
        public String chain() { return chain; }
        public boolean blocking() { return blockSince >= 0; }
    }

    private record Task(long time, UUID owner, Runnable action) {}

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static final List<Task> TASKS = new ArrayList<>();
    /** Идёт наш собственный удар — чтобы не усиливать его бонусом отмены. */
    private static boolean striking;

    public static State state(ServerPlayer p) {
        State s = STATES.computeIfAbsent(p.getUUID(), id -> new State());
        s.player = p;
        return s;
    }

    public static boolean counterReady(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return s != null && now(p) < s.counterUntil;
    }

    public static void forget(UUID id) {
        STATES.remove(id);
        TASKS.removeIf(t -> t.owner.equals(id));
    }

    private static long now(ServerPlayer p) { return p.server.overworld().getGameTime(); }

    /** Выполнить действие игрока чуть позже, если он ещё жив. */
    public static void later(ServerPlayer p, int ticks, Runnable action) {
        TASKS.add(new Task(now(p) + ticks, p.getUUID(), () -> {
            if (p.isAlive()) action.run();
        }));
    }

    // ---------- ввод ----------

    public static void input(ServerPlayer p, int kind, int value) {
        State s = state(p);
        switch (kind) {
            case LOCK -> s.lockId = value;
            case LIGHT -> attack(p, false);
            case HEAVY -> attack(p, true);
            case GUARD -> block(p, value == 1);
            case DODGE -> dodge(p, value);
            case ULTIMATE -> {
                if (s.gauge >= GAUGE_FULL) Ultimates.cast(p);
                else attack(p, true);
            }
            default -> {}
        }
    }

    public static void attack(ServerPlayer p, boolean heavy) {
        State s = state(p);
        long time = now(p);
        if (s.cine || p.isPassenger()) return;
        if (time < s.lockUntil) {
            // нажатие во время удара запоминается и сработает сразу после него
            s.buffered = heavy ? 2 : 1;
            return;
        }
        s.buffered = 0;
        if (s.blocking()) block(p, false);
        if (time < s.counterUntil && !heavy && counter(p, s)) return;
        boolean air = airborne(p);
        if (time > s.comboUntil) s.chain = "";
        // воздушная серия своя: наземные нажатия в неё не переносятся
        if (air && !s.chain.startsWith("a")) s.chain = "a";
        if (!air && s.chain.startsWith("a")) s.chain = "";
        String prefix = air ? "a" : "";
        String chain = s.chain.substring(prefix.length()) + (heavy ? "H" : "L");
        Move move = Move.of(chain, air);
        if (move == null) {
            chain = heavy ? "H" : "L";
            move = Move.of(chain, air);
        }
        PlayerData d = PlayerData.get(p);
        if (move.stamina > 0) {
            if (d.stamina < move.stamina) {
                say(p, "Не хватает выносливости");
                return;
            }
            d.stamina -= move.stamina;
            d.save(p);
        }
        s.chain = prefix + chain;
        start(p, s, move, move.lock);
        LivingEntity target = best(p, s, 7.0, 140);
        if (move == Move.SLAM) {
            s.slamSince = time;
            s.safeUntil = Math.max(s.safeUntil, time + 6);
            impulse(p, new Vec3(p.getDeltaMovement().x * 0.3, -1.6, p.getDeltaMovement().z * 0.3));
            p.resetFallDistance();
            return;
        }
        if (target != null) lunge(p, target, air);
        if (air) {
            impulse(p, new Vec3(p.getDeltaMovement().x, 0.2, p.getDeltaMovement().z));
            p.resetFallDistance();
        }
        s.pending = move;
        s.pendingAt = time + move.hit;
    }

    private static void start(ServerPlayer p, State s, Move move, int lock) {
        long time = now(p);
        s.lockUntil = time + lock;
        s.comboUntil = time + lock + COMBO_GAP;
        Net.animate(p, Net.COMBAT_ANIMATION + move.ordinal());
        sound(p, move.heavy() ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_SWEEP, move.heavy() ? 0.7f : 1.3f);
    }

    public static boolean airborne(ServerPlayer p) {
        return !p.onGround() && !p.isInWater() && !p.getAbilities().flying && !p.onClimbable();
    }

    private static void impulse(ServerPlayer p, Vec3 motion) {
        p.setDeltaMovement(motion);
        p.hurtMarked = true;
    }

    private static void lunge(ServerPlayer p, LivingEntity target, boolean air) {
        Vec3 to = target.position().subtract(p.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z), gap = flat - target.getBbWidth() / 2 - 1.6;
        if (gap <= 0.2) return;
        double speed = Math.min(1.1, gap * 0.35);
        impulse(p, new Vec3(to.x / flat * speed, air ? Math.max(-0.1, Math.min(0.4, to.y * 0.2)) : p.getDeltaMovement().y, to.z / flat * speed));
    }

    // ---------- цели ----------

    public static boolean canHit(ServerPlayer p, Entity e) {
        if (!(e instanceof LivingEntity living) || e == p || !living.isAlive() || e.isSpectator()) return false;
        if (e instanceof Player other) return p.server.isPvpAllowed() && p.canHarmPlayer(other);
        if (e instanceof Ally || e instanceof Companion || e instanceof TamableAnimal t && t.isTame()) return false;
        if (e instanceof dev.shinobioath.war.WarNinja soldier && soldier.battle() != null && soldier.battle().sideOf(p) == soldier.side()) return false;
        if (e instanceof dev.shinobioath.rank.ExamNinja n && n.mode() != dev.shinobioath.rank.ExamNinja.Mode.FIGHTER) return false;
        if (e instanceof Mentor || e instanceof Scholar || e instanceof AbstractVillager || e instanceof ArmorStand) return false;
        return !e.getPersistentData().contains(ClanAbility.EXPIRES);
    }

    private static boolean inArc(ServerPlayer p, LivingEntity e, double reach, int arc) {
        Vec3 to = e.position().subtract(p.position());
        double flat = Math.sqrt(to.x * to.x + to.z * to.z) - e.getBbWidth() / 2;
        if (flat > reach || e.getY() > p.getY() + 3.0 || e.getY() + e.getBbHeight() < p.getY() - 1.5) return false;
        if (arc >= 360 || flat < 0.6) return true;
        Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
        double len = Math.sqrt(to.x * to.x + to.z * to.z);
        return (look.x * to.x + look.z * to.z) / len >= Math.cos(Math.toRadians(arc / 2.0));
    }

    private static List<LivingEntity> within(ServerPlayer p, double reach, int arc) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(reach + 3.0, 3.0, reach + 3.0),
                e -> canHit(p, e) && inArc(p, e, reach, arc) && p.hasLineOfSight(e));
    }

    /** Захваченная цель, иначе ближайшая перед игроком. */
    private static LivingEntity best(ServerPlayer p, State s, double reach, int arc) {
        if (s.lockId >= 0 && p.serverLevel().getEntity(s.lockId) instanceof LivingEntity locked
                && canHit(p, locked) && p.distanceTo(locked) <= reach + 2.0) return locked;
        return within(p, reach, arc).stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
    }

    // ---------- урон ----------

    public static float baseDamage(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        // серии бьют часто, поэтому оружие входит в урон не целиком
        double value = p.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.6 + 2.0;
        return (float) (value * (1.0 + 0.08 * d.rank().power));
    }

    private static boolean damage(ServerPlayer p, LivingEntity target, float amount) {
        target.invulnerableTime = 0;
        striking = true;
        try {
            return target.hurt(p.damageSources().playerAttack(p), amount);
        } finally {
            striking = false;
        }
    }

    private static boolean finishable(ServerPlayer p, LivingEntity e) {
        if (!(e instanceof Enemy) || e instanceof BeastEntity || e instanceof Player) return false;
        float share = e.getMaxHealth() >= 100 ? 0.1f : 0.2f;
        return e.getHealth() <= e.getMaxHealth() * share;
    }

    private static void resolve(ServerPlayer p, State s, Move move) {
        List<LivingEntity> targets = within(p, move.reach, move.arc);
        LivingEntity main = best(p, s, move.reach, move.arc);
        if (main != null && !targets.contains(main) && inArc(p, main, move.reach + 0.5, 360)) targets.add(main);
        slash(p, move);
        if (move.heavy() && main != null && targets.contains(main) && finishable(p, main)) {
            finish(p, s, main);
            return;
        }
        float amount = baseDamage(p) * move.power;
        for (LivingEntity target : targets) {
            if (!damage(p, target, amount)) continue;
            react(p, target, move);
            landed(p, s, move.heavy() ? 7 : 4);
        }
        if (move == Move.LAUNCHER && !targets.isEmpty()) {
            // игрок сам взлетает следом за противником
            impulse(p, new Vec3(p.getDeltaMovement().x, 0.78, p.getDeltaMovement().z));
            s.comboUntil = now(p) + 30;
            s.chain = "a";
        }
    }

    /** Реакция противника на попадание. */
    private static void react(ServerPlayer p, LivingEntity target, Move move) {
        Vec3 away = target.position().subtract(p.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0, p.getYRot()) : away.normalize();
        boolean heavyBody = target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= 0.9 || target.getBbWidth() > 1.6;
        if (!heavyBody && !(target instanceof PropEntity)) {
            Vec3 motion = switch (move) {
                case LAUNCHER -> new Vec3(away.x * 0.05, 0.85, away.z * 0.05);
                case PALM -> new Vec3(away.x * 1.5, 0.35, away.z * 1.5);
                case SMASH -> new Vec3(away.x * 0.5, 0.45, away.z * 0.5);
                case HEAVY, COUNTER, LIGHT4 -> new Vec3(away.x * 0.7, 0.28, away.z * 0.7);
                case AIR1, AIR2 -> new Vec3(away.x * 0.08, 0.28, away.z * 0.08);
                case AIR3 -> new Vec3(away.x * 0.6, -0.5, away.z * 0.6);
                default -> new Vec3(away.x * 0.14, 0.1, away.z * 0.14);
            };
            target.setDeltaMovement(motion);
            target.hurtMarked = true;
        }
        if (target instanceof Mob mob) {
            int stun = move == Move.SWEEP ? 30 : move.heavy() || move == Move.LIGHT4 ? 14 : 8;
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, move == Move.SWEEP ? 5 : 2, false, false));
            if (mob instanceof GeoEntity geo) geo.triggerAnim("action", "hit");
        }
        ServerLevel level = p.serverLevel();
        double y = target.getY() + target.getBbHeight() * 0.6;
        level.sendParticles(ParticleTypes.CRIT, target.getX(), y, target.getZ(), move.heavy() ? 24 : 8, 0.25, 0.3, 0.25, 0.25);
        if (move.heavy() || move == Move.LIGHT4) level.sendParticles(ParticleTypes.EXPLOSION, target.getX(), y, target.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, target.blockPosition(), move.heavy() ? SoundEvents.PLAYER_ATTACK_CRIT : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.9f, 1.0f);
    }

    public static int elementColor(ServerPlayer p) {
        return switch (PlayerData.get(p).element) {
            case "fire" -> 0xFF7A20;
            case "wind" -> 0x8CF5C0;
            case "water" -> 0x3A9CFF;
            case "earth" -> 0xC89A55;
            case "lightning" -> 0xA8B8FF;
            default -> 0xE0F0FF;
        };
    }

    private static void slash(ServerPlayer p, Move move) {
        float tilt = switch (move) {
            case LIGHT1, AIR1 -> 18;
            case LIGHT2, AIR2 -> -18;
            case LIGHT3, HEAVY -> 4;
            case LAUNCHER -> 80;
            case SMASH -> 90;
            case PALM -> 45;
            default -> 0;
        };
        boolean round = move == Move.LIGHT4 || move == Move.SWEEP || move == Move.AIR3;
        double height = move == Move.SWEEP ? 0.25 : 1.1;
        JutsuEffect.slash(p, round ? JutsuEffect.SHOCK : JutsuEffect.SLASH, p.position().add(0, height, 0), 7,
                move.heavy() || round ? 1.45f : 1.0f, elementColor(p), tilt);
    }

    /** Попадание: счётчик серии и шкала ультимейта. */
    private static void landed(ServerPlayer p, State s, int gauge) {
        s.hits++;
        s.hitsUntil = now(p) + 60;
        charge(s, gauge);
        sync(p, gauge >= 7 ? 0.7f : 0.25f, 0, 0);
    }

    static void charge(State s, float amount) { s.gauge = Math.min(GAUGE_FULL, s.gauge + amount); }

    // ---------- блок, уклонение, контратака ----------

    public static void block(ServerPlayer p, boolean on) {
        State s = state(p);
        if (on == s.blocking() || on && (s.cine || PlayerData.get(p).stamina <= 0)) return;
        if (on) {
            s.blockSince = now(p);
            s.pending = null;
            s.chain = "";
            s.buffered = 0;
            Net.animate(p, Net.COMBAT_ANIMATION + Move.BLOCK.ordinal());
        } else {
            s.blockSince = -1;
            Net.animate(p, Net.COMBAT_STOP);
        }
        sync(p, 0, 0, 0);
    }

    /** direction: 0 рывок вперёд, 1 назад, 2 влево, 3 вправо. */
    public static void dodge(ServerPlayer p, int direction) {
        State s = state(p);
        long time = now(p);
        if (s.cine || p.isPassenger() || time < s.dodgeReady || direction < 0 || direction > 3) return;
        boolean air = airborne(p);
        if (air && s.airDashed) return;
        Move move = direction == 0 ? Move.DASH : direction == 1 ? Move.DODGE_BACK : direction == 2 ? Move.DODGE_LEFT : Move.DODGE_RIGHT;
        PlayerData d = PlayerData.get(p);
        if (d.stamina < move.stamina) {
            say(p, "Не хватает выносливости");
            return;
        }
        d.stamina -= move.stamina;
        d.save(p);
        if (s.blocking()) block(p, false);
        // уклонение отменяет начатый удар
        s.pending = null;
        s.buffered = 0;
        s.airDashed |= air;
        s.dodgeReady = time + 12;
        s.dodgeUntil = time + 10;
        start(p, s, move, move.lock);
        Vec3 forward = Vec3.directionFromRotation(0, p.getYRot()), right = new Vec3(-forward.z, 0, forward.x);
        Vec3 way = direction == 0 ? forward : direction == 1 ? forward.scale(-1) : direction == 2 ? right.scale(-1) : right;
        double speed = 1.05;
        LivingEntity target = direction == 0 ? best(p, s, 14.0, 70) : null;
        double y = air ? 0.15 : 0.12;
        if (target != null) {
            Vec3 to = target.position().subtract(p.position());
            double flat = Math.max(0.1, Math.sqrt(to.x * to.x + to.z * to.z));
            way = new Vec3(to.x / flat, 0, to.z / flat);
            speed = Math.min(2.2, Math.max(0.6, flat * 0.3));
            if (to.y > 1.0) y = Math.min(0.9, to.y * 0.2);
        } else if (direction == 0) {
            speed = 1.6;
        }
        impulse(p, new Vec3(way.x * speed, y, way.z * speed));
        p.resetFallDistance();
        p.serverLevel().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.3, p.getZ(), 12, 0.3, 0.2, 0.3, 0.02);
        JutsuEffect.at(p, JutsuEffect.AFTERIMAGE, p.position(), 8, 1.0f);
        sound(p, SoundEvents.ENDER_DRAGON_FLAP, 1.8f);
    }

    private static boolean counter(ServerPlayer p, State s) {
        if (!(p.serverLevel().getEntity(s.counterTarget) instanceof LivingEntity target) || !canHit(p, target) || p.distanceTo(target) > 12.0) return false;
        s.counterUntil = 0;
        Vec3 behind = target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(target.getBbWidth() / 2 + 1.1));
        Vec3 spot = p.serverLevel().noCollision(p, p.getBoundingBox().move(behind.subtract(p.position()))) ? behind : p.position();
        Vec3 to = target.position().subtract(spot);
        float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
        p.serverLevel().sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 1, p.getZ(), 16, 0.3, 0.5, 0.3, 0.02);
        p.teleportTo(p.serverLevel(), spot.x, spot.y, spot.z, yaw, p.getXRot());
        s.lockId = s.lockId >= 0 ? target.getId() : s.lockId;
        start(p, s, Move.COUNTER, Move.COUNTER.lock);
        s.chain = "";
        s.safeUntil = now(p) + 8;
        s.pending = Move.COUNTER;
        s.pendingAt = now(p) + Move.COUNTER.hit;
        say(p, "Контратака!");
        return true;
    }

    private static void openCounter(ServerPlayer p, State s, Entity attacker) {
        s.counterUntil = now(p) + COUNTER_TICKS;
        s.counterTarget = attacker.getId();
        sync(p, 0, 0, 0);
    }

    private static boolean inFront(ServerPlayer p, DamageSource source) {
        Vec3 from = source.getSourcePosition();
        if (from == null) return false;
        Vec3 to = from.subtract(p.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1.0e-4) return true;
        return Vec3.directionFromRotation(0, p.getYRot()).dot(to.normalize()) > -0.35;
    }

    /** Отменяет урон: неуязвимость, уклонение, идеальный блок. */
    public static boolean intercept(ServerPlayer p, DamageSource source) {
        State s = STATES.get(p.getUUID());
        if (s == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        long time = now(p);
        if (time < s.safeUntil) return true;
        Entity attacker = source.getEntity();
        if (attacker == null || attacker == p) return false;
        if (time < s.dodgeUntil) {
            if (time >= s.counterUntil) {
                say(p, "Идеальное уклонение!");
                charge(s, 10);
                openCounter(p, s, attacker);
            }
            return true;
        }
        if (s.blocking() && time - s.blockSince <= PERFECT_TICKS && inFront(p, source)) {
            say(p, "Идеальный блок!");
            charge(s, 15);
            openCounter(p, s, attacker);
            if (attacker instanceof LivingEntity living && source.getDirectEntity() == attacker) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 4, false, false));
                living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 1, false, false));
                Vec3 away = living.position().subtract(p.position()).multiply(1, 0, 1).normalize();
                living.setDeltaMovement(away.x * 0.6, 0.25, away.z * 0.6);
                living.hurtMarked = true;
                if (living instanceof GeoEntity geo) geo.triggerAnim("action", "hit");
            }
            Vec3 front = p.position().add(Vec3.directionFromRotation(0, p.getYRot()).scale(0.8));
            p.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, front.x, p.getY() + 1.2, front.z, 30, 0.2, 0.3, 0.2, 0.4);
            sound(p, SoundEvents.ANVIL_PLACE, 1.9f);
            return true;
        }
        return false;
    }

    /** Обычный блок: проходит 30% урона, остальное уходит в выносливость. */
    public static float guard(ServerPlayer p, DamageSource source, float amount) {
        State s = STATES.get(p.getUUID());
        if (s == null || !s.blocking() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !inFront(p, source)) return amount;
        PlayerData d = PlayerData.get(p);
        int cost = Math.max(4, (int) (amount * 3));
        if (d.stamina < cost) {
            d.stamina = 0;
            d.save(p);
            block(p, false);
            s.lockUntil = now(p) + Move.STAGGER.lock;
            Net.animate(p, Net.COMBAT_ANIMATION + Move.STAGGER.ordinal());
            p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 3, false, false));
            say(p, "Блок пробит!");
            sound(p, SoundEvents.SHIELD_BREAK, 1.0f);
            return amount;
        }
        d.stamina -= cost;
        d.save(p);
        sound(p, SoundEvents.SHIELD_BLOCK, 1.1f);
        return amount * 0.3f;
    }

    /** Полученный урон заряжает шкалу. */
    public static void hurt(ServerPlayer p, float amount) {
        State s = state(p);
        charge(s, Math.min(20, amount * 2));
        sync(p, 0, 0, 0);
    }

    // ---------- отмена в технику ----------

    /** Вызывается перед техникой: обрывает восстановление после удара и усиливает технику, если серия идёт. */
    public static void cancelInto(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        if (s == null || s.cine) return;
        long time = now(p);
        if (s.hits == 0 || time > s.comboUntil) return;
        s.pending = null;
        s.buffered = 0;
        s.lockUntil = time;
        s.comboUntil = time + 30;
        s.cancelUntil = time + 40;
        charge(s, 8);
        p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1, p.getZ(), 14, 0.3, 0.5, 0.3, 0.08);
        sync(p, 0, 0, 0);
    }

    /** Множитель урона техник сразу после отмены. */
    public static float cancelBonus(ServerPlayer p) {
        State s = STATES.get(p.getUUID());
        return !striking && s != null && now(p) < s.cancelUntil ? 1.25f : 1.0f;
    }

    // ---------- добивание ----------

    private static void finish(ServerPlayer p, State s, LivingEntity target) {
        s.cine = true;
        s.chain = "";
        s.pending = null;
        s.buffered = 0;
        s.lockUntil = now(p) + Move.FINISHER.lock;
        s.safeUntil = now(p) + Move.FINISHER.lock + 4;
        if (target instanceof Mob mob) {
            mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 9, false, false));
            mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 4, false, false));
        }
        Vec3 away = p.position().subtract(target.position()).multiply(1, 0, 1);
        away = away.lengthSqr() < 1.0e-4 ? new Vec3(0, 0, 1) : away.normalize();
        Vec3 spot = target.position().add(away.scale(target.getBbWidth() / 2 + 1.0));
        if (p.serverLevel().noCollision(p, p.getBoundingBox().move(spot.subtract(p.position())))) {
            float yaw = (float) (Math.toDegrees(Math.atan2(-away.z, -away.x)) - 90.0);
            p.teleportTo(p.serverLevel(), spot.x, spot.y, spot.z, yaw, 0.0f);
        }
        Net.animate(p, Net.COMBAT_ANIMATION + Move.FINISHER.ordinal());
        say(p, "Добивание!");
        sync(p, 0, 1, Move.FINISHER.ticks);
        for (int i = 1; i <= 3; i++) {
            later(p, i * 5, () -> {
                if (!target.isAlive()) return;
                p.serverLevel().sendParticles(ParticleTypes.CRIT, target.getX(), target.getY() + 1, target.getZ(), 20, 0.3, 0.4, 0.3, 0.4);
                target.setDeltaMovement(0, 0.18, 0);
                target.hurtMarked = true;
                sound(p, SoundEvents.PLAYER_ATTACK_STRONG, 0.8f);
            });
        }
        later(p, 22, () -> {
            if (target.isAlive()) {
                JutsuEffect.slash(p, JutsuEffect.SHOCK, target.position().add(0, 0.8, 0), 10, 2.0f, elementColor(p), 0);
                p.serverLevel().sendParticles(ParticleTypes.EXPLOSION_EMITTER, target.getX(), target.getY() + 1, target.getZ(), 1, 0, 0, 0, 0);
                sound(p, SoundEvents.GENERIC_EXPLODE, 1.3f);
                damage(p, target, target.getMaxHealth() * 4);
                landed(p, s, 10);
            }
            s.cine = false;
        });
    }

    // ---------- тики ----------

    public static void tick(long time) {
        List<Task> due = new ArrayList<>();
        TASKS.removeIf(t -> {
            if (t.time > time) return false;
            due.add(t);
            return true;
        });
        due.forEach(t -> t.action.run());
        for (State s : new ArrayList<>(STATES.values())) tick(s, time);
    }

    private static void tick(State s, long time) {
        ServerPlayer p = s.player;
        if (p == null || !p.isAlive() || p.hasDisconnected()) return;
        if (s.pending != null && time >= s.pendingAt) {
            Move move = s.pending;
            s.pending = null;
            resolve(p, s, move);
        }
        if (s.slamSince >= 0) {
            p.resetFallDistance();
            if (p.onGround() || p.isInWater() || time - s.slamSince > 40) slam(p, s);
        }
        if (p.onGround()) s.airDashed = false;
        if (s.buffered > 0 && time >= s.lockUntil) {
            boolean heavy = s.buffered == 2;
            s.buffered = 0;
            attack(p, heavy);
        }
        if (s.blocking() && time % 5 == 0) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 7, 2, false, false, false));
        if (s.hits > 0 && time > s.hitsUntil) {
            s.hits = 0;
            sync(p, 0, 0, 0);
        }
        if (s.counterUntil > 0 && time == s.counterUntil) sync(p, 0, 0, 0);
    }

    private static void slam(ServerPlayer p, State s) {
        s.slamSince = -1;
        s.safeUntil = Math.max(s.safeUntil, now(p) + 6);
        s.chain = "";
        ServerLevel level = p.serverLevel();
        JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 0.15, 0), 10, 2.4f, elementColor(p), 0);
        level.sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(), 60, 1.6, 0.1, 1.6, 0.08);
        sound(p, SoundEvents.GENERIC_EXPLODE, 1.5f);
        float amount = baseDamage(p) * Move.SLAM.power;
        for (LivingEntity target : within(p, Move.SLAM.reach, 360)) {
            if (!damage(p, target, amount)) continue;
            react(p, target, Move.SMASH);
            landed(p, s, 6);
        }
        sync(p, 1.0f, 0, 0);
    }

    // ---------- связь с клиентом ----------

    /** shake — тряска камеры, cine — 1 добивание, 2 ультимейт. */
    public static void sync(ServerPlayer p, float shake, int cine, int cineTicks) {
        State s = state(p);
        CompoundTag t = new CompoundTag();
        t.putInt("gauge", (int) s.gauge);
        t.putInt("hits", s.hits);
        t.putInt("counter", (int) Math.max(0, s.counterUntil - now(p)));
        t.putBoolean("block", s.blocking());
        t.putFloat("shake", shake);
        t.putInt("cine", cine);
        t.putInt("cineTicks", cineTicks);
        Net.combat(p, t);
    }

    static void sound(ServerPlayer p, SoundEvent sound, float pitch) {
        p.level().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 0.9f, pitch);
    }

    static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    static void schedule(ServerPlayer p, int ticks, Runnable action) { later(p, ticks, action); }

    private CombatService() {}
}
