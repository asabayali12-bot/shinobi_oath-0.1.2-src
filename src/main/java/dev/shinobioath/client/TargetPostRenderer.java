package dev.shinobioath.client;

import dev.shinobioath.rank.TargetPost;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Тренировочный столб с мишенью. */
public class TargetPostRenderer extends GeoEntityRenderer<TargetPost> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    public TargetPostRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<TargetPost>() {
            @Override
            public ResourceLocation getModelResource(TargetPost e) { return file("geo/entity/target_post.geo.json"); }

            @Override
            public ResourceLocation getTextureResource(TargetPost e) { return file("textures/entity/target_post.png"); }

            @Override
            public ResourceLocation getAnimationResource(TargetPost e) { return file("animations/entity/companion.animation.json"); }
        });
        shadowRadius = 0.4f;
    }
}
