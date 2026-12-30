package dev.shinobioath.summon;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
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

/** Панцирный страж: большой союзник, который прикрывает хозяина и бьёт врагов. */
public class ShellBeast extends PathfinderMob implements GeoEntity, Ally {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.shell.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.shell.walk");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private UUID owner;
    private int life = 1200;

    public ShellBeast(EntityType<? extends ShellBeast> type, Level level) { super(type, level); }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 80.0).add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.MOVEMENT_SPEED, 0.22).add(Attributes.ARMOR, 8.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public void summon(ServerPlayer p, int ticks, float health, float damage) {
        owner = p.getUUID();
        life = ticks;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
        setHealth(health);
        setCustomName(Component.literal("Панцирный страж"));
    }

    @Override
    public ServerPlayer ownerPlayer() {
        return owner != null && level() instanceof ServerLevel s ? s.getServer().getPlayerList().getPlayer(owner) : null;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerPlayer p = ownerPlayer();
        if (--life <= 0 || p == null) {
            discard();
            return;
        }
        if (tickCount % 10 != 0) return;
        var enemies = level().getEntitiesOfClass(Monster.class, getBoundingBox().inflate(14.0), m -> m.isAlive());
        enemies.stream().filter(m -> m.distanceTo(this) < 10.0f).forEach(m -> m.setTarget(this));
        if (getTarget() == null || !getTarget().isAlive()) {
            setTarget(enemies.stream().min((a, b) -> Float.compare(distanceTo(a), distanceTo(b))).orElse(null));
        }
        if (getTarget() == null && distanceTo(p) > 5.0f) getNavigation().moveTo(p, 1.3);
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        triggerAnim("action", "bite");
        return super.doHurtTarget(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player || source.getEntity() instanceof Ally) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 5, state -> state.setAndContinue(state.isMoving() ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
                .triggerableAnim("bite", RawAnimation.begin().thenPlay("animation.shell.bite")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    public boolean shouldBeSaved() { return false; }
}
