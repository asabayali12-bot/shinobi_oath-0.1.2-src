package dev.shinobioath.rank;

import dev.shinobioath.Oath;
import dev.shinobioath.anim.ShinobiAnims;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.item.ThrownShuriken;
import dev.shinobioath.quest.ChallengeService;
import dev.shinobioath.quest.QuestService;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.Role;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Противник, часовой или подопечный на испытаниях и в миссиях. Не сохраняется. */
public class ExamNinja extends PathfinderMob implements GeoEntity, Uniformed {
    /** ACTOR — участник кат-сцены, FOLLOWER — идёт за хозяином, ALLY — сражается на его стороне. */
    public enum Mode { FIGHTER, STUDENT, SENTRY, ACTOR, FOLLOWER, ALLY }

    /** Сила по ступени 0–6: здоровье, урон, скорость. */
    private static final int[] HEALTH = {20, 26, 44, 60, 90, 100, 160}, DAMAGE = {3, 4, 5, 6, 8, 8, 10};
    private static final double[] SPEED = {0.28, 0.29, 0.30, 0.31, 0.32, 0.34, 0.33};

    private static final EntityDataAccessor<Integer> LOOK_FACTION = SynchedEntityData.defineId(ExamNinja.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LOOK_ROLE = SynchedEntityData.defineId(ExamNinja.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> SKIN = SynchedEntityData.defineId(ExamNinja.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(ExamNinja.class, EntityDataSerializers.FLOAT);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    private Mode mode = Mode.FIGHTER;
    private int tier, burst = -1;
    private UUID owner;
    private LivingEntity prey;
    private BooleanSupplier active;
    private final List<Vec3> route = new ArrayList<>();
    private int leg;

    public ExamNinja(EntityType<? extends ExamNinja> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 24.0).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 48.0);
    }

    public static ExamNinja create(ServerLevel level) { return Oath.EXAM_NINJA.get().create(level); }

    /** active отвечает, нужен ли ещё этот боец; как только нет — он исчезает. */
    public void setup(Mode mode, int tier, UUID owner, double healthScale, BooleanSupplier active, String name) {
        this.mode = mode;
        this.tier = Math.max(0, Math.min(HEALTH.length - 1, tier));
        this.owner = owner;
        this.active = active;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH[this.tier] * healthScale);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(DAMAGE[this.tier]);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(mode == Mode.SENTRY ? 0.2 : SPEED[this.tier]);
        setHealth(getMaxHealth());
        setCustomName(Component.literal(name));
        setCustomNameVisible(mode != Mode.SENTRY && mode != Mode.ACTOR);
    }

    /** Свой облик героя сюжета и его рост. */
    public void story(String skin, float size) {
        entityData.set(SKIN, skin);
        entityData.set(SIZE, size);
    }

    @Override
    public String skin() { return entityData.get(SKIN); }

    @Override
    public float size() { return entityData.get(SIZE); }

    /** Только вид. */
    public void preview(int faction, Role role) {
        entityData.set(LOOK_FACTION, faction);
        entityData.set(LOOK_ROLE, role.ordinal());
    }

    @Override
    public int faction() { return entityData.get(LOOK_FACTION); }

    @Override
    public Role role() { return Role.of(entityData.get(LOOK_ROLE)); }

    public Mode mode() { return mode; }

    public int tier() { return tier; }

    public UUID owner() { return owner; }

    public void setPrey(LivingEntity prey) { this.prey = prey; }

    public void patrol(List<Vec3> points) {
        route.clear();
        route.addAll(points);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LOOK_FACTION, Faction.ROGUES);
        entityData.define(LOOK_ROLE, 0);
        entityData.define(SKIN, "");
        entityData.define(SIZE, 1.0f);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { ShinobiAnims.register(this, controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0f) {
            @Override
            public boolean canUse() { return mode != Mode.SENTRY && mode != Mode.ACTOR && super.canUse(); }
        });
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (active == null || !active.getAsBoolean()) {
            discard();
            return;
        }
        if (mode == Mode.SENTRY) {
            sentry();
            return;
        }
        if (mode == Mode.STUDENT || mode == Mode.ACTOR) return;
        if (mode == Mode.FOLLOWER) {
            follow();
            return;
        }
        if (mode == Mode.ALLY) ally();
        LivingEntity target = prey != null && prey.isAlive() && !(prey instanceof Player pl && (pl.isCreative() || pl.isSpectator())) ? prey : null;
        setTarget(target);
        setAggressive(target != null);
        if (target == null) return;
        if (burst >= 0) {
            telegraph();
        } else if (tier >= 2 && tickCount % (tier >= 4 ? 40 : 60) == 0 && distanceTo(target) > 4 && hasLineOfSight(target)) {
            throwAt(target);
        } else if (tier >= 6 && tickCount % 130 == 0 || tier == 4 && tickCount % 160 == 0) {
            // круг под ногами виден заранее
            burst = 30;
            getNavigation().stop();
            ShinobiAnims.play(this, "cast");
        } else if (tier >= 5 && tickCount % 110 == 0 && distanceTo(target) > 3) {
            behind(target);
        } else if (tier >= 3 && tickCount % 90 == 0) {
            leap(target);
        }
    }

    private Player leader() { return owner == null ? null : level().getPlayerByUUID(owner); }

    private void follow() {
        Player leader = leader();
        if (leader == null || tickCount % 10 != 0) return;
        double distance = distanceTo(leader);
        setSprinting(distance > 9);
        // отставший догоняет сразу, чтобы задание не зависало
        if (distance > 22 && leader.onGround()) teleportTo(leader.getX(), leader.getY(), leader.getZ());
        else if (distance > 3) getNavigation().moveTo(leader, 1.15);
        else getNavigation().stop();
    }

    /** Союзник бьёт ближайшего врага своего друга, а без врагов идёт следом. */
    private void ally() {
        if (tickCount % 10 != 0) return;
        if (prey == null || !prey.isAlive()) {
            prey = level().getEntitiesOfClass(ExamNinja.class, getBoundingBox().inflate(24.0),
                            n -> n.mode == Mode.FIGHTER && n.isAlive() && n.owner != null && n.owner.equals(owner))
                    .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        }
        if (prey == null) follow();
    }

    private void sentry() {
        if (route.size() < 2) return;
        Vec3 to = route.get(leg % route.size());
        if (position().distanceToSqr(to) < 2.5) leg++;
        else if (tickCount % 10 == 0 && getNavigation().isDone()) getNavigation().moveTo(to.x, to.y, to.z, 1.0);
        // конус взгляда нарисован на земле
        if (tickCount % 8 == 0) {
            DustParticleOptions dust = new DustParticleOptions(new Vector3f(1.0f, 0.25f, 0.2f), 1.0f);
            double facing = Math.toRadians(yHeadRot);
            for (int side = -1; side <= 1; side++) for (int r = 2; r <= 10; r += 2) {
                double a = facing + side * Math.toRadians(55);
                ((ServerLevel) level()).sendParticles(dust, getX() - Math.sin(a) * r, getY() + 0.15, getZ() + Math.cos(a) * r, 1, 0, 0, 0, 0);
            }
        }
    }

    /** Видит ли часовой игрока: спереди и не за укрытием, а вплотную — со всех сторон. */
    public boolean sees(ServerPlayer p) {
        double distance = distanceTo(p);
        double range = p.isCrouching() || p.hasEffect(MobEffects.INVISIBILITY) ? 5.0 : 10.0;
        if (distance < (p.isCrouching() ? 1.5 : 2.5)) return true;
        if (distance > range || !hasLineOfSight(p)) return false;
        Vec3 look = Vec3.directionFromRotation(0, yHeadRot);
        Vec3 to = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        return look.dot(to) > 0.55;
    }

    private void throwAt(LivingEntity target) {
        ThrownShuriken shuriken = new ThrownShuriken(this, level());
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double dy = target.getY(0.5) - shuriken.getY() + Math.sqrt(dx * dx + dz * dz) * 0.04;
        shuriken.shoot(dx, dy, dz, 1.6f, 3.0f);
        level().addFreshEntity(shuriken);
        triggerAnim("action", "throw");
        playSound(SoundEvents.SNOWBALL_THROW, 0.6f, 1.4f);
    }

    private void leap(LivingEntity target) {
        double distance = distanceTo(target);
        if (distance < 4 || distance > 14 || !onGround()) return;
        Vec3 to = target.position().subtract(position()).multiply(1, 0, 1).normalize();
        setDeltaMovement(to.x * 1.1, 0.45, to.z * 1.1);
        ShinobiAnims.play(this, "slash");
    }

    private void behind(LivingEntity target) {
        ServerLevel level = (ServerLevel) level();
        Vec3 back = target.position().subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(1.6));
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1, getZ(), 20, 0.3, 0.6, 0.3, 0.02);
        if (level.noCollision(this, getBoundingBox().move(back.subtract(position())))) teleportTo(back.x, back.y, back.z);
        level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1, getZ(), 20, 0.3, 0.6, 0.3, 0.02);
        playSound(SoundEvents.ENDERMAN_TELEPORT, 0.7f, 1.6f);
    }

    private void telegraph() {
        ServerLevel level = (ServerLevel) level();
        getNavigation().stop();
        if (burst % 5 == 0) {
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12;
                level.sendParticles(ParticleTypes.FLAME, getX() + Math.cos(a) * 4, getY() + 0.2, getZ() + Math.sin(a) * 4, 1, 0, 0, 0, 0);
            }
        }
        if (burst-- > 0) return;
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 12, 2.0, 0.2, 2.0, 0);
        level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE, getSoundSource(), 1.0f, 0.9f);
        if (prey != null && prey.distanceTo(this) <= 4.5 && prey.hurt(damageSources().mobAttack(this), DAMAGE[tier])) {
            prey.setDeltaMovement(prey.getDeltaMovement().add(0, 0.5, 0));
            prey.hurtMarked = true;
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "slash");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        Entity attacker = source.getEntity();
        // часовых не убивают — их обходят
        if (mode == Mode.SENTRY) {
            if (active != null && attacker instanceof ServerPlayer p && p.getUUID().equals(owner)) ExamService.spotted(p);
            return false;
        }
        if (mode == Mode.ACTOR) return false;
        if (mode == Mode.STUDENT || mode == Mode.FOLLOWER || mode == Mode.ALLY) {
            // подопечного ранят только враги
            return attacker instanceof ExamNinja enemy && enemy.mode == Mode.FIGHTER && super.hurt(source, amount);
        }
        if (attacker instanceof ExamNinja other && other.mode != Mode.ALLY) return false;
        // напарник на экзаменах и состязаниях не помогает
        if (attacker instanceof Companion && (ExamService.testing(owner) || ChallengeService.busy(owner))) return false;
        float passed = ShinobiAnims.defend(this, source, amount);
        return passed > 0 && super.hurt(source, passed);
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1, getZ(), 30, 0.3, 0.7, 0.3, 0.03);
            ContractService.onKill(this);
            QuestService.onKill(this);
        }
        super.die(source);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected boolean shouldDropLoot() { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }
}
