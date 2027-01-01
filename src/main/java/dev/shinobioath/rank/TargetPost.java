package dev.shinobioath.rank;

import dev.shinobioath.Oath;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Тренировочный столб с мишенью: не получает урона, а засчитывает попадания своему ученику. */
public class TargetPost extends PathfinderMob implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private UUID owner;
    private BooleanSupplier active;
    private Hit onHit;

    /** ranged — попадание издали (сюрикен, кунай, техника), а не удар рукой. */
    public interface Hit { void accept(TargetPost post, boolean ranged); }

    public TargetPost(EntityType<? extends TargetPost> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    public static TargetPost create(ServerLevel level) { return Oath.TARGET_POST.get().create(level); }

    public void setup(UUID owner, BooleanSupplier active, Hit onHit) {
        this.owner = owner;
        this.active = active;
        this.onHit = onHit;
    }

    @Override
    public void tick() {
        super.tick();
        // оставшийся без хозяина столб убирается сам
        if (!level().isClientSide && active != null && !active.getAsBoolean()) discard();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        if (onHit != null && source.getEntity() instanceof ServerPlayer p && p.getUUID().equals(owner)) {
            ServerLevel level = (ServerLevel) level();
            level.sendParticles(ParticleTypes.CRIT, getX(), getY() + 1.2, getZ(), 8, 0.2, 0.2, 0.2, 0.1);
            level.playSound(null, blockPosition(), SoundEvents.ARROW_HIT_PLAYER, getSoundSource(), 0.6f, 1.2f);
            onHit.accept(this, source.getDirectEntity() != p);
        }
        return false;
    }

    @Override
    public boolean isPushable() { return false; }

    @Override
    public void push(double x, double y, double z) {}

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
