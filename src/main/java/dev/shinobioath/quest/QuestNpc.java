package dev.shinobioath.quest;

import dev.shinobioath.Oath;
import dev.shinobioath.anim.ShinobiAnims;
import dev.shinobioath.rank.Uniformed;
import dev.shinobioath.war.Role;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** Житель, дающий побочные задания. Остаётся в мире. */
public class QuestNpc extends PathfinderMob implements GeoEntity, Uniformed {
    private static final EntityDataAccessor<Integer> GIVER = SynchedEntityData.defineId(QuestNpc.class, EntityDataSerializers.INT);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public QuestNpc(EntityType<? extends QuestNpc> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.25);
    }

    public static QuestNpc create(ServerLevel level, Side.Giver giver) {
        QuestNpc npc = Oath.QUEST_NPC.get().create(level);
        if (npc != null) npc.setGiver(giver);
        return npc;
    }

    private void setGiver(Side.Giver giver) {
        entityData.set(GIVER, giver.ordinal());
        setCustomName(Component.literal(giver.title));
        setCustomNameVisible(true);
    }

    public Side.Giver giver() {
        Side.Giver giver = Side.Giver.of(entityData.get(GIVER));
        return giver == null ? Side.Giver.ELDER : giver;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(GIVER, 0);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("giver", entityData.get(GIVER));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(GIVER, tag.getInt("giver"));
    }

    @Override
    public int faction() { return 0; }

    @Override
    public Role role() { return Role.MEDIC; }

    @Override
    public String skin() { return giver().skin; }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { ShinobiAnims.register(this, controllers); }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0f));
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) { return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY); }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer p) {
            ShinobiAnims.play(this, "cast");
            QuestService.visit(p, giver());
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
