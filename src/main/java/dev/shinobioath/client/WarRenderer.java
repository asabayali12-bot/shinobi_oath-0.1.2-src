package dev.shinobioath.client;

import dev.shinobioath.Oath;
import dev.shinobioath.war.Role;
import dev.shinobioath.rank.Uniformed;
import net.minecraft.world.entity.Mob;
import software.bernie.geckolib.animatable.GeoEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

/** Солдаты войны и экзаменаторы: модель по роли, цвет по стороне, движения — общие для шиноби. */
public class WarRenderer<T extends Mob & GeoEntity & Uniformed> extends GeoEntityRenderer<T> {
    private static ResourceLocation file(String path) { return new ResourceLocation("shinobi_oath", path); }

    public WarRenderer(EntityRendererProvider.Context context) {
        super(context, new GeoModel<T>() {
            @Override
            public ResourceLocation getModelResource(T e) { return file("geo/entity/war_" + e.role().id + ".geo.json"); }

            @Override
            public ResourceLocation getTextureResource(T e) { return file("textures/entity/war_" + e.role().id + "_" + e.faction() + ".png"); }

            @Override
            public ResourceLocation getAnimationResource(T e) { return file("animations/entity/companion.animation.json"); }
        });
        shadowRadius = 0.5f;
        addRenderLayer(new BlockAndItemGeoLayer<T>(this) {
            @Override
            protected ItemStack getStackForBone(GeoBone bone, T e) {
                if (!bone.getName().equals("right_item")) return null;
                return new ItemStack(e.role() == Role.COMMANDER ? Oath.CLEAVER.get() : e.role() == Role.JONIN ? Oath.KATANA.get() : Oath.KUNAI.get());
            }

            @Override
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, T e) {
                return ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, T e, MultiBufferSource buffers,
                    float partialTick, int light, int overlay) {
                pose.mulPose(Axis.XP.rotationDegrees(-90.0f));
                super.renderStackForBone(pose, bone, stack, e, buffers, partialTick, light, overlay);
            }
        });
    }

    @Override
    public void render(T e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        if (e.role() == Role.COMMANDER) pose.scale(1.2f, 1.2f, 1.2f);
        super.render(e, yaw, partialTick, pose, buffers, light);
        pose.popPose();
    }
}
