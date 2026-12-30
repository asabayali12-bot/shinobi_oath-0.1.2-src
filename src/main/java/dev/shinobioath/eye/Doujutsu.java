package dev.shinobioath.eye;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.net.Net;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.*;

/** Пробуждение, улучшение, активация и способности глаз. */
public final class Doujutsu {
    private static final Set<UUID> ACTIVE = new HashSet<>();
    private static final Map<UUID, long[]> READY = new HashMap<>();
    private static final Map<UUID, Integer> SECONDS = new HashMap<>();

    public static boolean active(UUID id) { return ACTIVE.contains(id); }

    public static void forget(UUID id) {
        ACTIVE.remove(id);
        READY.remove(id);
        SECONDS.remove(id);
    }

    public static void ready(UUID id) { READY.remove(id); }

    /** Чего не хватает для пробуждения, или null. */
    public static String missing(PlayerData d, EyeKind eye) {
        boolean genin = d.rank().ordinal() >= Rank.GENIN.ordinal(), jonin = d.rank().ordinal() >= Rank.JONIN.ordinal();
        return switch (eye) {
            case AMBER -> jonin || genin && d.clan.equals("uchiha") ? null : "Uchiha: Генин, остальные: Джонин";
            case CRYSTAL -> jonin || genin && d.clan.equals("hyuga") ? null : "Hyuga: Генин, остальные: Джонин";
            case SKY -> d.eyeStages[EyeKind.CRYSTAL.ordinal()] >= 3 ? null : "Хрустальное око 3 ступени";
            case GRAVITY -> d.eyeStages[EyeKind.AMBER.ordinal()] >= 5 || jonin && d.clan.equals("otsutsuki") ? null
                    : "Янтарное око 5 ступени (Otsutsuki: Джонин)";
            case ECLIPSE -> d.eyeStages[EyeKind.GRAVITY.ordinal()] >= 3 && d.rank() == Rank.KAGE ? null : "Око тяжести 3 ступени и ранг Каге";
        };
    }

    /** Пробудить глаз или поднять его на следующую ступень. */
    public static void improve(ServerPlayer p, int index) {
        EyeKind eye = EyeKind.of(index);
        if (eye == null) return;
        PlayerData d = PlayerData.get(p);
        int stage = d.eyeStages[index];
        if (stage == 0) {
            if (missing(d, eye) != null) return;
        } else {
            if (stage >= eye.stages.length || d.eyeXp[index] < EyeKind.upgradeXp(stage) || d.jp < EyeKind.upgradeJp(stage)) return;
            d.eyeXp[index] -= EyeKind.upgradeXp(stage);
            d.jp -= EyeKind.upgradeJp(stage);
        }
        d.eyeStages[index] = stage + 1;
        d.dojutsu = index;
        d.save(p);
        awaken(p, eye);
        p.sendSystemMessage(Component.literal((stage == 0 ? "§6Пробуждено: " : "§6Новая ступень: ") + eye.title + "§r — " + eye.stages[stage]));
    }

    public static void select(ServerPlayer p, int index) {
        PlayerData d = PlayerData.get(p);
        if (EyeKind.of(index) == null || d.eyeStages[index] == 0) return;
        d.dojutsu = index;
        d.save(p);
        Net.look(p);
    }

    private static void awaken(ServerPlayer p, EyeKind eye) {
        ACTIVE.add(p.getUUID());
        JutsuEffect.follow(p, JutsuEffect.EYE, 60, eye.ordinal());
        Net.animate(p, dev.shinobioath.ability.AbilityEffects.TRANSFORM);
        sound(p, SoundEvents.END_PORTAL_SPAWN, 1.6f);
        sound(p, SoundEvents.BEACON_ACTIVATE, 0.8f);
        ring(p, eye);
        Net.look(p);
    }

    /** Клавиша активации: включить или погасить глаза. */
    public static void toggle(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        EyeKind eye = EyeKind.of(d.dojutsu);
        if (ACTIVE.remove(p.getUUID())) {
            sound(p, SoundEvents.BEACON_DEACTIVATE, 1.5f);
            Net.look(p);
            d.save(p);
            return;
        }
        if (eye == null) {
            say(p, "Глаза ещё не пробуждены (меню M)");
            return;
        }
        if (d.chakra < 10) {
            say(p, "Не хватает чакры");
            return;
        }
        d.chakra -= 10;
        d.save(p);
        ACTIVE.add(p.getUUID());
        sound(p, SoundEvents.BEACON_ACTIVATE, 1.7f);
        ring(p, eye);
        say(p, eye.title);
        Net.look(p);
    }

    /** Раз в секунду: расход чакры, пассивные эффекты и опыт глаза. */
    public static void second(ServerPlayer p) {
        if (!active(p.getUUID())) return;
        PlayerData d = PlayerData.get(p);
        EyeKind eye = EyeKind.of(d.dojutsu);
        int stage = eye == null ? 0 : d.eyeStages[d.dojutsu];
        int drain = eye == EyeKind.AMBER && stage >= 5 ? 1 : eye == EyeKind.ECLIPSE ? 4 : 2;
        if (eye == null || d.chakra < drain) {
            ACTIVE.remove(p.getUUID());
            say(p, "Чакра кончилась: глаза погасли");
            Net.look(p);
            return;
        }
        d.chakra -= drain;
        if (SECONDS.merge(p.getUUID(), 1, Integer::sum) % 10 == 0) d.eyeXp[d.dojutsu]++;
        d.save(p);
        switch (eye) {
            case AMBER -> passive(p, MobEffects.MOVEMENT_SPEED, stage >= 4 ? 1 : 0);
            case CRYSTAL -> {
                passive(p, MobEffects.NIGHT_VISION, 0);
                for (LivingEntity e : near(p, p.position(), 8.0 + stage * 4)) effect(e, MobEffects.GLOWING, 30, 0);
            }
            case SKY -> passive(p, MobEffects.SLOW_FALLING, 0);
            case GRAVITY -> passive(p, MobEffects.DAMAGE_RESISTANCE, 0);
            case ECLIPSE -> {
                passive(p, MobEffects.DAMAGE_BOOST, 1);
                passive(p, MobEffects.NIGHT_VISION, 0);
            }
        }
    }

    /** Победы с активными глазами дают им опыт. */
    public static void onKill(ServerPlayer p) {
        if (!active(p.getUUID())) return;
        PlayerData d = PlayerData.get(p);
        if (EyeKind.of(d.dojutsu) == null) return;
        d.eyeXp[d.dojutsu] += 3;
        d.save(p);
    }

    public static void cooldowns(ServerPlayer p, net.minecraft.nbt.CompoundTag out) {
        out.putBoolean("eyesActive", active(p.getUUID()));
        long[] ready = READY.get(p.getUUID());
        if (ready == null) return;
        long now = p.server.overworld().getGameTime();
        for (int i = 0; i < ready.length; i++) out.putInt("cd" + (EyeAbility.BASE + i), (int) Math.max(0, ready[i] - now));
    }

    public static void use(ServerPlayer p, EyeAbility a) {
        PlayerData d = PlayerData.get(p);
        long now = p.server.overworld().getGameTime();
        long[] ready = READY.computeIfAbsent(p.getUUID(), id -> new long[EyeAbility.values().length]);
        long left = ready[a.ordinal()] - now;
        if (left > 0 && left <= 20L * 200) {
            say(p, "Перезарядка: " + (left + 19) / 20 + " с");
            return;
        }
        int cost = d.jutsuCost(a.chakra);
        if (d.chakra < cost) {
            say(p, "Не хватает чакры");
            return;
        }
        int stage = d.eyeStages[a.eye.ordinal()];
        if (!run(p, a, d.jutsuPower() * (1.0f + 0.15f * (stage - 1)))) {
            say(p, "Нет подходящей цели");
            return;
        }
        d = PlayerData.get(p);
        d.spend(cost);
        d.eyeXp[a.eye.ordinal()] += 2;
        ready[a.ordinal()] = now + a.cooldown * 20L;
        d.save(p);
        say(p, a.title);
        if (!active(p.getUUID())) {
            ACTIVE.add(p.getUUID());
            Net.look(p);
        }
    }

    private static boolean run(ServerPlayer p, EyeAbility a, float power) {
        DustParticleOptions dust = dust(a.eye.color == 0x14101C ? a.eye.pattern : a.eye.color);
        switch (a) {
            case A0 -> { // Прозрение
                effect(p, MobEffects.MOVEMENT_SPEED, 160, 1);
                effect(p, MobEffects.DAMAGE_RESISTANCE, 160, 2);
                for (LivingEntity e : near(p, p.position(), 20.0)) effect(e, MobEffects.GLOWING, 160, 0);
                JutsuEffect.follow(p, JutsuEffect.GUARD_RING, 30, 1.0f);
                sound(p, SoundEvents.ENDER_EYE_DEATH, 1.6f);
            }
            case A1 -> { // Янтарный морок
                LivingEntity t = lookAt(p, 20.0);
                if (t == null) return false;
                effect(t, MobEffects.MOVEMENT_SLOWDOWN, 100, 9);
                effect(t, MobEffects.WEAKNESS, 100, 3);
                effect(t, MobEffects.BLINDNESS, 100, 0);
                if (t instanceof Mob m) m.setTarget(null);
                hit(p, t, 8.0f * power);
                JutsuEffect.at(p, JutsuEffect.EYE, t.position().add(0, t.getBbHeight() - 0.9, 0), 40, a.eye.ordinal());
                sound(p, SoundEvents.ILLUSIONER_CAST_SPELL, 0.6f);
            }
            case A2 -> { // Янтарный вихрь
                for (LivingEntity e : near(p, p.position(), 8.0)) {
                    Vec3 away = e.position().subtract(p.position()).normalize();
                    e.setDeltaMovement(-away.z * 1.1, 0.6, away.x * 1.1);
                    e.hurtMarked = true;
                    e.setSecondsOnFire(5);
                    hit(p, e, 10.0f * power);
                }
                spiral(p, dust, 6.0);
                sound(p, SoundEvents.BLAZE_SHOOT, 0.6f);
            }
            case A3 -> { // Янтарный исполин
                effect(p, MobEffects.ABSORPTION, 400, 4);
                effect(p, MobEffects.DAMAGE_BOOST, 400, 2);
                effect(p, MobEffects.DAMAGE_RESISTANCE, 400, 1);
                JutsuEffect.follow(p, JutsuEffect.GIANT, 400, 1.0f);
                sound(p, SoundEvents.WITHER_SPAWN, 1.5f);
            }
            case A4 -> { // Всевидение
                for (LivingEntity e : near(p, p.position(), 48.0)) effect(e, MobEffects.GLOWING, 300, 0);
                effect(p, MobEffects.NIGHT_VISION, 600, 0);
                JutsuEffect.follow(p, JutsuEffect.DOME, 20, 6.0f);
                sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f);
            }
            case A5 -> { // Хрустальные касания
                LivingEntity t = lookAt(p, 5.0);
                if (t == null) return false;
                for (int i = 0; i < 5; i++) {
                    t.invulnerableTime = 0;
                    hit(p, t, 3.0f * power);
                    JutsuEffect.at(p, JutsuEffect.IMPACT, t.position().add((i % 2 - 0.5) * 0.7, 0.4 + i * 0.3, 0), 6 + i, 0.8f);
                }
                effect(t, MobEffects.WEAKNESS, 160, 3);
                effect(t, MobEffects.MOVEMENT_SLOWDOWN, 100, 3);
                sound(p, SoundEvents.AMETHYST_BLOCK_BREAK, 1.3f);
            }
            case A6 -> { // Хрустальный купол
                effect(p, MobEffects.DAMAGE_RESISTANCE, 80, 3);
                for (LivingEntity e : near(p, p.position(), 6.0)) {
                    hit(p, e, 9.0f * power);
                    knock(p, e, 2.4);
                }
                JutsuEffect.follow(p, JutsuEffect.DOME, 40, 3.5f);
                sound(p, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.6f);
            }
            case A7 -> { // Лазурный луч
                Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
                double reach = p.pick(24.0, 1.0f, false).getLocation().distanceTo(eye);
                Set<LivingEntity> struck = new HashSet<>();
                for (double i = 1.0; i <= reach; i += 1.0) struck.addAll(near(p, eye.add(look.scale(i)).subtract(0, 0.8, 0), 0.8));
                struck.forEach(e -> hit(p, e, 11.0f * power));
                JutsuEffect.follow(p, JutsuEffect.BEAM, 20, (float) reach);
                sound(p, SoundEvents.GUARDIAN_ATTACK, 1.8f);
            }
            case A8 -> { // Парение
                p.setDeltaMovement(p.getDeltaMovement().x, 1.1, p.getDeltaMovement().z);
                p.hurtMarked = true;
                effect(p, MobEffects.SLOW_FALLING, 300, 0);
                effect(p, MobEffects.MOVEMENT_SPEED, 300, 2);
                JutsuEffect.follow(p, JutsuEffect.RING, 16, 0.8f);
                sound(p, SoundEvents.PHANTOM_FLAP, 0.8f);
            }
            case A9 -> { // Лазурная буря
                var targets = near(p, p.position(), 14.0);
                if (targets.isEmpty()) return false;
                targets.stream().limit(8).forEach(e -> {
                    JutsuEffect.at(p, JutsuEffect.BOLT, e.position(), 10, 1.0f);
                    hit(p, e, 14.0f * power);
                });
                sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.6f);
            }
            case A10 -> { // Притяжение
                var targets = near(p, p.position(), 14.0);
                if (targets.isEmpty()) return false;
                for (LivingEntity e : targets) {
                    Vec3 to = p.position().subtract(e.position()).normalize().scale(1.4);
                    e.setDeltaMovement(to.x, 0.35, to.z);
                    e.hurtMarked = true;
                    hit(p, e, 4.0f * power);
                }
                JutsuEffect.follow(p, JutsuEffect.DOME, 14, 2.0f);
                sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.5f);
            }
            case A11 -> { // Отталкивание
                for (LivingEntity e : near(p, p.position(), 10.0)) {
                    hit(p, e, 9.0f * power);
                    knock(p, e, 3.2);
                }
                JutsuEffect.at(p, JutsuEffect.RING, p.position().add(0, 0.8, 0), 14, 2.5f);
                sound(p, SoundEvents.GENERIC_EXPLODE, 1.4f);
            }
            case A12 -> { // Падение камня
                Vec3 at = p.pick(24.0, 1.0f, false).getLocation();
                p.serverLevel().explode(p, at.x, at.y + 0.5, at.z, 4.0f * Math.min(power, 1.8f), net.minecraft.world.level.Level.ExplosionInteraction.NONE);
                JutsuEffect.at(p, JutsuEffect.METEOR, at, 16, 1.0f);
            }
            case A13 -> { // Тьма затмения
                for (LivingEntity e : near(p, p.position(), 14.0)) {
                    effect(e, MobEffects.BLINDNESS, 160, 0);
                    effect(e, MobEffects.WITHER, 100, 1);
                    if (e instanceof Mob m) m.setTarget(null);
                }
                effect(p, MobEffects.INVISIBILITY, 120, 0);
                JutsuEffect.at(p, JutsuEffect.MIST, p.position(), 160, 1.0f);
                sound(p, SoundEvents.WARDEN_SONIC_CHARGE, 0.8f);
            }
            case A14 -> { // Цепи затмения
                var targets = near(p, p.position(), 14.0);
                if (targets.isEmpty()) return false;
                for (LivingEntity e : targets) {
                    effect(e, MobEffects.MOVEMENT_SLOWDOWN, 140, 9);
                    hit(p, e, 8.0f * power);
                    JutsuEffect.at(p, JutsuEffect.SIGIL, e.position().add(0, 0.2, 0), 140, 1.0f);
                }
                sound(p, SoundEvents.CHAIN_PLACE, 0.5f);
            }
            case A15 -> { // Солнечная корона
                for (LivingEntity e : near(p, p.position(), 16.0)) {
                    e.setSecondsOnFire(8);
                    hit(p, e, 20.0f * power);
                }
                JutsuEffect.follow(p, JutsuEffect.CORONA, 40, 1.0f);
                sound(p, SoundEvents.END_PORTAL_SPAWN, 0.8f);
            }
        }
        burst(p, dust, 40);
        return true;
    }

    private static void ring(ServerPlayer p, EyeKind eye) {
        DustParticleOptions dust = dust(eye == EyeKind.ECLIPSE ? eye.pattern : eye.color);
        for (int i = 0; i < 40; i++) {
            double a = i * Math.PI / 20.0;
            p.serverLevel().sendParticles(dust, p.getX() + Math.cos(a) * 1.2, p.getY() + 0.1, p.getZ() + Math.sin(a) * 1.2, 2, 0.02, 0.4, 0.02, 0.0);
        }
    }

    private static DustParticleOptions dust(int rgb) {
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255.0f, (rgb >> 8 & 255) / 255.0f, (rgb & 255) / 255.0f), 1.3f);
    }

    private static void burst(ServerPlayer p, ParticleOptions particle, int count) {
        p.serverLevel().sendParticles(particle, p.getX(), p.getY() + 0.7, p.getZ(), count / 2, 0.6, 0.3, 0.6, 0.02);
    }

    private static void spiral(ServerPlayer p, ParticleOptions dust, double radius) {
        for (int i = 0; i < 200; i++) {
            double a = i * 0.35, r = radius * i / 200.0;
            p.serverLevel().sendParticles(dust, p.getX() + Math.cos(a) * r, p.getY() + 0.4 + i * 0.008, p.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            if (i % 4 == 0) p.serverLevel().sendParticles(ParticleTypes.FLAME, p.getX() + Math.cos(a) * r, p.getY() + 0.3, p.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    private static LivingEntity lookAt(ServerPlayer p, double range) {
        Vec3 start = p.getEyePosition(), reach = p.getLookAngle().scale(range);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, start.add(reach), p.getBoundingBox().expandTowards(reach).inflate(1.0),
                e -> e instanceof LivingEntity && e.isAlive() && !JutsuEffect.friendly(p, e), range * range);
        return hit != null && p.hasLineOfSight(hit.getEntity()) ? (LivingEntity) hit.getEntity() : null;
    }

    private static List<LivingEntity> near(ServerPlayer p, Vec3 at, double radius) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, Math.min(radius, 6.0), radius),
                e -> e.isAlive() && !(e instanceof Player) && !JutsuEffect.friendly(p, e));
    }

    private static void passive(ServerPlayer p, MobEffect effect, int amplifier) {
        // ночное зрение мигает, если осталось меньше 10 секунд
        p.addEffect(new MobEffectInstance(effect, effect == MobEffects.NIGHT_VISION ? 260 : 40, amplifier, false, false));
    }

    private static void effect(LivingEntity e, MobEffect effect, int ticks, int amplifier) { e.addEffect(new MobEffectInstance(effect, ticks, amplifier)); }

    private static void hit(ServerPlayer p, LivingEntity e, float damage) { e.hurt(p.damageSources().playerAttack(p), damage); }

    private static void knock(ServerPlayer p, LivingEntity e, double strength) {
        e.knockback(strength, p.getX() - e.getX(), p.getZ() - e.getZ());
        e.hurtMarked = true;
    }

    private static void sound(ServerPlayer p, SoundEvent sound, float pitch) {
        p.level().playSound(null, p.blockPosition(), sound, SoundSource.PLAYERS, 0.7f, pitch);
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private Doujutsu() {}
}
