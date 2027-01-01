package dev.shinobioath.war;

import dev.shinobioath.Oath;
import dev.shinobioath.anim.ShinobiAnims;
import dev.shinobioath.item.ThrownShuriken;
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
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.Comparator;

/** Солдат войны деревень. Живёт только пока идёт сражение, в мире не сохраняется. */
public class WarNinja extends PathfinderMob implements GeoEntity, dev.shinobioath.rank.Uniformed {
    private static final EntityDataAccessor<Integer> FACTION = SynchedEntityData.defineId(WarNinja.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(WarNinja.class, EntityDataSerializers.INT);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private Battle battle;
    private int side;

    public WarNinja(EntityType<? extends WarNinja> type, Level level) {
        super(type, level);
        xpReward = 0;
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 24.0).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 48.0);
    }

    public void setup(Battle battle, int side, int faction, Role role) {
        this.battle = battle;
        this.side = side;
        preview(faction, role);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(role.health);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(role.damage);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(role.speed);
        setHealth(role.health);
        setCustomName(Component.literal(role.title + " · " + Faction.title(faction)).withStyle(s -> s.withColor(Faction.color(faction))));
        setCustomNameVisible(role == Role.JONIN || role == Role.COMMANDER);
    }

    /** Только вид, без сражения — для показа модели. */
    public void preview(int faction, Role role) {
        entityData.set(FACTION, faction);
        entityData.set(ROLE, role.ordinal());
    }

    @Override
    public int faction() { return entityData.get(FACTION); }

    @Override
    public Role role() { return Role.of(entityData.get(ROLE)); }

    public int side() { return side; }

    public Battle battle() { return battle; }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(FACTION, Faction.ROGUES);
        entityData.define(ROLE, 0);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { ShinobiAnims.register(this, controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.1, true));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0f));
    }

    /** Враг ли это существо для солдата. */
    public boolean hostileTo(LivingEntity e) {
        if (battle == null || e == null || !e.isAlive() || e.isSpectator()) return false;
        if (e instanceof WarNinja other) return other.battle == battle && other.side != side;
        if (e instanceof ServerPlayer p) return !p.isCreative() && battle.hostile(side, p);
        return false;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (battle == null || battle.over) {
            discard();
            return;
        }
        LivingEntity target = getTarget();
        if (tickCount % 10 == 0 && (!hostileTo(target) || tickCount % 60 == 0)) {
            target = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(28.0, 10.0, 28.0), this::hostileTo)
                    .stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            setTarget(target);
        }
        setAggressive(target != null);
        if (target == null) {
            // без врага держатся своей точки
            Vec3 rally = battle.rally(side);
            if (tickCount % 20 == 0 && position().distanceToSqr(rally) > 36) {
                getNavigation().moveTo(rally.x + random.nextInt(7) - 3, rally.y, rally.z + random.nextInt(7) - 3, 1.0);
            }
        } else if (role() == Role.SCOUT && tickCount % 30 == 0 && distanceTo(target) > 4 && hasLineOfSight(target)) {
            throwAt(target);
        } else if ((role() == Role.JONIN || role() == Role.COMMANDER) && tickCount % 90 == 0) {
            special(target);
        }
        if (role() == Role.MEDIC && tickCount % 60 == 0) mend();
    }

    private void throwAt(LivingEntity target) {
        ThrownShuriken shuriken = new ThrownShuriken(this, level());
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double dy = target.getY(0.5) - shuriken.getY() + Math.sqrt(dx * dx + dz * dz) * 0.04;
        shuriken.shoot(dx, dy, dz, 1.7f, 2.0f);
        level().addFreshEntity(shuriken);
        triggerAnim("action", "throw");
        playSound(SoundEvents.SNOWBALL_THROW, 0.6f, 1.4f);
    }

    /** Капитан прыгает на цель, маршал бьёт по кругу. */
    private void special(LivingEntity target) {
        ServerLevel level = (ServerLevel) level();
        double distance = distanceTo(target);
        if (role() == Role.COMMANDER && distance < 5) {
            ShinobiAnims.play(this, "cast");
            level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.3, getZ(), 12, 2.0, 0.2, 2.0, 0);
            level.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE, getSoundSource(), 1.0f, 0.9f);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(4.5), this::hostileTo)) {
                e.hurt(damageSources().mobAttack(this), role().damage);
                e.setDeltaMovement(e.getDeltaMovement().add(0, 0.5, 0));
                e.hurtMarked = true;
            }
        } else if (distance > 4 && distance < 14 && onGround()) {
            Vec3 to = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            setDeltaMovement(to.x * 1.1, 0.45, to.z * 1.1);
            ShinobiAnims.play(this, "slash");
        }
    }

    private void mend() {
        for (WarNinja friend : level().getEntitiesOfClass(WarNinja.class, getBoundingBox().inflate(6.0),
                n -> n.battle == battle && n.side == side && n.getHealth() < n.getMaxHealth())) {
            friend.heal(5.0f);
            ((ServerLevel) level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, friend.getX(), friend.getY() + 1.2, friend.getZ(), 6, 0.3, 0.4, 0.3, 0);
            ShinobiAnims.play(this, "cast");
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "slash");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || battle == null || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        Entity attacker = source.getEntity();
        // свои по своим не бьют
        if (attacker instanceof WarNinja other && other.battle == battle && other.side == side) return false;
        if (attacker instanceof ServerPlayer p && !battle.attack(side, p)) return false;
        float passed = ShinobiAnims.defend(this, source, amount);
        if (passed <= 0) return false;
        boolean result = super.hurt(source, passed);
        if (result && attacker instanceof ServerPlayer p) battle.credit(p.getUUID(), 1);
        if (result && attacker instanceof LivingEntity living && hostileTo(living)) setTarget(living);
        return result;
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide && battle != null) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1, getZ(), 30, 0.3, 0.7, 0.3, 0.03);
            if (source.getEntity() instanceof ServerPlayer p) WarService.onSoldierKilled(p, this);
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

    public static WarNinja create(ServerLevel level) { return Oath.WAR_NINJA.get().create(level); }
}
