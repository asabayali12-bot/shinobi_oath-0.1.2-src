package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.shinobioath.beast.BeastEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** У каждого хвостатого своя модель, текстура и анимации. */
public class BeastRenderer extends GeoEntityRenderer<BeastEntity> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    public BeastRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<BeastEntity>() {
            @Override
            public ResourceLocation getModelResource(BeastEntity b) { return file("geo/entity/" + b.kind().model() + ".geo.json"); }

            @Override
            public ResourceLocation getTextureResource(BeastEntity b) { return file("textures/entity/" + b.kind().model() + ".png"); }

            @Override
            public ResourceLocation getAnimationResource(BeastEntity b) { return file("animations/entity/" + b.kind().model() + ".animation.json"); }
        });
        shadowRadius = 1.6f;
    }

    @Override
    public void preRender(PoseStack pose, BeastEntity beast, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
            boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        if (!isReRender) {
            float size = beast.kind().scale;
            pose.scale(size, size, size);
        }
        super.preRender(pose, beast, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
    }
}
