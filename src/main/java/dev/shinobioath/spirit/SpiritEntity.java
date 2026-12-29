package dev.shinobioath.spirit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public class SpiritEntity extends Monster {
    private Spirit kind = Spirit.DUNE_TORTOISE;
    private final ServerBossEvent bar;

    public SpiritEntity(EntityType<? extends SpiritEntity> type, Level level) {
        super(type, level);
        this.bar = new ServerBossEvent(Component.literal(kind.title), kind.color, BossEvent.BossBarOverlay.NOTCHED_10);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 300.0).add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28).add(Attributes.FOLLOW_RANGE, 48.0);
    }

    public Spirit kind() { return kind; }

    public void setKind(Spirit kind) {
        this.kind = kind;
        bar.setName(Component.literal(kind.title));
        bar.setColor(kind.color);
        setCustomName(Component.literal(kind.title));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        bar.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        if (tickCount % 100 == 0 && target != null && distanceTo(target) <= 16.0f && hasLineOfSight(target)) {
            target.hurt(damageSources().mobAttack(this), 3.0f + kind.rank() * 0.5f);
            ((ServerLevel) level()).sendParticles(kind.particle, target.getX(), target.getY() + 1.0, target.getZ(), 40, 0.5, 0.8, 0.5, 0.05);
        }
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
    public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("Spirit", kind.rank());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Spirit")) setKind(Spirit.byRank(t.getInt("Spirit")));
    }
}
