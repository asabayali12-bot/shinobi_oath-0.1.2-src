package dev.shinobioath.client;

import dev.shinobioath.combat.PropEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public class PropRenderer extends GeoEntityRenderer<PropEntity> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    public PropRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<PropEntity>() {
            @Override
            public ResourceLocation getModelResource(PropEntity e) { return file("geo/entity/prop_" + e.kind().id + ".geo.json"); }

            @Override
            public ResourceLocation getTextureResource(PropEntity e) { return file("textures/entity/prop_" + e.kind().id + ".png"); }

            @Override
            public ResourceLocation getAnimationResource(PropEntity e) { return file("animations/entity/prop_" + e.kind().id + ".animation.json"); }
        });
        shadowRadius = 0.4f;
    }
}
