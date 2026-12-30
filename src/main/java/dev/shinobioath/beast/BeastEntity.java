package dev.shinobioath.beast;

import dev.shinobioath.Oath;
import dev.shinobioath.jutsu.JutsuEffect;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/** Хвостатый зверь как босс: своя полоса здоровья, предупреждаемые атаки, фазы и особая механика. */
public class BeastEntity extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(BeastEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation APPEAR = RawAnimation.begin().thenPlay("animation.avatar.appear");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.avatar.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.avatar.walk");
    /** Время предупреждения перед атакой и длительность запечатывания, в тиках. */
    public static final int WINDUP = 25, SEAL_TICKS = 100;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.NOTCHED_10);
    private Vec3 lair;
    private UUID hunter;
    private int cooldown = 60, windup, pending, armor, combo, flight, ignored;
    private float burst;
    private boolean revived;
    private String lastDamage = "";
    private ServerPlayer sealer;
    private int sealing;
    private Vec3 sealerStart;

    public BeastEntity(EntityType<? extends BeastEntity> type, Level level) {
        super(type, level);
        xpReward = 100;
        setMaxUpStep(1.5f);
        bar.setVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 300.0).add(Attributes.ATTACK_DAMAGE, 9.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ARMOR, 8.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    public void setup(BeastKind kind, Vec3 home, UUID by) {
        entityData.set(KIND, kind.ordinal());
        lair = home;
        hunter = by;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.health);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(kind.damage);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(kind.speed);
        setHealth(kind.health);
        setCustomName(Component.literal(kind.title));
        if (kind == BeastKind.ASH) armor = 8;
        refreshDimensions();
    }

    public BeastKind kind() {
        BeastKind kind = BeastKind.of(entityData.get(KIND));
        return kind == null ? BeastKind.ASH : kind;
    }

    public UUID hunter() { return hunter; }

    public boolean weakened() { return getHealth() <= getMaxHealth() * 0.25f; }

    public boolean sealing() { return sealer != null; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(KIND, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        if (KIND.equals(key)) refreshDimensions();
        super.onSyncedDataUpdated(key);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.fixed(kind().width, kind().height);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 24.0f));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    /** Начать запечатывание: зверь замирает, шиноби должен устоять рядом. */
    public void startSealing(ServerPlayer p) {
        sealer = p;
        sealing = SEAL_TICKS;
        sealerStart = p.position();
        windup = 0;
        setNoAi(true);
        setNoGravity(false);
        for (int i = 0; i < 4; i++) {
            JutsuEffect.at(p, JutsuEffect.SIGIL, position().add((i % 2 - 0.5) * getBbWidth(), 0.2 + i * 0.3, (i / 2 - 0.5) * getBbWidth()), SEAL_TICKS, 2.0f);
        }
        playSound(SoundEvents.CHAIN_PLACE, 2.0f, 0.5f);
        p.displayClientMessage(Component.literal("Запечатывание… стойте на месте"), true);
    }

    private void stopSealing(String why) {
        if (sealer != null) sealer.displayClientMessage(Component.literal(why), true);
        sealer = null;
        setNoAi(false);
    }

    private void sealingTick(ServerLevel level) {
        ServerPlayer p = sealer;
        if (!p.isAlive() || p.level() != level || p.position().distanceTo(sealerStart) > 3.0 || p.hurtTime > 0) {
            stopSealing("Запечатывание сорвано");
            return;
        }
        Vec3 from = position().add(0, getBbHeight() * 0.5, 0), to = p.position().add(0, 1, 0);
        for (int i = 0; i < 12; i++) {
            Vec3 at = from.lerp(to, (i + (tickCount % 4) / 4.0) / 12.0);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
        if (--sealing > 0) return;
        sealer = null;
        BeastService.sealed(p, this);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || !isAlive()) return;
        bar.setProgress(getHealth() / getMaxHealth());
        bar.setName(Component.literal(kind().title + (weakened() ? " — можно запечатать" : "")));
        if (sealer != null) {
            sealingTick(level);
            return;
        }
        if (isNoAi()) return;
        mechanic(level);
        LivingEntity target = getTarget();
        // ушедший далеко от логова возвращается и восстанавливается
        if (lair != null && position().distanceTo(lair) > 48.0) {
            teleportTo(lair.x, lair.y, lair.z);
            heal(getMaxHealth() * 0.2f);
            setTarget(null);
            windup = 0;
        }
        if (target == null || !target.isAlive()) {
            windup = 0;
            return;
        }
        if (windup > 0) {
            warn(level, target);
            if (--windup == 0) attack(target);
            return;
        }
        if (--cooldown <= 0 && distanceTo(target) < 32.0f) {
            pending = combo++ % 3;
            windup = WINDUP;
            getNavigation().stop();
            triggerAnim("action", "roar");
            playSound(SoundEvents.RAVAGER_ROAR, 1.5f, 0.6f + random.nextFloat() * 0.3f);
        }
    }

    /** Предупреждение: столб частиц над целью и вокруг зверя. */
    private void warn(ServerLevel level, LivingEntity target) {
        var dust = BeastAttacks.dust(kind().color);
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3 + windup * 0.3, r = 1.0 + windup * 0.08;
            level.sendParticles(dust, target.getX() + Math.cos(a) * r, target.getY() + 0.1, target.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0);
            level.sendParticles(dust, getX() + Math.cos(a) * getBbWidth(), getY() + getBbHeight(), getZ() + Math.sin(a) * getBbWidth(), 1, 0, 0, 0, 0);
        }
    }

    private void attack(LivingEntity target) {
        triggerAnim("action", "attack");
        if (pending == 2) {
            orb(target);
        } else {
            BeastAttacks.perform(this, kind(), pending == 1, target, this::enemy, 1.0f);
        }
        boolean angry = getHealth() < getMaxHealth() * 0.5f;
        cooldown = angry ? 45 : 80;
    }

    public boolean enemy(LivingEntity e) {
        return e != this && !(e instanceof BeastEntity) && (e instanceof Player p ? !p.isCreative() && !p.isSpectator() : e == getTarget()
                || !(e instanceof Monster));
    }

    /** Сфера зверя: общий сильный выстрел всех хвостатых. */
    private void orb(LivingEntity target) {
        ServerLevel level = (ServerLevel) level();
        Vec3 from = position().add(0, getBbHeight() * 0.8, 0), to = target.position().add(0, 0.5, 0);
        for (int i = 0; i < 24; i++) {
            Vec3 at = from.lerp(to, i / 24.0);
            level.sendParticles(BeastAttacks.dust(0x281030), at.x, at.y, at.z, 10, 0.35, 0.35, 0.35, 0.0);
            level.sendParticles(BeastAttacks.dust(kind().color), at.x, at.y, at.z, 6, 0.5, 0.5, 0.5, 0.0);
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, to.x, to.y, to.z, 1, 0, 0, 0, 0);
        playSound(SoundEvents.GENERIC_EXPLODE, 2.0f, 0.6f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(4.0), this::enemy)) {
            e.hurt(damageSources().mobAttack(this), kind().damage * 1.4f);
        }
    }

    /** Особая механика каждого зверя, раз в тик. */
    private void mechanic(ServerLevel level) {
        switch (kind()) {
            case ASH -> {
                if (tickCount % 400 == 0 && armor == 0) armor = 8;
                if (armor > 0 && tickCount % 10 == 0) level.sendParticles(BeastAttacks.dust(kind().color), getX(), getY() + 1, getZ(), 12, 1.5, 0.6, 1.5, 0);
            }
            case LAVA -> {
                if (getHealth() < getMaxHealth() * 0.5f && tickCount % 20 == 0) {
                    level.sendParticles(ParticleTypes.FLAME, getX(), getY() + 0.2, getZ(), 60, 3.0, 0.1, 3.0, 0.01);
                    for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.0, 1.0, 4.0), this::enemy)) {
                        e.setSecondsOnFire(3);
                    }
                }
            }
            case GALE -> {
                if (getTarget() != null && tickCount % 300 == 200) flight = 80;
                if (flight > 0) {
                    flight--;
                    setNoGravity(true);
                    double up = lair == null || getY() < lair.y + 6 ? 0.18 : 0.0;
                    setDeltaMovement(getDeltaMovement().x * 0.8, up, getDeltaMovement().z * 0.8);
                    if (flight == 0) setNoGravity(false);
                }
            }
            case VENOM -> {
                if (tickCount % 20 == 0 && !isOnFire() && getHealth() < getMaxHealth()) heal(getMaxHealth() * 0.008f);
            }
            case VOID -> {
                if (getTarget() != null && tickCount % 300 == 100 && getHealth() < getMaxHealth() * 0.66f) spawnShards(level);
            }
            default -> {}
        }
        if (tickCount % 100 == 0) burst = 0;
    }

    private void spawnShards(ServerLevel level) {
        for (int i = 0; i < 3; i++) {
            var vex = EntityType.ENDERMITE.spawn(level, blockPosition().offset(i * 3 - 3, 0, 3), MobSpawnType.MOB_SUMMONED);
            if (vex == null) continue;
            vex.setCustomName(Component.literal("Осколок пустоты"));
            vex.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30.0);
            vex.setHealth(30.0f);
            vex.getPersistentData().putLong(dev.shinobioath.ability.ClanAbility.EXPIRES, level.getGameTime() + 600L);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return super.hurt(source, amount);
        if (sealer != null) return false;
        BeastKind kind = kind();
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING) || source.getEntity() == null && source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) return false;
            // никакой удар не снимает больше восьмой части здоровья
            amount = Math.min(amount, getMaxHealth() * 0.125f);
            if (kind == BeastKind.ASH && armor > 0) {
                armor--;
                amount *= 0.3f;
                if (armor == 0) playSound(SoundEvents.SAND_BREAK, 2.0f, 0.5f);
            }
            if (kind == BeastKind.STORM && source.is(DamageTypeTags.IS_PROJECTILE) && random.nextBoolean()) {
                Vec3 side = Vec3.directionFromRotation(0, getYRot() + (random.nextBoolean() ? 90 : -90));
                setDeltaMovement(side.x * 1.2, 0.3, side.z * 1.2);
                return false;
            }
            if (kind == BeastKind.FROST && source.getDirectEntity() instanceof LivingEntity near) {
                near.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                near.setTicksFrozen(200);
            }
            if (kind == BeastKind.CRYSTAL && source.getEntity() instanceof LivingEntity by && by != this
                    && source.getDirectEntity() == by) {
                by.hurt(damageSources().magic(), Math.min(6.0f, amount * 0.2f));
            }
            if (kind == BeastKind.VOID) {
                if (source.getMsgId().equals(lastDamage)) amount *= 0.6f;
                lastDamage = source.getMsgId();
            }
        }
        if (kind == BeastKind.SUN && !revived && amount >= getHealth()) {
            revived = true;
            setHealth(getMaxHealth() * 0.4f);
            addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000, 1));
            addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 6000, 1));
            ((ServerLevel) level()).sendParticles(ParticleTypes.FLAME, getX(), getY() + 1.5, getZ(), 400, 2.0, 1.5, 2.0, 0.2);
            playSound(SoundEvents.ENDER_DRAGON_GROWL, 2.0f, 0.7f);
            return true;
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && kind == BeastKind.TIDE && (burst += amount) > getMaxHealth() * 0.12f) {
            burst = 0;
            BeastAttacks.perform(this, kind, false, getTarget(), this::enemy, 1.0f);
        }
        return hurt;
    }

    /** Боссы не поддаются сильным замедлениям, слепоте и увяданию. */
    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        if (effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN && effect.getAmplifier() > 1) return false;
        if (effect.getEffect() == MobEffects.LEVITATION || effect.getEffect() == MobEffects.WITHER) return false;
        return super.canBeAffected(effect);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel level) BeastService.defeated(level, this);
    }

    @Override
    public boolean fireImmune() { return kind() == BeastKind.LAVA || kind() == BeastKind.SUN; }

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

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    protected boolean shouldDespawnInPeaceful() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 6, state -> state.setAndContinue(
                tickCount < 16 ? APPEAR : state.isMoving() ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, "action", 3, state -> PlayState.STOP)
                .triggerableAnim("attack", RawAnimation.begin().thenPlay("animation.avatar.attack"))
                .triggerableAnim("roar", RawAnimation.begin().thenPlay("animation.avatar.roar")));
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "attack");
        return super.doHurtTarget(target);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    protected boolean isSunBurnTick() { return false; }
}
