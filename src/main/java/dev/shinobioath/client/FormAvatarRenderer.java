package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.shinobioath.form.Form;
import dev.shinobioath.form.FormAvatar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Великаны на GeckoLib: барс непрозрачный, астральные светятся и просвечивают. */
public class FormAvatarRenderer extends GeoEntityRenderer<FormAvatar> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    public FormAvatarRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<FormAvatar>() {
            @Override
            public ResourceLocation getModelResource(FormAvatar a) { return file("geo/entity/" + (a.beast() == null ? a.form().id() : a.beast().model()) + ".geo.json"); }

            @Override
            public ResourceLocation getTextureResource(FormAvatar a) { return file("textures/entity/" + (a.beast() == null ? a.form().id() : a.beast().model()) + ".png"); }

            @Override
            public ResourceLocation getAnimationResource(FormAvatar a) { return file("animations/entity/" + (a.beast() == null ? a.form().id() : a.beast().model()) + ".animation.json"); }
        });
    }

    @Override
    public RenderType getRenderType(FormAvatar avatar, ResourceLocation texture, MultiBufferSource buffers, float partialTick) {
        return avatar.form() == Form.BEAST ? RenderType.entityCutoutNoCull(texture) : RenderType.entityTranslucent(texture);
    }

    @Override
    protected int getBlockLightLevel(FormAvatar avatar, net.minecraft.core.BlockPos pos) {
        return avatar.form() == Form.BEAST ? super.getBlockLightLevel(avatar, pos) : 15;
    }

    @Override
    protected void applyRotations(FormAvatar avatar, PoseStack pose, float age, float yaw, float partialTick) {
        pose.mulPose(Axis.YP.rotationDegrees(180.0f - Mth.rotLerp(partialTick, avatar.yRotO, avatar.getYRot())));
    }

    @Override
    public void render(FormAvatar avatar, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        var host = avatar.host();
        var mc = Minecraft.getInstance();
        // изнутри великан закрыл бы весь обзор
        if (host != null && host == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) return;
        pose.pushPose();
        if (host != null) {
            var at = host.getPosition(partialTick).subtract(avatar.getPosition(partialTick));
            pose.translate(at.x, at.y, at.z);
        }
        super.render(avatar, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }
}
