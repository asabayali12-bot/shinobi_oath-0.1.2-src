package dev.shinobioath.test;

import dev.shinobioath.client.OathScreen;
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
        var server = mc.getSingleplayerServer();
        if (t == 60) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var level = p.serverLevel();
            level.setDayTime(5000);
            var top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, p.blockPosition());
            var center = top.below().offset(0, 0, 30);
            dev.shinobioath.village.VillageBuilder.build(level, center);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            p.teleportTo(level, center.getX() + 0.5, center.getY() + 30, center.getZ() + 36.5, 180.0f, 40.0f);
        });
        if (t == 80) {
            mc.setScreen(null);
            mc.options.hideGui = true;
        }
        if (t == 300) shot(mc, "1_village_above");
        if (t == 301) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var c = dev.shinobioath.village.VillageData.get(p.serverLevel()).center();
            p.teleportTo(p.serverLevel(), c.getX() + 0.5, c.getY() + 4, c.getZ() + 12.5, 180.0f, 8.0f);
        });
        if (t == 400) shot(mc, "2_square");
        if (t == 401) {
            mc.options.hideGui = false;
            mc.setScreen(new OathScreen());
        }
        if (t == 440) shot(mc, "3_menu");
        if (t == 460) mc.stop();
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
