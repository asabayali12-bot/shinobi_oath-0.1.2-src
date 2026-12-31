package dev.shinobioath.client;

import com.mojang.math.Axis;
import dev.shinobioath.combat.Move;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/** Позы всего тела на каждый приём: руки, ноги, разворот, наклон. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class CombatPoses {
    /** {время, правая рука xyz, левая рука xyz, правая нога, левая нога, разворот, наклон, подъём}. */
    private static final float[][][] FRAMES = new float[Move.values().length][][];

    /** Стойка: кулаки перед собой. */
    private static float[] g(float t) { return g(t, 0, 0); }

    private static float[] g(float t, float yaw, float lean) { return new float[]{t, -0.9f, -0.35f, 0.1f, -0.9f, 0.35f, -0.1f, 0, 0, yaw, lean, 0}; }

    private static float[] k(float... v) { return v; }

    private static void set(Move move, float[]... frames) { FRAMES[move.ordinal()] = frames; }

    static {
        set(Move.LIGHT1, g(0),
                k(0.2f, -0.3f, -0.2f, 0.3f, -1.0f, 0.45f, -0.1f, 0.2f, -0.2f, -20, 4, 0),
                k(0.45f, -1.65f, -0.05f, 0, -0.9f, 0.5f, -0.1f, 0.35f, -0.45f, 30, 10, 0),
                k(0.75f, -1.55f, -0.1f, 0, -0.9f, 0.5f, -0.1f, 0.3f, -0.4f, 22, 8, 0), g(1));
        set(Move.LIGHT2, g(0),
                k(0.2f, -1.0f, -0.45f, 0.1f, -0.3f, 0.2f, -0.3f, -0.2f, 0.2f, 20, 4, 0),
                k(0.45f, -0.9f, -0.5f, 0.1f, -1.65f, 0.05f, 0, -0.45f, 0.35f, -30, 10, 0),
                k(0.75f, -0.9f, -0.5f, 0.1f, -1.55f, 0.1f, 0, -0.4f, 0.3f, -22, 8, 0), g(1));
        set(Move.LIGHT3, g(0),
                k(0.3f, -1.4f, 0.9f, 1.3f, -0.9f, 0.35f, -0.1f, 0.2f, -0.2f, -55, 0, 0),
                k(0.55f, -1.55f, -0.95f, 0.3f, -0.6f, 0.3f, -0.4f, -0.25f, 0.3f, 48, 8, 0),
                k(0.8f, -1.45f, -0.85f, 0.2f, -0.6f, 0.3f, -0.4f, -0.2f, 0.25f, 42, 6, 0), g(1));
        set(Move.LIGHT4, g(0),
                k(0.2f, -0.4f, 0, 1.1f, -0.4f, 0, -1.1f, -0.3f, 0.2f, -60, -6, 0),
                k(0.45f, -0.4f, 0, 1.3f, -0.4f, 0, -1.3f, -1.65f, 0.15f, 120, -16, 0.15f),
                k(0.72f, -0.4f, 0, 1.3f, -0.4f, 0, -1.3f, -1.5f, 0.15f, 300, -12, 0.1f), g(1, 360, 0));
        set(Move.HEAVY, g(0),
                k(0.3f, 0.9f, 0.2f, 0.5f, -1.5f, 0.3f, -0.1f, 0.4f, -0.5f, -55, 8, -0.1f),
                k(0.5f, -1.75f, -0.1f, 0, 0.6f, 0, -0.4f, 0.7f, -0.85f, 45, 24, -0.15f),
                k(0.8f, -1.65f, -0.1f, 0, 0.5f, 0, -0.4f, 0.6f, -0.75f, 40, 20, -0.12f), g(1));
        set(Move.SMASH, g(0),
                k(0.35f, -3.0f, -0.35f, 0, -3.0f, 0.35f, 0, -0.2f, 0.2f, 0, -18, 0.35f),
                k(0.55f, -0.5f, -0.35f, 0, -0.5f, 0.35f, 0, -0.75f, 0.55f, 0, 44, -0.25f),
                k(0.8f, -0.5f, -0.35f, 0, -0.5f, 0.35f, 0, -0.75f, 0.55f, 0, 40, -0.25f), g(1));
        set(Move.SWEEP, g(0),
                k(0.25f, -0.4f, 0, 1.2f, -0.4f, 0, -1.2f, -0.8f, 0.9f, -40, 20, -0.45f),
                k(0.55f, -0.3f, 0, 1.3f, -0.3f, 0, -1.3f, -1.45f, 0.7f, 180, 18, -0.55f),
                k(0.8f, -0.3f, 0, 1.3f, -0.3f, 0, -1.3f, -1.2f, 0.6f, 320, 14, -0.4f), g(1, 360, 0));
        set(Move.LAUNCHER, g(0),
                k(0.3f, 0.7f, 0, 0.2f, -1.0f, 0.4f, -0.1f, -0.5f, 0.6f, -25, 26, -0.35f),
                k(0.55f, -2.9f, -0.15f, 0, 0.4f, 0, -0.6f, -1.1f, 0.3f, 25, -18, 0.35f),
                k(0.8f, -2.8f, -0.15f, 0, 0.4f, 0, -0.6f, -1.0f, 0.3f, 20, -12, 0.25f), g(1));
        set(Move.PALM, g(0),
                k(0.3f, 0.3f, 0, 0.9f, 0.3f, 0, -0.9f, 0.3f, -0.3f, 0, -10, -0.1f),
                k(0.5f, -1.6f, -0.3f, 0, -1.6f, 0.3f, 0, 0.8f, -0.9f, 0, 22, -0.2f),
                k(0.8f, -1.55f, -0.3f, 0, -1.55f, 0.3f, 0, 0.75f, -0.85f, 0, 20, -0.2f), g(1));
        set(Move.AIR1, g(0),
                k(0.4f, -1.65f, -0.1f, 0, -0.5f, 0.4f, -0.6f, -0.9f, 0.5f, 28, 18, 0),
                k(0.75f, -1.55f, -0.1f, 0, -0.5f, 0.4f, -0.6f, -0.8f, 0.4f, 22, 14, 0), g(1));
        set(Move.AIR2, g(0),
                k(0.4f, -0.5f, -0.4f, 0.6f, -1.65f, 0.1f, 0, 0.5f, -1.55f, -28, -6, 0),
                k(0.75f, -0.5f, -0.4f, 0.6f, -1.55f, 0.1f, 0, 0.4f, -1.4f, -22, -4, 0), g(1));
        set(Move.AIR3, g(0),
                k(0.3f, -2.6f, 0, 0.5f, -2.6f, 0, -0.5f, -0.6f, -0.6f, 0, -45, 0.1f),
                k(0.6f, -1.0f, 0, 1.0f, -1.0f, 0, -1.0f, -1.8f, 0.2f, 0, -200, 0.1f),
                k(0.85f, -0.6f, 0, 0.8f, -0.6f, 0, -0.8f, -0.5f, 0.1f, 0, -330, 0), g(1, 0, -360));
        set(Move.SLAM, g(0),
                k(0.2f, -3.1f, -0.3f, 0, -3.1f, 0.3f, 0, -0.9f, -0.6f, 0, -20, 0.2f),
                k(0.5f, -0.4f, -0.4f, 0, -0.4f, 0.4f, 0, -0.3f, 0.3f, 0, 50, -0.1f),
                k(0.82f, -0.2f, -0.3f, 0, -0.2f, 0.3f, 0, -1.3f, 0.7f, 0, 40, -0.5f), g(1));
        set(Move.COUNTER, g(0),
                k(0.2f, -1.6f, -1.2f, 0.3f, -0.9f, 0.35f, -0.1f, 0.1f, -0.1f, -90, 6, 0),
                k(0.55f, -1.6f, 0.4f, 1.4f, -0.6f, 0.3f, -0.6f, -0.6f, 0.4f, 200, 10, -0.1f),
                k(0.8f, -1.7f, -0.1f, 0, 0.4f, 0, -0.5f, 0.5f, -0.65f, 360, 18, -0.1f), g(1, 360, 0));
        set(Move.DASH, g(0),
                k(0.2f, 1.1f, 0, 0.35f, 1.1f, 0, -0.35f, -0.8f, 0.8f, 0, 44, -0.15f),
                k(0.7f, 1.1f, 0, 0.35f, 1.1f, 0, -0.35f, 0.7f, -0.7f, 0, 40, -0.15f), g(1));
        set(Move.DODGE_BACK, g(0),
                k(0.3f, -0.6f, 0, 0.9f, -0.6f, 0, -0.9f, -0.9f, -0.3f, 0, -32, 0.2f),
                k(0.7f, -0.6f, 0, 0.7f, -0.6f, 0, -0.7f, -0.3f, 0.4f, 0, -14, 0), g(1));
        set(Move.DODGE_LEFT, g(0),
                k(0.35f, -0.4f, 0, 1.3f, -0.9f, 0, -0.4f, -0.3f, 0.45f, 40, 20, -0.3f), g(1));
        set(Move.DODGE_RIGHT, g(0),
                k(0.35f, -0.9f, 0, 0.4f, -0.4f, 0, -1.3f, 0.45f, -0.3f, -40, 20, -0.3f), g(1));
        set(Move.BLOCK, k(0, -1.45f, -0.75f, 0, -1.6f, 0.75f, 0, 0.35f, -0.35f, 0, 9, -0.08f));
        set(Move.STAGGER, g(0),
                k(0.2f, -0.3f, 0, 1.0f, -0.3f, 0, -1.0f, 0.35f, -0.25f, 0, -26, 0),
                k(0.7f, -0.3f, 0, 0.8f, -0.3f, 0, -0.8f, 0.3f, -0.2f, 0, -18, 0), g(1));
        set(Move.FINISHER, g(0),
                k(0.1f, -1.65f, -0.05f, 0, -0.9f, 0.5f, -0.1f, 0.35f, -0.45f, 30, 10, 0),
                k(0.18f, -0.9f, -0.5f, 0.1f, -1.65f, 0.05f, 0, -0.45f, 0.35f, -30, 10, 0),
                k(0.3f, -1.55f, -0.95f, 0.3f, -0.6f, 0.3f, -0.4f, -0.25f, 0.3f, 48, 8, 0),
                k(0.42f, -0.4f, 0, 0.9f, -0.4f, 0, -0.9f, -1.6f, 0.2f, 0, -16, 0.1f),
                k(0.56f, -0.3f, 0, 0.6f, -0.3f, 0, -0.6f, -0.6f, 0.7f, -70, 24, -0.4f),
                k(0.7f, -0.4f, 0, 1.3f, -0.4f, 0, -1.3f, -1.9f, 0.3f, 320, -20, 0.35f),
                k(0.84f, -1.0f, 0, 1.4f, 0.3f, 0, -0.9f, -0.7f, 0.8f, 360, 22, -0.3f), g(1, 360, 0));
        set(Move.ULTIMATE, g(0),
                k(0.2f, -1.2f, -0.9f, 0, -1.2f, 0.9f, 0, -0.7f, 0.5f, 0, 24, -0.35f),
                k(0.45f, -1.2f, -0.9f, 0, -1.2f, 0.9f, 0, -0.7f, 0.5f, 0, 24, -0.38f),
                k(0.6f, -2.9f, 0, 0.7f, -2.9f, 0, -0.7f, 0, 0, 0, -16, 0.3f),
                k(0.68f, -1.5f, 0, 1.45f, -1.5f, 0, -1.45f, 0.4f, -0.4f, 0, 10, 0),
                k(0.86f, -1.4f, 0, 1.4f, -1.4f, 0, -1.4f, 0.4f, -0.4f, 0, 8, 0), g(1));
    }

    private static final Set<Integer> PUSHED = new HashSet<>();
    private static final HumanoidModel.ArmPose POSE = HumanoidModel.ArmPose.create("SHINOBI_COMBAT", false, (model, entity, arm) -> {
        float[] f = frame(entity.getId(), partialTick());
        if (f == null) return;
        boolean right = arm == HumanoidArm.RIGHT;
        var part = right ? model.rightArm : model.leftArm;
        int i = right ? 1 : 4;
        part.xRot = f[i];
        part.yRot = f[i + 1];
        part.zRot = f[i + 2];
        // ноги двигаются вместе с руками: своей позы для них в игре нет
        var leg = right ? model.rightLeg : model.leftLeg;
        leg.xRot = f[right ? 7 : 8];
        leg.yRot = 0;
        leg.zRot = 0;
    });

    /** Доля тика последнего кадра: позе рук она не передаётся. */
    private static float partial;

    private static float partialTick() { return partial; }

    private static float[] frame(int entity, float partialTick) {
        int[] state = ClientState.combat.get(entity);
        if (state == null) return null;
        Move move = Move.values()[state[0]];
        float[][] frames = FRAMES[move.ordinal()];
        if (frames == null) return null;
        if (move == Move.BLOCK) return frames[0];
        float t = (ClientState.ticks - state[1] + partialTick) / move.ticks;
        if (t >= 1.0f) return null;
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

    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre e) {
        partial = e.getPartialTick();
        float[] f = frame(e.getEntity().getId(), e.getPartialTick());
        if (f == null) return;
        var model = e.getRenderer().getModel();
        model.rightArmPose = POSE;
        model.leftArmPose = POSE;
        var pose = e.getPoseStack();
        pose.pushPose();
        float yaw = Mth.rotLerp(e.getPartialTick(), e.getEntity().yBodyRotO, e.getEntity().yBodyRot);
        pose.translate(0, 0.9 + f[11], 0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.YP.rotationDegrees(f[9]));
        pose.mulPose(Axis.XP.rotationDegrees(f[10]));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(0, -0.9, 0);
        PUSHED.add(e.getEntity().getId());
    }

    @SubscribeEvent
    public static void after(RenderPlayerEvent.Post e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }
}
