package dev.shinobioath.beast;

import dev.shinobioath.jutsu.JutsuEffect;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Двадцать атак. Одни и те же использует и зверь, и его джинчурики. */
public final class BeastAttacks {
    /** Кто бьёт, кого можно задеть и с какой силой. */
    private record Blow(LivingEntity caster, ServerLevel level, Predicate<LivingEntity> enemy, float power) {
        List<LivingEntity> around(Vec3 at, double radius) {
            return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, Math.min(radius, 8.0), radius),
                    e -> e != caster && e.isAlive() && enemy.test(e));
        }

        List<LivingEntity> line(Vec3 look, double length, double width) {
            List<LivingEntity> found = new ArrayList<>();
            for (double i = 2.0; i <= length; i += width) {
                for (LivingEntity e : around(caster.position().add(look.scale(i)), width)) if (!found.contains(e)) found.add(e);
            }
            return found;
        }

        void hit(LivingEntity e, float damage) {
            e.invulnerableTime = 0;
            DamageSource source = caster instanceof ServerPlayer p ? p.damageSources().playerAttack(p) : caster.damageSources().mobAttack(caster);
            e.hurt(source, damage * power);
        }

        void throwAway(LivingEntity e, double out, double up) {
            Vec3 away = e.position().subtract(caster.position()).normalize();
            e.setDeltaMovement(away.x * out, up, away.z * out);
            e.hurtMarked = true;
        }

        void effect(LivingEntity e, MobEffect effect, int ticks, int amplifier) { e.addEffect(new MobEffectInstance(effect, ticks, amplifier)); }

        void particles(ParticleOptions what, Vec3 at, int count, double spread, double speed) {
            level.sendParticles(what, at.x, at.y, at.z, count, spread, spread * 0.5, spread, speed);
        }

        void sound(SoundEvent sound, float pitch) { level.playSound(null, caster.blockPosition(), sound, SoundSource.HOSTILE, 1.5f, pitch); }
    }

    public static DustParticleOptions dust(int rgb) {
        return new DustParticleOptions(new Vector3f((rgb >> 16 & 255) / 255.0f, (rgb >> 8 & 255) / 255.0f, (rgb & 255) / 255.0f), 2.5f);
    }

    /**
     * Выполнить атаку зверя.
     *
     * @param target главная цель или null
     * @return сколько врагов задето
     */
    public static int perform(LivingEntity caster, BeastKind kind, boolean second, LivingEntity target, Predicate<LivingEntity> enemy, float power) {
        Blow b = new Blow(caster, (ServerLevel) caster.level(), enemy, power);
        Vec3 here = caster.position();
        Vec3 look = target != null ? target.position().subtract(here).multiply(1, 0, 1).normalize()
                : Vec3.directionFromRotation(0.0f, caster.getYRot());
        DustParticleOptions dust = dust(kind.color);
        Vec3 spot = target != null ? target.position() : here.add(look.scale(8.0));
        List<LivingEntity> hit;
        switch (kind) {
            case ASH -> {
                if (!second) { // Песчаная волна
                    hit = b.line(look, 18.0, 3.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 9);
                        b.effect(e, MobEffects.BLINDNESS, 60, 0);
                        b.throwAway(e, 1.2, 0.4);
                    }
                    for (int i = 2; i < 18; i++) b.particles(dust, here.add(look.scale(i)).add(0, 0.6, 0), 30, 1.2, 0.0);
                    b.sound(SoundEvents.SAND_BREAK, 0.5f);
                } else { // Жало из недр
                    hit = b.around(spot, 3.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 13);
                        b.effect(e, MobEffects.POISON, 100, 1);
                        e.setDeltaMovement(0, 1.0, 0);
                        e.hurtMarked = true;
                    }
                    JutsuEffectAt.spike(b.level, caster, spot, kind.color);
                    b.sound(SoundEvents.EVOKER_FANGS_ATTACK, 0.6f);
                }
            }
            case FROST -> {
                if (!second) { // Ледяные копья
                    hit = b.around(here, 16.0).stream().limit(5).toList();
                    for (LivingEntity e : hit) {
                        b.hit(e, 9);
                        b.effect(e, MobEffects.MOVEMENT_SLOWDOWN, 80, 3);
                        for (int i = 0; i < 8; i++) b.particles(ParticleTypes.SNOWFLAKE, e.position().add(0, i * 0.5, 0), 6, 0.1, 0.0);
                    }
                    b.sound(SoundEvents.GLASS_BREAK, 0.6f);
                } else { // Буран
                    hit = b.around(here, 11.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 7);
                        b.effect(e, MobEffects.MOVEMENT_SLOWDOWN, 140, 2);
                        b.effect(e, MobEffects.DIG_SLOWDOWN, 140, 1);
                        e.setTicksFrozen(300);
                    }
                    b.particles(ParticleTypes.SNOWFLAKE, here.add(0, 2, 0), 700, 6.0, 0.15);
                    b.sound(SoundEvents.POWDER_SNOW_BREAK, 0.4f);
                }
            }
            case STORM -> {
                if (!second) { // Грозовая цепь
                    hit = b.around(here, 18.0).stream().limit(6).toList();
                    for (LivingEntity e : hit) {
                        b.hit(e, 11);
                        JutsuEffectAt.bolt(b.level, caster, e.position());
                    }
                    b.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.5f);
                } else { // Громовой рывок
                    hit = b.line(look, 14.0, 2.5);
                    for (LivingEntity e : hit) {
                        b.hit(e, 14);
                        b.throwAway(e, 1.0, 0.5);
                    }
                    for (int i = 1; i < 14; i++) b.particles(ParticleTypes.ELECTRIC_SPARK, here.add(look.scale(i)).add(0, 1, 0), 12, 0.5, 0.1);
                    caster.setDeltaMovement(look.x * 2.2, 0.3, look.z * 2.2);
                    caster.hurtMarked = true;
                    b.sound(SoundEvents.TRIDENT_RIPTIDE_3, 0.8f);
                }
            }
            case LAVA -> {
                if (!second) { // Извержение
                    hit = b.around(spot, 5.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 14);
                        e.setSecondsOnFire(6);
                        e.setDeltaMovement(0, 1.1, 0);
                        e.hurtMarked = true;
                    }
                    b.particles(ParticleTypes.LAVA, spot.add(0, 0.5, 0), 120, 2.5, 0.0);
                    b.particles(ParticleTypes.FLAME, spot.add(0, 2, 0), 200, 1.5, 0.25);
                    b.sound(SoundEvents.GENERIC_EXPLODE, 0.6f);
                } else { // Таран
                    hit = b.line(look, 12.0, 2.5);
                    for (LivingEntity e : hit) {
                        b.hit(e, 15);
                        b.throwAway(e, 2.4, 0.6);
                    }
                    caster.setDeltaMovement(look.x * 2.0, 0.2, look.z * 2.0);
                    caster.hurtMarked = true;
                    for (int i = 1; i < 12; i++) b.particles(ParticleTypes.FLAME, here.add(look.scale(i)).add(0, 0.3, 0), 10, 0.6, 0.02);
                    b.sound(SoundEvents.RAVAGER_ROAR, 0.7f);
                }
            }
            case TIDE -> {
                if (!second) { // Цунами
                    hit = b.around(here, 13.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 10);
                        e.clearFire();
                        b.throwAway(e, 2.2, 0.6);
                    }
                    for (int ring = 3; ring <= 12; ring += 3) for (int i = 0; i < 24; i++) {
                        double a = i * Math.PI / 12;
                        b.particles(ParticleTypes.SPLASH, here.add(Math.cos(a) * ring, 0.8, Math.sin(a) * ring), 14, 0.5, 0.2);
                    }
                    b.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.4f);
                } else { // Водяная пасть
                    hit = b.around(spot, 3.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 17);
                        b.effect(e, MobEffects.MOVEMENT_SLOWDOWN, 100, 2);
                        Vec3 pull = here.subtract(e.position()).normalize();
                        e.setDeltaMovement(pull.x * 1.3, 0.4, pull.z * 1.3);
                        e.hurtMarked = true;
                    }
                    b.particles(ParticleTypes.BUBBLE_POP, spot.add(0, 1, 0), 200, 1.5, 0.1);
                    b.particles(dust, spot.add(0, 1, 0), 100, 1.5, 0.0);
                    b.sound(SoundEvents.ELDER_GUARDIAN_CURSE, 1.4f);
                }
            }
            case GALE -> {
                if (!second) { // Лезвия ветра
                    hit = b.around(here, 16.0).stream().filter(e -> e.position().subtract(here).multiply(1, 0, 1).normalize().dot(look) > 0.5).toList();
                    for (LivingEntity e : hit) b.hit(e, 13);
                    for (int side = -2; side <= 2; side++) {
                        Vec3 way = look.yRot(side * 0.25f);
                        for (int i = 2; i < 16; i += 2) b.particles(ParticleTypes.SWEEP_ATTACK, here.add(way.scale(i)).add(0, 1, 0), 1, 0.1, 0.0);
                    }
                    b.sound(SoundEvents.PHANTOM_FLAP, 0.6f);
                } else { // Смерч
                    hit = b.around(spot, 5.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 9);
                        e.setDeltaMovement(0, 1.5, 0);
                        e.hurtMarked = true;
                    }
                    for (int i = 0; i < 90; i++) {
                        double a = i * 0.5, r = 0.6 + i * 0.04;
                        b.particles(ParticleTypes.CLOUD, spot.add(Math.cos(a) * r, i * 0.09, Math.sin(a) * r), 2, 0.1, 0.01);
                    }
                    b.sound(SoundEvents.ELYTRA_FLYING, 1.4f);
                }
            }
            case CRYSTAL -> {
                if (!second) { // Кристальная сеть
                    hit = b.around(spot, 5.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 8);
                        b.effect(e, MobEffects.MOVEMENT_SLOWDOWN, 100, 6);
                    }
                    for (int i = -5; i <= 5; i++) for (int k = -5; k <= 5; k++) {
                        if (i % 2 == 0 || k % 2 == 0) b.particles(dust, spot.add(i * 0.9, 0.2, k * 0.9), 1, 0.05, 0.0);
                    }
                    b.sound(SoundEvents.AMETHYST_BLOCK_PLACE, 0.5f);
                } else { // Осколки
                    hit = b.around(here, 12.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 14);
                        b.effect(e, MobEffects.WEAKNESS, 100, 1);
                    }
                    for (int i = 0; i < 40; i++) {
                        double a = i * Math.PI / 20;
                        for (int r = 2; r < 11; r += 2) b.particles(ParticleTypes.END_ROD, here.add(Math.cos(a) * r, 1 + i % 3, Math.sin(a) * r), 1, 0.0, 0.0);
                    }
                    b.sound(SoundEvents.AMETHYST_CLUSTER_BREAK, 0.4f);
                }
            }
            case VENOM -> {
                if (!second) { // Ядовитое облако
                    hit = b.around(spot, 6.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 6);
                        b.effect(e, MobEffects.POISON, 160, 2);
                        b.effect(e, MobEffects.CONFUSION, 160, 0);
                    }
                    b.particles(dust, spot.add(0, 1.2, 0), 500, 3.0, 0.02);
                    b.sound(SoundEvents.PUFFER_FISH_BLOW_UP, 0.5f);
                } else { // Три пасти
                    hit = b.around(here, 9.0);
                    for (LivingEntity e : hit) {
                        for (int i = 0; i < 3; i++) b.hit(e, 6);
                        b.effect(e, MobEffects.WITHER, 80, 1);
                        b.particles(ParticleTypes.CRIT, e.position().add(0, 1, 0), 30, 0.5, 0.3);
                    }
                    b.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.7f);
                }
            }
            case SUN -> {
                if (!second) { // Солнечный рёв
                    hit = b.around(here, 14.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 14);
                        e.setSecondsOnFire(8);
                        b.throwAway(e, 1.8, 0.5);
                    }
                    for (int ring = 3; ring <= 12; ring += 3) for (int i = 0; i < 24; i++) {
                        double a = i * Math.PI / 12;
                        b.particles(ParticleTypes.FLAME, here.add(Math.cos(a) * ring, 1.0, Math.sin(a) * ring), 4, 0.3, 0.05);
                    }
                    b.sound(SoundEvents.ENDER_DRAGON_GROWL, 0.8f);
                } else { // Падающее солнце
                    hit = b.around(spot, 7.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 24);
                        e.setSecondsOnFire(6);
                    }
                    JutsuEffectAt.meteor(b.level, caster, spot);
                    b.particles(ParticleTypes.EXPLOSION_EMITTER, spot.add(0, 1, 0), 3, 2.0, 0.0);
                    b.sound(SoundEvents.GENERIC_EXPLODE, 0.5f);
                }
            }
            case VOID -> {
                if (!second) { // Луч пустоты
                    hit = b.line(look, 32.0, 3.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 26);
                        b.effect(e, MobEffects.WITHER, 100, 2);
                    }
                    for (int i = 3; i < 32; i++) {
                        b.particles(ParticleTypes.SONIC_BOOM, here.add(look.scale(i)).add(0, 2, 0), i % 3 == 0 ? 1 : 0, 0.0, 0.0);
                        b.particles(dust, here.add(look.scale(i)).add(0, 2, 0), 20, 0.8, 0.0);
                    }
                    b.sound(SoundEvents.WARDEN_SONIC_BOOM, 0.6f);
                } else { // Затмение
                    hit = b.around(here, 18.0);
                    for (LivingEntity e : hit) {
                        b.hit(e, 14);
                        b.effect(e, MobEffects.DARKNESS, 160, 0);
                        b.effect(e, MobEffects.LEVITATION, 40, 1);
                    }
                    b.particles(ParticleTypes.REVERSE_PORTAL, here.add(0, 3, 0), 800, 8.0, 0.4);
                    b.sound(SoundEvents.WITHER_SPAWN, 0.6f);
                }
            }
            default -> hit = List.of();
        }
        return hit.size();
    }

    /** Объёмные эффекты атак, когда бьёт джинчурики; звери обходятся частицами. */
    private static final class JutsuEffectAt {
        static void bolt(ServerLevel level, LivingEntity caster, Vec3 at) {
            if (caster instanceof ServerPlayer p) JutsuEffect.at(p, JutsuEffect.BOLT, at, 10, 1.6f);
            else level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 2, at.z, 60, 0.15, 2.0, 0.15, 0.05);
        }

        static void spike(ServerLevel level, LivingEntity caster, Vec3 at, int color) {
            if (caster instanceof ServerPlayer p) JutsuEffect.at(p, JutsuEffect.SIGIL, at.add(0, 0.2, 0), 20, 2.0f);
            for (int i = 0; i < 12; i++) level.sendParticles(dust(color), at.x, at.y + i * 0.3, at.z, 8, 0.4 - i * 0.03, 0.1, 0.4 - i * 0.03, 0.0);
        }

        static void meteor(ServerLevel level, LivingEntity caster, Vec3 at) {
            if (caster instanceof ServerPlayer p) JutsuEffect.at(p, JutsuEffect.METEOR, at, 16, 2.0f);
            for (int i = 0; i < 16; i++) level.sendParticles(ParticleTypes.FLAME, at.x, at.y + i * 0.6, at.z, 20, 0.6, 0.2, 0.6, 0.02);
        }
    }

    private BeastAttacks() {}
}
