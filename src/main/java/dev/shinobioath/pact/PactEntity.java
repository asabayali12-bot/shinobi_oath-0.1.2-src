package dev.shinobioath.pact;

import dev.shinobioath.summon.Ally;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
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

import java.util.Comparator;
import java.util.UUID;

/** Призванный союзник: ходит за хозяином, дерётся и сам применяет своё умение. */
public class PactEntity extends PathfinderMob implements PactCreature, Ally {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(PactEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation APPEAR = RawAnimation.begin().thenPlay("animation.avatar.appear");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.avatar.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.avatar.walk");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private UUID owner;
    private int life = 2400, skillWait = 60, petWait, level = 0;
    private boolean stay;

    public PactEntity(EntityType<? extends PactEntity> type, Level world) {
        super(type, world);
        setMaxUpStep(1.2f);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 30.0).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 32.0).add(Attributes.ARMOR, 4.0);
    }

    public void setup(Creature c, ServerPlayer p, int rank, int ticks) {
        entityData.set(KIND, c.ordinal());
        owner = p.getUUID();
        level = rank;
        life = ticks;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(c.health * (1.0 + rank * 0.2));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(c.damage * (1.0 + rank * 0.15));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(c.speed);
        setHealth(getMaxHealth());
        setCustomName(Component.literal(c.title + " · " + (rank + 1)));
        refreshDimensions();
    }

    @Override
    public Creature creature() {
        Creature c = Creature.index(entityData.get(KIND));
        return c == null ? Creature.POND : c;
    }

    public boolean flies() { return creature().pact() == Pact.BIRD; }

    public UUID owner() { return owner; }

    public boolean staying() { return stay; }

    @Override
    public ServerPlayer ownerPlayer() {
        return owner != null && level() instanceof ServerLevel s ? s.getServer().getPlayerList().getPlayer(owner) : null;
    }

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
    public EntityDimensions getDimensions(Pose pose) { return EntityDimensions.fixed(creature().width, creature().height); }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true) {
            @Override
            public boolean canUse() { return !flies() && super.canUse(); }

            @Override
            public boolean canContinueToUse() { return !flies() && super.canContinueToUse(); }
        });
    }

    /** Приказ хозяина: напасть и сразу применить умение. */
    public void order(LivingEntity target) {
        stay = false;
        if (target != null) setTarget(target);
        skillWait = Math.min(skillWait, 5);
    }

    private boolean enemy(LivingEntity e) {
        return e != this && !(e instanceof Player) && !(e instanceof Ally) && (e == getTarget() || e instanceof Monster);
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerPlayer p = ownerPlayer();
        if (--life <= 0 || p == null || p.level() != level()) {
            vanish();
            return;
        }
        if (petWait > 0) petWait--;
        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || target.distanceTo(p) > 32.0f || target instanceof Player || target instanceof Ally)) {
            setTarget(null);
            target = null;
        }
        if (target == null && tickCount % 10 == 0) {
            LivingEntity wanted = p.getLastHurtMob();
            if (wanted == null || !wanted.isAlive() || wanted instanceof Player || wanted instanceof Ally || wanted.distanceTo(p) > 20.0f) {
                wanted = level().getEntitiesOfClass(Monster.class, getBoundingBox().inflate(12.0), m -> m.isAlive()).stream()
                        .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            }
            setTarget(wanted);
            target = wanted;
        }
        if (--skillWait <= 0 && tickCount % 5 == 0) {
            if (PactSkills.perform(this, creature(), target, p, this::enemy, 1.0f + level * 0.15f) && worthIt(p, target)) {
                triggerAnim("action", "roar");
                skillWait = 160;
            } else {
                skillWait = 20;
            }
        }
        if (flies()) fly(p, target);
        else if (target == null) follow(p);
    }

    /** Лечащие и защитные умения не тратят долгую паузу, пока некого лечить и не с кем драться. */
    private boolean worthIt(ServerPlayer p, LivingEntity target) { return target != null || p.getHealth() < p.getMaxHealth(); }

    private void follow(ServerPlayer p) {
        if (stay || tickCount % 10 != 0) return;
        if (distanceTo(p) > 24.0f) teleportTo(p.getX(), p.getY(), p.getZ());
        else if (distanceTo(p) > 4.0f + getBbWidth()) getNavigation().moveTo(p, 1.25);
    }

    /** Птицы летят прямо к цели или держатся над плечом хозяина. */
    private void fly(ServerPlayer p, LivingEntity target) {
        setNoGravity(true);
        getNavigation().stop();
        if (distanceTo(p) > 32.0f) teleportTo(p.getX(), p.getY() + 2.0, p.getZ());
        Vec3 goal = target != null ? target.position().add(0, target.getBbHeight() * 0.7, 0)
                : stay ? position() : p.position().add(1.5, 2.2, 1.5);
        Vec3 way = goal.subtract(position());
        double speed = Math.min(0.55, way.length() * 0.15);
        setDeltaMovement(getDeltaMovement().scale(0.5).add(way.normalize().scale(speed)));
        if (way.horizontalDistanceSqr() > 0.2) {
            setYRot((float) (Math.atan2(way.z, way.x) * 180.0 / Math.PI) - 90.0f);
            yBodyRot = getYRot();
        }
        if (target != null && distanceTo(target) < getBbWidth() + 1.2f && tickCount % 20 == 0) doHurtTarget(target);
    }

    private void vanish() {
        if (level() instanceof ServerLevel s) s.sendParticles(ParticleTypes.POOF, getX(), getY() + getBbHeight() * 0.5, getZ(), 30,
                getBbWidth() * 0.4, getBbHeight() * 0.3, getBbWidth() * 0.4, 0.03);
        discard();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && p.getUUID().equals(owner)) {
            var stack = p.getItemInHand(hand);
            if (p.isShiftKeyDown()) {
                stay = !stay;
                getNavigation().stop();
                p.displayClientMessage(Component.literal(creature().title + (stay ? ": ждёт здесь" : ": идёт за вами")), true);
            } else if (stack.is(creature().pact().food)) {
                if (!p.getAbilities().instabuild) stack.shrink(1);
                heal(getMaxHealth() * 0.4f);
                PactService.addBond(p, creature().pact(), 5);
                ((ServerLevel) level()).sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight(), getZ(), 7, 0.4, 0.3, 0.4, 0.0);
            } else if (stack.isEmpty() && petWait == 0) {
                petWait = 1200;
                PactService.addBond(p, creature().pact(), 2);
                ((ServerLevel) level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, getX(), getY() + getBbHeight(), getZ(), 10, 0.4, 0.3, 0.4, 0.0);
                p.displayClientMessage(Component.literal(creature().title + " доволен"), true);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player || source.getEntity() instanceof Ally) return false;
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && ownerPlayer() != null) PactService.fallen(ownerPlayer(), creature());
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "attack");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 6, state -> state.setAndContinue(
                tickCount < 16 ? APPEAR : state.isMoving() || flies() ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, "action", 3, state -> PlayState.STOP)
                .triggerableAnim("attack", RawAnimation.begin().thenPlay("animation.avatar.attack"))
                .triggerableAnim("roar", RawAnimation.begin().thenPlay("animation.avatar.roar")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
