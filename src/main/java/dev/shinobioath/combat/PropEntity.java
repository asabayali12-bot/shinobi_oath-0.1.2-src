package dev.shinobioath.combat;

import dev.shinobioath.Oath;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Декорации, по которым можно бить: манекен считает урон и не ломается, остальное разлетается.
 * Присесть и ударить пустой рукой — забрать обратно.
 */
public class PropEntity extends Mob implements GeoEntity {
    public enum Kind {
        DUMMY("training_dummy", 20, 0.8f, 1.9f),
        JAR("clay_jar", 4, 0.7f, 0.85f),
        CRATE("wooden_crate", 10, 0.9f, 0.9f),
        PAPER_LANTERN("paper_lantern", 4, 0.6f, 1.7f),
        STONE_LANTERN("stone_lantern", 30, 0.8f, 1.45f);

        public final String id;
        public final int health;
        public final float width, height;

        Kind(String id, int health, float width, float height) {
            this.id = id;
            this.health = health;
            this.width = width;
            this.height = height;
        }
    }

    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(PropEntity.class, EntityDataSerializers.INT);
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.avatar.idle");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private float total;
    private long lastHit;

    public PropEntity(EntityType<? extends PropEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.MOVEMENT_SPEED, 0.0);
    }

    public Kind kind() {
        int i = entityData.get(KIND);
        return i >= 0 && i < Kind.values().length ? Kind.values()[i] : Kind.DUMMY;
    }

    public void setKind(Kind kind) {
        entityData.set(KIND, kind.ordinal());
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(kind.health);
        setHealth(kind.health);
        refreshDimensions();
    }

    /** Урон, набранный манекеном за текущую серию. */
    public float total() { return total; }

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
    public EntityDimensions getDimensions(Pose pose) { return EntityDimensions.fixed(kind().width, kind().height); }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved() || !isAlive()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            discard();
            return true;
        }
        if (source.getDirectEntity() instanceof Player p && p.isShiftKeyDown() && p.getMainHandItem().isEmpty()) {
            if (!p.getAbilities().instabuild) spawnAtLocation(new ItemStack(Oath.prop(kind())));
            level().playSound(null, blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.8f, 1.0f);
            discard();
            return true;
        }
        if (kind() == Kind.DUMMY) {
            if (source.is(DamageTypeTags.IS_FALL)) return false;
            long now = level().getGameTime();
            if (now - lastHit > 60) total = 0;
            lastHit = now;
            total += amount;
            triggerAnim("action", "hit");
            level().playSound(null, blockPosition(), SoundEvents.GRASS_HIT, SoundSource.BLOCKS, 1.0f, 0.8f);
            if (source.getEntity() instanceof Player p) {
                p.displayClientMessage(Component.literal(String.format("Урон: %.1f   за серию: %.1f", amount, total)), true);
            }
            return true;
        }
        triggerAnim("action", "hit");
        return super.hurt(source, amount);
    }

    private Block material() {
        return switch (kind()) {
            case DUMMY -> Blocks.HAY_BLOCK;
            case JAR -> Blocks.TERRACOTTA;
            case CRATE -> Blocks.OAK_PLANKS;
            case PAPER_LANTERN -> Blocks.WHITE_WOOL;
            case STONE_LANTERN -> Blocks.STONE;
        };
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!(level() instanceof ServerLevel level)) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, material().defaultBlockState()),
                getX(), getY() + kind().height / 2, getZ(), 60, kind().width / 3, kind().height / 4, kind().width / 3, 0.15);
        level.playSound(null, blockPosition(), material().defaultBlockState().getSoundType().getBreakSound(), SoundSource.BLOCKS, 1.2f, 1.0f);
        Item loot = switch (kind()) {
            case JAR -> random.nextFloat() < 0.25f ? Oath.CHAKRA_PILL.get() : random.nextFloat() < 0.5f ? Oath.SHURIKEN.get() : null;
            case CRATE -> random.nextBoolean() ? Oath.SHURIKEN.get() : Items.STICK;
            case PAPER_LANTERN -> Items.GLOWSTONE_DUST;
            case STONE_LANTERN -> Items.COBBLESTONE;
            case DUMMY -> null;
        };
        if (loot != null) spawnAtLocation(new ItemStack(loot));
    }

    @Override
    protected void tickDeath() { remove(RemovalReason.KILLED); }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public boolean canBeLeashed(Player player) { return false; }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) { return null; }

    @Override
    protected SoundEvent getDeathSound() { return null; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("prop", kind().ordinal());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(KIND, tag.getInt("prop"));
        refreshDimensions();
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle", 4, state -> state.setAndContinue(IDLE)));
        controllers.add(new AnimationController<>(this, "action", 1, state -> PlayState.STOP)
                .triggerableAnim("hit", RawAnimation.begin().thenPlay("animation.avatar.hit")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
