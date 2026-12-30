package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.shinobioath.form.Form;
import dev.shinobioath.form.TransformService;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/** Объёмные детали форм на теле игрока: рога, крылья, хвосты, плащи, кольца. Размеры в пикселях модели. */
public class FormLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation WHITE = new ResourceLocation("shinobi_oath", "textures/entity/white.png");
    private static final int BRIGHT = 15728880;
    private final Map<String, ModelPart> boxes = new HashMap<>();

    private PoseStack pose;
    private MultiBufferSource buffers;
    private int light;

    public FormLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTick, float age, float headYaw, float headPitch) {
        ClientState.Look look = ClientState.looks.get(player.getUUID());
        if (look == null || player.isInvisible()) return;
        Form form = Form.of(look.form());
        var vessel = dev.shinobioath.beast.BeastKind.of(look.vessel());
        if (form == null && vessel == null) return;
        this.pose = pose;
        this.buffers = buffers;
        this.light = light;
        var m = getParentModel();
        float wave = Mth.sin(age * 0.15f);
        if (vessel != null) {
            // покров своего зверя: пламя его цвета и столько же хвостов
            int c = vessel.color;
            box(m.head, -5.2f, -9.2f, -5.2f, 10.4f, 10.4f, 10.4f, c, 0.2f, true);
            box(m.body, -5.1f, -0.7f, -3.1f, 10.2f, 13.4f, 6.2f, c, 0.28f, true);
            box(m.rightArm, -3.8f, -2.8f, -2.8f, 5.6f, 13.6f, 5.6f, c, 0.28f, true);
            box(m.leftArm, -1.8f, -2.8f, -2.8f, 5.6f, 13.6f, 5.6f, c, 0.28f, true);
            for (int i = 0; i < vessel.tails; i++) {
                float spread = vessel.tails == 1 ? 0 : -70 + 140f * i / (vessel.tails - 1);
                tail(m.body, age + i * 13, spread, 7, 2.4f, c, 0xFFFFFF, 0.7f, true);
            }
        }
        if (form == null) return;
        switch (form) {
            case SAGE -> {
                // отметины у глаз, накидка с полами и большой свиток за спиной
                for (int s = -1; s <= 1; s += 2) {
                    box(m.head, s * 2.1f - 1.4f, -4.9f, -4.75f, 2.8f, 0.5f, 0.1f, 0xE8582C, 1, true);
                    box(m.head, s * 3.4f - 0.3f, -4.9f, -4.75f, 0.6f, 2.6f, 0.1f, 0xE8582C, 1, true);
                    box(m.body, s * 3.2f - 1.4f, -0.4f, -2.9f, 2.8f, 12.5f, 0.6f, 0xC23B22, 1, false);
                }
                box(m.body, -4.8f, -0.4f, 2.3f, 9.6f, 13.0f, 0.7f, 0xC23B22, 1, false);
                box(m.body, -4.8f, 12.6f, 2.3f, 9.6f, 2.0f, 0.7f, 0x221010, 1, false);
                pose.pushPose();
                m.body.translateAndRotate(pose);
                pose.translate(0, 6 / 16f, 4.6f / 16f);
                pose.mulPose(Axis.ZP.rotationDegrees(35));
                part(-7, -2, -1.6f, 14, 4, 3.2f, 0xE8DCB0, 1, false);
                part(-8.5f, -2.4f, -2.0f, 1.6f, 4.8f, 4, 0x4A6B2A, 1, false);
                part(6.9f, -2.4f, -2.0f, 1.6f, 4.8f, 4, 0x4A6B2A, 1, false);
                pose.popPose();
                // широкие рукава, высокий ворот и развевающиеся полы
                box(m.rightArm, -4.0f, -2.8f, -2.9f, 5.8f, 8.6f, 5.8f, 0xC23B22, 1, false);
                box(m.leftArm, -1.8f, -2.8f, -2.9f, 5.8f, 8.6f, 5.8f, 0xC23B22, 1, false);
                box(m.rightArm, -4.1f, 5.6f, -3.0f, 6.0f, 1.2f, 6.0f, 0x221010, 1, false);
                box(m.leftArm, -1.9f, 5.6f, -3.0f, 6.0f, 1.2f, 6.0f, 0x221010, 1, false);
                box(m.body, -5.0f, -2.2f, 1.4f, 10.0f, 2.6f, 1.8f, 0xE8DCB0, 1, false);
                coat(m.body, wave, 0xC23B22, 0x221010);
                motes(m.body, age, 7, 12, 0x7FD858, 1.6f);
            }
            case LUMINARY -> {
                // белый плащ, два рога, кольцо с семью светилами
                box(m.body, -4.7f, -0.3f, -2.7f, 9.4f, 12.6f, 5.4f, 0xF2ECD8, 1, false);
                coat(m.body, wave, 0xF2ECD8, 0xD8B850);
                for (int s = -1; s <= 1; s += 2) {
                    box(m.head, s * 2.6f - 0.7f, -11.5f, -3.0f, 1.4f, 3.5f, 1.4f, 0xF4E6B0, 1, true);
                    box(m.head, s * 2.6f - 0.45f, -13.5f, -2.8f, 0.9f, 2.2f, 0.9f, 0xFFF8D8, 1, true);
                }
                box(m.head, -0.6f, -6.9f, -4.8f, 1.2f, 1.6f, 0.1f, 0xC02848, 1, true);
                pose.pushPose();
                m.body.translateAndRotate(pose);
                pose.translate(0, 1 / 16f, 7 / 16f);
                for (int i = 0; i < 24; i++) {
                    pose.pushPose();
                    pose.mulPose(Axis.ZP.rotationDegrees(i * 15 + age));
                    part(-1.5f, -10.4f, -0.3f, 3, 0.8f, 0.6f, 0xF4D868, 1, true);
                    pose.popPose();
                }
                for (int i = 0; i < 7; i++) {
                    pose.pushPose();
                    pose.mulPose(Axis.ZP.rotationDegrees(i * 360 / 7f - age * 2));
                    pose.translate(0, -13 / 16f, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(age * 6));
                    part(-1.4f, -1.4f, -1.4f, 2.8f, 2.8f, 2.8f, 0x15121C, 1, false);
                    part(-1.9f, -1.9f, -1.9f, 3.8f, 3.8f, 3.8f, 0x9A70E0, 0.35f, true);
                    pose.popPose();
                }
                pose.popPose();
            }
            case CLOAK -> {
                // пламя покрова на всём теле, уши, когти и два хвоста
                int c = 0x4FD8FF;
                box(m.head, -5.1f, -9.1f, -5.1f, 10.2f, 10.2f, 10.2f, c, 0.22f, true);
                box(m.body, -5.0f, -0.6f, -3.0f, 10.0f, 13.2f, 6.0f, c, 0.3f, true);
                box(m.rightArm, -3.7f, -2.7f, -2.7f, 5.4f, 13.4f, 5.4f, c, 0.3f, true);
                box(m.leftArm, -1.7f, -2.7f, -2.7f, 5.4f, 13.4f, 5.4f, c, 0.3f, true);
                box(m.rightLeg, -2.6f, 0.0f, -2.6f, 5.2f, 12.4f, 5.2f, c, 0.3f, true);
                box(m.leftLeg, -2.6f, 0.0f, -2.6f, 5.2f, 12.4f, 5.2f, c, 0.3f, true);
                for (int s = -1; s <= 1; s += 2) {
                    box(m.head, s * 3.0f - 1.4f, -11.6f, -2.0f, 2.8f, 2.8f, 1.6f, 0x2A78C0, 1, false);
                    box(m.head, s * 3.4f - 0.7f, -13.2f, -1.8f, 1.4f, 1.8f, 1.2f, 0xD8FAFF, 1, true);
                    box(m.head, s * 2.2f - 1.6f, -2.6f, -4.8f, 3.2f, 0.45f, 0.1f, 0x0A2A50, 1, true);
                }
                for (int i = 0; i < 3; i++) {
                    box(m.rightArm, -2.8f + i * 1.3f, 9.8f, -3.3f, 0.6f, 3.6f, 0.9f, 0xF0FFFF, 1, true);
                    box(m.leftArm, -0.6f + i * 1.3f, 9.8f, -3.3f, 0.6f, 3.6f, 0.9f, 0xF0FFFF, 1, true);
                }
                for (int s = -1; s <= 1; s += 2) tail(m.body, age + s * 9, s * 24, 7, 3.0f, 0x4FD8FF, 0xF0FFFF, 0.75f, true);
            }
            case COMET -> {
                // языки белого пламени, ядро в груди, осколки на орбите
                for (int i = 0; i < 9; i++) {
                    float x = (i % 3 - 1) * 2.8f, z = (i / 3 - 1) * 2.8f, h = 4 + Mth.sin(age * 0.5f + i * 1.9f) * 2;
                    box(m.head, x - 1.0f, -8.6f - h, z - 1.0f, 2.0f, h, 2.0f, i % 2 == 0 ? 0xFF5A5A : 0xFFE0D0, 0.85f, true);
                }
                box(m.body, -1.8f, 2.4f, -3.2f, 3.6f, 3.6f, 0.9f, 0xFFF4E0, 1, true);
                box(m.body, -2.8f, 1.4f, -3.0f, 5.6f, 5.6f, 0.6f, 0xFF4040, 0.45f, true);
                for (int s = -1; s <= 1; s += 2) {
                    box(m.head, s * 2.2f - 1.2f, -4.3f, -4.8f, 2.4f, 1.0f, 0.1f, 0xFFFFFF, 1, true);
                    box(s < 0 ? m.rightArm : m.leftArm, s < 0 ? -3.6f : -1.4f, 4.0f, -2.6f, 5.0f, 6.8f, 5.2f, 0xFF5A5A, 0.35f, true);
                    for (int i = 0; i < 3; i++) tail(m.body, age * 2 + i * 7 + s, s * (15 + i * 18), 5, 2.2f, 0xFF6050, 0xFFF0E0, 0.6f, true);
                }
                motes(m.body, age * 3, 8, 13, 0xFFC0A0, 1.6f);
            }
            case SEAL -> {
                // чёрные узоры, рог и перепончатые крылья
                for (int i = 0; i < 4; i++) {
                    box(m.head, -4.6f + i * 0.8f, -6.6f + i * 1.5f, -4.75f, 1.0f, 1.6f, 0.1f, 0x1A0828, 1, false);
                    box(m.rightArm, -3.2f, i * 2.6f, -2.35f - 0.1f, 4.4f, 0.7f, 4.7f, 0x1A0828, 1, false);
                    box(m.body, -4.35f + i * 2.2f, i * 2.4f, -2.45f, 1.2f, 3.0f, 0.2f, 0x1A0828, 1, false);
                }
                box(m.head, -3.8f, -10.8f, -3.6f, 1.6f, 3.0f, 1.6f, 0x3A1858, 1, false);
                box(m.head, -3.5f, -13.0f, -3.9f, 1.0f, 2.4f, 1.0f, 0x7A3CC8, 1, true);
                box(m.head, 0.9f, -4.3f, -4.8f, 2.4f, 1.0f, 0.1f, 0xFFD040, 1, true);
                wings(m.body, age, 0x2A1040, 0x7A3CC8, 1.0f);
            }
            case MARK -> {
                // узор на правой руке и половине лица, один белый рог, осколки
                for (int i = 0; i < 5; i++) {
                    box(m.rightArm, -3.35f, i * 2.3f - 1.0f, -2.35f, 4.7f, 0.5f, 4.7f, 0xC02848, 1, true);
                    box(m.rightArm, -2.6f + (i % 2) * 2.0f, i * 2.3f - 0.5f, -2.5f, 0.8f, 1.8f, 0.2f, 0x20040C, 1, false);
                }
                box(m.head, -4.2f, -8.2f, -4.75f, 1.2f, 4.0f, 0.1f, 0xC02848, 1, true);
                box(m.head, -3.6f, -4.6f, -4.75f, 2.8f, 0.5f, 0.1f, 0xC02848, 1, true);
                box(m.head, -3.6f, -11.0f, -4.2f, 1.6f, 3.2f, 1.6f, 0xE8E0D8, 1, false);
                box(m.head, -3.9f, -13.4f, -3.9f, 1.0f, 2.6f, 1.0f, 0xFFFFFF, 1, true);
                box(m.head, 0.9f, -4.3f, -4.8f, 2.4f, 1.0f, 0.1f, 0xE0F0FF, 1, true);
                motes(m.body, age, 6, 9, 0xC02848, 1.5f);
            }
            case WARRIOR, COLOSSUS -> {
                int c = form.color;
                box(m.body, -1.6f, 2.0f, -2.9f, 3.2f, 3.2f, 0.6f, c, 1, true);
                box(m.body, -4.4f, -0.3f, -2.4f, 8.8f, 12.4f, 4.8f, c, 0.25f, true);
            }
            case GATES -> {
                // столбы ауры растут с каждым затвором; с шестого краснеет кожа
                int gate = Math.max(1, look.gate()), c = TransformService.gateColor(gate);
                for (int i = 0; i < 4 + gate * 2; i++) {
                    float a = i * Mth.TWO_PI / (4 + gate * 2) + age * 0.05f, rise = (age * 0.9f + i * 7) % 16;
                    float h = 4 + gate * 0.8f;
                    box(m.body, Mth.cos(a) * 8 - 0.5f, 16 - rise - h, Mth.sin(a) * 8 - 0.5f, 1.0f, h, 1.0f, c, 0.6f, true);
                }
                for (int i = 0; i < 6; i++) box(m.head, (i % 3 - 1) * 2.8f - 0.9f, -10.0f - gate * 0.3f - (i % 2),
                        (i / 3) * 3.6f - 2.7f, 1.8f, 2.0f + gate * 0.3f, 1.8f, c, 0.8f, true);
                for (int s = -1; s <= 1; s += 2) box(m.head, s * 2.2f - 1.2f, -4.3f, -4.8f, 2.4f, 1.0f, 0.1f, gate >= 3 ? 0xFFFFFF : c, 1, true);
                if (gate >= 6) {
                    box(m.head, -4.6f, -8.6f, -4.65f, 9.2f, 8.8f, 0.1f, 0xE04030, 0.4f, false);
                    box(m.rightArm, -3.4f, -2.4f, -2.4f, 4.8f, 12.8f, 4.8f, 0xE04030, 0.35f, false);
                    box(m.leftArm, -1.4f, -2.4f, -2.4f, 4.8f, 12.8f, 4.8f, 0xE04030, 0.35f, false);
                }
            }
            case DRAGON -> {
                // рога, чешуйчатые наплечники, крылья и толстый хвост
                for (int s = -1; s <= 1; s += 2) {
                    box(m.head, s * 3.4f - 0.9f, -10.6f, -1.0f, 1.8f, 2.8f, 1.8f, 0xD8C890, 1, false);
                    box(m.head, s * 4.0f - 0.7f, -12.6f, 0.4f, 1.4f, 2.2f, 1.4f, 0xD8C890, 1, false);
                    box(m.head, s * 4.4f - 0.5f, -13.8f, 1.8f, 1.0f, 1.4f, 1.6f, 0xF0E4B0, 1, false);
                    box(m.head, s * 2.2f - 1.2f, -4.3f, -4.8f, 2.4f, 1.0f, 0.1f, 0xF4D040, 1, true);
                    box(s < 0 ? m.rightArm : m.leftArm, s < 0 ? -4.2f : -1.4f, -3.4f, -3.0f, 5.6f, 3.0f, 6.0f, 0x2FA88A, 1, false);
                    box(s < 0 ? m.rightArm : m.leftArm, s < 0 ? -3.4f : -1.4f, 6.0f, -2.4f, 4.8f, 4.6f, 4.8f, 0x1F7860, 1, false);
                }
                for (int i = 0; i < 4; i++) box(m.body, -0.6f, i * 3.0f, 2.0f, 1.2f, 2.0f, 2.2f, 0xD8C890, 1, false);
                wings(m.body, age, 0x1F7860, 0x5FD8B0, 1.25f);
                tail(m.body, age, 0, 9, 3.6f, 0x2FA88A, 0xD8C890, 1.0f, false);
            }
            default -> {}
        }
    }

    /** Коробка на части тела. */
    private void box(ModelPart parent, float x, float y, float z, float w, float h, float d, int rgb, float alpha, boolean glow) {
        pose.pushPose();
        parent.translateAndRotate(pose);
        part(x, y, z, w, h, d, rgb, alpha, glow);
        pose.popPose();
    }

    private void part(float x, float y, float z, float w, float h, float d, int rgb, float alpha, boolean glow) {
        // сетка из одного куба 1x1x1, растянутая масштабом: не пересоздаётся каждый кадр
        ModelPart cube = boxes.computeIfAbsent("cube", key -> {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("all", CubeListBuilder.create().texOffs(0, 0).addBox(0, 0, 0, 1, 1, 1), PartPose.ZERO);
            return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("all");
        });
        VertexConsumer buffer = buffers.getBuffer(alpha < 1 ? RenderType.entityTranslucent(WHITE) : RenderType.entityCutoutNoCull(WHITE));
        pose.pushPose();
        pose.translate(x / 16f, y / 16f, z / 16f);
        pose.scale(w, h, d);
        cube.render(pose, buffer, glow ? BRIGHT : light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                (rgb >> 16 & 255) / 255.0f, (rgb >> 8 & 255) / 255.0f, (rgb & 255) / 255.0f, alpha);
        pose.popPose();
    }

    /** Хвост из звеньев, каждое качается чуть позже предыдущего. */
    private void tail(ModelPart body, float age, float spread, int links, float thick, int color, int tip, float alpha, boolean glow) {
        pose.pushPose();
        body.translateAndRotate(pose);
        pose.translate(0, 11 / 16f, 2 / 16f);
        pose.mulPose(Axis.YP.rotationDegrees(spread));
        pose.mulPose(Axis.XP.rotationDegrees(-10));
        for (int i = 0; i < links; i++) {
            pose.mulPose(Axis.XP.rotationDegrees(i < 3 ? -2 : 13));
            pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(age * 0.12f + i * 0.7f) * 9));
            float t = thick * (1.0f - i * 0.6f / links);
            part(-t / 2, -t / 2, 0, t, t, 3.4f, i >= links - 2 ? tip : color, alpha, glow);
            pose.translate(0, 0, 3.0f / 16f);
        }
        pose.popPose();
    }

    /** Пара перепончатых крыльев, медленно машущих. */
    private void wings(ModelPart body, float age, int membrane, int bone, float size) {
        float flap = Mth.sin(age * 0.12f) * 16;
        for (int s = -1; s <= 1; s += 2) {
            pose.pushPose();
            body.translateAndRotate(pose);
            pose.translate(s * 1.5f / 16f, 2 / 16f, 2.4f / 16f);
            pose.mulPose(Axis.YP.rotationDegrees(-s * (28 + flap)));
            pose.mulPose(Axis.ZP.rotationDegrees(-s * 12));
            pose.scale(size, size, size);
            float x = s < 0 ? -1 : 0;
            part(x * 9, -1.0f, -0.5f, 9, 1.2f, 1.0f, bone, 1, false);
            part(x * 8, 0.0f, -0.15f, 8, 8.0f, 0.3f, membrane, 1, false);
            pose.translate(s * 8.5f / 16f, 0, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(-s * 28));
            part(x * 10, -1.0f, -0.4f, 10, 1.0f, 0.8f, bone, 1, false);
            for (int i = 0; i < 4; i++) part(s < 0 ? -(i + 1) * 2.4f : i * 2.4f, 0, -0.12f, 2.4f, 9.0f - i * 2.0f, 0.24f, membrane, 1, false);
            pose.popPose();
        }
    }

    /** Полы плаща, которые слегка развеваются. */
    private void coat(ModelPart body, float wave, int cloth, int trim) {
        for (int s = -1; s <= 1; s += 2) {
            pose.pushPose();
            body.translateAndRotate(pose);
            pose.translate(s * 2.4f / 16f, 12 / 16f, 2.2f / 16f);
            pose.mulPose(Axis.XP.rotationDegrees(14 + wave * s * 6));
            part(-2.3f, 0, 0, 4.6f, 10, 0.6f, cloth, 1, false);
            part(-2.3f, 10, 0, 4.6f, 1.2f, 0.6f, trim, 1, false);
            pose.popPose();
        }
    }

    /** Мелкие кубики, кружащие вокруг тела. */
    private void motes(ModelPart body, float age, int count, float radius, int color, float size) {
        for (int i = 0; i < count; i++) {
            float a = age * 0.06f + i * Mth.TWO_PI / count;
            pose.pushPose();
            body.translateAndRotate(pose);
            pose.translate(Mth.cos(a) * radius / 16f, (6 + Mth.sin(age * 0.09f + i * 2) * 7) / 16f, Mth.sin(a) * radius / 16f);
            pose.mulPose(Axis.YP.rotationDegrees(age * 7 + i * 40));
            pose.mulPose(Axis.XP.rotationDegrees(45));
            part(-size / 2, -size / 2, -size / 2, size, size, size, color, 1, true);
            pose.popPose();
        }
    }
}
