package dev.shinobioath.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.shinobioath.companion.Companion;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

import java.util.function.Function;

/** Общий рендер шиноби на GeckoLib: модель по имени, оружие в руке. */
public class ShinobiRenderer<T extends Mob & GeoEntity> extends GeoEntityRenderer<T> {
    public ShinobiRenderer(EntityRendererProvider.Context context, String name, float size, Function<T, ItemStack> weapon) {
        super(context, new DefaultedEntityGeoModel<T>(new ResourceLocation("shinobi_oath", name), true));
        shadowRadius = 0.5f * size;
        withScale(size);
        addRenderLayer(new BlockAndItemGeoLayer<T>(this) {
            @Override
            protected ItemStack getStackForBone(GeoBone bone, T mob) {
                return bone.getName().equals("right_item") ? weapon.apply(mob) : null;
            }

            @Override
            protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, T mob) {
                return ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            }

            @Override
            protected void renderStackForBone(PoseStack pose, GeoBone bone, ItemStack stack, T mob,
                    MultiBufferSource buffers, float partialTick, int light, int overlay) {
                pose.mulPose(Axis.XP.rotationDegrees(-90.0f));
                super.renderStackForBone(pose, bone, stack, mob, buffers, partialTick, light, overlay);
            }
        });
    }

    @Override
    public void preRender(PoseStack pose, T mob, BakedGeoModel model, MultiBufferSource buffers, VertexConsumer buffer,
            boolean isReRender, float partialTick, int light, int overlay, float red, float green, float blue, float alpha) {
        if (mob instanceof Companion companion) {
            int level = companion.visibleLevel();
            model.getBone("vest").ifPresent(b -> b.setHidden(level < 3));
            model.getBone("sheath").ifPresent(b -> b.setHidden(level < 5));
            model.getBone("guard_right").ifPresent(b -> b.setHidden(level < 7));
            model.getBone("guard_left").ifPresent(b -> b.setHidden(level < 7));
        }
        super.preRender(pose, mob, model, buffers, buffer, isReRender, partialTick, light, overlay, red, green, blue, alpha);
    }
}
