package dev.shinobioath.eye;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.Jutsu;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class StormEye {
    private static final int[] XP = {0, 5, 15, 30, 60, 120};
    private static final Set<UUID> SHIELD = new HashSet<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    public static void forget(UUID id) {
        SHIELD.remove(id);
        COOLDOWN.remove(id);
    }

    public static void addXp(ServerPlayer p, int xp) {
        PlayerData d = PlayerData.get(p);
        d.battleXp += xp;
        while (d.eyeStage < 5 && d.battleXp >= XP[d.eyeStage + 1]) {
            ++d.eyeStage;
            p.sendSystemMessage(Component.literal("Око Бури: стадия " + d.eyeStage));
        }
        d.save(p);
    }

    public static void setStage(ServerPlayer p, int stage) {
        PlayerData d = PlayerData.get(p);
        d.eyeStage = Math.max(0, Math.min(5, stage));
        SHIELD.remove(p.getUUID());
        d.save(p);
        p.sendSystemMessage(Component.literal("Око Бури: стадия " + d.eyeStage));
    }

    public static void recordDanger(ServerPlayer p, float amount) {
        float left = p.getHealth() - amount;
        if (left > 0.0f && left <= 6.0f && amount >= 2.0f) addXp(p, 1);
    }

    public static boolean tryEvade(ServerPlayer p, DamageSource source) {
        int stage = PlayerData.get(p).eyeStage;
        if (stage == 0 || !(source.getEntity() instanceof LivingEntity attacker) || attacker == p) return false;
        if (p.getRandom().nextFloat() >= stage * 0.05f) return false;
        attacker.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60));
        p.displayClientMessage(Component.literal("Атака предугадана"), true);
        return true;
    }

    public static void toggleShield(ServerPlayer p) {
        if (PlayerData.get(p).eyeStage < 4) {
            p.displayClientMessage(Component.literal("Щит открывается на 4 стадии Ока"), true);
            return;
        }
        boolean off = SHIELD.remove(p.getUUID());
        if (!off) SHIELD.add(p.getUUID());
        p.displayClientMessage(Component.literal(off ? "Щит выключен" : "Щит включён"), true);
    }

    public static boolean use(ServerPlayer p, int action) {
        if (action == 4) {
            toggleShield(p);
            return true;
        }
        if (action < 0 || action > 3) return false;
        PlayerData d = PlayerData.get(p);
        long now = p.serverLevel().getGameTime();
        long until = COOLDOWN.getOrDefault(p.getUUID(), 0L);
        if (now < until && until - now <= 60L) return false;

        boolean used = false;
        if (action == 3 && d.eyeStage >= 3) {
            Optional<Jutsu> copy = Arrays.stream(Jutsu.values()).filter(j -> j.name().equals(d.copied)).findFirst();
            if (copy.isPresent()) {
                copy.get().replay(p);
                used = true;
            }
        } else if (action == 2 && d.eyeStage >= 4) {
            used = step(p, d);
        } else if (action == 0 || action == 1) {
            LivingEntity t = lookTarget(p, 16.0);
            if (t == null) return false;
            if (action == 0 && d.eyeStage >= 3 && d.spend(35)) {
                d.save(p);
                t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80));
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 3));
                if (t instanceof ServerPlayer target) suppress(target, d.eyeStage);
                for (int i = 0; i < 6; ++i) {
                    double a = i * Math.PI / 3.0;
                    p.serverLevel().sendParticles(ParticleTypes.SQUID_INK, t.getX() + Math.cos(a) * 3.0, t.getY() + 1.0, t.getZ() + Math.sin(a) * 3.0, 20, 0.2, 0.7, 0.2, 0.0);
                }
                used = true;
            } else if (action == 1 && d.eyeStage >= 4 && d.spend(50)) {
                d.save(p);
                t.setSecondsOnFire(12);
                t.addEffect(new MobEffectInstance(MobEffects.WITHER, 100));
                p.serverLevel().sendParticles(ParticleTypes.LARGE_SMOKE, t.getX(), t.getY() + 1.0, t.getZ(), 40, 0.4, 0.8, 0.4, 0.02);
                used = true;
            }
        }
        if (used) COOLDOWN.put(p.getUUID(), now + 60L);
        return used;
    }

    /** Рывок останавливается перед стеной; чакра тратится только при успехе. */
    private static boolean step(ServerPlayer p, PlayerData d) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        HitResult wall = p.serverLevel().clip(new ClipContext(eye, eye.add(look.scale(8.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        double distance = wall.getType() == HitResult.Type.MISS ? 8.0 : eye.distanceTo(wall.getLocation()) - 0.6;
        for (double s = distance; s >= 1.0; s -= 0.5) {
            Vec3 move = look.scale(s);
            if (p.serverLevel().noCollision(p, p.getBoundingBox().move(move))) {
                if (!d.spend(30)) return false;
                d.save(p);
                p.teleportTo(p.getX() + move.x, p.getY() + move.y, p.getZ() + move.z);
                p.resetFallDistance();
                return true;
            }
        }
        return false;
    }

    private static void suppress(ServerPlayer target, int stage) {
        PlayerData d = PlayerData.get(target);
        if (d.spirit == 0) return;
        d.control = Math.max(0.0f, d.control - stage * 8);
        d.cloak = stage >= 4 ? 0 : Math.max(0, d.cloak - 1);
        d.save(target);
    }

    public static void tick(ServerPlayer p) {
        if (!SHIELD.contains(p.getUUID())) return;
        PlayerData d = PlayerData.get(p);
        int phase = d.eyeStage == 5 ? 2 : (p.getHealth() < p.getMaxHealth() / 2.0f ? 1 : 0);
        if (!d.spend(6 + phase * 4)) {
            SHIELD.remove(p.getUUID());
            return;
        }
        d.save(p);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, phase));
        if (d.eyeStage < 5) p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40));
        p.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK, p.getX(), p.getY() + 1.0, p.getZ(), 30 * (phase + 1), 0.8, 1.0, 0.8, 0.1);
    }

    private static LivingEntity lookTarget(ServerPlayer p, double range) {
        Vec3 start = p.getEyePosition();
        Vec3 dir = p.getLookAngle().scale(range);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, start.add(dir),
                p.getBoundingBox().expandTowards(dir).inflate(1.0), e -> e instanceof LivingEntity && e.isAlive(), range * range);
        return hit != null && p.hasLineOfSight(hit.getEntity()) ? (LivingEntity) hit.getEntity() : null;
    }
}
