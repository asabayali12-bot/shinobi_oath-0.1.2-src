package dev.shinobioath.raid;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Помощник босса. Исчезает вместе с хозяином, добычи не даёт. */
public class RaidMinion extends Monster implements GeoEntity {
    /** Вид помощника: модель, здоровье, урон, скорость. */
    public enum Type {
        SOLDIER("minion_soldier", "Воин старой войны", 24, 4, 0.29),
        CENTIPEDE("minion_centipede", "Многоножка", 16, 3, 0.33),
        BONE("minion_bone", "Костяной слуга", 22, 4, 0.27),
        SPAWN("minion_spawn", "Порождение", 28, 5, 0.27),
        ILLUSION("boss_moth", "Двойник", 6, 0, 0.0);

        public final String model, title;
        public final int health, damage;
        public final double speed;

        Type(String model, String title, int health, int damage, double speed) {
            this.model = model;
            this.title = title;
            this.health = health;
            this.damage = damage;
            this.speed = speed;
        }
    }

    /** Через сколько тиков уцелевший двойник взрывается. */
    public static final int ILLUSION_TICKS = 160;

    private static final EntityDataAccessor<Integer> TYPE = SynchedEntityData.defineId(RaidMinion.class, EntityDataSerializers.INT);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private RaidBoss owner;
    private float power = 1.0f;

    public RaidMinion(EntityType<? extends RaidMinion> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 48.0);
    }

    public void setup(RaidBoss boss, Type type, float strength) {
        owner = boss;
        power = strength;
        entityData.set(TYPE, type.ordinal());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(type.health);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(type.damage * strength);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(type.speed);
        setHealth(type.health);
        refreshDimensions();
    }

    /** Только вид, без хозяина — для показа модели. */
    public void preview(Type type) {
        entityData.set(TYPE, type.ordinal());
        refreshDimensions();
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (TYPE.equals(key)) refreshDimensions();
        super.onSyncedDataUpdated(key);
    }

    @Override
    public net.minecraft.world.entity.EntityDimensions getDimensions(net.minecraft.world.entity.Pose pose) {
        return switch (type()) {
            case CENTIPEDE -> net.minecraft.world.entity.EntityDimensions.fixed(0.9f, 0.6f);
            case SPAWN -> net.minecraft.world.entity.EntityDimensions.fixed(0.9f, 1.5f);
            default -> super.getDimensions(pose);
        };
    }

    public Type type() { return Type.values()[Math.max(0, Math.min(Type.values().length - 1, entityData.get(TYPE)))]; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(TYPE, 0);
    }

    @Override
    public Component getDisplayName() { return Component.literal(type() == Type.ILLUSION ? BossKind.MOTH.title : type().title); }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, false, false, RaidBoss::isVictim));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (owner == null || !owner.isAlive()) {
            discard();
            return;
        }
        // двойник стоит на месте и взрывается, если его не разбить
        if (type() == Type.ILLUSION && tickCount >= ILLUSION_TICKS) burst();
    }

    private void burst() {
        ServerLevel level = (ServerLevel) level();
        level.sendParticles(ParticleTypes.END_ROD, getX(), getY() + 1, getZ(), 60, 0.3, 0.6, 0.3, 0.3);
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1, getZ(), 6, 1.2, 0.5, 1.2, 0);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(3.0), RaidBoss::isVictim)) {
            e.hurt(damageSources().mobAttack(owner), 8.0f * power);
        }
        discard();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        if (type() == Type.ILLUSION) return false;
        triggerAnim("action", "attack");
        boolean done = super.doHurtTarget(target);
        if (done && type() == Type.CENTIPEDE && target instanceof LivingEntity living) living.addEffect(new MobEffectInstance(MobEffects.POISON, 40, 0));
        return done;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // свои не задевают своих
        if (source.getEntity() instanceof RaidBoss || source.getEntity() instanceof RaidMinion) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 5, state -> state.setAndContinue(state.isMoving()
                ? RawAnimation.begin().thenLoop("animation.avatar.walk") : RawAnimation.begin().thenLoop("animation.avatar.idle"))));
        AnimationController<RaidMinion> action = new AnimationController<>(this, "action", 2, state -> PlayState.STOP);
        action.triggerableAnim("attack", RawAnimation.begin().thenPlay("animation.avatar.attack"));
        action.triggerableAnim("hit", RawAnimation.begin().thenPlay("animation.avatar.hit"));
        controllers.add(action);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected boolean shouldDropLoot() { return false; }
}
