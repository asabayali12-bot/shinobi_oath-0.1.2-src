package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.shinobioath.companion.Companion;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

/** Напарник на модели GeckoLib: суставы, оружие в руке, снаряжение по уровню. */
public class CompanionRenderer extends GeoEntityRenderer<Companion> {
    public CompanionRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(new ResourceLocation("shinobi_oath", "companion"), true));
        shadowRadius = 0.5f;
        addRenderLayer(new BlockAndItemGeoLayer<Companion>(this) {
            @Override
            protected ItemStack getStackForBone(GeoBone bone, Companion companion) {
                return bone.getName().equals("right_item") ? companion.getMainHandItem() : null;
            }

            @Override
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, Companion companion) {
                return ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, Companion companion,
                    MultiBufferSource buffers, float partialTick, int light, int overlay) {
                pose.mulPose(Axis.XP.rotationDegrees(-90.0f));
                super.renderStackForBone(pose, bone, stack, companion, buffers, partialTick, light, overlay);
            }
        });
    }

    @Override
    public void preRender(PoseStack pose, Companion companion, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
            boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        int level = companion.visibleLevel();
        model.getBone("vest").ifPresent(b -> b.setHidden(level < 3));
        model.getBone("sheath").ifPresent(b -> b.setHidden(level < 5));
        model.getBone("guard_right").ifPresent(b -> b.setHidden(level < 7));
        model.getBone("guard_left").ifPresent(b -> b.setHidden(level < 7));
        super.preRender(pose, companion, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
    }
}
