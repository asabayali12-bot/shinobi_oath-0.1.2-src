package dev.shinobioath.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.shinobioath.Oath;
import dev.shinobioath.ability.AbilityService;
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
    private static final KeyMapping[] SLOTS = {key("ability1", 90), key("ability2", 88), key("ability3", 67), key("ability4", 86)};
    private static final KeyMapping[] EYE = {key("genjutsu", 71), key("flame", 72), key("step", 74), key("copy", 75)};
    private static final KeyMapping SHIELD = key("shield", 82);
    private static final KeyMapping CLOAK = key("cloak", 78);
    private static final KeyMapping BURST = key("burst", 85);
    private static final KeyMapping MENU = key("menu", 77);

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::tick);
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        for (KeyMapping k : SLOTS) e.register(k);
        for (KeyMapping k : EYE) e.register(k);
        e.register(SHIELD);
        e.register(CLOAK);
        e.register(BURST);
        e.register(MENU);
    }

    private static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
        for (int i = 1; i <= 4; ++i) if (ClientState.cooldown[i] > 0) ClientState.cooldown[i]--;
        for (int i = 0; i < 4; ++i) {
            while (SLOTS[i].consumeClick()) send(0, i);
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
            g.drawString(font, "Чакра " + d.chakra + "/" + d.maxChakra() + "  Око " + d.eyeStage, 8, 8, 0x66CCFF);
            if (d.spirit > 0) g.drawString(font, "Покров " + d.cloak + "  Контроль " + (int) d.control, 8, 20, 0xFFAA33);
            for (int i = 0; i < 4; i++) {
                int ability = d.slots[i];
                if (ability == 0 || !d.learned(ability)) continue;
                int left = (ClientState.cooldown[ability] + 19) / 20;
                String text = "[" + SLOTS[i].getTranslatedKeyMessage().getString() + "] " + AbilityService.title(d, ability) + (left > 0 ? "  " + left + " с" : "");
                g.drawString(font, text, 8, height - 110 + i * 11, left > 0 ? 0x888888 : 0xFFFFFF);
            }
            if (!ClientState.title.isEmpty()) {
                String line = ClientState.goal;
                var player = Minecraft.getInstance().player;
                if (ClientState.marker && player != null) {
                    double dx = d.targetX + 0.5 - player.getX(), dz = d.targetZ + 0.5 - player.getZ();
                    line += "  (X " + d.targetX + ", Z " + d.targetZ + ", " + (int) Math.sqrt(dx * dx + dz * dz) + " бл.)";
                }
                g.drawString(font, ClientState.title, 8, 36, 0xFFD966);
                g.drawString(font, line, 8, 48, 0xFFFFFF);
            }
        });
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Oath.WARDEN.get(), c -> renderer(c, 1.0f, skin("mire_warden")));
        e.registerEntityRenderer(Oath.MENTOR.get(), c -> renderer(c, 1.0f, skin("mentor")));
        e.registerEntityRenderer(Oath.EXAMINER.get(), c -> renderer(c, 1.15f, skin("dark_examiner")));
        e.registerEntityRenderer(Oath.SPIRIT.get(), c -> renderer(c, 2.5f, new ResourceLocation("minecraft", "textures/entity/player/wide/steve.png")));
    }

    private static <T extends Mob> HumanoidMobRenderer<T, HumanoidModel<T>> renderer(EntityRendererProvider.Context c, float size, ResourceLocation texture) {
        return new HumanoidMobRenderer<T, HumanoidModel<T>>(c, new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER)), 0.5f * size) {
            @Override
            public ResourceLocation getTextureLocation(T e) {
                return texture;
            }

            @Override
            protected void scale(T e, PoseStack pose, float partialTick) {
                pose.scale(size, size, size);
            }
        };
    }

    private static ResourceLocation skin(String name) {
        return new ResourceLocation("shinobi_oath", "textures/entity/" + name + ".png");
    }

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.shinobi_oath." + name, InputConstants.Type.KEYSYM, code, "category.shinobi_oath");
    }
}
