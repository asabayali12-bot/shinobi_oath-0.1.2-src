package dev.shinobioath.client;

import dev.shinobioath.summon.ShadowClone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/** Клон выглядит как хозяин: его скин и броня. */
public class CloneRenderer extends HumanoidMobRenderer<ShadowClone, PlayerModel<ShadowClone>> {
    public CloneRenderer(EntityRendererProvider.Context c) {
        super(c, new PlayerModel<>(c.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), c.getModelManager()));
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowClone clone) {
        UUID owner = clone.owner() == null ? clone.getUUID() : clone.owner();
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(owner);
        return info == null ? DefaultPlayerSkin.getDefaultSkin(owner) : info.getSkinLocation();
    }
}
