package dev.shinobioath.client;

import net.minecraft.world.item.ItemStack;
import dev.shinobioath.companion.Companion;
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
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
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
    private static final KeyMapping[] SLOTS = {key("ability1", 90), key("ability2", 88), key("ability3", 67), key("ability4", 86),
            key("ability5", 71), key("ability6", 72), key("ability7", 74)};
    private static final KeyMapping MENU = key("menu", 77);
    private static final KeyMapping FOCUS = key("concentrate", 82);
    private static boolean focusing;
    private static final KeyMapping EYES = key("eyes", 89);
    private static final KeyMapping TRANSFORM = key("transform", 66);
    private static final KeyMapping VESSEL = key("vessel", 78);

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent e) {
        MinecraftForge.EVENT_BUS.addListener(ClientSetup::tick);
    }

    @SubscribeEvent
    public static void layers(EntityRenderersEvent.AddLayers e) {
        for (String skin : e.getSkins()) {
            if (e.getSkin(skin) instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer renderer) {
                renderer.addLayer(new LookLayer(renderer));
                renderer.addLayer(new FormLayer(renderer));
            }
        }
    }

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent e) {
        for (KeyMapping k : SLOTS) e.register(k);
        e.register(MENU);
        e.register(FOCUS);
        e.register(EYES);
        e.register(TRANSFORM);
        e.register(VESSEL);
        e.register(CombatClient.STANCE);
        e.register(CombatClient.GUARD);
    }

    private static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
        ClientState.ticks++;
        for (int i = 1; i < 128; ++i) if (ClientState.cooldown[i] > 0) ClientState.cooldown[i]--;
        for (int i = 0; i < SLOTS.length; ++i) {
            while (SLOTS[i].consumeClick()) send(0, i);
        }
        if (ClientState.openQuiz) {
            ClientState.openQuiz = false;
            if (!(Minecraft.getInstance().screen instanceof ExamScreen)) Minecraft.getInstance().setScreen(new ExamScreen());
        }
        if (ClientState.openTalk) {
            ClientState.openTalk = false;
            if (!(Minecraft.getInstance().screen instanceof TalkScreen)) Minecraft.getInstance().setScreen(new TalkScreen());
        }
        if (ClientState.openCreator && Minecraft.getInstance().screen == null) {
            ClientState.openCreator = false;
            Minecraft.getInstance().setScreen(new CreatorScreen());
        }
        // клавиша концентрации действует, пока её держат
        boolean focus = FOCUS.isDown() && Minecraft.getInstance().screen == null;
        if (focus != focusing) {
            focusing = focus;
            send(7, focus ? 1 : 0);
        }
        while (EYES.consumeClick()) send(11, 0);
        while (TRANSFORM.consumeClick()) send(12, 0);
        while (VESSEL.consumeClick()) send(17, 0);
        while (MENU.consumeClick()) {
            if (Minecraft.getInstance().screen == null) Minecraft.getInstance().setScreen(new OathScreen());
        }
    }

    private static void bar(net.minecraft.client.gui.GuiGraphics g, Font font, int x, int y, int value, int max, int color, String name) {
        int width = 110, filled = max <= 0 ? 0 : Math.min(width - 2, (width - 2) * value / max);
        g.fill(x, y, x + width, y + 11, 0xC0101018);
        g.fill(x + 1, y + 1, x + 1 + filled, y + 10, color);
        g.drawString(font, name + value + "/" + max, x + 4, y + 2, 0xFFFFFF);
    }

    static KeyMapping slotKey(int slot) { return SLOTS[slot]; }

    private static void send(int kind, int value) {
        Net.CHANNEL.sendToServer(new Net.Input(kind, value));
    }

    @SubscribeEvent
    public static void hud(RegisterGuiOverlaysEvent e) {
        e.registerAboveAll("hud", (gui, g, partialTick, width, height) -> {
            if (Minecraft.getInstance().options.hideGui || Cinema.playing()) return;
            PlayerData d = ClientState.data;
            var eye = dev.shinobioath.eye.EyeKind.of(d.dojutsu);
            if (ClientState.eyesActive && eye != null) {
                // цветная кайма по краям экрана, пока глаза активны
                int tint = (eye == dev.shinobioath.eye.EyeKind.ECLIPSE ? eye.pattern : eye.color) & 0xFFFFFF;
                for (int i = 0; i < 4; i++) {
                    int a = (44 - i * 10) << 24, w = i * 4;
                    g.fill(w, w, width - w, w + 4, a | tint);
                    g.fill(w, height - w - 4, width - w, height - w, a | tint);
                    g.fill(w, w + 4, w + 4, height - w - 4, a | tint);
                    g.fill(width - w - 4, w + 4, width - w, height - w - 4, a | tint);
                }
                g.blit(new net.minecraft.resources.ResourceLocation("shinobi_oath", "textures/gui/eye/" + eye.id() + "_" + d.eyeStages[d.dojutsu] + ".png"),
                        124, 6, 0, 0, 24, 24, 24, 24);
            }
            Font font = Minecraft.getInstance().font;
            CombatClient.hud(g, font, width, height);
            g.drawString(font, d.rank().title + "   Око " + d.eyeStage, 8, 6, 0xFFD966);
            bar(g, font, 8, 17, d.chakra, d.maxChakra(), 0xFF2E86DE, "Чакра ");
            bar(g, font, 8, 29, d.stamina, d.maxStamina(), 0xFF3FA34D, "Силы ");
            var beast = dev.shinobioath.beast.BeastKind.of(d.beast);
            if (beast != null && ClientState.title.isEmpty()) g.drawString(font, beast.title + "  связь " + d.bond, 8, d.spirit > 0 ? 54 : 42, beast.color);
            if (d.spirit > 0) g.drawString(font, "Покров " + d.cloak + "  Контроль " + (int) d.control, 8, 42, 0xFFAA33);
            // столбик у правого края не закрывает обзор и сообщения над панелью предметов
            int top = height / 2 - SLOTS.length * Slots.SIZE / 2;
            for (int i = 0; i < SLOTS.length; i++) {
                int ability = d.slots[i], x = width - Slots.SIZE - 4, y = top + i * Slots.SIZE;
                boolean learned = ability > 0 && d.learned(ability);
                var form = dev.shinobioath.form.Form.of(ClientState.activeForm);
                if (form != null && i >= dev.shinobioath.form.Form.FIRST_SLOT) {
                    ability = form.ability(i - dev.shinobioath.form.Form.FIRST_SLOT).number();
                    learned = true;
                }
                Slots.draw(g, x, y, ability, learned, false);
                int left = ability >= 1 && ability < 128 ? (ClientState.cooldown[ability] + 19) / 20 : 0;
                if (left > 0) {
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 200);
                    g.fill(x + 1, y + 1, x + Slots.SIZE - 1, y + Slots.SIZE - 1, 0x90000000);
                    g.drawCenteredString(font, String.valueOf(left), x + Slots.SIZE / 2, y + 6, 0xFFFFFF);
                    g.pose().popPose();
                } else {
                    String key = SLOTS[i].getTranslatedKeyMessage().getString();
                    Slots.label(g, font, x, y, key.length() > 3 ? key.substring(0, 3) : key);
                }
            }
            if (!ClientState.title.isEmpty()) {
                String line = ClientState.goal;
                var player = Minecraft.getInstance().player;
                if (ClientState.marker && player != null) {
                    double dx = d.targetX + 0.5 - player.getX(), dz = d.targetZ + 0.5 - player.getZ();
                    line += "  (X " + d.targetX + ", Z " + d.targetZ + ", " + (int) Math.sqrt(dx * dx + dz * dz) + " бл.)";
                }
                g.drawString(font, ClientState.title, 8, 56, 0xFFD966);
                g.drawString(font, line, 8, 68, 0xFFFFFF);
            }
            // активные задания под заданием наставника
            int row = ClientState.title.isEmpty() ? 68 : 82;
            var self = Minecraft.getInstance().player;
            for (int i = 0; i < ClientState.trackers.size() && self != null; i++) {
                var quest = ClientState.trackers.getCompound(i);
                String goal = quest.getString("goal");
                if (quest.contains("x")) {
                    double dx = quest.getInt("x") + 0.5 - self.getX(), dz = quest.getInt("z") + 0.5 - self.getZ();
                    goal += "  (X " + quest.getInt("x") + ", Z " + quest.getInt("z") + ", " + (int) Math.sqrt(dx * dx + dz * dz) + " бл.)";
                }
                g.drawString(font, quest.getString("title"), 8, row, 0xFFD966);
                g.drawString(font, goal, 8, row + 11, 0xFFFFFF);
                row += 25;
            }
        });
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(Oath.WARDEN.get(), c -> new ShinobiRenderer<>(c, "mire_warden", 1.15f, m -> new ItemStack(Oath.CLEAVER.get())));
        e.registerEntityRenderer(Oath.MENTOR.get(), c -> new ShinobiRenderer<>(c, "mentor", 1.0f, m -> ItemStack.EMPTY));
        e.registerEntityRenderer(Oath.COMPANION.get(), c -> new ShinobiRenderer<>(c, "companion", 0.95f, Companion::getMainHandItem));
        e.registerEntityRenderer(Oath.THROWN_SHURIKEN.get(), ThrownItemRenderer::new);
        e.registerEntityRenderer(Oath.JUTSU_EFFECT.get(), EffectRenderer::new);
        e.registerEntityRenderer(Oath.FORM_AVATAR.get(), FormAvatarRenderer::new);
        e.registerEntityRenderer(Oath.BEAST.get(), BeastRenderer::new);
        e.registerEntityRenderer(Oath.PROP.get(), PropRenderer::new);
        e.registerEntityRenderer(Oath.RAID_BOSS.get(), RaidRenderer::boss);
        e.registerEntityRenderer(Oath.RAID_MINION.get(), RaidRenderer::minion);
        e.registerEntityRenderer(Oath.WAR_NINJA.get(), WarRenderer::new);
        e.registerEntityRenderer(Oath.EXAM_NINJA.get(), WarRenderer::new);
        e.registerEntityRenderer(Oath.QUEST_NPC.get(), WarRenderer::new);
        e.registerEntityRenderer(Oath.TARGET_POST.get(), TargetPostRenderer::new);
        e.registerEntityRenderer(Oath.PACT.get(), ctx -> new PactRenderer<>(ctx));
        e.registerEntityRenderer(Oath.PACT_CHAMPION.get(), ctx -> new PactRenderer<>(ctx));
        e.registerEntityRenderer(Oath.SHADOW_CLONE.get(), CloneRenderer::new);
        e.registerEntityRenderer(Oath.SHELL_BEAST.get(), ctx -> new ShinobiRenderer<>(ctx, "shell_beast", 1.2f, m -> ItemStack.EMPTY));
        e.registerEntityRenderer(Oath.SCHOLAR.get(), c -> new ShinobiRenderer<>(c, "scholar", 0.95f, m -> ItemStack.EMPTY));
        e.registerEntityRenderer(Oath.REIGO.get(), c -> new ShinobiRenderer<>(c, "reigo", 1.1f, m -> new ItemStack(Oath.KATANA.get())));
        e.registerEntityRenderer(Oath.EXAMINER.get(), c -> new ShinobiRenderer<>(c, "dark_examiner", 1.15f, m -> new ItemStack(Oath.KUNAI.get())));
        e.registerEntityRenderer(Oath.SPIRIT.get(), c -> renderer(c, 2.5f, new ResourceLocation("minecraft", "textures/entity/player/wide/steve.png")));
    }

    private static <T extends Mob> HumanoidMobRenderer<T, HumanoidModel<T>> renderer(EntityRendererProvider.Context c, float size, ResourceLocation texture) {
        return new HumanoidMobRenderer<T, HumanoidModel<T>>(c, new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER)), 0.5f * size) {
            {
                // броня на теле, как у игрока
                addLayer(new HumanoidArmorLayer<>(this, new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                        new HumanoidModel<>(c.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), c.getModelManager()));
            }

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
