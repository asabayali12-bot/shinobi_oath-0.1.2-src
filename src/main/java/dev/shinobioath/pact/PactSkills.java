package dev.shinobioath.pact;

import dev.shinobioath.beast.BeastAttacks;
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

import java.util.List;
import java.util.function.Predicate;

/** Умения существ. Ими пользуются и союзники, и вожаки на испытаниях. */
public final class PactSkills {
    private record Act(LivingEntity caster, ServerLevel level, ServerPlayer owner, Predicate<LivingEntity> enemy, float power) {
        List<LivingEntity> around(Vec3 at, double radius) {
            return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, Math.min(radius, 8.0), radius),
                    e -> e != caster && e.isAlive() && enemy.test(e));
        }

        void hit(LivingEntity e, float damage) {
            e.invulnerableTime = 0;
            // урон союзника засчитывается хозяину через Ally
            DamageSource source = caster.damageSources().mobAttack(caster);
            e.hurt(source, damage * power);
        }

        /** Свои: само существо и его хозяин. */
        List<LivingEntity> friends() {
            return owner == null || owner.distanceTo(caster) > 24.0f ? List.of(caster) : List.of(caster, owner);
        }

        void effect(LivingEntity e, MobEffect effect, int ticks, int amplifier) { e.addEffect(new MobEffectInstance(effect, ticks, amplifier)); }

        void particles(ParticleOptions what, Vec3 at, int count, double spread) {
            level.sendParticles(what, at.x, at.y, at.z, count, spread, spread, spread, 0.02);
        }

        void line(ParticleOptions what, Vec3 from, Vec3 to) {
            for (int i = 0; i <= 14; i++) particles(what, from.lerp(to, i / 14.0), 2, 0.05);
        }

        void sound(SoundEvent sound, float pitch) { level.playSound(null, caster.blockPosition(), sound, SoundSource.NEUTRAL, 1.0f, pitch); }
    }

    /** true — умение сработало. Атакующим нужна цель, лечащим и защитным нет. */
    public static boolean perform(LivingEntity caster, Creature c, LivingEntity target, ServerPlayer owner, Predicate<LivingEntity> enemy, float power) {
        Act a = new Act(caster, (ServerLevel) caster.level(), owner, enemy, power);
        Vec3 here = caster.position(), mouth = here.add(0, caster.getBbHeight() * 0.7, 0);
        Vec3 there = target == null ? here : target.position().add(0, target.getBbHeight() * 0.5, 0);
        var color = BeastAttacks.dust(c.pact().color);
        switch (c) {
            case POND -> {
                if (target == null) return false;
                a.line(BeastAttacks.dust(0xE05870), mouth, there);
                a.hit(target, 5);
                Vec3 pull = here.subtract(target.position()).normalize();
                target.setDeltaMovement(pull.x * 1.1, 0.35, pull.z * 1.1);
                target.hurtMarked = true;
                a.sound(SoundEvents.FROG_TONGUE, 1.0f);
            }
            case BOMBER -> {
                if (target == null) return false;
                a.line(ParticleTypes.FLAME, mouth, there);
                for (LivingEntity e : a.around(target.position(), 3.0)) {
                    a.hit(e, 9);
                    e.setSecondsOnFire(6);
                }
                a.sound(SoundEvents.BLAZE_SHOOT, 0.7f);
            }
            case ELDER_TOAD -> {
                if (target == null) return false;
                caster.setDeltaMovement(0, 0.8, 0);
                caster.hurtMarked = true;
                for (LivingEntity e : a.around(target.position(), 6.0)) {
                    a.hit(e, 20);
                    e.setDeltaMovement(e.getDeltaMovement().add(0, 0.9, 0));
                    e.hurtMarked = true;
                }
                a.particles(ParticleTypes.EXPLOSION, target.position(), 24, 2.5);
                a.sound(SoundEvents.GENERIC_EXPLODE, 0.7f);
            }
            case ADDER -> {
                if (target == null || caster.distanceTo(target) > 6.0f) return false;
                a.hit(target, 6);
                a.effect(target, MobEffects.POISON, 120, 1);
                a.particles(color, there, 30, 0.4);
                a.sound(SoundEvents.SPIDER_HURT, 1.8f);
            }
            case CONSTRICTOR -> {
                if (target == null || caster.distanceTo(target) > 8.0f) return false;
                a.hit(target, 8);
                a.effect(target, MobEffects.MOVEMENT_SLOWDOWN, 100, 9);
                a.effect(target, MobEffects.WEAKNESS, 100, 1);
                for (int i = 0; i < 24; i++) a.particles(color, target.position().add(Math.cos(i * 0.8) * 0.8, i * 0.08, Math.sin(i * 0.8) * 0.8), 1, 0.0);
                a.sound(SoundEvents.LEASH_KNOT_PLACE, 0.5f);
            }
            case HORNED_SERPENT -> {
                if (target == null) return false;
                a.particles(ParticleTypes.POOF, here, 40, 0.8);
                caster.teleportTo(target.getX(), target.getY(), target.getZ());
                for (LivingEntity e : a.around(target.position(), 4.0)) {
                    a.hit(e, 22);
                    a.effect(e, MobEffects.POISON, 100, 1);
                    e.setDeltaMovement(0, 1.0, 0);
                    e.hurtMarked = true;
                }
                a.particles(color, target.position().add(0, 1, 0), 80, 1.5);
                a.sound(SoundEvents.RAVAGER_ROAR, 1.5f);
            }
            case DROPLET -> {
                for (LivingEntity e : a.friends()) {
                    e.heal(6.0f * power);
                    a.particles(ParticleTypes.HAPPY_VILLAGER, e.position().add(0, 1, 0), 16, 0.6);
                }
                a.sound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f);
            }
            case CORROSIVE -> {
                if (target == null) return false;
                a.line(ParticleTypes.ITEM_SLIME, mouth, there);
                for (LivingEntity e : a.around(target.position(), 3.5)) {
                    a.hit(e, 7);
                    a.effect(e, MobEffects.WEAKNESS, 160, 1);
                    a.effect(e, MobEffects.POISON, 100, 0);
                }
                a.sound(SoundEvents.SLIME_SQUISH, 0.6f);
            }
            case MOTHER_SLUG -> {
                for (LivingEntity e : a.friends()) {
                    e.heal(14.0f * power);
                    a.effect(e, MobEffects.ABSORPTION, 300, 2);
                    a.effect(e, MobEffects.REGENERATION, 160, 1);
                    a.particles(ParticleTypes.HEART, e.position().add(0, 1.5, 0), 10, 0.8);
                }
                a.sound(SoundEvents.BEACON_POWER_SELECT, 1.3f);
            }
            case PUP -> {
                List<LivingEntity> found = a.around(here, 32.0);
                if (found.isEmpty()) return false;
                found.forEach(e -> a.effect(e, MobEffects.GLOWING, 200, 0));
                a.sound(SoundEvents.WOLF_AMBIENT, 1.6f);
            }
            case WAR_HOUND -> {
                for (LivingEntity e : a.friends()) {
                    a.effect(e, MobEffects.MOVEMENT_SPEED, 160, 1);
                    a.effect(e, MobEffects.DAMAGE_BOOST, 160, 0);
                }
                a.particles(ParticleTypes.NOTE, mouth, 8, 0.8);
                a.sound(SoundEvents.WOLF_HOWL, 0.9f);
            }
            case TWIN_HOUND -> {
                if (target == null) return false;
                caster.teleportTo(target.getX() - 1.0, target.getY(), target.getZ());
                a.hit(target, 12);
                a.hit(target, 12);
                a.effect(target, MobEffects.MOVEMENT_SLOWDOWN, 80, 2);
                a.particles(ParticleTypes.SWEEP_ATTACK, there, 6, 0.6);
                a.sound(SoundEvents.WOLF_GROWL, 0.7f);
            }
            case SPARROW -> {
                if (target == null) return false;
                a.line(ParticleTypes.CLOUD, mouth, there);
                a.hit(target, 6);
                target.setDeltaMovement(0, 0.8, 0);
                target.hurtMarked = true;
                a.sound(SoundEvents.PARROT_FLY, 1.6f);
            }
            case HAWK -> {
                List<LivingEntity> near = a.around(here, 7.0);
                if (near.isEmpty()) return false;
                for (LivingEntity e : near) {
                    a.hit(e, 8);
                    e.knockback(2.0, caster.getX() - e.getX(), caster.getZ() - e.getZ());
                    e.hurtMarked = true;
                }
                a.particles(ParticleTypes.CLOUD, here, 80, 3.0);
                a.sound(SoundEvents.PHANTOM_FLAP, 0.8f);
            }
            case THUNDERBIRD -> {
                if (target == null) return false;
                for (LivingEntity e : a.around(target.position(), 6.0)) {
                    a.hit(e, 19);
                    a.particles(ParticleTypes.ELECTRIC_SPARK, e.position().add(0, 2, 0), 40, 0.3);
                }
                if (owner != null) a.effect(owner, MobEffects.SLOW_FALLING, 200, 0);
                a.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.6f);
            }
            case IMP -> {
                if (target == null) return false;
                a.line(BeastAttacks.dust(0x808080), mouth, there);
                a.hit(target, 8);
                a.effect(target, MobEffects.MOVEMENT_SLOWDOWN, 40, 2);
                a.sound(SoundEvents.STONE_HIT, 0.7f);
            }
            case STAFF_APE -> {
                List<LivingEntity> near = a.around(here, 5.0);
                if (near.isEmpty()) return false;
                for (LivingEntity e : near) {
                    a.hit(e, 11);
                    e.knockback(1.6, caster.getX() - e.getX(), caster.getZ() - e.getZ());
                    e.hurtMarked = true;
                }
                for (int i = 0; i < 16; i++) a.particles(ParticleTypes.SWEEP_ATTACK, here.add(Math.cos(i * 0.4) * 3, 1, Math.sin(i * 0.4) * 3), 1, 0.0);
                a.sound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f);
            }
            case APE_KING -> {
                for (LivingEntity e : a.around(here, 9.0)) {
                    a.hit(e, 16);
                    a.effect(e, MobEffects.WEAKNESS, 120, 1);
                }
                for (LivingEntity e : a.friends()) a.effect(e, MobEffects.DAMAGE_BOOST, 200, 1);
                a.particles(ParticleTypes.ANGRY_VILLAGER, mouth, 14, 1.2);
                a.sound(SoundEvents.RAVAGER_ROAR, 1.0f);
            }
            case TORTOISE -> {
                for (LivingEntity e : a.friends()) a.effect(e, MobEffects.DAMAGE_RESISTANCE, 160, 1);
                for (LivingEntity e : a.around(here, 12.0)) if (e instanceof net.minecraft.world.entity.Mob m) m.setTarget(caster);
                a.particles(color, mouth, 60, 1.2);
                a.sound(SoundEvents.TURTLE_SHAMBLE, 0.5f);
            }
            case MOON_CAT -> {
                for (LivingEntity e : a.friends()) a.effect(e, MobEffects.INVISIBILITY, 140, 0);
                for (LivingEntity e : a.around(here, 14.0)) if (e instanceof net.minecraft.world.entity.Mob m) m.setTarget(null);
                a.particles(ParticleTypes.END_ROD, mouth, 30, 1.0);
                a.sound(SoundEvents.CAT_PURREOW, 0.8f);
            }
            case QILIN -> {
                for (LivingEntity e : a.around(here, 9.0)) {
                    a.hit(e, 17);
                    e.setSecondsOnFire(7);
                }
                for (LivingEntity e : a.friends()) e.heal(10.0f * power);
                a.particles(ParticleTypes.SOUL_FIRE_FLAME, mouth, 120, 3.0);
                a.sound(SoundEvents.END_PORTAL_SPAWN, 1.7f);
            }
        }
        return true;
    }

    private PactSkills() {}
}
