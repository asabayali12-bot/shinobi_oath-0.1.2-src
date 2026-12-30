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
        if (t == 690) server.execute(() -> {
            var p = server.getPlayerList().getPlayers().get(0);
            var d = dev.shinobioath.data.PlayerData.get(p);
            d.ninjaXp = 3000;
            d.clan = "uchiha";
            d.jp = 1000;
            p.getInventory().armor.set(3, net.minecraft.world.item.ItemStack.EMPTY);
            d.save(p);
            dev.shinobioath.eye.Doujutsu.improve(p, 0);
            p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180.0f, 0.0f);
        });
        if (t == 691) {
            mc.setScreen(null);
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 720) shot(mc, "e1_awaken");
        if (t == 760) mc.setScreen(new dev.shinobioath.client.EyeScreen());
        if (t == 790) shot(mc, "e2_screen");
        String[] show = {"A0", "A3", "A6", "A7", "A12", "A15"};
        int step = (t - 800) / 40, part = (t - 800) % 40;
        if (t >= 800 && step < show.length) {
            var ability = dev.shinobioath.eye.EyeAbility.valueOf(show[step]);
            if (part == 0) {
                mc.setScreen(null);
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                server.execute(() -> {
                    var p = server.getPlayerList().getPlayers().get(0);
                    p.removeAllEffects();
                    p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(32.0), y -> y != p)
                            .forEach(net.minecraft.world.entity.Entity::discard);
                    var d = dev.shinobioath.data.PlayerData.get(p);
                    d.dojutsu = ability.eye.ordinal();
                    d.eyeStages[d.dojutsu] = ability.eye.stages.length;
                    d.chakra = 225;
                    d.save(p);
                    p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180.0f, 15.0f);
                });
            }
            if (part == 8) server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                dev.shinobioath.eye.Doujutsu.ready(p.getUUID());
                dev.shinobioath.eye.Doujutsu.use(p, ability);
            });
                        if (part == 9 && show[step].equals("A7")) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            if (part == 13) shot(mc, "e3_" + ability.name());
        }
        if (t == 800 + show.length * 40 + 10) mc.stop();
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
