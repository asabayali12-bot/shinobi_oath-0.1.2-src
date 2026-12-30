package dev.shinobioath.companion;

import dev.shinobioath.Oath;
import dev.shinobioath.summon.Ally;
import dev.shinobioath.anim.ShinobiAnims;
import dev.shinobioath.item.ThrownShuriken;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.UUID;

/** Напарник-шиноби: следует за хозяином, дерётся, бросает сюрикены и растёт в уровне. */
public class Companion extends PathfinderMob implements GeoEntity, Ally {
    private static final EntityDataAccessor<Integer> LEVEL = SynchedEntityData.defineId(Companion.class, EntityDataSerializers.INT);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private UUID owner;

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(LEVEL, 1);
    }

    /** Уровень, видимый клиенту: от него зависит, что надето на модели. */
    public int visibleLevel() { return entityData.get(LEVEL); }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { ShinobiAnims.register(this, controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "slash");
        return super.doHurtTarget(target);
    }

    public Companion(EntityType<? extends Companion> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0.0f);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.32).add(Attributes.FOLLOW_RANGE, 32.0);
    }

    /** Кому засчитать победу: удар напарника считается ударом хозяина. */
    public static Entity credit(Entity attacker) {
        if (attacker instanceof Ally ally && ally.ownerPlayer() != null) return ally.ownerPlayer();
        return attacker;
    }

    public UUID owner() { return owner; }

    public void setOwner(UUID owner) { this.owner = owner; }

    @Override
    public ServerPlayer ownerPlayer() {
        return owner != null && level() instanceof ServerLevel s ? s.getServer().getPlayerList().getPlayer(owner) : null;
    }

    public void applyLevel(int level, boolean heal) {
        entityData.set(LEVEL, level);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(30.0 + (level - 1) * 4.0);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(3.0 + (level - 1) * 0.5);
        if (heal) setHealth(getMaxHealth());
        setCustomName(Component.literal("Напарник Рэн · ур. " + level));
        setCustomNameVisible(true);
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(level >= 10 ? Oath.CLEAVER.get() : level >= 5 ? Oath.KATANA.get() : Oath.KUNAI.get()));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, true));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0f));
    }

    private static boolean enemy(LivingEntity e) {
        return e != null && e.isAlive() && !(e instanceof Player) && !(e instanceof Companion)
                && !e.getType().getCategory().isFriendly() && e.getType().getCategory() != MobCategory.MISC;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerPlayer player = ownerPlayer();
        if (player == null || player.level() != level()) return;
        // лишний напарник (например из выгруженного чанка) исчезает
        if (tickCount % 20 == 0 && !CompanionService.isCurrent(player, this)) {
            discard();
            return;
        }
        if (tickCount % 10 == 0) choose(player);
        LivingEntity target = getTarget();
        if (target != null && tickCount % 40 == 0 && distanceTo(target) > 5.0f && hasLineOfSight(target)) throwAt(target);
        setSprinting(distanceTo(target != null ? target : player) > 8.0f);
        if (target != null && visibleLevel() >= 5 && tickCount % 200 == 0 && distanceTo(target) < 10.0f && hasLineOfSight(target)) fireBurst(target);
        if (target == null) {
            double distance = distanceTo(player);
            if (distance > 16.0 && player.onGround()) teleportTo(player.getX(), player.getY(), player.getZ());
            else if (distance > 4.0) getNavigation().moveTo(player, 1.2);
            else getNavigation().stop();
            if (tickCount % 40 == 0) heal(1.0f);
        }
    }

    private void choose(ServerPlayer player) {
        LivingEntity target = getTarget();
        if (enemy(target) && distanceTo(player) < 24.0f) return;
        LivingEntity next = enemy(player.getLastHurtByMob()) ? player.getLastHurtByMob()
                : enemy(player.getLastHurtMob()) ? player.getLastHurtMob() : null;
        if (next == null || distanceTo(next) > 24.0f) {
            next = level().getEntitiesOfClass(Monster.class, getBoundingBox().inflate(10.0), m -> m.isAlive() && hasLineOfSight(m))
                    .stream().min((a, b) -> Float.compare(distanceTo(a), distanceTo(b))).orElse(null);
        }
        setTarget(next);
    }

    /** Техника напарника с 5 уровня: огненная волна по цели. */
    private void fireBurst(LivingEntity target) {
        ShinobiAnims.play(this, "cast");
        ServerLevel level = (ServerLevel) level();
        Vec3 from = getEyePosition(), step = target.getEyePosition().subtract(from).scale(0.1);
        for (int i = 1; i <= 10; i++) {
            Vec3 at = from.add(step.scale(i));
            level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0.01);
        }
        playSound(SoundEvents.FIRECHARGE_USE, 0.8f, 1.0f);
        if (target.hurt(damageSources().mobAttack(this), 4.0f + visibleLevel() / 2.0f)) target.setSecondsOnFire(3);
    }

    @Override
    public boolean killedEntity(ServerLevel level, LivingEntity dead) {
        ShinobiAnims.play(this, "victory");
        return super.killedEntity(level, dead);
    }

    private void throwAt(LivingEntity target) {
        ThrownShuriken shuriken = new ThrownShuriken(this, level());
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        double dy = target.getY(0.5) - shuriken.getY() + Math.sqrt(dx * dx + dz * dz) * 0.04;
        shuriken.shoot(dx, dy, dz, 1.8f, 1.0f);
        level().addFreshEntity(shuriken);
        triggerAnim("action", "throw");
        playSound(SoundEvents.SNOWBALL_THROW, 0.6f, 1.4f);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // игроки и их техники не ранят напарников
        if (source.getEntity() instanceof Player || source.getEntity() instanceof Companion) return false;
        float passed = ShinobiAnims.defend(this, source, amount);
        return passed > 0.0f && super.hurt(source, passed);
    }

    @Override
    public void die(DamageSource source) {
        ServerPlayer player = ownerPlayer();
        if (player != null) CompanionService.onDeath(player, this);
        if (level() instanceof ServerLevel s) s.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1.0, getZ(), 40, 0.4, 0.8, 0.4, 0.05);
        super.die(source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("Owner", owner);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) owner = tag.getUUID("Owner");
    }
}
