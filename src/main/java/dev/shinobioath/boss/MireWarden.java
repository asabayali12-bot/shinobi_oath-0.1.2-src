package dev.shinobioath.boss;

import dev.shinobioath.anim.ShinobiAnims;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import dev.shinobioath.data.PlayerData;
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
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class MireWarden extends Monster implements GeoEntity {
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

    private final ServerBossEvent bar = new ServerBossEvent(Component.literal("Страж Топей"),
            BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_6);

    public MireWarden(EntityType<? extends MireWarden> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 180.0).add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        float hp = getHealth() / getMaxHealth();
        setSprinting(getTarget() != null && distanceTo(getTarget()) > 8.0f);
        bar.setProgress(hp);
        LivingEntity target = getTarget();
        if (target == null || (tickCount % 40 != 0 && tickCount % 120 != 0)) return;
        ServerLevel level = (ServerLevel) level();
        int phase = hp > 0.66f ? 1 : (hp > 0.33f ? 2 : 3);
        if (phase >= 2) ShinobiAnims.play(this, "cast");
        if (phase == 1 && target instanceof ServerPlayer p && PlayerData.get(p).cloak > 0) phase = 2;
        if (phase >= 2 && tickCount % 40 == 0) {
            level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.0, getZ(), 150, 5.0, 1.5, 5.0, 0.01);
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60));
        }
        if (phase == 3 && tickCount % 120 == 0) {
            Vec3 back = target.position().subtract(target.getLookAngle().multiply(2.0, 0.0, 2.0));
            if (level.noCollision(this, getBoundingBox().move(back.subtract(position())))) teleportTo(back.x, back.y, back.z);
        }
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
