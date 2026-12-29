package dev.shinobioath.test;

import dev.shinobioath.client.AbilityScreen;
import dev.shinobioath.client.ClientState;
import dev.shinobioath.client.OathScreen;
import dev.shinobioath.client.SkillScreen;
import dev.shinobioath.data.PlayerData;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Открывает мир, проходит по экранам и делает снимки. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class UiShots {
    private static boolean started;
    private static int t;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || System.getProperty("shinobi.shots") == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (!started && mc.screen instanceof TitleScreen && mc.getOverlay() == null) {
            started = true;
            mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.CREATIVE, false,
                    Difficulty.NORMAL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                    new WorldOptions(1L, false, false), WorldPresets::createNormalWorldDimensions);
            return;
        }
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        t++;
        if (t == 100) {
            mc.setScreen(null);
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                PlayerData d = PlayerData.get(p);
                d.clan = "ember";
                d.eyeStage = 4;
                d.jp = 460;
                d.slots = new int[]{1, 2, 5, 6, 7, 9, 0};
                d.save(p);
            });
        }
        if (t == 200) shot(mc, "1_hud");
        if (t == 201) mc.setScreen(new AbilityScreen());
        if (t == 240) shot(mc, "2_slots");
        if (t == 241) mc.setScreen(new SkillScreen());
        if (t == 280) shot(mc, "3_tree");
        if (t == 281) mc.setScreen(new OathScreen());
        if (t == 320) shot(mc, "4_menu");
        if (t == 321) {
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        for (int i = 0; i < 4; i++) {
            if (t == 360 + i * 30) ClientState.animate(mc.player.getId(), i);
            if (t == 368 + i * 30) shot(mc, "5_pose" + i);
        }
        if (t == 500) mc.stop();
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
