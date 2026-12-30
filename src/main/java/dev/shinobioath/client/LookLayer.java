package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.shinobioath.character.Choices;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** Объёмные причёски и цвета деревни на модели игрока. */
public class LookLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation WHITE = new ResourceLocation("shinobi_oath", "textures/entity/white.png");
    private final ModelPart[] hair = new ModelPart[Choices.HAIR.length];
    private final ModelPart band, sash, eyes, pupils;

    public LookLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
        for (int style = 1; style < hair.length; style++) hair[style] = hairStyle(style);
        // два светящихся глаза перед лицом (чуть впереди верхнего слоя скина)
        eyes = part(new float[][]{{-3.1f, -4.3f, -4.62f, 2.2f, 1.4f, 0.1f}, {0.9f, -4.3f, -4.62f, 2.2f, 1.4f, 0.1f}});
        pupils = part(new float[][]{{-2.3f, -4.0f, -4.68f, 0.6f, 0.8f, 0.05f}, {1.7f, -4.0f, -4.68f, 0.6f, 0.8f, 0.05f}});
        band = part(new float[][]{{-1.35f, 1.0f, -2.35f, 4.7f, 2.0f, 4.7f}});
        sash = part(new float[][]{{-4.35f, 9.6f, -2.35f, 8.7f, 1.7f, 4.7f}, {-3.5f, 11.0f, -2.7f, 1.6f, 4.0f, 0.4f}});
    }

    private static ModelPart part(float[][] boxes) {
        MeshDefinition mesh = new MeshDefinition();
        CubeListBuilder cubes = CubeListBuilder.create();
        for (float[] b : boxes) cubes.texOffs(0, 0).addBox(b[0], b[1], b[2], b[3], b[4], b[5]);
        mesh.getRoot().addOrReplaceChild("all", cubes, PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("all");
    }

    private static ModelPart hairStyle(int style) {
        MeshDefinition mesh = new MeshDefinition();
        // шире верхнего слоя скина (±4.5), иначе он закрывает причёску
        CubeListBuilder cap = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.8f, -9.5f, -4.8f, 9.6f, 2.2f, 9.6f)
                .addBox(-4.8f, -8.0f, 3.7f, 9.6f, 5.0f, 1.2f)
                .addBox(-4.9f, -8.0f, -3.0f, 0.5f, 3.5f, 7.0f).addBox(4.4f, -8.0f, -3.0f, 0.5f, 3.5f, 7.0f)
                .addBox(-4.8f, -7.6f, -4.85f, 3.0f, 1.3f, 0.3f).addBox(1.0f, -7.6f, -4.85f, 3.8f, 0.9f, 0.3f);
        if (style == 3) cap.addBox(-4.8f, -4.0f, 3.7f, 9.6f, 10.0f, 1.4f).addBox(-5.1f, -8.0f, -2.0f, 0.8f, 11.0f, 3.0f)
                .addBox(4.3f, -8.0f, -2.0f, 0.8f, 11.0f, 3.0f);
        if (style == 4) cap.addBox(-1.5f, -7.5f, 4.6f, 3.0f, 3.0f, 2.0f).addBox(-1.0f, -5.0f, 5.5f, 2.0f, 9.0f, 1.8f);
        if (style == 5) cap.addBox(-2.0f, -12.5f, -0.5f, 4.0f, 3.2f, 4.0f);
        var root = mesh.getRoot().addOrReplaceChild("all", cap, PartPose.ZERO);
        if (style == 2) {
            float[][] spikes = {{-2.5f, -9.4f, -2.5f, -0.35f, 0.4f}, {1.8f, -9.4f, -1.5f, -0.25f, -0.45f}, {0, -9.9f, 0.5f, 0.1f, 0.05f},
                    {-2.8f, -9.2f, 1.5f, 0.45f, 0.55f}, {2.5f, -9.2f, 1.8f, 0.5f, -0.6f}, {0, -8.8f, 3.8f, 0.8f, 0}, {0.5f, -9.4f, -3, -0.6f, -0.15f}};
            for (int i = 0; i < spikes.length; i++) {
                float[] s = spikes[i];
                root.addOrReplaceChild("spike" + i, CubeListBuilder.create().texOffs(0, 0).addBox(-1.1f, -3.6f, -1.1f, 2.2f, 3.8f, 2.2f),
                        PartPose.offsetAndRotation(s[0], s[1], s[2], s[3], 0, s[4]));
            }
        }
        return LayerDefinition.create(mesh, 64, 64).bakeRoot().getChild("all");
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
            float partialTick, float age, float headYaw, float headPitch) {
        ClientState.Look look = ClientState.preview != null && player == Minecraft.getInstance().player
                ? ClientState.preview : ClientState.looks.get(player.getUUID());
        if (look == null || player.isInvisible()) return;
        var eye = dev.shinobioath.eye.EyeKind.of(look.eye());
        if (eye != null) {
            VertexConsumer glow = buffers.getBuffer(RenderType.eyes(WHITE));
            draw(pose, glow, 15728640, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, getParentModel().head, eyes,
                    eye == dev.shinobioath.eye.EyeKind.ECLIPSE ? eye.pattern : eye.color);
            draw(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE)), 15728640, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                    getParentModel().head, pupils, eye == dev.shinobioath.eye.EyeKind.ECLIPSE ? 0x000000 : eye.pattern);
        }
        if (!look.created()) return;
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        ModelPart style = hair[Choices.index(look.hair(), hair.length)];
        if (style != null) draw(pose, buffer, light, overlay, getParentModel().head, style, Choices.HAIR_RGB[Choices.index(look.hairColor(), Choices.HAIR_RGB.length)]);
        int color = Choices.VILLAGES[Choices.index(look.village(), Choices.VILLAGES.length)].color();
        draw(pose, buffer, light, overlay, getParentModel().leftArm, band, color);
        draw(pose, buffer, light, overlay, getParentModel().body, sash, color);
    }

    private static void draw(PoseStack pose, VertexConsumer buffer, int light, int overlay, ModelPart parent, ModelPart part, int rgb) {
        pose.pushPose();
        parent.translateAndRotate(pose);
        part.render(pose, buffer, light, overlay, (rgb >> 16 & 255) / 255.0f, (rgb >> 8 & 255) / 255.0f, (rgb & 255) / 255.0f, 1.0f);
        pose.popPose();
    }
}
