package dev.shinobioath.client;

import com.mojang.math.Axis;
import dev.shinobioath.form.Form;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Set;

/** Своя стойка и бег у каждой формы. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class FormPoses {
    /** Стоя: рука x, y, z; на ходу: рука x, y, z; наклон стоя, наклон на ходу, высота над землёй. Для левой руки y и z зеркальны. */
    private static final float[][] POSE = {
            {-0.85f, -0.75f, 0.0f, 0.9f, 0.0f, 0.15f, 0, 14, 0},      // покой природы: ладони вместе
            {-0.35f, 0.0f, 0.55f, -0.1f, 0.0f, 0.7f, 0, 10, 0.35f},   // семь светил: парит
            {-0.3f, 0.0f, 0.45f, 1.35f, 0.0f, 0.25f, 14, 32, 0},      // покров: бег, руки назад
            {0, 0, 0, 0, 0, 0, 0, 0, 0},                              // барс: игрок скрыт
            {0.25f, 0.0f, 0.5f, 1.2f, 0.0f, 0.4f, 6, 30, 0.12f},      // горение
            {0.15f, 0.0f, 0.4f, 0.8f, 0.0f, 0.35f, 8, 22, 0},         // печать
            {-1.1f, -0.3f, 0.0f, -0.9f, -0.3f, 0.0f, 0, 12, 0},       // клеймо: рука вперёд
            {-1.0f, -1.0f, 0.0f, -1.0f, -1.0f, 0.0f, 0, 0, 0},        // воитель: руки скрещены
            {-1.0f, -1.0f, 0.0f, -1.0f, -1.0f, 0.0f, 0, 0, 0},        // исполин
            {-1.35f, -0.55f, 0.0f, 1.1f, 0.0f, 0.3f, 8, 34, 0},       // затворы: боевая стойка
            {-0.2f, 0.0f, 0.8f, 0.6f, 0.0f, 0.9f, 6, 24, 0},          // дракон
    };
    private static final Set<Integer> PUSHED = new HashSet<>();
    private static final HumanoidModel.ArmPose ARMS = HumanoidModel.ArmPose.create("SHINOBI_FORM", false,
            (model, entity, arm) -> arm(entity instanceof Player p ? p : null, arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm,
                    arm == HumanoidArm.RIGHT ? 1.0f : -1.0f));

    private static Form form(Player player) {
        ClientState.Look look = ClientState.looks.get(player.getUUID());
        return look == null ? null : Form.of(look.form());
    }

    private static float moving(Player p) { return Mth.clamp((float) p.getDeltaMovement().horizontalDistance() * 7.0f, 0.0f, 1.0f); }

    private static void arm(Player p, ModelPart arm, float side) {
        Form form = p == null ? null : form(p);
        if (form == null) return;
        float[] f = POSE[form.ordinal()];
        float t = moving(p), breathe = Mth.sin(p.tickCount * 0.1f) * 0.04f;
        arm.xRot = Mth.lerp(t, f[0], f[3]) + breathe;
        arm.yRot = Mth.lerp(t, f[1], f[4]) * side;
        arm.zRot = Mth.lerp(t, f[2], f[5]) * side;
    }

    private static boolean replaced(Player player) {
        ClientState.Look look = ClientState.looks.get(player.getUUID());
        return look != null && (look.shape() || Form.of(look.form()) == Form.BEAST);
    }

    /** Барс и облик зверя заменяют игрока целиком. Выполняется первым, чтобы другие позы не начинали работу зря. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hide(RenderPlayerEvent.Pre e) {
        if (replaced(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && replaced(player)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void before(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        Form form = form(p);
        if (form == null || form == Form.BEAST) return;
        float[] f = POSE[form.ordinal()];
        // техники, удары и предметы в руках важнее стойки формы
        if (!ClientState.animations.containsKey(p.getId()) && !p.swinging && !p.isUsingItem()) {
            var model = e.getRenderer().getModel();
            model.rightArmPose = ARMS;
            model.leftArmPose = ARMS;
        }
        var pose = e.getPoseStack();
        pose.pushPose();
        float yaw = Mth.rotLerp(e.getPartialTick(), p.yBodyRotO, p.yBodyRot);
        float hover = f[8] > 0 ? f[8] + Mth.sin((p.tickCount + e.getPartialTick()) * 0.1f) * 0.08f : 0;
        pose.translate(0, 0.9 + hover, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(moving(p), f[6], f[7])));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(0, -0.9, 0);
        PUSHED.add(p.getId());
    }

    @SubscribeEvent
    public static void after(RenderPlayerEvent.Post e) {
        if (PUSHED.remove(e.getEntity().getId())) e.getPoseStack().popPose();
    }
}
