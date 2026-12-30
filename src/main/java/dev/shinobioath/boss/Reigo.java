package dev.shinobioath.boss;

import dev.shinobioath.anim.ShinobiAnims;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Рэйго, мастер теневых клинков: заходит за спину, ниже половины здоровья слепит. */
public class Reigo extends Monster implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { ShinobiAnims.register(this, controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    private boolean transformed;

    @Override
    public boolean hurt(DamageSource source, float amount) {
        float passed = ShinobiAnims.defend(this, source, amount);
        if (passed <= 0.0f) return false;
        boolean result = super.hurt(source, passed);
        if (result && !level().isClientSide && !transformed && isAlive() && getHealth() < getMaxHealth() / 2.0f) {
            transformed = true;
            ShinobiAnims.play(this, "transform");
            ((ServerLevel) level()).sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1.0, getZ(), 60, 0.5, 1.0, 0.5, 0.08);
        }
        return result;
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        ShinobiAnims.play(this, "slash");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity dead) {
        ShinobiAnims.play(this, "victory");
        return super.killedEntity(level, dead);
    }

    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Рэйго, мастер теневых клинков"),
            BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);

    public Reigo(EntityType<? extends Reigo> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 180.0).add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.31).add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, true));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        setSprinting(getTarget() != null && distanceTo(getTarget()) > 8.0f);
        bar.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        if (target == null || tickCount % 120 != 0) return;
        Vec3 back = target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(2.0));
        if (level().noCollision(this, getBoundingBox().move(back.subtract(position())))) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.SQUID_INK, getX(), getY() + 1.0, getZ(), 30, 0.4, 0.8, 0.4, 0.02);
            teleportTo(back.x, back.y, back.z);
            ShinobiAnims.play(this, "cast");
        }
        if (getHealth() < getMaxHealth() / 2.0f) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40));
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        bar.addPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bar.removePlayer(p);
    }
}
