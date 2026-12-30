package dev.shinobioath.summon;

import dev.shinobioath.Oath;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/** Клон с обликом хозяина. Приманка не бьёт, а отвлекает врагов на себя. */
public class ShadowClone extends PathfinderMob implements Ally {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(ShadowClone.class, EntityDataSerializers.OPTIONAL_UUID);
    private int life = 200;
    private boolean decoy;
    private float blast;

    public ShadowClone(EntityType<? extends ShadowClone> type, Level level) {
        super(type, level);
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0.0f);
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 12.0).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.33).add(Attributes.FOLLOW_RANGE, 24.0);
    }

    public static ShadowClone create(ServerPlayer p, Vec3 at, int life, float damage, boolean decoy, float blast) {
        ShadowClone c = Oath.SHADOW_CLONE.get().create(p.level());
        if (c == null) return null;
        c.entityData.set(OWNER, Optional.of(p.getUUID()));
        c.life = life;
        c.decoy = decoy;
        c.blast = blast;
        c.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(damage);
        c.moveTo(at.x, at.y, at.z, p.getYRot(), 0.0f);
        c.setYHeadRot(p.getYRot());
        for (EquipmentSlot slot : EquipmentSlot.values()) c.setItemSlot(slot, p.getItemBySlot(slot).copy());
        p.level().addFreshEntity(c);
        c.poof();
        return c;
    }

    public UUID owner() { return entityData.get(OWNER).orElse(null); }

    @Override
    public ServerPlayer ownerPlayer() {
        return owner() != null && level() instanceof ServerLevel s ? s.getServer().getPlayerList().getPlayer(owner()) : null;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(OWNER, Optional.empty());
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, true));
    }

    private void poof() {
        if (level() instanceof ServerLevel s) s.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.0, getZ(), 25, 0.3, 0.6, 0.3, 0.03);
    }

    private void vanish() {
        poof();
        if (blast > 0 && ownerPlayer() != null) {
            for (Monster m : level().getEntitiesOfClass(Monster.class, getBoundingBox().inflate(3.0))) m.hurt(damageSources().playerAttack(ownerPlayer()), blast);
            ((ServerLevel) level()).sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 1.0, getZ(), 5, 1.0, 0.5, 1.0, 0);
        }
        discard();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (--life <= 0 || ownerPlayer() == null) {
            vanish();
            return;
        }
        if (tickCount % 10 != 1) return;
        var enemies = level().getEntitiesOfClass(Monster.class, getBoundingBox().inflate(12.0), m -> m.isAlive());
        if (decoy) enemies.forEach(m -> m.setTarget(this));
        else if (getTarget() == null || !getTarget().isAlive()) {
            setTarget(enemies.stream().min((a, b) -> Float.compare(distanceTo(a), distanceTo(b))).orElse(null));
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player || source.getEntity() instanceof Ally) return false;
        return super.hurt(source, amount);
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) vanish();
    }

    @Override
    public boolean shouldBeSaved() { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); }
}
