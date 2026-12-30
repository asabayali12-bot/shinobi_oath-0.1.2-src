package dev.shinobioath.client;

import dev.shinobioath.pact.PactCreature;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Модель по виду существа: одна для союзника и для вожака. */
public class PactRenderer<T extends LivingEntity & PactCreature> extends GeoEntityRenderer<T> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    public PactRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<T>() {
            @Override
            public ResourceLocation getModelResource(T e) { return file("geo/entity/pact_" + e.creature().id() + ".geo.json"); }

            @Override
            public ResourceLocation getTextureResource(T e) { return file("textures/entity/pact_" + e.creature().id() + ".png"); }

            @Override
            public ResourceLocation getAnimationResource(T e) { return file("animations/entity/pact_" + e.creature().id() + ".animation.json"); }
        });
        shadowRadius = 0.6f;
    }
}
