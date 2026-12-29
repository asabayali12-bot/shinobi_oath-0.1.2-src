package dev.shinobioath.test;

import com.mojang.authlib.GameProfile;
import dev.shinobioath.Oath;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.mission.MissionService;
import dev.shinobioath.mission.Missions;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/** Проходит все миссии на сервере. В готовый jar не попадает. */
@GameTestHolder("shinobi_oath")
@PrefixGameTestTemplate(false)
public class MissionTests {
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void allMissions(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        level.setDayTime(18000);
        // у стандартного тестового игрока нет сетевого канала, поэтому подключаем свой
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "tester"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, p);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 1, 4));
        p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        helper.assertTrue(Missions.all().size() == 8, "expected 8 missions, got " + Missions.all().size());
        helper.assertTrue(Oath.MENTOR.get().spawn(level, at, MobSpawnType.EVENT) != null, "mentor did not spawn");
        for (int i = 0; i < Missions.all().size(); i++) {
            MissionService.talk(p);
            for (var o : Missions.all().get(i).objectives()) {
                PlayerData d = PlayerData.get(p);
                if (o.type().equals("reach")) {
                    d.targetX = p.getBlockX();
                    d.targetZ = p.getBlockZ();
                    d.save(p);
                    MissionService.tick(p);
                } else if (o.type().equals("kill")) {
                    MissionService.tick(p);
                    var mobs = level.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(64.0),
                            m -> m.isAlive() && m.getPersistentData().contains("shinobi_oath_mission"));
                    helper.assertTrue(mobs.size() == o.count(), "mission " + (i + 1) + ": spawned " + mobs.size());
                    mobs.forEach(m -> m.hurt(p.damageSources().playerAttack(p), 10000.0f));
                } else {
                    var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(o.target()));
                    p.getInventory().add(new ItemStack(item, o.count()));
                    MissionService.talk(p);
                }
            }
            if (PlayerData.get(p).quest == i) MissionService.talk(p);
            helper.assertTrue(PlayerData.get(p).quest == i + 1, "mission " + (i + 1) + " not completed, step " + PlayerData.get(p).step);
        }
        helper.succeed();
    }
}
