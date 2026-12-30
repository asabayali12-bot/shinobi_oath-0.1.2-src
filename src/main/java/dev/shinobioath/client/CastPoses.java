package dev.shinobioath.client;

import dev.shinobioath.ability.AbilityEffects;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Позы рук при использовании умений, без сторонних библиотек. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class CastPoses {
    private static final HumanoidModel.ArmPose[] POSES = new HumanoidModel.ArmPose[6];

    static {
        for (int type = 0; type < 6; type++) {
            int animation = type;
            POSES[type] = HumanoidModel.ArmPose.create("SHINOBI_CAST_" + type, false,
                    (model, entity, arm) -> pose(animation, progress(entity.getId()), arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm,
                            arm == HumanoidArm.RIGHT ? 1.0f : -1.0f));
        }
    }

    private static float progress(int id) {
        int[] state = ClientState.animations.get(id);
        return state == null ? 1.0f : Mth.clamp((ClientState.ticks - state[1]) / (float) ClientState.ANIMATION_TICKS, 0.0f, 1.0f);
    }

    /** side: 1 — правая рука, -1 — левая. */
    private static void pose(int animation, float t, ModelPart arm, float side) {
        float in = Mth.sin(Math.min(1.0f, t * 3.0f) * Mth.HALF_PI);
        float out = t < 0.75f ? 1.0f : (1.0f - t) * 4.0f;
        // концентрация держится ровно, без начала и конца
        float power = animation == AbilityEffects.CONCENTRATE ? 1.0f : in * out;
        float x, y, z = 0.0f;
        switch (animation) {
            case AbilityEffects.RAISE -> { x = -2.9f; y = 0.0f; z = side * 0.35f; }
            case AbilityEffects.SLAM -> { x = t < 0.4f ? -2.8f : -0.5f; y = 0.0f; z = side * 0.15f; }
            case AbilityEffects.GUARD -> { x = -1.25f; y = -side * 0.75f; }
            case AbilityEffects.CONCENTRATE -> { x = -0.95f; y = -side * 0.8f; }
            case AbilityEffects.TRANSFORM -> { x = -0.35f; y = 0.0f; z = side * 1.15f; }
            default -> { x = -1.57f; y = -side * 0.12f; }
        }
        arm.xRot = Mth.lerp(power, arm.xRot, x);
        arm.yRot = Mth.lerp(power, arm.yRot, y);
        arm.zRot = Mth.lerp(power, arm.zRot, z);
    }

    @SubscribeEvent
    public static void render(RenderPlayerEvent.Pre e) {
        Player player = e.getEntity();
        int[] state = ClientState.animations.get(player.getId());
        if (state == null || state[0] >= POSES.length) return;
        if (ClientState.ticks - state[1] >= ClientState.ANIMATION_TICKS) {
            ClientState.animations.remove(player.getId());
            return;
        }
        var model = e.getRenderer().getModel();
        model.rightArmPose = POSES[state[0]];
        // бросок вперёд делается одной рукой, остальные позы двумя
        if (state[0] != AbilityEffects.THRUST) model.leftArmPose = POSES[state[0]];
    }
}
