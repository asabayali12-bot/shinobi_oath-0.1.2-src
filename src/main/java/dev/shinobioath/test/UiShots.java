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
            d.setRank(dev.shinobioath.data.Rank.JONIN);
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
                d.setRank(dev.shinobioath.data.Rank.KAGE);
                d.save(p);
                p.teleportTo(p.serverLevel(), p.getX(), p.getY(), p.getZ(), 180.0f, 12.0f);
            });
        }
        if (t == 690) {
            mc.setScreen(null);
            server.execute(() -> {
                var p = server.getPlayerList().getPlayers().get(0);
                var level = p.serverLevel();
                var floor = p.blockPosition().above(40);
                for (int fx = -14; fx <= 14; fx++) for (int fz = -14; fz <= 14; fz++) {
                    level.setBlockAndUpdate(floor.offset(fx, -1, fz), net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState());
                }
                p.teleportTo(level, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, 180.0f, 0.0f);
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.ninjaXp = 3000;
                d.setRank(dev.shinobioath.data.Rank.KAGE);
                d.jp = 10000;
                d.forms = (1 << dev.shinobioath.form.Form.values().length) - 1;
                d.form = 0;
                p.getInventory().armor.set(3, net.minecraft.world.item.ItemStack.EMPTY);
                p.getInventory().selected = 8;
                d.save(p);
            });
        }
        combat(mc, server);
    }

    private static final dev.shinobioath.combat.Move[] POSES = {dev.shinobioath.combat.Move.LIGHT1, dev.shinobioath.combat.Move.LIGHT3,
            dev.shinobioath.combat.Move.LIGHT4, dev.shinobioath.combat.Move.HEAVY, dev.shinobioath.combat.Move.SMASH,
            dev.shinobioath.combat.Move.LAUNCHER, dev.shinobioath.combat.Move.SWEEP, dev.shinobioath.combat.Move.AIR2,
            dev.shinobioath.combat.Move.BLOCK, dev.shinobioath.combat.Move.DASH};

    private static void onServer(net.minecraft.client.server.IntegratedServer server, java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
        server.execute(() -> action.accept(server.getPlayerList().getPlayers().get(0)));
    }

    private static net.minecraft.world.entity.Mob spawn(net.minecraft.server.level.ServerPlayer p, net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.Mob> type,
            double dx, double dz, float yaw) {
        var mob = type.create(p.serverLevel());
        mob.moveTo(focus.x + dx, focus.y, focus.z + dz, yaw, 0);
        mob.setNoAi(true);
        mob.yBodyRot = yaw;
        mob.yHeadRot = yaw;
        p.serverLevel().addFreshEntity(mob);
        return mob;
    }

    private static void clear(net.minecraft.server.level.ServerPlayer p) {
        p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(48.0), y -> y != p)
                .forEach(net.minecraft.world.entity.Entity::discard);
    }

    private static void home(net.minecraft.server.level.ServerPlayer p) {
        p.teleportTo(p.serverLevel(), focus.x, focus.y, focus.z, 180.0f, 8.0f);
        p.setHealth(p.getMaxHealth());
    }

    private static void combat(Minecraft mc, net.minecraft.client.server.IntegratedServer server) {
        if (t == 695) {
            mc.setScreen(null);
            focus = mc.player.position();
            onServer(server, p -> {
                clear(p);
                p.getInventory().clearContent();
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.element = "fire";
                d.stamina = d.maxStamina();
                d.save(p);
                home(p);
            });
        }
        // позы приёмов: кадр середины удара держится, пока делается снимок
        int step = (t - 720) / 8, part = (t - 720) % 8;
        if (t >= 720 && step < POSES.length) {
            var move = POSES[step];
            if (t == 720) {
                mc.options.hideGui = true;
                camera(mc, 55.0f, 3.3, 1.1);
            }
            int at = move == dev.shinobioath.combat.Move.BLOCK ? 0 : Math.round(move.ticks * 0.5f) - 1;
            dev.shinobioath.client.ClientState.combat.put(mc.player.getId(), new int[]{move.ordinal(), dev.shinobioath.client.ClientState.ticks - at});
            if (part == 6) shot(mc, "m_" + step + "_" + move.name().toLowerCase(java.util.Locale.ROOT));
        }
        int s = 720 + POSES.length * 8 + 4;
        if (raidStart > 0) {
            raids(mc, server, t - raidStart);
            return;
        }
        if (t == s) {
            dev.shinobioath.client.ClientState.combat.clear();
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            onServer(server, p -> {
                home(p);
                p.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.KATANA.get()));
                p.getInventory().selected = 0;
                spawn(p, net.minecraft.world.entity.EntityType.HUSK, 0.0, -2.6, 0.0f);
            });
            mc.player.getInventory().selected = 0;
            dev.shinobioath.client.CombatClient.toggle(mc);
        }
        if (t == s + 20) {
            for (var e : mc.level.entitiesForRendering()) {
                if (e instanceof net.minecraft.world.entity.monster.Husk) dev.shinobioath.client.CombatClient.lockId = e.getId();
            }
            dev.shinobioath.net.Net.CHANNEL.sendToServer(new dev.shinobioath.net.Net.Input(30, dev.shinobioath.client.CombatClient.lockId));
        }
        if (t == s + 36) shot(mc, "c0_lock");
        if (t == s + 40 || t == s + 49 || t == s + 58) dev.shinobioath.net.Net.CHANNEL.sendToServer(new dev.shinobioath.net.Net.Input(31, 0));
        if (t == s + 63) shot(mc, "c1_fight");
        if (t == s + 90) onServer(server, p -> {
            clear(p);
            home(p);
            for (int i = -1; i <= 1; i++) spawn(p, net.minecraft.world.entity.EntityType.HUSK, i * 3.0, -4.0, 0.0f);
            dev.shinobioath.combat.CombatService.state(p).gauge = 100;
            dev.shinobioath.combat.CombatService.sync(p, 0, 0, 0);
        });
        if (t == s + 105) shot(mc, "c2_ready");
        if (t == s + 106) dev.shinobioath.net.Net.CHANNEL.sendToServer(new dev.shinobioath.net.Net.Input(35, 0));
        if (t == s + 120) shot(mc, "c3_ultimate_charge");
        if (t == s + 134) shot(mc, "c4_ultimate_burst");
        if (t == s + 170) onServer(server, p -> {
            clear(p);
            home(p);
            spawn(p, net.minecraft.world.entity.EntityType.HUSK, 0.0, -2.4, 0.0f).setHealth(3.0f);
        });
        if (t == s + 195) dev.shinobioath.net.Net.CHANNEL.sendToServer(new dev.shinobioath.net.Net.Input(32, 0));
        if (t == s + 209) shot(mc, "c5_finisher");
        if (t == s + 240) {
            dev.shinobioath.client.CombatClient.toggle(mc);
            mc.options.hideGui = true;
            onServer(server, p -> {
                clear(p);
                home(p);
                p.teleportTo(p.serverLevel(), focus.x, focus.y, focus.z + 9.0, 180.0f, 0.0f);
                p.setInvisible(true);
                var kinds = dev.shinobioath.combat.PropEntity.Kind.values();
                for (int i = 0; i < kinds.length; i++) {
                    var prop = (dev.shinobioath.combat.PropEntity) spawn(p, dev.shinobioath.Oath.PROP.get(), 3.6 - i * 1.8, 0.0, 0.0f);
                    prop.setKind(kinds[i]);
                    prop.yBodyRot = 0.0f;
                }
            });
        }
        if (t == s + 270) camera(mc, 0.0f, 6.0, 1.0);
        if (t == s + 285) shot(mc, "c6_props");
        if (t == s + 290) {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            mc.setScreen(new dev.shinobioath.client.CombatScreen());
        }
        if (t == s + 315) shot(mc, "c7_help");
        if (t == s + 325) raidStart = t + 5;
    }

    private static int raidStart;

    /** Боссы по одному, зоны ударов, настоящий бой на арене и меню рейдов. */
    private static void raids(Minecraft mc, net.minecraft.client.server.IntegratedServer server, int r) {
        var kinds = dev.shinobioath.raid.BossKind.values();
        if (r == 0) {
            mc.setScreen(null);
            mc.options.hideGui = true;
        }
        int each = 40, i = r / each, part = r % each;
        if (r >= 0 && i < kinds.length) {
            var kind = kinds[i];
            if (part == 0) onServer(server, p -> {
                clear(p);
                p.setInvisible(true);
                p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                p.teleportTo(p.serverLevel(), focus.x, focus.y + 20, focus.z, 180.0f, 0.0f);
                var boss = (dev.shinobioath.raid.RaidBoss) spawn(p, dev.shinobioath.Oath.RAID_BOSS.get(), 0.0, 0.0, 195.0f);
                boss.setup(kind, boss.position(), 1);
            });
            if (part == 3) {
                boolean big = kind.large();
                camera(mc, 12.0f, big ? 12.0 : 5.0, big ? 2.5 : 0.9);
            }
            if (part == 34) shot(mc, "b_" + i + "_" + kind.id);
            if (kind.large()) {
                if (part == 35) camera(mc, -65.0f, 13.0, 2.5);
                if (part == 39) shot(mc, "b_side");
            }
        }
        int s = kinds.length * each;
        if (r == s) onServer(server, p -> {
            clear(p);
            var kinds2 = dev.shinobioath.raid.RaidMinion.Type.values();
            for (int n = 0; n < 4; n++) {
                var m = (dev.shinobioath.raid.RaidMinion) spawn(p, dev.shinobioath.Oath.RAID_MINION.get(), 3.0 - n * 2.0, 0.0, 190.0f);
                m.preview(kinds2[n]);
            }
        });
        if (r == s + 3) camera(mc, 10.0f, 6.0, 0.8);
        if (r == s + 30) shot(mc, "b_minions");
        if (r == s + 32) {
            mc.setCameraEntity(mc.player);
            onServer(server, p -> {
                clear(p);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setInvisible(false);
                home(p);
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.ninjaXp = 3000;
                d.setRank(dev.shinobioath.data.Rank.KAGE);
                d.save(p);
                dev.shinobioath.raid.RaidService.create(p, 0, true);
            });
        }
        // настоящий бой: зоны ударов на арене
        if (r == s + 42) {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if (r == s + 190) onServer(server, p -> {
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 2000, 4));
            var raid = dev.shinobioath.raid.RaidService.raid(dev.shinobioath.raid.BossKind.GENSAI);
            var at = dev.shinobioath.raid.Arena.floor(dev.shinobioath.raid.BossKind.GENSAI);
            p.teleportTo(p.serverLevel(), at.x, at.y, at.z + 10, 180.0f, 25.0f);
            raid.boss.teleportTo(at.x, at.y, at.z - 2);
            raid.boss.cast(dev.shinobioath.raid.Atk.RAIN, raid.boss.victims());
        });
        if (r == s + 214) shot(mc, "r0_rain");
        if (r == s + 250) onServer(server, p -> {
            var raid = dev.shinobioath.raid.RaidService.raid(dev.shinobioath.raid.BossKind.GENSAI);
            raid.boss.cast(dev.shinobioath.raid.Atk.CONE, raid.boss.victims());
        });
        if (r == s + 268) shot(mc, "r1_cone");
        if (r == s + 300) onServer(server, p -> {
            var raid = dev.shinobioath.raid.RaidService.raid(dev.shinobioath.raid.BossKind.GENSAI);
            raid.boss.cast(dev.shinobioath.raid.Atk.FLOOR, raid.boss.victims());
        });
        if (r == s + 340) shot(mc, "r2_floor");
        if (r == s + 390) onServer(server, p -> {
            var raid = dev.shinobioath.raid.RaidService.raid(dev.shinobioath.raid.BossKind.GENSAI);
            raid.boss.cast(dev.shinobioath.raid.Atk.BEAM, raid.boss.victims());
        });
        if (r == s + 440) shot(mc, "r3_beam");
        if (r == s + 490) {
            mc.options.hideGui = true;
            onServer(server, p -> {
                var at = dev.shinobioath.raid.Arena.floor(dev.shinobioath.raid.BossKind.GENSAI);
                p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                p.teleportTo(p.serverLevel(), at.x, at.y + 22, at.z + 24, 180.0f, 45.0f);
            });
        }
        if (r == s + 550) shot(mc, "r4_arena");
        if (r == s + 560) {
            mc.options.hideGui = false;
            onServer(server, p -> {
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                dev.shinobioath.raid.RaidService.leave(p);
            });
        }
        if (r == s + 600) mc.setScreen(new dev.shinobioath.client.RaidScreen());
        if (r == s + 640) shot(mc, "r5_menu");
        if (r == s + 642) mc.setScreen(new OathScreen());
        if (r == s + 660) shot(mc, "r6_main_menu");
        if (r >= s + 670) war(mc, server, r - (s + 670));
    }

    /** Войска, стычка, аванпост и меню войны. */
    private static void war(Minecraft mc, net.minecraft.client.server.IntegratedServer server, int w) {
        var roles = dev.shinobioath.war.Role.values();
        if (w == 0) {
            mc.setScreen(null);
            mc.options.hideGui = true;
            onServer(server, p -> {
                clear(p);
                p.setInvisible(true);
                p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                p.teleportTo(p.serverLevel(), focus.x, focus.y + 20, focus.z, 180.0f, 0.0f);
                for (int n = 0; n < roles.length; n++) soldier(p, 3.0 - n * 1.5, 0, roles[n]);
            });
        }
        if (w == 3) camera(mc, 8.0f, 5.0, 0.7);
        if (w == 30) shot(mc, "w0_roles");
        if (w == 32) onServer(server, p -> {
            clear(p);
            for (int f = 0; f <= 5; f++) soldier(p, 3.75 - f * 1.5, f, dev.shinobioath.war.Role.GENIN);
        });
        if (w == 60) shot(mc, "w1_sides");
        if (w == 62) onServer(server, p -> {
            clear(p);
            for (int f = 0; f <= 5; f++) soldier(p, 3.75 - f * 1.5, f, dev.shinobioath.war.Role.JONIN);
        });
        if (w == 90) shot(mc, "w2_captains");
        if (w == 92) {
            mc.setCameraEntity(mc.player);
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            onServer(server, p -> {
                clear(p);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.setInvisible(false);
                home(p);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 4000, 4));
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.created = true;
                d.village = 0;
                d.ninjaXp = 3000;
                d.setRank(dev.shinobioath.data.Rank.KAGE);
                d.save(p);
                dev.shinobioath.war.WarService.reset();
                dev.shinobioath.war.WarData.get(p.server).conflicts = false;
                var at = net.minecraft.core.BlockPos.containing(focus.x, focus.y, focus.z - 14);
                dev.shinobioath.war.WarService.skirmish(p.server, dev.shinobioath.war.Battle.Kind.SKIRMISH, at, 0, dev.shinobioath.war.Faction.ROGUES, 6);
            });
        }
        if (w == 130) shot(mc, "w3_battle");
        if (w == 190) shot(mc, "w4_battle_later");
        if (w == 192) onServer(server, p -> {
            dev.shinobioath.war.WarService.reset();
            clear(p);
            home(p);
            var data = dev.shinobioath.war.WarData.get(p.server);
            data.posts.clear();
            dev.shinobioath.war.WarService.ensurePosts(p.server);
            var post = data.posts.get(0);
            post.x = (int) focus.x;
            post.z = (int) focus.z - 12;
        });
        if (w == 260) shot(mc, "w5_post");
        if (w == 262) {
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            onServer(server, p -> dev.shinobioath.war.WarService.take(p, 0));
            mc.setScreen(new dev.shinobioath.client.WarScreen());
        }
        if (w == 310) shot(mc, "w6_menu");
        if (w == 312) mc.setScreen(new OathScreen());
        if (w == 330) shot(mc, "w7_main_menu");
        if (w >= 340) ranks(mc, server, w - 340);
    }

    /** Меню ранга, этапы экзаменов, регалии и кабинет Каге. */
    private static void ranks(Minecraft mc, net.minecraft.client.server.IntegratedServer server, int k) {
        if (k == 0) {
            mc.setScreen(null);
            onServer(server, p -> {
                dev.shinobioath.war.WarService.reset();
                clear(p);
                home(p);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 6000, 4));
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.setRank(dev.shinobioath.data.Rank.GENIN);
                d.ninjaXp = 400;
                java.util.Arrays.fill(d.drills, 2);
                d.contracts[1] = 2;
                d.trials = 0;
                d.save(p);
            });
        }
        if (k == 4) mc.setScreen(new dev.shinobioath.client.RankScreen());
        if (k == 40) shot(mc, "n0_rank");
        if (k == 42) {
            mc.setScreen(null);
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            onServer(server, p -> dev.shinobioath.rank.ExamService.start(p, true));
        }
        if (k == 100) shot(mc, "n1_protect");
        if (k == 102) onServer(server, p -> {
            dev.shinobioath.rank.ExamService.cancel(p);
            var d = dev.shinobioath.data.PlayerData.get(p);
            d.trials = 1 << dev.shinobioath.data.Rank.CHUNIN.ordinal();
            d.save(p);
            dev.shinobioath.rank.ExamService.start(p, false);
        });
        if (k == 140) shot(mc, "n2_quiz");
        if (k == 142) onServer(server, p -> {
            var exam = dev.shinobioath.rank.ExamService.of(p);
            while (exam.step().stage() == dev.shinobioath.rank.ExamService.Stage.QUIZ) dev.shinobioath.rank.ExamService.answer(p, exam.answer);
            p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            var at = dev.shinobioath.rank.ExamGround.at(exam.slot, 0, 24);
            p.teleportTo(p.serverLevel(), at.x, at.y + 8, at.z - 3, 180.0f, 30.0f);
        });
        if (k == 143) mc.options.hideGui = true;
        if (k == 143) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (k == 200) shot(mc, "n3_stealth");
        if (k == 202) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            onServer(server, p -> {
                dev.shinobioath.rank.ExamService.cancel(p);
                p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.setRank(dev.shinobioath.data.Rank.ACADEMY);
                d.ninjaXp = 100;
                d.contracts[0] = 2;
                d.trials = 0;
                d.save(p);
                dev.shinobioath.rank.ExamService.start(p, true);
            });
        }
        if (k == 230) mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        if (k == 260) shot(mc, "n4_targets");
        if (k == 262) {
            mc.options.hideGui = true;
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            onServer(server, p -> {
                dev.shinobioath.rank.ExamService.cancel(p);
                home(p);
                p.getInventory().armor.set(3, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.ANBU_MASK.get()));
                p.getInventory().armor.set(2, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.KAGE_MANTLE.get()));
                p.getInventory().setItem(0, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.ANBU_MASK.get()));
                p.getInventory().setItem(1, new net.minecraft.world.item.ItemStack(dev.shinobioath.Oath.KAGE_MANTLE.get()));
            });
        }
        if (k == 300) shot(mc, "n5_regalia_front");
        if (k == 302) mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        if (k == 320) shot(mc, "n6_regalia_back");
        if (k == 322) {
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            onServer(server, p -> {
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.setRank(dev.shinobioath.data.Rank.KAGE);
                d.reputation[0] = 60;
                d.jp = 500;
                d.save(p);
                dev.shinobioath.rank.KageService.claim(p);
                dev.shinobioath.rank.KageData.get(p.server).seats[0].treasury = 450;
            });
        }
        if (k == 330) mc.setScreen(new dev.shinobioath.client.KageScreen());
        if (k == 380) shot(mc, "n7_kage");
        if (k == 382) mc.setScreen(new dev.shinobioath.client.RankScreen());
        if (k == 420) shot(mc, "n8_rank_kage");
        if (k == 422) mc.setScreen(new OathScreen());
        if (k == 440) shot(mc, "n9_main_menu");
        if (k >= 450) quests(mc, server, k - 450);
    }

    private static void quests(Minecraft mc, net.minecraft.client.server.IntegratedServer server, int k) {
        if (k == 0) {
            mc.setScreen(null);
            mc.options.hideGui = false;
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
            onServer(server, p -> {
                clear(p);
                home(p);
                p.getInventory().armor.set(3, net.minecraft.world.item.ItemStack.EMPTY);
                p.getInventory().armor.set(2, net.minecraft.world.item.ItemStack.EMPTY);
                var d = dev.shinobioath.data.PlayerData.get(p);
                d.clan = "ember";
                d.contract = -1;
                d.warMission = -1;
                d.save(p);
            });
        }
        String[] tabs = {"q1_saga", "q2_side", "q3_missions", "q4_battles", "q5_chronicle"};
        for (int i = 0; i < tabs.length; i++) {
            if (k == 10 + i * 30) {
                dev.shinobioath.client.QuestScreen.tab = i;
                mc.setScreen(new dev.shinobioath.client.QuestScreen());
            }
            if (k == 35 + i * 30) shot(mc, tabs[i]);
        }
        if (k == 160) {
            mc.setScreen(null);
            onServer(server, dev.shinobioath.quest.QuestService::startSaga);
        }
        if (k == 200) shot(mc, "q6_talk");
        if (k == 202) {
            mc.setScreen(null);
            onServer(server, p -> {
                // сразу к сцене последней главы
                var d = dev.shinobioath.data.PlayerData.get(p);
                var saga = dev.shinobioath.quest.QuestService.state(d, dev.shinobioath.quest.QuestService.Track.SAGA);
                saga.putInt("id", 4);
                saga.putInt("step", 2);
                d.save(p);
                dev.shinobioath.quest.QuestService.logout(p);
            });
        }
        if (k == 250) shot(mc, "q7_cutscene_wide");
        if (k == 330) shot(mc, "q8_cutscene_close");
        if (k == 520) onServer(server, p -> {
            dev.shinobioath.quest.QuestService.abandon(p, 0);
            lineup(p, new String[]{"seiran", "issei", "saya", "dzendo", "mokuren", "kurohai", "ancestor", "thief"});
        });
        if (k == 560) {
            mc.options.hideGui = true;
            shot(mc, "q9_story_cast");
        }
        if (k == 562) onServer(server, p -> lineup(p, new String[]{"herbalist", "cartographer", "smith", "elder", "keeper", "kid", "traveler", "outlaw"}));
        if (k == 600) shot(mc, "q10_villagers");
        if (k == 602) {
            mc.options.hideGui = false;
            onServer(server, p -> {
                clearCast(p);
                dev.shinobioath.quest.QuestService.takeCriminal(p, 2);
                var d = dev.shinobioath.data.PlayerData.get(p);
                var job = dev.shinobioath.quest.QuestService.state(d, dev.shinobioath.quest.QuestService.Track.JOB);
                job.putInt("step", 1);
                job.putInt("x", p.getBlockX());
                job.putInt("z", p.getBlockZ());
                d.save(p);
            });
        }
        if (k == 680) shot(mc, "q11_boss_hunt");
        if (k == 682) {
            onServer(server, p -> {
                dev.shinobioath.quest.QuestService.abandon(p, 2);
                dev.shinobioath.quest.ChallengeService.startTrials(p);
            });
        }
        if (k == 780) shot(mc, "q12_tower");
        if (k == 790) mc.stop();
    }

    private static final java.util.List<net.minecraft.world.entity.Entity> CAST = new java.util.ArrayList<>();

    private static void clearCast(net.minecraft.server.level.ServerPlayer p) {
        CAST.forEach(net.minecraft.world.entity.Entity::discard);
        CAST.clear();
    }

    /** Все облики в ряд перед игроком. */
    private static void lineup(net.minecraft.server.level.ServerPlayer p, String[] skins) {
        clearCast(p);
        var level = p.serverLevel();
        p.teleportTo(level, p.getX(), p.getY(), p.getZ(), 180.0f, 5.0f);
        for (int i = 0; i < skins.length; i++) {
            var ninja = dev.shinobioath.rank.ExamNinja.create(level);
            ninja.setup(dev.shinobioath.rank.ExamNinja.Mode.ACTOR, 0, p.getUUID(), 1.0, () -> true, skins[i]);
            ninja.story(skins[i], 1.0f);
            ninja.moveTo(p.getX() + (i - (skins.length - 1) / 2.0) * 1.25, p.getY(), p.getZ() - 5.0, 0, 0);
            ninja.yHeadRot = ninja.yBodyRot = 0;
            level.addFreshEntity(ninja);
            CAST.add(ninja);
        }
    }

    private static void soldier(net.minecraft.server.level.ServerPlayer p, double dx, int faction, dev.shinobioath.war.Role role) {
        var w = (dev.shinobioath.war.WarNinja) spawn(p, dev.shinobioath.Oath.WAR_NINJA.get(), dx, 0.0, 190.0f);
        w.preview(faction, role);
    }

    /** Точка, вокруг которой ставить камеру; null — сам игрок. */
    private static net.minecraft.world.phys.Vec3 focus;

    /** Камера-стойка на расстоянии от игрока, смотрящая на него. */
    private static void camera(net.minecraft.client.Minecraft mc, float yaw, double far, double high) {
        var stand = new net.minecraft.world.entity.decoration.ArmorStand(net.minecraft.world.entity.EntityType.ARMOR_STAND, mc.level);
        double a = Math.toRadians(yaw);
        var at = focus != null ? focus : mc.player.position();
        double x = at.x + Math.sin(a) * far, z = at.z - Math.cos(a) * far;
        double y = at.y + high + far * 0.12 - stand.getEyeHeight();
        stand.moveTo(x, y, z, yaw, 7.0f);
        stand.setOldPosAndRot();
        stand.yHeadRot = yaw;
        stand.yHeadRotO = yaw;
        mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        mc.setCameraEntity(stand);
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
