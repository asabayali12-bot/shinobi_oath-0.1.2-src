package dev.shinobioath.combat;

import dev.shinobioath.boss.DarkExaminer;
import dev.shinobioath.boss.MireWarden;
import dev.shinobioath.boss.Reigo;
import dev.shinobioath.pact.PactChampion;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Три фазы боссов: рывок ярости на 2/3 и 1/3 здоровья и удар по отмеченному кругу, от которого можно уйти. */
public final class BossPhases {
    public static final String PHASE = "shinobi_phase", SLAM_AT = "shinobi_slam";
    public static final double SLAM_RADIUS = 3.0;

    public static boolean boss(LivingEntity e) {
        return e instanceof MireWarden || e instanceof Reigo || e instanceof DarkExaminer || e instanceof PactChampion;
    }

    public static int phase(LivingEntity e) { return Math.max(1, e.getPersistentData().getInt(PHASE)); }

    public static void tick(LivingEntity entity) {
        if (!(entity instanceof Mob boss) || !boss(boss) || !(boss.level() instanceof ServerLevel level) || !boss.isAlive()) return;
        var data = boss.getPersistentData();
        long now = level.getGameTime();
        if (data.contains(SLAM_AT)) {
            warn(level, data.getDouble("slamX"), data.getDouble("slamY"), data.getDouble("slamZ"), now);
            if (now >= data.getLong(SLAM_AT)) slam(level, boss);
        }
        if (boss.tickCount % 5 != 0) return;
        float share = boss.getHealth() / boss.getMaxHealth();
        int wanted = share > 0.66f ? 1 : share > 0.33f ? 2 : 3;
        if (wanted > phase(boss)) enter(level, boss, wanted);
        int phase = phase(boss);
        if (phase < 2) return;
        boss.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, phase - 2));
        boss.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, phase - 2));
        LivingEntity target = boss.getTarget();
        long next = data.getLong("slamNext");
        if (target != null && !data.contains(SLAM_AT) && now >= next && boss.distanceTo(target) < 20) {
            data.putLong(SLAM_AT, now + 30);
            data.putLong("slamNext", now + (phase == 3 ? 100 : 160));
            data.putDouble("slamX", target.getX());
            data.putDouble("slamY", target.getY());
            data.putDouble("slamZ", target.getZ());
            level.playSound(null, boss.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.0f, 0.7f);
        }
    }

    private static void enter(ServerLevel level, Mob boss, int phase) {
        boss.getPersistentData().putInt(PHASE, phase);
        boss.getPersistentData().putLong("slamNext", level.getGameTime() + 40);
        // короткая неуязвимость, пока босс перестраивается
        boss.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 30, 4));
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, boss.getBoundingBox().inflate(5.0), x -> x != boss)) {
            Vec3 away = e.position().subtract(boss.position()).multiply(1, 0, 1).normalize();
            e.setDeltaMovement(away.x * 1.2, 0.5, away.z * 1.2);
            e.hurtMarked = true;
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, boss.getX(), boss.getY() + 1, boss.getZ(), 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, boss.getX(), boss.getY() + 1, boss.getZ(), 80, 0.6, 1.0, 0.6, 0.15);
        level.playSound(null, boss.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.4f, phase == 2 ? 0.9f : 0.7f);
        String text = "§c" + boss.getName().getString() + ": фаза " + phase + (phase == 2 ? " — ярость" : " — последний натиск");
        for (ServerPlayer p : level.players()) if (p.distanceTo(boss) < 40) p.sendSystemMessage(Component.literal(text));
    }

    private static void warn(ServerLevel level, double x, double y, double z, long now) {
        if (now % 3 != 0) return;
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            level.sendParticles(ParticleTypes.FLAME, x + Math.cos(a) * SLAM_RADIUS, y + 0.1, z + Math.sin(a) * SLAM_RADIUS, 1, 0, 0, 0, 0);
        }
    }

    private static void slam(ServerLevel level, Mob boss) {
        var data = boss.getPersistentData();
        Vec3 at = new Vec3(data.getDouble("slamX"), data.getDouble("slamY"), data.getDouble("slamZ"));
        data.remove(SLAM_AT);
        if (level.noCollision(boss, boss.getBoundingBox().move(at.subtract(boss.position())))) boss.teleportTo(at.x, at.y, at.z);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.3, at.z, 12, 1.4, 0.2, 1.4, 0);
        level.playSound(null, boss.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 1.0f, 0.9f);
        float amount = 6.0f + 3.0f * phase(boss);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, boss.getBoundingBox().inflate(SLAM_RADIUS + 1),
                x -> x != boss && x.position().distanceTo(at) <= SLAM_RADIUS && (x instanceof Player || x instanceof dev.shinobioath.companion.Companion
                        || x instanceof dev.shinobioath.summon.Ally))) {
            e.hurt(level.damageSources().mobAttack(boss), amount);
            e.setDeltaMovement(e.getDeltaMovement().add(0, 0.6, 0));
            e.hurtMarked = true;
        }
    }

    private BossPhases() {}
}
