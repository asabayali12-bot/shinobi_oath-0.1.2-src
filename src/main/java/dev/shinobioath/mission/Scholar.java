package dev.shinobioath.mission;

import dev.shinobioath.anim.ShinobiAnims;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Учёный, которого нужно проводить: идёт за ближайшим игроком, не гибнет по дороге. */
public class Scholar extends PathfinderMob implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { ShinobiAnims.register(this, controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    public Scholar(EntityType<? extends Scholar> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomName(Component.literal("Учёный"));
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.32);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0f));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 10 != 0) return;
        Player player = level().getNearestPlayer(this, 128.0);
        if (player == null) return;
        setSprinting(distanceTo(player) > 9.0f);
        double distance = distanceTo(player);
        // отставший учёный догоняет сразу, чтобы миссия не зависала
        if (distance > 20.0 && player.onGround()) teleportTo(player.getX(), player.getY(), player.getZ());
        else if (distance > 3.0) getNavigation().moveTo(player, 1.0);
        else getNavigation().stop();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }
}
