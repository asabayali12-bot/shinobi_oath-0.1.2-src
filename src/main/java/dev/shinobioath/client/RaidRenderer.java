package dev.shinobioath.client;

import dev.shinobioath.raid.RaidBoss;
import dev.shinobioath.raid.RaidMinion;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.function.Function;

/** Боссы и их помощники: модель, текстура и анимации по имени вида. */
public class RaidRenderer<T extends LivingEntity & GeoEntity> extends GeoEntityRenderer<T> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    private RaidRenderer(EntityRendererProvider.Context context, Function<T, String> name, float shadow) {
        super(context, new GeoModel<T>() {
            @Override
            public ResourceLocation getModelResource(T e) { return file("geo/entity/" + name.apply(e) + ".geo.json"); }

            @Override
            public ResourceLocation getTextureResource(T e) { return file("textures/entity/" + name.apply(e) + ".png"); }

            @Override
            public ResourceLocation getAnimationResource(T e) { return file("animations/entity/" + name.apply(e) + ".animation.json"); }
        });
        shadowRadius = shadow;
    }

    public static RaidRenderer<RaidBoss> boss(EntityRendererProvider.Context context) {
        return new RaidRenderer<>(context, e -> "boss_" + e.kind().id, 0.8f) {
            // падение показывает своя анимация, а не поворот всей модели
            @Override
            protected float getDeathMaxRotation(RaidBoss e) { return 0.0f; }
        };
    }

    public static RaidRenderer<RaidMinion> minion(EntityRendererProvider.Context context) {
        return new RaidRenderer<>(context, e -> e.type().model, 0.4f);
    }
}
