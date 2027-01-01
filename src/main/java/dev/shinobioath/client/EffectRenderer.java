package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.shinobioath.jutsu.JutsuEffect;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Рисует эффекты техник объёмными светящимися фигурами. */
public class EffectRenderer extends EntityRenderer<JutsuEffect> {
    private static final ResourceLocation WHITE = new ResourceLocation("shinobi_oath", "textures/entity/white.png");

    public EffectRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    public ResourceLocation getTextureLocation(JutsuEffect e) { return WHITE; }

    @Override
    public void render(JutsuEffect e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        VertexConsumer v = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        float age = e.tickCount + partialTick, size = e.size();
        float fade = Mth.clamp((e.life() - age) / 4.0f, 0.0f, 1.0f);
        float facing = Mth.lerp(partialTick, e.yRotO, e.getYRot());
        pose.pushPose();
        switch (e.kind()) {
            case JutsuEffect.SLASH -> {
                // полумесяц перед игроком: проносится за первые тики и тает
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                pose.mulPose(Axis.ZP.rotationDegrees(e.getXRot()));
                float sweep = Math.min(1.0f, age / 3.0f);
                float alpha = Mth.clamp((e.life() - age) / e.life(), 0.0f, 1.0f);
                for (int i = 0; i <= 22; i++) {
                    float part = i / 22.0f;
                    if (part > sweep) break;
                    float a = -75.0f + 150.0f * part, thick = 0.02f + 0.1f * Mth.sin(part * Mth.PI);
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(a));
                    pose.translate(0, 0, 1.15f * size);
                    box(v, pose, -0.09f * size, -0.018f, -thick * size, 0.09f * size, 0.018f, thick * size, e.color(), 0.9f * alpha);
                    box(v, pose, -0.09f * size, -0.008f, thick * size, 0.09f * size, 0.008f, (thick + 0.06f) * size, 0xFFFFFF, alpha);
                    pose.popPose();
                }
            }
            case JutsuEffect.SHOCK -> {
                float grow = 0.3f + 0.7f * Math.min(1.0f, age / Math.max(1.0f, e.life() * 0.7f));
                float alpha = Mth.clamp((e.life() - age) / (e.life() * 0.5f), 0.0f, 1.0f);
                float radius = size * grow;
                int parts = Math.max(24, (int) (radius * 14));
                for (int i = 0; i < parts; i++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(i * 360.0f / parts + age * 6));
                    pose.translate(0, 0, radius);
                    float half = (float) Math.PI * radius / parts * 0.9f;
                    box(v, pose, -half, -0.02f, -0.14f, half, 0.02f, 0.05f, e.color(), 0.85f * alpha);
                    box(v, pose, -half, -0.01f, 0.05f, half, 0.01f, 0.1f, 0xFFFFFF, 0.7f * alpha);
                    pose.popPose();
                }
            }
            case JutsuEffect.ORB -> {
                // сфера в правой руке
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                pose.translate(-0.45, 1.05, 0.7);
                orb(v, pose, age, 0.22f * size, 0x66B3FF, 0xE8F6FF);
                for (int i = 0; i < 3; i++) ring(v, pose, age * 40 + i * 60, i * 60, 0.34f, 0.025f, 0xBFE4FF, 0.8f);
            }
            case JutsuEffect.SPARKS -> {
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                pose.translate(-0.4, 0.95, 0.55);
                orb(v, pose, age, 0.14f, 0x9FC0FF, 0xFFFFFF);
                for (int i = 0; i < 9; i++) jagged(v, pose, i * 40 + age * 23, i * 77 + age * 31, 0.75f, (int) age + i, 0xD6E4FF);
            }
            case JutsuEffect.FIREBALL -> {
                pose.translate(0, 0.4, 0);
                orb(v, pose, age, 0.55f * size, 0xFF5A10, 0xFFE27A);
                for (int i = 0; i < 6; i++) {
                    pose.pushPose();
                    pose.mulPose(Axis.YP.rotationDegrees(age * 25 + i * 60));
                    pose.translate(0.65 * size, Mth.sin(age + i) * 0.25, 0);
                    cube(v, pose, 0.14f * size, 0xFF9A20, 0.7f);
                    pose.popPose();
                }
            }
            case JutsuEffect.DRAGON -> dragon(v, pose, e, age, facing);
            case JutsuEffect.BLADE -> {
                pose.translate(0, 0.4, 0);
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                for (int i = -5; i <= 5; i++) {
                    float x = i * 0.13f, z = -x * x * 1.3f;
                    box(v, pose, x - 0.08f, -0.03f, z - 0.12f, x + 0.08f, 0.03f, z + 0.06f, 0xD8FFE8, 0.85f * fade);
                    box(v, pose, x - 0.08f, -0.02f, z - 0.4f, x + 0.08f, 0.02f, z - 0.12f, 0x9CF0C4, 0.35f * fade);
                }
            }
            case JutsuEffect.WALL -> {
                float rise = Math.min(1.0f, age / 5.0f) * fade;
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                box(v, pose, -0.52f, 0, -0.35f, 0.52f, 2.3f * rise, 0.35f, 0x8A6236, 1.0f);
                box(v, pose, -0.55f, 0, -0.45f, 0.0f, 0.9f * rise, 0.45f, 0x6E4A28, 1.0f);
                box(v, pose, -0.3f, 2.3f * rise, -0.25f, 0.2f, 2.65f * rise, 0.25f, 0xA07A48, 1.0f);
                box(v, pose, 0.05f, 0.9f * rise, -0.42f, 0.45f, 1.5f * rise, 0.42f, 0x9A7044, 1.0f);
            }
            case JutsuEffect.BOLT -> {
                float y = 0, x = 0, z = 0;
                for (int i = 0; i < 12; i++) {
                    float nx = Mth.sin(i * 12.9f + (int) age * 7) * 0.5f, nz = Mth.cos(i * 7.7f + (int) age * 5) * 0.5f;
                    beam(v, pose, x, y, z, nx, y + 1.0f, nz, 0.14f, 0xFFFFFF, fade);
                    beam(v, pose, x, y, z, nx, y + 1.0f, nz, 0.34f, 0x8FA8FF, 0.35f * fade);
                    x = nx;
                    z = nz;
                    y += 1.0f;
                }
            }
            case JutsuEffect.RING -> {
                float radius = (0.3f + age * 0.3f) * size;
                ring(v, pose, 0, 0, radius, 0.09f, 0xFFFFFF, fade * 0.9f);
                ring(v, pose, 0, 0, radius * 0.7f, 0.06f, 0x8FD0FF, fade * 0.7f);
            }
            case JutsuEffect.MIST -> {
                for (int i = 0; i < 70; i++) {
                    float a = i * 2.4f + age * 0.02f * (i % 2 == 0 ? 1 : -1), r = 1.0f + (i * 37 % 60) / 10.0f;
                    pose.pushPose();
                    pose.translate(Mth.cos(a) * r, 0.3f + (i * 13 % 20) / 10.0f + Mth.sin(age * 0.08f + i) * 0.2f, Mth.sin(a) * r);
                    cube(v, pose, 0.35f + (i % 3) * 0.15f, i % 4 == 0 ? 0x8A5AB0 : 0xC9B8E0, 0.16f * fade);
                    pose.popPose();
                }
            }
            case JutsuEffect.SIGIL -> {
                pose.mulPose(Axis.YP.rotationDegrees(age * 9));
                ring(v, pose, 0, 0, 0.55f, 0.05f, 0xE850B4, fade);
                for (int i = 0; i < 3; i++) {
                    float a = i * Mth.TWO_PI / 3, b = a + Mth.TWO_PI / 3;
                    beam(v, pose, Mth.cos(a) * 0.55f, 0, Mth.sin(a) * 0.55f, Mth.cos(b) * 0.55f, 0, Mth.sin(b) * 0.55f, 0.05f, 0xFF9AE0, fade);
                }
                pose.translate(0, Mth.sin(age * 0.2f) * 0.1f, 0);
                cube(v, pose, 0.09f, 0xFFFFFF, fade);
            }
            case JutsuEffect.IMPACT -> {
                for (int i = 0; i < 8; i++) {
                    float a = i * Mth.TWO_PI / 8, r1 = (0.1f + age * 0.12f) * size, r2 = (0.35f + age * 0.18f) * size;
                    beam(v, pose, Mth.cos(a) * r1, Mth.sin(a) * r1, 0, Mth.cos(a) * r2, Mth.sin(a) * r2, 0, 0.07f, 0xFFE27A, fade);
                    beam(v, pose, 0, Mth.sin(a) * r1, Mth.cos(a) * r1, 0, Mth.sin(a) * r2, Mth.cos(a) * r2, 0.07f, 0xFFFFFF, fade);
                }
            }
            case JutsuEffect.AFTERIMAGE -> {
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                for (int i = 1; i <= 3; i++) {
                    float z = -i * 0.7f, a = 0.35f / i * fade;
                    box(v, pose, -0.3f, 0.7f, z - 0.1f, 0.3f, 1.4f, z + 0.1f, 0x40C8B0, a);
                    box(v, pose, -0.22f, 1.4f, z - 0.2f, 0.22f, 1.85f, z + 0.2f, 0x40C8B0, a);
                    box(v, pose, -0.25f, 0.0f, z - 0.1f, 0.25f, 0.7f, z + 0.1f, 0x40C8B0, a);
                }
            }
            case JutsuEffect.GUARD_RING -> {
                for (int i = 0; i < 3; i++) {
                    pose.pushPose();
                    pose.translate(0, 0.4 + i * 0.6, 0);
                    ring(v, pose, age * (i % 2 == 0 ? 20 : -20), 0, 0.85f, 0.04f, 0xFF5A5A, 0.75f * fade);
                    pose.popPose();
                }
            }
            case JutsuEffect.EYE -> {
                // большое объёмное око над головой при пробуждении
                var eye = dev.shinobioath.eye.EyeKind.of((int) size);
                if (eye != null) {
                    float grow = Mth.clamp(age / 12.0f, 0.0f, 1.0f);
                    pose.translate(0, 2.7 + Mth.sin(age * 0.15f) * 0.06, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(-facing));
                    pose.scale(grow, grow, grow);
                    eyeball(v, pose, eye, age, fade);
                }
            }
            case JutsuEffect.BEAM -> {
                pose.translate(0, 1.25, 0);
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                pose.mulPose(Axis.XP.rotationDegrees(e.getXRot()));
                box(v, pose, -0.05f, -0.05f, 1.2f, 0.05f, 0.05f, size, 0xFFFFFF, fade);
                box(v, pose, -0.12f, -0.12f, 1.2f, 0.12f, 0.12f, size, 0x40B8FF, 0.35f * fade);
                for (float z = 2.0f; z < size; z += 2.0f) {
                    pose.pushPose();
                    pose.translate(0, 0, z);
                    pose.mulPose(Axis.XP.rotationDegrees(90));
                    ring(v, pose, age * 30 + z * 40, 0, 0.24f, 0.03f, 0xBFE8FF, fade);
                    pose.popPose();
                }
            }
            case JutsuEffect.DOME -> {
                float radius = size * Math.min(1.0f, age / 6.0f);
                for (int i = -3; i <= 3; i++) {
                    float h = i / 4.0f;
                    pose.pushPose();
                    pose.translate(0, 1.0 + h * radius, 0);
                    ring(v, pose, age * (i % 2 == 0 ? 12 : -12), 0, radius * Mth.sqrt(1 - h * h), 0.06f, 0xC8FFF4, 0.7f * fade);
                    pose.popPose();
                }
                for (int i = 0; i < 6; i++) {
                    pose.pushPose();
                    pose.translate(0, 1.0, 0);
                    pose.mulPose(Axis.YP.rotationDegrees(i * 30 + age * 6));
                    pose.mulPose(Axis.ZP.rotationDegrees(90));
                    ring(v, pose, 0, 0, radius, 0.04f, 0x8FE8D8, 0.45f * fade);
                    pose.popPose();
                }
            }
            case JutsuEffect.GIANT -> {
                // полупрозрачный великан-защитник вокруг владельца
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                float a = 0.22f * fade * Math.min(1.0f, age / 10.0f), swing = Mth.sin(age * 0.08f) * 0.12f;
                int c = 0xF0A018;
                box(v, pose, -1.0f, 1.0f, -0.8f, 1.0f, 2.9f, -0.35f, c, a);
                box(v, pose, -0.55f, 3.0f, -0.75f, 0.55f, 3.9f, -0.15f, c, a);
                box(v, pose, -0.35f, 3.5f, -0.14f, -0.1f, 3.65f, -0.1f, 0xFFF4C0, 0.9f * fade);
                box(v, pose, 0.1f, 3.5f, -0.14f, 0.35f, 3.65f, -0.1f, 0xFFF4C0, 0.9f * fade);
                for (int side = -1; side <= 1; side += 2) {
                    beam(v, pose, side * 0.5f, 3.8f, -0.45f, side * 0.95f, 4.5f, -0.5f, 0.2f, c, a * 2);
                    beam(v, pose, side * 1.0f, 2.7f, -0.55f, side * 1.75f, 1.7f, -0.1f + swing * side, 0.5f, c, a);
                    beam(v, pose, side * 1.75f, 1.7f, -0.1f + swing * side, side * 1.5f, 1.5f, 0.9f + swing * side, 0.42f, c, a);
                    for (int i = 0; i < 3; i++) beam(v, pose, 0, 1.2f + i * 0.5f, -0.6f, side * 1.15f, 1.4f + i * 0.5f, 0.45f, 0.12f, c, a * 1.6f);
                }
            }
            case JutsuEffect.CORONA -> {
                pose.translate(0, 2.8, 0);
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                orb(v, pose, age, 0.5f, 0x100A14, 0x000000);
                float r = 0.9f + Math.min(age, 20) * 0.08f;
                for (int i = 0; i < 16; i++) {
                    float a = i * Mth.TWO_PI / 16 + age * 0.05f, far = r * (i % 2 == 0 ? 2.6f : 1.8f);
                    beam(v, pose, Mth.cos(a) * r, Mth.sin(a) * r, 0, Mth.cos(a) * far, Mth.sin(a) * far, 0, 0.16f, 0xFFC83C, 0.85f * fade);
                }
                pose.translate(0, -2.6, 0);
                ring(v, pose, age * 8, 0, age * 0.4f, 0.2f, 0xFFB020, fade);
            }
            case JutsuEffect.METEOR -> {
                float height = Math.max(0.0f, 8.0f - age * 1.2f);
                pose.translate(0, height, 0);
                pose.mulPose(Axis.YP.rotationDegrees(age * 20));
                cube(v, pose, 0.9f, 0x5A6A60, fade);
                pose.mulPose(Axis.XP.rotationDegrees(45));
                cube(v, pose, 0.75f, 0x46544C, fade);
                pose.mulPose(Axis.ZP.rotationDegrees(45));
                cube(v, pose, 1.05f, 0xC8F070, 0.18f * fade);
            }
            case JutsuEffect.TELE_CIRCLE, JutsuEffect.SAFE -> {
                // контур виден сразу, заливка растёт до момента удара
                float grow = Mth.clamp(age / Math.max(1.0f, e.life() - 1), 0.0f, 1.0f);
                boolean safe = e.kind() == JutsuEffect.SAFE;
                int color = safe ? 0x40FF80 : e.color();
                pose.translate(0, 0.06, 0);
                sector(v, pose, 0, size, 180, color, safe ? 0.3f : 0.16f);
                if (!safe) sector(v, pose, 0, size * grow, 180, color, 0.34f);
                sector(v, pose, size - 0.18f, size, 180, color, 0.9f);
                if (safe) box(v, pose, -0.1f, 0, -0.1f, 0.1f, 3.5f, 0.1f, color, 0.45f);
            }
            case JutsuEffect.TELE_CONE -> {
                float grow = Mth.clamp(age / Math.max(1.0f, e.life() - 1), 0.0f, 1.0f);
                pose.translate(0, 0.07, 0);
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                sector(v, pose, 0, size, e.getXRot(), e.color(), 0.18f);
                sector(v, pose, 0, size * grow, e.getXRot(), e.color(), 0.38f);
                sector(v, pose, size - 0.18f, size, e.getXRot(), e.color(), 0.9f);
            }
            case JutsuEffect.TELE_LINE -> {
                float grow = Mth.clamp(age / Math.max(1.0f, e.life() - 1), 0.0f, 1.0f), half = e.getXRot();
                pose.translate(0, 0.07, 0);
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                box(v, pose, -half, 0, 0, half, 0.01f, size, e.color(), 0.18f);
                box(v, pose, -half, 0.01f, 0, half, 0.02f, size * grow, e.color(), 0.38f);
                for (int side = -1; side <= 1; side += 2) box(v, pose, side * half - 0.07f, 0, 0, side * half + 0.07f, 0.06f, size, e.color(), 0.9f);
            }
            case JutsuEffect.LASER -> {
                float half = e.getXRot();
                pose.translate(0, 0.9, 0);
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                box(v, pose, -half * 0.35f, -0.25f, 0, half * 0.35f, 0.25f, size, 0xFFFFFF, 0.95f);
                box(v, pose, -half, -0.6f, 0, half, 0.6f, size, e.color(), 0.5f);
            }
            case JutsuEffect.WAVE -> {
                // кольцо расходится от центра: его нужно перепрыгнуть
                float r = Math.min(size, age * 0.6f);
                pose.translate(0, 0.05, 0);
                for (int i = 0; i < 48; i++) {
                    float a = i * Mth.TWO_PI / 48;
                    pose.pushPose();
                    pose.translate(Mth.cos(a) * r, 0, Mth.sin(a) * r);
                    float w = r * 0.07f + 0.08f;
                    box(v, pose, -w, 0, -w, w, 0.55f, w, e.color(), 0.55f);
                    pose.popPose();
                }
            }
            case JutsuEffect.SHOT -> {
                pose.translate(0, 0.3, 0);
                pose.mulPose(Axis.YP.rotationDegrees(age * 24));
                pose.mulPose(Axis.XP.rotationDegrees(age * 17));
                cube(v, pose, size * 0.22f, 0xFFFFFF, 1.0f);
                cube(v, pose, size * 0.34f, e.color(), 0.65f);
                pose.mulPose(Axis.ZP.rotationDegrees(45));
                cube(v, pose, size * 0.42f, e.color(), 0.25f);
            }
            default -> {
                // каменные кулаки: обломки вокруг рук
                pose.mulPose(Axis.YP.rotationDegrees(-facing));
                for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 3; i++) {
                    pose.pushPose();
                    pose.translate(side * 0.42 + Mth.cos(age * 0.2f + i * 2) * 0.16, 0.8 + Mth.sin(age * 0.17f + i * 2) * 0.12,
                            Mth.sin(age * 0.2f + i * 2) * 0.16);
                    cube(v, pose, 0.06f, 0xB09070, 1.0f);
                    pose.popPose();
                }
            }
        }
        pose.popPose();
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    private static void dragon(VertexConsumer v, PoseStack pose, JutsuEffect e, float age, float facing) {
        pose.translate(0, 0.4, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-facing));
        pose.mulPose(Axis.XP.rotationDegrees(e.getXRot()));
        int body = Math.min(14, (int) (age * 1.2f) + 1);
        for (int i = 1; i <= body; i++) {
            pose.pushPose();
            pose.translate(Mth.sin(age * 0.6f - i * 0.6f) * 0.45f, Mth.cos(age * 0.5f - i * 0.55f) * 0.25f, -i * 0.42f);
            float s = 0.36f - i * 0.018f;
            cube(v, pose, s, i % 2 == 0 ? 0x2E78E0 : 0x4FA0F0, 0.82f);
            box(v, pose, -0.05f, s, -0.12f, 0.05f, s + 0.18f, 0.08f, 0xC8ECFF, 0.8f);
            pose.popPose();
        }
        box(v, pose, -0.45f, -0.25f, -0.35f, 0.45f, 0.4f, 0.45f, 0x3A8AEA, 0.92f);
        box(v, pose, -0.3f, 0.0f, 0.45f, 0.3f, 0.28f, 1.05f, 0x4FA0F0, 0.92f);
        box(v, pose, -0.28f, -0.3f, 0.3f, 0.28f, -0.14f, 0.95f, 0x2E6AC8, 0.92f);
        for (int side = -1; side <= 1; side += 2) {
            box(v, pose, side * 0.3f - 0.09f, 0.18f, 0.44f, side * 0.3f + 0.09f, 0.34f, 0.56f, 0xFFFFFF, 1.0f);
            beam(v, pose, side * 0.25f, 0.35f, 0.0f, side * 0.6f, 0.85f, -0.55f, 0.11f, 0xD8F4FF, 0.95f);
            beam(v, pose, side * 0.28f, 0.05f, 1.0f, side * 0.75f, 0.1f, 0.35f, 0.045f, 0xC8ECFF, 0.9f);
        }
    }

    /** Глазное яблоко с радужкой и своим узором у каждого ока. */
    private static void eyeball(VertexConsumer v, PoseStack pose, dev.shinobioath.eye.EyeKind eye, float age, float fade) {
        int white = eye == dev.shinobioath.eye.EyeKind.ECLIPSE ? 0x2A2030 : 0xEDE8E0;
        box(v, pose, -0.34f, -0.34f, -0.3f, 0.34f, 0.34f, 0.18f, white, fade);
        box(v, pose, -0.44f, -0.22f, -0.22f, 0.44f, 0.22f, 0.14f, white, fade);
        box(v, pose, -0.22f, -0.44f, -0.22f, 0.22f, 0.44f, 0.14f, white, fade);
        box(v, pose, -0.27f, -0.27f, 0.18f, 0.27f, 0.27f, 0.23f, eye.color, fade);
        pose.pushPose();
        pose.translate(0, 0, 0.25);
        pose.mulPose(Axis.ZP.rotationDegrees(age * 6));
        float s = 0.2f;
        switch (eye) {
            case AMBER -> {
                for (int i = 0; i < 3; i++) {
                    pose.pushPose();
                    pose.mulPose(Axis.ZP.rotationDegrees(i * 120));
                    beam(v, pose, 0, 0.07f, 0, 0, s + 0.04f, 0, 0.07f, eye.pattern, fade);
                    beam(v, pose, -0.06f, s, 0, 0.06f, s, 0, 0.04f, eye.pattern, fade);
                    pose.popPose();
                }
            }
            case CRYSTAL -> {
                for (int i = 0; i < 6; i++) {
                    float a = i * Mth.TWO_PI / 6, b = (i + 1) * Mth.TWO_PI / 6;
                    beam(v, pose, Mth.cos(a) * s, Mth.sin(a) * s, 0, Mth.cos(b) * s, Mth.sin(b) * s, 0, 0.035f, eye.pattern, fade);
                    beam(v, pose, 0, 0, 0, Mth.cos(a) * s, Mth.sin(a) * s, 0, 0.02f, eye.pattern, fade);
                }
            }
            case SKY -> {
                for (int i = 0; i < 4; i++) {
                    float a = i * Mth.HALF_PI;
                    beam(v, pose, 0, 0, 0, Mth.cos(a) * (s + 0.05f), Mth.sin(a) * (s + 0.05f), 0, 0.06f, eye.pattern, fade);
                    box(v, pose, Mth.cos(a + 0.785f) * 0.13f - 0.03f, Mth.sin(a + 0.785f) * 0.13f - 0.03f, -0.01f,
                            Mth.cos(a + 0.785f) * 0.13f + 0.03f, Mth.sin(a + 0.785f) * 0.13f + 0.03f, 0.02f, eye.pattern, fade);
                }
            }
            case GRAVITY -> {
                for (int ring = 0; ring < 2; ring++) for (int i = 0; i < 3; i++) {
                    float turn = ring * 1.047f, r = s - ring * 0.08f;
                    float a = i * Mth.TWO_PI / 3 + turn, b = (i + 1) * Mth.TWO_PI / 3 + turn;
                    beam(v, pose, Mth.cos(a) * r, Mth.sin(a) * r, 0, Mth.cos(b) * r, Mth.sin(b) * r, 0, 0.035f, eye.pattern, fade);
                }
            }
            case ECLIPSE -> {
                for (int i = 0; i < 12; i++) {
                    float a = i * Mth.TWO_PI / 12, far = i % 2 == 0 ? 0.26f : 0.2f;
                    beam(v, pose, Mth.cos(a) * 0.12f, Mth.sin(a) * 0.12f, 0, Mth.cos(a) * far, Mth.sin(a) * far, 0, 0.035f, eye.pattern, fade);
                }
            }
        }
        cube(v, pose, 0.055f, eye == dev.shinobioath.eye.EyeKind.SKY ? 0x0A2A50 : 0x000000, fade);
        pose.popPose();
    }

    private static void orb(VertexConsumer v, PoseStack pose, float age, float radius, int shell, int core) {
        cube(v, pose, radius * 0.45f, core, 1.0f);
        for (int i = 0; i < 3; i++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(age * (31 + i * 9) + i * 30));
            pose.mulPose(Axis.XP.rotationDegrees(age * (23 + i * 7) + i * 45));
            cube(v, pose, radius * (0.75f + i * 0.14f), shell, 0.38f - i * 0.07f);
            pose.popPose();
        }
    }

    private static void ring(VertexConsumer v, PoseStack pose, float spin, float tilt, float radius, float thick, int color, float alpha) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.mulPose(Axis.ZP.rotationDegrees(tilt));
        int parts = 24;
        for (int i = 0; i < parts; i++) {
            float a = i * Mth.TWO_PI / parts, b = (i + 1) * Mth.TWO_PI / parts;
            beam(v, pose, Mth.cos(a) * radius, 0, Mth.sin(a) * radius, Mth.cos(b) * radius, 0, Mth.sin(b) * radius, thick, color, alpha);
        }
        pose.popPose();
    }

    private static void jagged(VertexConsumer v, PoseStack pose, float yaw, float pitch, float length, int seed, int color) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        float x = 0, y = 0;
        for (int i = 1; i <= 4; i++) {
            float nx = Mth.sin(seed * 3.1f + i * 2.3f) * 0.12f, ny = Mth.cos(seed * 1.7f + i * 4.1f) * 0.12f;
            beam(v, pose, x, y, (i - 1) * length / 4, nx, ny, i * length / 4, 0.025f, color, 0.9f);
            x = nx;
            y = ny;
        }
        pose.popPose();
    }

    /** Брусок между двумя точками. */
    private static void beam(VertexConsumer v, PoseStack pose, float x1, float y1, float z1, float x2, float y2, float z2, float thick, int color, float alpha) {
        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float length = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        pose.pushPose();
        pose.translate(x1, y1, z1);
        pose.mulPose(Axis.YP.rotation((float) Mth.atan2(dx, dz)));
        pose.mulPose(Axis.XP.rotation((float) -Math.asin(length == 0 ? 0 : dy / length)));
        box(v, pose, -thick / 2, -thick / 2, 0, thick / 2, thick / 2, length, color, alpha);
        pose.popPose();
    }

    /** Плоский сектор кольца на земле; half — половина угла в градусах вокруг направления взгляда (+Z). */
    private static void sector(VertexConsumer v, PoseStack pose, float inner, float outer, float half, int color, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        int steps = Math.max(4, (int) (half / 5));
        float from = -half * Mth.DEG_TO_RAD, step = 2 * half * Mth.DEG_TO_RAD / steps;
        for (int i = 0; i < steps; i++) {
            float a = from + step * i, b = a + step;
            quad(v, m, n, color, alpha, Mth.sin(a) * inner, 0, Mth.cos(a) * inner, Mth.sin(a) * outer, 0, Mth.cos(a) * outer,
                    Mth.sin(b) * outer, 0, Mth.cos(b) * outer, Mth.sin(b) * inner, 0, Mth.cos(b) * inner);
        }
    }

    private static void cube(VertexConsumer v, PoseStack pose, float half, int color, float alpha) {
        box(v, pose, -half, -half, -half, half, half, half, color, alpha);
    }

    private static void box(VertexConsumer v, PoseStack pose, float x1, float y1, float z1, float x2, float y2, float z2, int color, float alpha) {
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        quad(v, m, n, color, alpha, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
        quad(v, m, n, color, alpha, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1);
        quad(v, m, n, color, alpha, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1);
        quad(v, m, n, color, alpha, x2, y1, z2, x2, y2, z2, x1, y2, z2, x1, y1, z2);
        quad(v, m, n, color, alpha, x1, y1, z2, x1, y2, z2, x1, y2, z1, x1, y1, z1);
        quad(v, m, n, color, alpha, x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
    }

    private static void quad(VertexConsumer v, Matrix4f m, Matrix3f n, int color, float alpha, float... p) {
        for (int i = 0; i < 4; i++) {
            v.vertex(m, p[i * 3], p[i * 3 + 1], p[i * 3 + 2])
                    .color((color >> 16 & 255) / 255.0f, (color >> 8 & 255) / 255.0f, (color & 255) / 255.0f, alpha)
                    .uv(i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT)
                    .normal(n, 0, 1, 0).endVertex();
        }
    }
}
