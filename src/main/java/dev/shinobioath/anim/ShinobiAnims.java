package dev.shinobioath.anim;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;

/** Общий набор анимаций всех шиноби: движение, бой, защита, техники. */
public final class ShinobiAnims {
    /** Удары сильнее этого не блокируются и не уклоняются. */
    public static final float HEAVY_HIT = 20.0f;
    private static final RawAnimation IDLE = loop("idle"), COMBAT = loop("combat"), WALK = loop("walk"),
            RUN = loop("run"), SPRINT = loop("sprint"), JUMP = loop("jump"), FALL = loop("fall");
    private static final String[] ACTIONS = {"slash", "throw", "block", "dodge", "cast", "transform", "victory", "hit"};

    private static RawAnimation loop(String name) { return RawAnimation.begin().thenLoop("animation.shinobi." + name); }

    public static <T extends Mob & GeoEntity> void register(T mob, AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(mob, "move", 5, state -> {
            double rise = mob.getY() - mob.yOld;
            if (!mob.onGround() && !mob.isInWater()) {
                if (rise > 0.03) return state.setAndContinue(JUMP);
                if (rise < -0.08) return state.setAndContinue(FALL);
            }
            if (!state.isMoving()) return state.setAndContinue(mob.isAggressive() ? COMBAT : IDLE);
            return state.setAndContinue(mob.isSprinting() ? SPRINT : mob.isAggressive() ? RUN : WALK);
        }));
        AnimationController<T> action = new AnimationController<>(mob, "action", 2, state -> PlayState.STOP);
        for (String name : ACTIONS) action.triggerableAnim(name, RawAnimation.begin().thenPlay("animation.shinobi." + name));
        controllers.add(action);
    }

    public static void play(GeoEntity mob, String name) { mob.triggerAnim("action", name); }

    /** Уклонение (урона нет) или блок (половина урона). Возвращает урон, который проходит. */
    public static <T extends Mob & GeoEntity> float defend(T mob, DamageSource source, float amount) {
        if (mob.level().isClientSide || source.getEntity() == null || amount > HEAVY_HIT
                || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
        float roll = mob.getRandom().nextFloat();
        if (roll < 0.12f) {
            play(mob, "dodge");
            Vec3 side = Vec3.directionFromRotation(0.0f, mob.getYRot() + (mob.getRandom().nextBoolean() ? 90.0f : -90.0f));
            mob.setDeltaMovement(mob.getDeltaMovement().add(side.scale(0.45)).add(0.0, 0.15, 0.0));
            mob.hurtMarked = true;
            return 0.0f;
        }
        if (roll < 0.32f) {
            play(mob, "block");
            return amount * 0.5f;
        }
        return amount;
    }
}
