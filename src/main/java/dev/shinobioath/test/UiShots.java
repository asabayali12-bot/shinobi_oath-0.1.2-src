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
            mc.createWorldOpenFlows().createFreshLevel("shots", new LevelSettings("shots", GameType.SURVIVAL, false,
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
            p.teleportTo(level, center.getX() + 0.5, center.getY() + 1, center.getZ() + 4.5, 180.0f, 10.0f);
            var inv = p.getInventory();
            var items = new net.minecraft.world.item.Item[]{dev.shinobioath.Oath.KATANA.get(), dev.shinobioath.Oath.KUNAI.get(), dev.shinobioath.Oath.CLEAVER.get(),
                    dev.shinobioath.Oath.SHURIKEN.get(), dev.shinobioath.Oath.CHAKRA_PILL.get(), dev.shinobioath.Oath.HEADBAND.get(),
                    dev.shinobioath.Oath.VEST.get(), dev.shinobioath.Oath.SANDALS.get()};
            for (int i = 0; i < items.length; i++) inv.setItem(i, new net.minecraft.world.item.ItemStack(items[i]));
            inv.armor.set(3, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.HEADBAND.get()));
            inv.armor.set(2, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.VEST.get()));
            inv.armor.set(0, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.SANDALS.get()));
        });
        if (t == 80) mc.setScreen(null);
        if (t == 100) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var d = dev.shinobioath.data.PlayerData.get(p);
            d.companionLevel = 7;
            d.save(p);
            dev.shinobioath.companion.CompanionService.toggle(p);
            var c = p.serverLevel().getEntitiesOfClass(dev.shinobioath.companion.Companion.class, p.getBoundingBox().inflate(8.0)).get(0);
            c.setNoAi(true);
            c.moveTo(p.getX() + 2.2, p.getY(), p.getZ() - 3.5, 0.0f, 0.0f);
            c.setYHeadRot(0.0f);
            c.setYBodyRot(0.0f);
        });
        if (t == 200) shot(mc, "1_companion");
        if (t == 202) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            p.serverLevel().getEntitiesOfClass(dev.shinobioath.companion.Companion.class, p.getBoundingBox().inflate(8.0))
                    .forEach(c -> c.triggerAnim("action", "slash"));
        });
        if (t >= 204 && t <= 214 && t % 2 == 0) shot(mc, "1b_slash_" + t);
        if (t == 215) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        if (t == 260) shot(mc, "2_armor_katana");
        if (t == 261) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            mc.player.getInventory().selected = 2;
        }
        if (t == 300) shot(mc, "3_cleaver");
        if (t == 301) mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (t == 340) shot(mc, "4_inventory");
        if (t == 341) mc.setScreen(new OathScreen());
        if (t == 380) shot(mc, "5_menu");
        if (t == 381) {
            mc.setScreen(null);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                var level = p.serverLevel();
                level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(32.0)).forEach(net.minecraft.world.entity.Entity::discard);
                p.getInventory().clearContent();
                var types = java.util.List.of(dev.shinobioath.Oath.MENTOR.get(), dev.shinobioath.Oath.SCHOLAR.get(),
                        dev.shinobioath.Oath.WARDEN.get(), dev.shinobioath.Oath.EXAMINER.get(), dev.shinobioath.Oath.REIGO.get());
                for (int i = 0; i < types.size(); i++) {
                    var m = types.get(i).create(level);
                    m.moveTo(p.getX() - 4.0 + i * 2.0, p.getY(), p.getZ() - 5.0, 0.0f, 0.0f);
                    m.setYHeadRot(0.0f);
                    m.setYBodyRot(0.0f);
                    m.setNoAi(true);
                    m.setCustomNameVisible(false);
                    level.addFreshEntity(m);
                }
                p.teleportTo(level, p.getX(), p.getY(), p.getZ(), 180.0f, 5.0f);
            });
        }
        if (t == 440) shot(mc, "6_lineup");
        if (t == 441) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var mobs = p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(16.0));
            String[] names = {"cast", "block", "transform", "victory", "slash"};
            int i = 0;
            for (var m : mobs) if (m instanceof software.bernie.geckolib.animatable.GeoEntity g) g.triggerAnim("action", names[i++ % names.length]);
        });
        if (t >= 446 && t <= 458 && t % 4 == 2) shot(mc, "7_actions_" + t);
        if (t == 470) mc.setScreen(new dev.shinobioath.client.CreatorScreen());
        if (t == 520) shot(mc, "8_creator");
        if (t == 521) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(32.0)).forEach(net.minecraft.world.entity.Entity::discard);
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("name", "Рэйкен");
            tag.putString("clan", "uchiha");
            tag.putInt("hair", 2);
            tag.putInt("hairColor", 3);
            tag.putInt("village", 0);
            tag.putInt("kit", 1);
            dev.shinobioath.character.CharacterService.create(p, tag);
        });
        if (t == 530) {
            mc.setScreen(null);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 580) shot(mc, "9_look");
        if (t == 582) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var d = dev.shinobioath.data.PlayerData.get(p);
            d.ninjaXp = 1300;
            d.chakra = 40;
            d.save(p);
            dev.shinobioath.ability.ChakraService.concentrate(p, true);
        });
        if (t == 620) shot(mc, "10_focus");
        if (t == 621) mc.setScreen(new dev.shinobioath.client.AbilityScreen());
        if (t == 650) shot(mc, "11_abilities");
        if (t == 655) {
            mc.setScreen(new dev.shinobioath.client.JutsuScreen());
        }
        if (t == 680) shot(mc, "12_library");
        if (t == 681) {
            mc.setScreen(null);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                dev.shinobioath.ability.ChakraService.concentrate(p, false);
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.ninjaXp = 3000;
                d.save(p);
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180.0f, 12.0f);
            });
        }
        String[] show = {"RASENGAN", "CHIDORI", "SHADOW_CLONE", "FIREBALL", "WATER_DRAGON", "WIND_BLADES", "EARTH_WALL", "THUNDER", "SHELL_SUMMON", "ILLUSION_MIST", "PUPPETRY", "COUNTER"};
        int step = (t - 700) / 40, part = (t - 700) % 40;
        if (t >= 700 && step < show.length) {
            var technique = dev.shinobioath.jutsu.Technique.valueOf(show[step]);
            if (part == 0) server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                var level = p.serverLevel();
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(32.0), x -> x != p)
                        .forEach(net.minecraft.world.entity.Entity::discard);
                var husk = net.minecraft.world.entity.EntityType.HUSK.create(level);
                husk.moveTo(p.getX(), p.getY(), p.getZ() - (technique.ordinal() == 0 ? 4.0 : 6.0), 0.0f, 0.0f);
                husk.setNoAi(true);
                level.addFreshEntity(husk);
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.chakra = 500;
                d.stamina = 500;
                d.save(p);
            });
            if (part == 5) server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                if (technique.name().equals("WATER_DRAGON") || technique.name().equals("WIND_BLADES")) {
                    p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 165.0f, -14.0f);
                } else {
                    p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180.0f, 12.0f);
                }
                dev.shinobioath.jutsu.TechniqueService.ready(p.getUUID());
                dev.shinobioath.jutsu.TechniqueService.use(p, technique.ordinal());
            });
            if (part == (technique.ordinal() == 7 ? 17 : 13)) shot(mc, "j" + (10 + step));
            if (part == 8 || part == 24) shot(mc, "k" + (10 + step) + "_" + part);
            // взгляд вбок после запуска: снаряд и клоны видны не из-за спины
            boolean side = technique.name().equals("WATER_DRAGON") || technique.name().equals("WIND_BLADES") || technique.name().equals("SHADOW_CLONE");
            if (side && part == 7) server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 225.0f, 5.0f);
            });
            if (side && (part == 10 || part == 11 || part == 30)) shot(mc, "s" + (10 + step) + "_" + part);
        }
        if (t == 700 + show.length * 40 + 10) mc.stop();
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
