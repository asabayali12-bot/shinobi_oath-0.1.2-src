package dev.shinobioath.combat;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.net.Net;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Ультимейты: у каждой стихии свой. Тратят всю шкалу. */
public final class Ultimates {
    public static final double RADIUS = 9.0;

    public static String name(String element) {
        return switch (element) {
            case "fire" -> "Солнечный горн";
            case "wind" -> "Око бури";
            case "water" -> "Девятый вал";
            case "earth" -> "Гнев гор";
            case "lightning" -> "Небесный приговор";
            default -> "Прорыв чакры";
        };
    }

    public static void cast(ServerPlayer p) {
        CombatService.State s = CombatService.state(p);
        if (s.gauge < CombatService.GAUGE_FULL || s.cine) return;
        s.gauge = 0;
        s.cine = true;
        s.chain = "";
        s.pending = null;
        s.buffered = 0;
        if (s.blocking()) CombatService.block(p, false);
        long time = p.server.overworld().getGameTime();
        s.lockUntil = time + Move.ULTIMATE.lock;
        s.safeUntil = time + Move.ULTIMATE.lock + 5;
        String element = PlayerData.get(p).element;
        int color = CombatService.elementColor(p);
        Net.animate(p, Net.COMBAT_ANIMATION + Move.ULTIMATE.ordinal());
        CombatService.say(p, "§6" + name(element) + "!");
        CombatService.sound(p, SoundEvents.BEACON_POWER_SELECT, 0.6f);
        CombatService.sync(p, 0, 2, Move.ULTIMATE.ticks);
        // кольца стихии собираются снизу вверх, пока копится удар
        for (int ring = 0; ring < 4; ring++) {
            int number = ring;
            CombatService.schedule(p, 1 + ring * 5, () -> JutsuEffect.slash(p, JutsuEffect.SHOCK,
                    p.position().add(0, 0.15 + number * 0.6, 0), 12, 2.4f - number * 0.4f, color, 0));
        }
        for (int i = 2; i <= 20; i += 3) {
            int step = i;
            CombatService.schedule(p, i, () -> p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + step * 0.08, p.getZ(),
                    10, 1.2 - step * 0.04, 0.1, 1.2 - step * 0.04, 0.01));
        }
        CombatService.schedule(p, 24, () -> burst(p, s, element, color));
        CombatService.schedule(p, Move.ULTIMATE.ticks, () -> s.cine = false);
    }

    private static void burst(ServerPlayer p, CombatService.State s, String element, int color) {
        ServerLevel level = p.serverLevel();
        PlayerData d = PlayerData.get(p);
        float amount = 24.0f * d.jutsuPower() * (1.0f + 0.15f * d.rank().ordinal());
        JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 0.2, 0), 16, 6.0f, color, 0);
        JutsuEffect.slash(p, JutsuEffect.SHOCK, p.position().add(0, 1.4, 0), 12, 4.0f, color, 0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(RADIUS),
                x -> CombatService.canHit(p, x) && p.distanceTo(x) <= RADIUS)) {
            Vec3 away = e.position().subtract(p.position()).multiply(1, 0, 1).normalize();
            e.invulnerableTime = 0;
            if (!e.hurt(p.damageSources().indirectMagic(p, p), amount)) continue;
            s.hits++;
            s.hitsUntil = p.server.overworld().getGameTime() + 60;
            switch (element) {
                case "fire" -> {
                    e.setSecondsOnFire(8);
                    level.sendParticles(ParticleTypes.FLAME, e.getX(), e.getY() + 1, e.getZ(), 50, 0.4, 0.8, 0.4, 0.08);
                    push(e, away, 0.8, 0.4);
                }
                case "wind" -> {
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, e.getX(), e.getY() + 1, e.getZ(), 8, 0.6, 0.8, 0.6, 0);
                    push(e, away, -0.3, 1.1);
                }
                case "water" -> {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 3));
                    level.sendParticles(ParticleTypes.SPLASH, e.getX(), e.getY() + 1, e.getZ(), 80, 0.6, 0.8, 0.6, 0.2);
                    push(e, away, 2.0, 0.45);
                }
                case "earth" -> {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 6));
                    level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,
                            net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()), e.getX(), e.getY() + 0.2, e.getZ(), 60, 0.5, 0.4, 0.5, 0.2);
                    push(e, away, 0.2, 0.9);
                }
                case "lightning" -> {
                    JutsuEffect.at(p, JutsuEffect.BOLT, e.position(), 10, 1.0f);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 5));
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + 1, e.getZ(), 40, 0.4, 0.8, 0.4, 0.5);
                }
                default -> push(e, away, 1.2, 0.5);
            }
        }
        switch (element) {
            case "fire" -> {
                level.sendParticles(ParticleTypes.LAVA, p.getX(), p.getY() + 1, p.getZ(), 60, 3, 1, 3, 0);
                CombatService.sound(p, SoundEvents.BLAZE_SHOOT, 0.5f);
            }
            case "lightning" -> {
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    JutsuEffect.at(p, JutsuEffect.BOLT, p.position().add(Math.cos(a) * 4, 0, Math.sin(a) * 4), 10, 1.0f);
                }
                CombatService.sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0f);
            }
            case "water" -> CombatService.sound(p, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.5f);
            default -> {}
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p.getX(), p.getY() + 1, p.getZ(), 1, 0, 0, 0, 0);
        CombatService.sound(p, SoundEvents.GENERIC_EXPLODE, 0.8f);
        CombatService.sync(p, 1.5f, 0, 0);
    }

    private static void push(LivingEntity e, Vec3 away, double out, double up) {
        e.setDeltaMovement(away.x * out, up, away.z * out);
        e.hurtMarked = true;
    }

    private Ultimates() {}
}
