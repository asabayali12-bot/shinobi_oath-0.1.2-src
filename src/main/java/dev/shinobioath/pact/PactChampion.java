package dev.shinobioath.pact;

import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/** Вожак семейства на испытании: враждебное редкое существо, победа над ним открывает призыв. */
public class PactChampion extends Monster implements PactCreature {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(PactChampion.class, EntityDataSerializers.INT);
    private static final RawAnimation APPEAR = RawAnimation.begin().thenPlay("animation.avatar.appear");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.avatar.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.avatar.walk");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.NOTCHED_6);
    private UUID challenger;
    private int skillWait = 60, life = 6000;

    public PactChampion(EntityType<? extends PactChampion> type, Level level) {
        super(type, level);
        setMaxUpStep(1.5f);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 200.0).add(Attributes.ATTACK_DAMAGE, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 40.0).add(Attributes.ARMOR, 6.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.8);
    }

    public void setup(Creature c, UUID by) {
        entityData.set(KIND, c.ordinal());
        challenger = by;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(c.health * 2.0);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(c.damage * 0.8);
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(Math.max(0.26, c.speed));
        setHealth(getMaxHealth());
        setCustomName(Component.literal("Вожак: " + c.title));
        bar.setName(getCustomName());
        refreshDimensions();
    }

    @Override
    public Creature creature() {
        Creature c = Creature.index(entityData.get(KIND));
        return c == null ? Creature.ELDER_TOAD : c;
    }

    public UUID challenger() { return challenger; }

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
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, true));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        bar.setProgress(getHealth() / getMaxHealth());
        if (--life <= 0) {
            discard();
            return;
        }
        LivingEntity target = getTarget();
        if (target != null && --skillWait <= 0) {
            boolean done = PactSkills.perform(this, creature(), target, null, e -> e == getTarget() || e instanceof Player p && !p.isCreative(), 0.7f);
            if (done) triggerAnim("action", "roar");
            skillWait = done ? 140 : 20;
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide || challenger == null) return;
        ServerPlayer p = level().getServer().getPlayerList().getPlayer(challenger);
        if (p != null) PactService.championDefeated(p, creature().pact());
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

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "attack");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected boolean shouldDespawnInPeaceful() { return true; }

    @Override
    protected boolean isSunBurnTick() { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 6, state -> state.setAndContinue(
                tickCount < 16 ? APPEAR : state.isMoving() ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, "action", 3, state -> PlayState.STOP)
                .triggerableAnim("attack", RawAnimation.begin().thenPlay("animation.avatar.attack"))
                .triggerableAnim("roar", RawAnimation.begin().thenPlay("animation.avatar.roar")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
