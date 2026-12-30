package dev.shinobioath.form;

import dev.shinobioath.beast.BeastKind;
import dev.shinobioath.beast.BeastService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Большое тело гигантской формы. Следует за владельцем, ударить его нельзя, в мире не сохраняется. */
public class FormAvatar extends Entity implements GeoEntity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(FormAvatar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> FORM = SynchedEntityData.defineId(FormAvatar.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BEAST = SynchedEntityData.defineId(FormAvatar.class, EntityDataSerializers.INT);
    private static final RawAnimation APPEAR = RawAnimation.begin().thenPlay("animation.avatar.appear");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("animation.avatar.idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("animation.avatar.walk");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ServerPlayer owner;
    private boolean moving;

    public FormAvatar(EntityType<? extends FormAvatar> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    public void bind(ServerPlayer p, Form form) {
        owner = p;
        entityData.set(OWNER, p.getId());
        entityData.set(FORM, form.ordinal());
        setPos(p.position());
        setYRot(p.getYRot());
    }

    /** Облик хвостатого вместо формы. */
    public void bindBeast(ServerPlayer p, BeastKind kind) {
        bind(p, Form.BEAST);
        entityData.set(BEAST, kind.ordinal());
    }

    public BeastKind beast() { return BeastKind.of(entityData.get(BEAST)); }

    public Form form() {
        Form form = Form.of(entityData.get(FORM));
        return form == null || !form.giant() ? Form.WARRIOR : form;
    }

    public Entity host() { return level().getEntity(entityData.get(OWNER)); }

    public void strike() { triggerAnim("action", "attack"); }

    @Override
    protected void defineSynchedData() {
        entityData.define(OWNER, -1);
        entityData.define(FORM, Form.WARRIOR.ordinal());
        entityData.define(BEAST, -1);
    }

    @Override
    public void tick() {
        super.tick();
        Entity host = host();
        boolean wanted = owner != null && (beast() == null ? TransformService.active(owner) == form() : BeastService.shaped(owner));
        if (!level().isClientSide && (owner == null || host != owner || !owner.isAlive() || !wanted)) {
            discard();
            return;
        }
        if (host == null) return;
        moving = host.position().subtract(host.xOld, host.yOld, host.zOld).horizontalDistanceSqr() > 0.001;
        setPos(host.position());
        setYRot(host instanceof net.minecraft.world.entity.LivingEntity living ? living.yBodyRot : host.getYRot());
    }

    /** Позиция задаётся владельцем, пакеты сервера не нужны. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {}

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) { return false; }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket() {
        return net.minecraftforge.network.NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "move", 5, state -> state.setAndContinue(
                tickCount < 16 ? APPEAR : moving ? WALK : IDLE)));
        controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
                .triggerableAnim("attack", RawAnimation.begin().thenPlay("animation.avatar.attack")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}
