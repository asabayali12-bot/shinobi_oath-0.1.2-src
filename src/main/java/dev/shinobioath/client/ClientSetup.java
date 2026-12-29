package dev.shinobioath.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.shinobioath.Oath;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = "shinobi_oath", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private static final KeyMapping[] SEALS = {key("seal1", 90), key("seal2", 88), key("seal3", 67), key("seal4", 86)};
    private static final KeyMapping NEXT = key("page", 66);
    private static final KeyMapping[] EYE = {key("genjutsu", 71), key("flame", 72), key("step", 74), key("copy", 75)};
    private static final KeyMapping SHIELD = key("shield", 82);
    private static final KeyMapping CLOAK = key("cloak", 78);
    private static final KeyMapping BURST = key("burst", 85);
    private static final KeyMapping MENU = key("menu", 77);
    private static int page;
    private static int idle;

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::tick);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        for (KeyMapping k : SEALS) e.register(k);
        for (KeyMapping k : EYE) e.register(k);
        e.register(NEXT);
        e.register(SHIELD);
        e.register(CLOAK);
        e.register(BURST);
        e.register(MENU);
    }

    private static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
        // через 4 секунды без печатей возвращаемся на первую страницу
        if (++idle > 80) page = 0;
        while (NEXT.consumeClick()) {
            page = (page + 1) % 3;
            idle = 0;
        }
        for (int i = 0; i < 4; ++i) {
            while (SEALS[i].consumeClick()) {
                send(0, page * 4 + i);
                idle = 0;
            }
            while (EYE[i].consumeClick()) send(1, i);
        }
        while (MENU.consumeClick()) {
            if (Minecraft.getInstance().screen == null) Minecraft.getInstance().setScreen(new OathScreen());
        }
        while (SHIELD.consumeClick()) send(1, 4);
        while (CLOAK.consumeClick()) send(2, 0);
        while (BURST.consumeClick()) send(2, 1);
    }

    private static void send(int kind, int value) {
        Net.CHANNEL.sendToServer(new Net.Input(kind, value));
    }

    @SubscribeEvent
    public static void hud(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("hud", (gui, g, partialTick, width, height) -> {
            if (Minecraft.getInstance().options.hideGui) return;
            PlayerData d = ClientState.data;
            Font font = Minecraft.getInstance().font;
            g.drawString(font, "Чакра " + d.chakra + "/" + d.maxChakra() + "  Око " + d.eyeStage + "  Печати " + (page + 1) + "/3", 8, 8, 0x66CCFF);
            if (d.spirit > 0) g.drawString(font, "Покров " + d.cloak + "  Контроль " + (int) d.control, 8, 20, 0xFFAA33);
        });
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Oath.WARDEN.get(), c -> renderer(c, 1.0f));
        e.registerEntityRenderer(Oath.SPIRIT.get(), c -> renderer(c, 2.5f));
    }

    private static <T extends Mob> HumanoidMobRenderer<T, HumanoidModel<T>> renderer(EntityRendererProvider.Context c, float size) {
        return new HumanoidMobRenderer<T, HumanoidModel<T>>(c, new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER)), 0.5f * size) {
            @Override
            public ResourceLocation getTextureLocation(T e) {
                return new ResourceLocation("minecraft", "textures/entity/player/wide/steve.png");
            }

            @Override
            protected void scale(T e, PoseStack pose, float partialTick) {
                pose.scale(size, size, size);
            }
        };
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.shinobi_oath." + name, InputConstants.Type.KEYSYM, code, "category.shinobi_oath");
    }
}
