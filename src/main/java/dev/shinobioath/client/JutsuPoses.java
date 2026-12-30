package dev.shinobioath.client;

import com.mojang.math.Axis;
import dev.shinobioath.jutsu.Technique;
import dev.shinobioath.net.Net;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/** Своя поза всего тела на каждую технику библиотеки. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class JutsuPoses {
    /** {время, правая рука xyz, левая рука xyz, поворот тела, наклон, подъём}. */
    private static final float[][][] FRAMES = {
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -0.5f, -0.2f, 0.9f, -0.9f, 0.5f, 0.0f, -35.0f, 8.0f, 0.0f}, {0.55f, -0.3f, -0.3f, 1.0f, -1.0f, 0.6f, 0.0f, -45.0f, 12.0f, 0.0f}, {0.72f, -1.6f, 0.1f, 0.0f, 0.4f, 0.0f, -0.5f, 30.0f, 22.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.25f, 0.3f, 0.0f, 0.5f, -0.6f, 0.6f, 0.0f, 0.0f, 28.0f, -0.15f}, {0.5f, 0.9f, 0.0f, 0.4f, -0.4f, 0.4f, 0.0f, 0.0f, 35.0f, -0.2f}, {0.7f, -1.7f, 0.15f, 0.0f, 0.8f, 0.0f, -0.4f, 0.0f, 30.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.2f, -1.0f, -0.7f, 0.0f, -1.0f, 0.7f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.55f, -1.5f, -0.8f, 0.0f, -0.8f, 0.8f, 0.0f, 0.0f, 6.0f, 0.0f}, {0.75f, -1.2f, -0.7f, 0.0f, -1.2f, 0.7f, 0.0f, 0.0f, -6.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.25f, -1.5f, -0.6f, 0.0f, -1.5f, 0.6f, 0.0f, 0.0f, -18.0f, 0.0f}, {0.45f, -1.5f, -0.6f, 0.0f, -1.5f, 0.6f, 0.0f, 0.0f, -24.0f, 0.0f}, {0.65f, -1.9f, -0.5f, 0.0f, -1.9f, 0.5f, 0.0f, 0.0f, 22.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -0.4f, 0.0f, 1.2f, -0.4f, 0.0f, -1.2f, 0.0f, 0.0f, 0.05f}, {0.55f, -2.7f, 0.0f, 0.4f, -2.7f, 0.0f, -0.4f, 0.0f, -12.0f, 0.12f}, {0.75f, -1.6f, -0.2f, 0.0f, -1.6f, 0.2f, 0.0f, 0.0f, 16.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -1.4f, -1.1f, 0.0f, 0.2f, 0.0f, -0.2f, -40.0f, 0.0f, 0.0f}, {0.65f, -1.5f, 0.9f, 0.0f, 0.4f, 0.0f, -0.5f, 45.0f, 0.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -2.6f, 0.0f, 0.2f, -2.6f, 0.0f, -0.2f, 0.0f, -10.0f, 0.1f}, {0.55f, -0.2f, -0.2f, 0.0f, -0.2f, 0.2f, 0.0f, 0.0f, 45.0f, -0.45f}, {0.8f, -0.2f, -0.2f, 0.0f, -0.2f, 0.2f, 0.0f, 0.0f, 45.0f, -0.45f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.4f, -3.1f, 0.0f, 0.1f, -0.7f, 0.6f, 0.0f, 0.0f, -8.0f, 0.1f}, {0.6f, -3.1f, 0.0f, 0.1f, -0.7f, 0.6f, 0.0f, 0.0f, -10.0f, 0.1f}, {0.75f, -1.0f, 0.0f, 0.0f, 0.3f, 0.0f, -0.3f, 0.0f, 24.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.25f, -1.2f, -0.8f, 0.0f, -1.2f, 0.8f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.5f, -2.8f, 0.0f, 0.3f, -2.8f, 0.0f, -0.3f, 0.0f, 0.0f, 0.2f}, {0.7f, 0.1f, 0.0f, 0.2f, 0.1f, 0.0f, -0.2f, 0.0f, 50.0f, -0.55f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -1.0f, -0.8f, 0.0f, -1.0f, 0.8f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.6f, -0.9f, 0.0f, 1.5f, -0.9f, 0.0f, -1.5f, 140.0f, 0.0f, 0.0f}, {0.85f, -0.9f, 0.0f, 1.5f, -0.9f, 0.0f, -1.5f, 320.0f, 0.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 360.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.25f, -1.7f, -0.3f, 0.0f, -0.9f, 0.8f, 0.0f, 10.0f, 0.0f, 0.0f}, {0.5f, -1.9f, 0.2f, 0.3f, -1.4f, 0.5f, 0.0f, -12.0f, 0.0f, 0.0f}, {0.75f, -1.6f, -0.4f, 0.0f, -1.9f, -0.2f, -0.3f, 12.0f, 0.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -1.3f, -0.9f, 0.0f, -1.3f, 0.9f, 0.0f, 0.0f, 0.0f, -0.1f}, {0.65f, 0.6f, 0.0f, 0.8f, 0.6f, 0.0f, -0.8f, 180.0f, -10.0f, 0.15f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 360.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.14f, -1.6f, 0.0f, 0.0f, 0.4f, 0.0f, 0.0f, 25.0f, 10.0f, 0.0f}, {0.28f, 0.4f, 0.0f, 0.0f, -1.6f, 0.0f, 0.0f, -25.0f, 10.0f, 0.0f}, {0.42f, -1.6f, 0.0f, 0.0f, 0.4f, 0.0f, 0.0f, 25.0f, 12.0f, 0.0f}, {0.56f, 0.4f, 0.0f, 0.0f, -1.6f, 0.0f, 0.0f, -25.0f, 12.0f, 0.0f}, {0.72f, 0.8f, 0.0f, 0.3f, -0.8f, 0.5f, 0.0f, -60.0f, 4.0f, 0.0f}, {0.86f, -1.8f, 0.2f, 0.0f, 0.6f, 0.0f, -0.4f, 40.0f, 20.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, 0.9f, 0.0f, 0.5f, 0.9f, 0.0f, -0.5f, 0.0f, 75.0f, -0.5f}, {0.7f, 0.9f, 0.0f, 0.5f, 0.9f, 0.0f, -0.5f, 0.0f, 75.0f, -0.55f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.15f, -1.5f, -0.9f, 0.0f, -1.1f, 0.3f, -0.2f, -30.0f, 6.0f, -0.1f}, {0.85f, -1.5f, -0.9f, 0.0f, -1.1f, 0.3f, -0.2f, -30.0f, 6.0f, -0.1f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.2f, 0.9f, 0.0f, 0.3f, 0.9f, 0.0f, -0.3f, 0.0f, 30.0f, -0.35f}, {0.45f, -3.0f, 0.0f, 0.2f, 0.4f, 0.0f, -0.9f, 200.0f, -20.0f, 0.2f}, {0.65f, -3.1f, 0.0f, 0.1f, -3.1f, 0.0f, -0.1f, 360.0f, -25.0f, 0.25f}, {0.8f, -0.4f, 0.0f, 0.1f, -0.4f, 0.0f, -0.1f, 360.0f, 35.0f, 0.0f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 360.0f, 0.0f, 0.0f}},
        {{0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}, {0.3f, -0.2f, 0.0f, 1.3f, -0.2f, 0.0f, -1.3f, 0.0f, -15.0f, 0.0f}, {0.55f, -1.4f, -1.0f, 0.0f, -1.4f, 1.0f, 0.0f, 0.0f, 14.0f, -0.2f}, {0.8f, 0.2f, 0.0f, 0.9f, 0.2f, 0.0f, -0.9f, 0.0f, -8.0f, -0.1f}, {1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}}
    };
    private static final Set<Integer> PUSHED = new HashSet<>();
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SHINOBI_JUTSU", false,
            (model, entity, arm) -> arm(entity.getId(), arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm, arm == HumanoidArm.RIGHT ? 1 : 4));

    /** Текущий кадр или null, если техника не играется. */
    private static float[] frame(int entity, float partialTick) {
        int[] state = ClientState.animations.get(entity);
        if (state == null || state[0] < Net.JUTSU_ANIMATION) return null;
        int index = state[0] - Net.JUTSU_ANIMATION;
        float t = (ClientState.ticks - state[1] + partialTick) / Technique.values()[index].animationTicks;
        if (t >= 1.0f) return null;
        float[][] frames = FRAMES[index];
        for (int i = 1; i < frames.length; i++) {
            if (t > frames[i][0]) continue;
            float[] a = frames[i - 1], b = frames[i], out = new float[a.length];
            float part = Mth.clamp((t - a[0]) / (b[0] - a[0]), 0.0f, 1.0f);
            float smooth = part * part * (3 - 2 * part);
            for (int j = 1; j < a.length; j++) out[j] = Mth.lerp(smooth, a[j], b[j]);
            return out;
        }
        return null;
    }

    private static void arm(int entity, ModelPart arm, int offset) {
        float[] f = frame(entity, 0.0f);
        if (f == null) return;
        arm.xRot = f[offset];
        arm.yRot = f[offset + 1];
        arm.zRot = f[offset + 2];
    }

    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre e) {
        float[] f = frame(e.getEntity().getId(), e.getPartialTick());
        if (f == null) return;
        var model = e.getRenderer().getModel();
        model.rightArmPose = POSE;
        model.leftArmPose = POSE;
        var pose = e.getPoseStack();
        pose.pushPose();
        float yaw = Mth.rotLerp(e.getPartialTick(), e.getEntity().yBodyRotO, e.getEntity().yBodyRot);
        pose.translate(0, 0.9 + f[9], 0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.YP.rotationDegrees(f[7]));
        pose.mulPose(Axis.XP.rotationDegrees(f[8]));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(0, -0.9, 0);
        PUSHED.add(e.getEntity().getId());
    }

    @SubscribeEvent
    public static void after(RenderPlayerEvent.Post e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }
}
