package dev.shinobioath.test;

import com.mojang.authlib.GameProfile;
import dev.shinobioath.Oath;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.raid.Arena;
import dev.shinobioath.raid.Atk;
import dev.shinobioath.raid.BossKind;
import dev.shinobioath.raid.RaidBoss;
import dev.shinobioath.raid.RaidService;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import dev.shinobioath.combat.BossPhases;
import dev.shinobioath.combat.CombatService;
import dev.shinobioath.combat.PropEntity;
import dev.shinobioath.mission.MissionService;
import dev.shinobioath.mission.Missions;
import dev.shinobioath.jutsu.Jutsu;
import dev.shinobioath.form.Form;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.pact.Creature;
import dev.shinobioath.pact.Pact;
import dev.shinobioath.pact.PactService;
import dev.shinobioath.pact.PactSkills;
import dev.shinobioath.Oath;
import dev.shinobioath.beast.BeastAttacks;
import dev.shinobioath.beast.BeastEntity;
import dev.shinobioath.beast.BeastKind;
import dev.shinobioath.beast.BeastService;
import dev.shinobioath.beast.BeastWorld;
import dev.shinobioath.form.FormAvatar;
import dev.shinobioath.form.TransformService;
import net.minecraft.world.entity.ai.attributes.Attributes;
import dev.shinobioath.eye.Doujutsu;
import dev.shinobioath.eye.EyeAbility;
import dev.shinobioath.eye.EyeKind;
import dev.shinobioath.jutsu.Technique;
import dev.shinobioath.jutsu.TechniqueService;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.data.Rank;
import dev.shinobioath.character.CharacterService;
import dev.shinobioath.anim.ShinobiAnims;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.companion.CompanionService;
import dev.shinobioath.village.VillageBuilder;
import dev.shinobioath.village.VillageService;
import net.minecraft.world.level.block.Blocks;
import dev.shinobioath.ability.AbilityService;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.Skill;
import dev.shinobioath.skill.SkillService;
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

import dev.shinobioath.war.Battle;
import dev.shinobioath.war.Faction;
import dev.shinobioath.war.Role;
import dev.shinobioath.war.WarData;
import dev.shinobioath.war.WarNinja;
import dev.shinobioath.war.WarService;

import dev.shinobioath.rank.ContractService;
import dev.shinobioath.rank.ExamNinja;
import dev.shinobioath.rank.ExamService;
import dev.shinobioath.rank.KageData;
import dev.shinobioath.rank.KageService;
import dev.shinobioath.rank.TargetPost;
import dev.shinobioath.rank.TrainingService;
import dev.shinobioath.quest.ChallengeService;
import dev.shinobioath.quest.Generator;
import dev.shinobioath.quest.QuestNpc;
import dev.shinobioath.quest.QuestService;
import dev.shinobioath.quest.Saga;
import dev.shinobioath.quest.Side;
import dev.shinobioath.quest.WorldState;
import java.util.UUID;

/** Проходит все миссии на сервере. В готовый jar не попадает. */
@GameTestHolder("shinobi_oath")
@PrefixGameTestTemplate(false)
public class MissionTests {
    // у стандартного тестового игрока нет сетевого канала, поэтому подключаем свой
    private static ServerPlayer player(GameTestHelper helper) {
        var level = helper.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "tester"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, p);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return p;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void scrollSkillsAndJutsu(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        helper.assertTrue(PlayerData.get(p).scrollGiven, "scroll was not given on login");
        SkillService.roll(p);
        helper.assertTrue(Clan.byId(PlayerData.get(p).clan) != null, "no clan after scroll");

        PlayerData d = PlayerData.get(p);
        d.clan = "none";
        d.jp = 1000;
        d.save(p);
        SkillService.buy(p, Skill.CHAKRA_2.ordinal());
        helper.assertTrue(PlayerData.get(p).skills == 0, "bought a locked skill");
        SkillService.buy(p, Skill.CHAKRA_1.ordinal());
        SkillService.buy(p, Skill.BODY_1.ordinal());
        d = PlayerData.get(p);
        helper.assertTrue(d.jp == 900 && d.maxChakra() == 125, "wrong result: jp " + d.jp + ", chakra " + d.maxChakra());
        helper.assertTrue(p.getMaxHealth() == 24.0f, "health bonus " + p.getMaxHealth());

        for (Jutsu j : Jutsu.values()) {
            d = PlayerData.get(p);
            d.element = j.element();
            d.chakra = d.maxChakra();
            d.save(p);
            helper.assertTrue(j.cast(p), j + " did not cast");
            helper.assertTrue(PlayerData.get(p).chakra < d.maxChakra(), j + " did not spend chakra");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void clanAbilities(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 2));
        for (Clan clan : Clan.values()) {
            AbilityService.forget(p.getUUID());
            PlayerData d = PlayerData.get(p);
            d.clan = clan.id;
            d.element = "wind";
            d.skills = 0;
            d.jp = 1000;
            d.save(p);
            SkillService.buy(p, Skill.ABILITY_2.ordinal());
            SkillService.buy(p, Skill.ABILITY_3.ordinal());
            for (int ability = 1; ability <= 4; ability++) AbilityService.assign(p, ability, ability - 1);
            for (int slot = 0; slot < 4; slot++) {
                p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                p.setYRot(0);
                p.setYHeadRot(0);
                p.setXRot(0);
                var target = EntityType.HUSK.spawn(level, at.south(3), MobSpawnType.EVENT);
                // цель всегда взрослая и на одном месте: детёныша взгляд по горизонтали не задевает
                target.setBaby(false);
                target.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 3.5, 0.0f, 0.0f);
                d = PlayerData.get(p);
                d.chakra = d.maxChakra();
                d.save(p);
                AbilityService.use(p, slot);
                int after = PlayerData.get(p).chakra;
                helper.assertTrue(after < d.maxChakra(), clan + " slot " + slot + " did not work");
                AbilityService.use(p, slot);
                helper.assertTrue(PlayerData.get(p).chakra == after, clan + " slot " + slot + " ignored cooldown");
                target.discard();
            }
            level.getEntitiesOfClass(IronGolem.class, p.getBoundingBox().inflate(32.0)).forEach(IronGolem::discard);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void sevenSlots(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        PlayerData d = PlayerData.get(p);
        d.eyeStage = 5;
        d.save(p);
        AbilityService.assign(p, 9, 6);
        helper.assertTrue(PlayerData.get(p).slots[6] == 9, "eye shield not in slot 7");
        AbilityService.assign(p, 1, 6);
        d = PlayerData.get(p);
        helper.assertTrue(d.slots[6] == 1 && d.slots[0] == 9, "slots did not swap");
        AbilityService.use(p, 0);
        AbilityService.clear(p, 6);
        helper.assertTrue(PlayerData.get(p).slots[6] == 0, "slot not cleared");
        AbilityService.assign(p, 10, 2);
        helper.assertTrue(PlayerData.get(p).slots[2] == 0, "assigned a locked ability");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "village", timeoutTicks = 200)
    public static void village(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4)).offset(200, 60, 200);
        // площадка может задевать блоки соседних тестов: сначала очищаем её
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(center.offset(-18, -3, -18), center.offset(18, 10, 18))) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        helper.assertTrue(!VillageBuilder.occupied(level, center), "empty area reported as occupied");
        VillageBuilder.build(level, center);
        helper.assertTrue(level.getBlockState(center.offset(VillageBuilder.BOARD)).is(Blocks.LECTERN), "no mission board");
        helper.assertTrue(level.getBlockState(center.offset(VillageBuilder.SPRING).below()).is(Blocks.WATER), "no spring");
        helper.assertTrue(VillageService.isBoard(level, center.offset(VillageBuilder.BOARD)), "board not recognised");
        level.setBlockAndUpdate(center.offset(0, 1, 0), Blocks.CHEST.defaultBlockState());
        helper.assertTrue(VillageBuilder.occupied(level, center), "a chest must block building");
        VillageService.useBoard(p);
        for (int i = 0; i < VillageService.BOUNTY_GOAL; i++) {
            var husk = EntityType.HUSK.create(level);
            VillageService.onKill(p, husk);
        }
        PlayerData d = PlayerData.get(p);
        helper.assertTrue(!d.bountyActive && d.jp == VillageService.BOUNTY_JP, "bounty not paid: " + d.jp);
        VillageService.useBoard(p);
        helper.assertTrue(!PlayerData.get(p).bountyActive, "second bounty on the same day");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "companion", timeoutTicks = 600)
    public static void companionFightsAndLevels(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        for (String name : new String[]{"kunai", "katana", "cleaver", "shuriken", "chakra_pill", "ninja_headband", "ninja_vest", "ninja_sandals"}) {
            helper.assertTrue(level.getRecipeManager().byKey(new ResourceLocation("shinobi_oath", name)).isPresent(), "no recipe " + name);
        }
        CompanionService.toggle(p);
        var found = level.getEntitiesOfClass(Companion.class, p.getBoundingBox().inflate(16.0), c -> p.getUUID().equals(c.owner()));
        helper.assertTrue(found.size() == 1, "companion not summoned");
        Companion c = found.get(0);
        var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
        husk.setBaby(false);
        husk.setNoAi(true);
        husk.setHealth(6.0f);
        helper.succeedWhen(() -> {
            helper.assertTrue(!husk.isAlive(), "companion has not beaten the husk, health " + husk.getHealth());
            helper.assertTrue(PlayerData.get(p).companionXp > 0, "no experience");
            CompanionService.addXp(p, c, 1000);
            helper.assertTrue(PlayerData.get(p).companionLevel >= 10 && c.getMainHandItem().is(Oath.CLEAVER.get()), "no level up");
            helper.assertTrue(!c.hurt(p.damageSources().playerAttack(p), 5.0f), "owner can hurt companion");
            CompanionService.toggle(p);
            helper.assertTrue(c.isRemoved() && PlayerData.get(p).companionId.isEmpty(), "companion not dismissed");
        });
    }

    @GameTest(template = "empty", batch = "defense", timeoutTicks = 200)
    public static void bossesDodgeAndBlock(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var boss = Oath.REIGO.get().create(helper.getLevel());
        int dodged = 0, blocked = 0, full = 0;
        for (int i = 0; i < 400; i++) {
            float passed = ShinobiAnims.defend(boss, p.damageSources().playerAttack(p), 8.0f);
            if (passed == 0.0f) dodged++;
            else if (passed == 4.0f) blocked++;
            else if (passed == 8.0f) full++;
        }
        helper.assertTrue(dodged > 0 && blocked > 0 && full > dodged + blocked, "defense " + dodged + "/" + blocked + "/" + full);
        helper.assertTrue(ShinobiAnims.defend(boss, p.damageSources().playerAttack(p), 100.0f) == 100.0f, "heavy hit was stopped");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "character", timeoutTicks = 200)
    public static void createShinobiAndUseEveryClan(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("name", "  Рэй<>кен  ");
        tag.putString("clan", "hyuga");
        tag.putInt("village", 3);
        tag.putInt("style", 2);
        tag.putInt("kit", 0);
        tag.putInt("hair", 99);
        CharacterService.create(p, tag);
        PlayerData d = PlayerData.get(p);
        helper.assertTrue(d.created && d.name.equals("Рэйкен") && d.clan.equals("hyuga") && d.hair == 0 && d.village == 3, "created: " + d.name);
        helper.assertTrue(p.getInventory().contains(new ItemStack(Oath.KATANA.get())) && p.getInventory().contains(new ItemStack(Oath.SHURIKEN.get())), "no kit");
        tag.putString("clan", "uchiha");
        tag.putInt("hair", 2);
        CharacterService.create(p, tag);
        helper.assertTrue(PlayerData.get(p).clan.equals("hyuga") && PlayerData.get(p).hair == 2, "clan changed or hair not saved");

        var center = p.position();
        for (Clan clan : Clan.values()) {
            if (clan.weight != 0) continue;
            for (int ability = 2; ability <= 4; ability++) {
                var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
                husk.setBaby(false);
                husk.setNoAi(true);
                husk.moveTo(center.x + 3.0, center.y, center.z, 90.0f, 0.0f);
                p.teleportTo(level, center.x, center.y, center.z, -90.0f, 5.0f);
                d = PlayerData.get(p);
                d.clan = clan.id;
                d.skills = 1 << Skill.ABILITY_2.ordinal() | 1 << Skill.ABILITY_3.ordinal();
                d.chakra = 500;
                d.slots[0] = ability;
                d.save(p);
                AbilityService.forget(p.getUUID());
                AbilityService.use(p, 0);
                helper.assertTrue(PlayerData.get(p).chakra < 500, "ability did nothing: " + clan.id + " " + ability);
                level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(40.0), e -> e != p)
                        .forEach(net.minecraft.world.entity.Entity::discard);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "chakra", timeoutTicks = 200)
    public static void chakraRanksAndTechniques(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        PlayerData d = PlayerData.get(p);
        helper.assertTrue(d.learned(12) && !d.learned(13) && !d.learned(15), "locked techniques");
        int max = d.maxChakra();
        ChakraService.addXp(p, 100);
        helper.assertTrue(PlayerData.get(p).rank() == Rank.ACADEMY, "experience alone must not promote");
        dev.shinobioath.rank.ExamService.promote(p, Rank.GENIN);
        d = PlayerData.get(p);
        helper.assertTrue(d.rank() == Rank.GENIN && d.maxChakra() == max + 25 && d.learned(13), "genin");
        dev.shinobioath.rank.ExamService.promote(p, Rank.JONIN);
        d = PlayerData.get(p);
        helper.assertTrue(d.rank() == Rank.JONIN && d.chakraControl() == 30 && d.jutsuCost(100) == 83, "jonin " + d.jutsuCost(100));

        // концентрация восстанавливает в пять раз быстрее
        d.chakra = 0;
        d.save(p);
        p.setOnGround(true);
        ChakraService.concentrate(p, true);
        ChakraService.second(p);
        d = PlayerData.get(p);
        helper.assertTrue(d.chakra == d.regen() * 5, "concentration " + d.chakra);
        ChakraService.concentrate(p, false);

        d.chakra = d.maxChakra();
        d.stamina = d.maxStamina();
        d.save(p);
        var center = p.position();
        var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(2), MobSpawnType.EVENT);
        husk.setBaby(false);
        husk.setNoAi(true);
        husk.moveTo(center.x + 2.0, center.y, center.z, 90.0f, 0.0f);
        p.teleportTo(level, center.x, center.y, center.z, -90.0f, 5.0f);
        for (int ability = 12; ability <= 15; ability++) {
            d = PlayerData.get(p);
            int chakra = d.chakra, stamina = d.stamina;
            d.slots[0] = ability;
            d.save(p);
            AbilityService.use(p, 0);
            helper.assertTrue(PlayerData.get(p).chakra < chakra, "technique did nothing " + ability);
            if (ability == 12) helper.assertTrue(PlayerData.get(p).stamina == stamina - 30, "no stamina spent");
        }
        helper.assertTrue(ChakraService.inMode(p), "chakra mode off");
        int before = PlayerData.get(p).chakra;
        ChakraService.second(p);
        helper.assertTrue(PlayerData.get(p).chakra == before - 4, "mode does not drain");
        ChakraService.forget(p.getUUID());
        level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(20.0), e -> e != p)
                .forEach(net.minecraft.world.entity.Entity::discard);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "library", timeoutTicks = 200)
    public static void everyTechniqueWorks(GameTestHelper helper) {
        // даём миру секунду: только что созданные существа видны не сразу
        helper.runAfterDelay(20, () -> {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = p.position();
        PlayerData d = PlayerData.get(p);
        helper.assertTrue(d.learned(Technique.BASE + Technique.FIREBALL.ordinal()) && !d.learned(Technique.BASE + Technique.THUNDER.ordinal()), "rank lock");
        for (Technique technique : Technique.values()) {
            var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
            husk.setBaby(false);
            husk.setNoAi(true);
            husk.moveTo(center.x + 3.0, center.y, center.z, 90.0f, 0.0f);
            p.teleportTo(level, center.x, center.y, center.z, -90.0f, 5.0f);
            d = PlayerData.get(p);
            d.ninjaXp = 3000;
            d.setRank(Rank.KAGE);
            d.chakra = 500;
            d.stamina = 500;
            d.slots[0] = Technique.BASE + technique.ordinal();
            d.save(p);
            TechniqueService.ready(p.getUUID());
            AbilityService.use(p, 0);
            d = PlayerData.get(p);
            helper.assertTrue(d.chakra < 500 && d.uses[technique.ordinal()] == 1, "technique did nothing: " + technique);
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(30.0), e -> e != p)
                    .forEach(net.minecraft.world.entity.Entity::discard);
            TechniqueService.forget(p.getUUID());
        }
        d = PlayerData.get(p);
        d.uses[0] = 5;
        d.jp = 100;
        d.save(p);
        TechniqueService.upgrade(p, 0);
        d = PlayerData.get(p);
        helper.assertTrue(d.upgrades[0] == 1 && d.jp == 0 && Technique.mastery(5) == 2, "upgrade not bought");
        helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "fireball", timeoutTicks = 100)
    public static void fireballFliesAndBurns(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = p.position();
        var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(4), MobSpawnType.EVENT);
        husk.setBaby(false);
        husk.setNoAi(true);
        husk.moveTo(center.x + 4.0, center.y, center.z, 90.0f, 0.0f);
        p.teleportTo(level, center.x, center.y, center.z, -90.0f, 5.0f);
        float health = husk.getHealth();
        PlayerData d = PlayerData.get(p);
        d.slots[0] = Technique.BASE + Technique.FIREBALL.ordinal();
        d.chakra = 100;
        d.save(p);
        AbilityService.use(p, 0);
        helper.succeedWhen(() -> helper.assertTrue(husk.getHealth() < health, "fireball did not hit"));
    }

    @GameTest(template = "empty", batch = "eyes", timeoutTicks = 200)
    public static void eyesAwakenGrowAndCast(GameTestHelper helper) {
        // даём миру секунду: только что созданные существа видны не сразу
        helper.runAfterDelay(20, () -> {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = p.position();
        PlayerData d = PlayerData.get(p);
        d.clan = "uchiha";
        d.save(p);
        Doujutsu.improve(p, EyeKind.AMBER.ordinal());
        helper.assertTrue(PlayerData.get(p).eyeStages[0] == 0, "awakened without rank");
        dev.shinobioath.rank.ExamService.promote(p, Rank.GENIN);
        Doujutsu.improve(p, EyeKind.AMBER.ordinal());
        d = PlayerData.get(p);
        helper.assertTrue(d.eyeStages[0] == 1 && d.dojutsu == 0 && d.learned(EyeAbility.BASE) && !d.learned(EyeAbility.BASE + 1), "awakening");
        Doujutsu.improve(p, EyeKind.AMBER.ordinal());
        helper.assertTrue(PlayerData.get(p).eyeStages[0] == 1, "upgraded for free");
        d.eyeXp[0] = 20;
        d.jp = 100;
        d.save(p);
        Doujutsu.improve(p, EyeKind.AMBER.ordinal());
        d = PlayerData.get(p);
        helper.assertTrue(d.eyeStages[0] == 2 && d.jp == 0 && d.eyeXp[0] == 0, "upgrade");

        Doujutsu.forget(p.getUUID());
        d.chakra = 100;
        d.save(p);
        Doujutsu.toggle(p);
        Doujutsu.second(p);
        helper.assertTrue(Doujutsu.active(p.getUUID()) && PlayerData.get(p).chakra == 88, "activation " + PlayerData.get(p).chakra);
        Doujutsu.toggle(p);
        helper.assertTrue(!Doujutsu.active(p.getUUID()), "not switched off");

        for (EyeAbility ability : EyeAbility.values()) {
            var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
            husk.setBaby(false);
            husk.setNoAi(true);
            husk.moveTo(center.x + 3.0, center.y, center.z, 90.0f, 0.0f);
            p.teleportTo(level, center.x, center.y, center.z, -90.0f, 5.0f);
            d = PlayerData.get(p);
            d.dojutsu = ability.eye.ordinal();
            d.eyeStages[d.dojutsu] = ability.eye.stages.length;
            d.ninjaXp = 3000;
            d.setRank(Rank.KAGE);
            d.chakra = 500;
            d.slots[0] = ability.number();
            d.save(p);
            Doujutsu.ready(p.getUUID());
            AbilityService.use(p, 0);
            helper.assertTrue(PlayerData.get(p).chakra < 500, "eye ability did nothing: " + ability.title);
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(40.0), e -> e != p)
                    .forEach(net.minecraft.world.entity.Entity::discard);
        }
        Doujutsu.forget(p.getUUID());
        helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "forms", timeoutTicks = 300)
    public static void formsUnlockChangeStatsAndCast(GameTestHelper helper) {
        // даём миру секунду: только что созданные существа видны не сразу
        helper.runAfterDelay(20, () -> {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = p.position();
        PlayerData d = PlayerData.get(p);
        d.jp = 10000;
        d.save(p);
        TransformService.unlock(p, Form.SAGE.ordinal());
        helper.assertTrue(PlayerData.get(p).forms == 0, "unlocked without rank");
        d.ninjaXp = 3000;
            d.setRank(Rank.KAGE);
        d.eyeStages[EyeKind.AMBER.ordinal()] = 5;
        d.save(p);
        TransformService.unlock(p, Form.DRAGON.ordinal());
        helper.assertTrue(PlayerData.get(p).forms == 0, "unlocked without the previous form");
        double health = p.getMaxHealth(), damage = p.getAttributeValue(Attributes.ATTACK_DAMAGE), speed = p.getAttributeValue(Attributes.MOVEMENT_SPEED);

        for (Form form : Form.values()) {
            TransformService.unlock(p, form.ordinal());
            d = PlayerData.get(p);
            helper.assertTrue(TransformService.unlocked(d, form) && d.form == form.ordinal(), "not unlocked: " + form);
            d.chakra = 500;
            d.stamina = 260;
            d.save(p);
            p.setHealth(p.getMaxHealth());
            TransformService.ready(p.getUUID());
            TransformService.toggle(p);
            helper.assertTrue(TransformService.active(p) == form, "not transformed: " + form);
            helper.assertTrue(p.getAttributeValue(Attributes.ATTACK_DAMAGE) > damage, "damage unchanged: " + form);
            int avatars = level.getEntitiesOfClass(FormAvatar.class, p.getBoundingBox().inflate(8.0), e -> e.isAlive()).size();
            helper.assertTrue(avatars == (form.giant() ? 1 : 0), "avatars " + avatars + " for " + form);
            TransformService.second(p);
            for (int number = 0; number < 2; number++) {
                var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
                husk.setBaby(false);
                husk.setNoAi(true);
                husk.moveTo(center.x + 3.0, center.y, center.z, 90.0f, 0.0f);
                p.teleportTo(level, center.x, center.y, center.z, -90.0f, 5.0f);
                d = PlayerData.get(p);
                d.chakra = 500;
                d.stamina = 260;
                d.save(p);
                TransformService.ready(p.getUUID());
                int gate = TransformService.gate(p);
                AbilityService.use(p, Form.FIRST_SLOT + number);
                boolean worked = PlayerData.get(p).chakra < 500 || PlayerData.get(p).stamina < 260 || TransformService.gate(p) > gate;
                helper.assertTrue(worked, "ability did nothing: " + form.ability(number).title);
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(40.0),
                        e -> e != p && !(e instanceof FormAvatar)).forEach(net.minecraft.world.entity.Entity::discard);
            }
            TransformService.toggle(p);
            p.removeAllEffects();
            helper.assertTrue(TransformService.active(p) == null, "still transformed: " + form);
            helper.assertTrue(p.getMaxHealth() == health && p.getAttributeValue(Attributes.ATTACK_DAMAGE) == damage
                    && p.getAttributeValue(Attributes.MOVEMENT_SPEED) <= speed + 0.001, "stats stayed after " + form);
            helper.assertTrue(level.getEntitiesOfClass(FormAvatar.class, p.getBoundingBox().inflate(16.0), e -> e.isAlive()).isEmpty(), "avatar stayed");
        }
        TransformService.forget(p.getUUID());
        helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "beasts", timeoutTicks = 400)
    public static void tailedBeastsFightSealAndServe(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = p.position();
        helper.runAfterDelay(20, () -> {
            // все десять: здоровье, обе атаки по манекену
            for (BeastKind kind : BeastKind.values()) {
                BeastEntity beast = BeastService.spawn(level, kind, center.add(-4, 0, 0), p.getUUID());
                beast.setNoAi(true);
                helper.assertTrue(beast.getMaxHealth() == kind.health && beast.getHealth() == kind.health, "health " + kind);
                for (boolean second : new boolean[]{false, true}) {
                    var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
                    husk.setBaby(false);
                    husk.setNoAi(true);
                    husk.moveTo(center.x + 3.0, center.y, center.z, 90.0f, 0.0f);
                    int hit = BeastAttacks.perform(beast, kind, second, husk, e -> e == husk, 1.0f);
                    helper.assertTrue(hit == 1 && husk.getHealth() < husk.getMaxHealth(), "attack missed: " + kind + " " + second);
                    husk.discard();
                }
                beast.hurt(level.damageSources().generic(), 100000.0f);
                helper.assertTrue(beast.isAlive() && beast.getHealth() < kind.health, "one blow killed " + kind);
                beast.discard();
            }
            PlayerData d = PlayerData.get(p);
            helper.assertTrue(BeastService.huntBlocked(d, BeastKind.ASH) != null, "hunt without rank");
            d.ninjaXp = 3000;
            d.setRank(Rank.KAGE);
            d.jp = 100;
            d.save(p);
            helper.assertTrue(BeastService.huntBlocked(d, BeastKind.VOID) != null, "ten tails without the nine");
            BeastService.buyScroll(p);
            helper.assertTrue(PlayerData.get(p).jp == 50, "scroll price");

            BeastEntity beast = BeastService.spawn(level, BeastKind.STORM, center.add(5, 0, 0), p.getUUID());
            beast.setNoAi(true);
            var scroll = new net.minecraft.world.item.ItemStack(Oath.SEALING_SCROLL.get());
            BeastService.trySeal(p, beast, scroll);
            helper.assertTrue(!beast.sealing(), "sealed a healthy beast");
            beast.setHealth(beast.getMaxHealth() * 0.2f);
            BeastService.trySeal(p, beast, scroll);
            helper.assertTrue(beast.sealing() && scroll.isEmpty(), "sealing did not start");
            helper.runAfterDelay(BeastEntity.SEAL_TICKS + 10, () -> {
                PlayerData after = PlayerData.get(p);
                helper.assertTrue(after.beast == BeastKind.STORM.ordinal() && beast.isRemoved(), "not sealed");
                helper.assertTrue(BeastWorld.get(level.getServer()).holder(BeastKind.STORM).equals(p.getUUID()), "world does not know the holder");
                int first = BeastKind.STORM.abilityNumber(0), second = BeastKind.STORM.abilityNumber(1);
                helper.assertTrue(after.learned(first) && !after.learned(second), "bond gate");
                double health = p.getMaxHealth(), damage = p.getAttributeValue(Attributes.ATTACK_DAMAGE);
                after.chakra = 500;
                after.save(p);
                BeastService.demand(p);
                BeastService.talk(p);
                helper.assertTrue(PlayerData.get(p).bond == 5, "talk and demand " + PlayerData.get(p).bond);
                helper.assertTrue(BeastService.cloak(p) && p.getAttributeValue(Attributes.ATTACK_DAMAGE) > damage, "cloak");
                BeastService.rampage(p, BeastKind.STORM);
                BeastService.calm(p);
                helper.assertTrue(p.getAttributeValue(Attributes.ATTACK_DAMAGE) == damage && p.getMaxHealth() == health, "stats stayed");
                PlayerData bonded = PlayerData.get(p);
                bonded.bond = 100;
                bonded.chakra = 500;
                bonded.slots[0] = first;
                bonded.slots[1] = second;
                bonded.save(p);
                p.removeAllEffects();
                helper.assertTrue(BeastService.shape(p) && p.getMaxHealth() > health, "shape");
                for (int slot = 0; slot < 2; slot++) {
                    int before = PlayerData.get(p).chakra;
                    BeastService.ready(p.getUUID());
                    AbilityService.use(p, slot);
                    helper.assertTrue(PlayerData.get(p).chakra < before, "jinchuriki ability " + slot);
                }
                BeastService.release(p);
                PlayerData free = PlayerData.get(p);
                helper.assertTrue(free.beast == -1 && p.getMaxHealth() == health && BeastWorld.get(level.getServer()).holder(BeastKind.STORM) == null, "release");
                level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(48.0), e -> e != p)
                        .forEach(net.minecraft.world.entity.Entity::discard);
                BeastService.forget(p.getUUID());
                helper.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "pacts", timeoutTicks = 300)
    public static void summoningContracts(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var center = p.position();
        helper.runAfterDelay(20, () -> {
            PlayerData d = PlayerData.get(p);
            d.jp = 5000;
            d.save(p);
            PactService.sign(p, 0);
            helper.assertTrue(PlayerData.get(p).pacts == 0, "signed without rank");
            d = PlayerData.get(p);
            d.ninjaXp = 3000;
            d.setRank(Rank.KAGE);
            d.chakra = 500;
            d.save(p);
            PactService.sign(p, 0);
            d = PlayerData.get(p);
            helper.assertTrue(PactService.signed(d, Pact.TOAD) && d.jp == 4900, "not signed");
            helper.assertTrue(PactService.unlocked(d, Creature.POND) && !PactService.unlocked(d, Creature.BOMBER), "tier lock");

            d.slots[0] = Creature.POND.number();
            d.save(p);
            AbilityService.use(p, 0);
            helper.assertTrue(PactService.active(p).size() == 1 && PlayerData.get(p).chakra < 500, "slot did not summon");
            var frog = PactService.active(p).get(0);
            helper.assertTrue(frog.ownerPlayer() == p && JutsuEffect.friendly(p, frog), "not an ally");
            PactService.addBond(p, Pact.TOAD, 30);
            helper.assertTrue(PactService.unlocked(PlayerData.get(p), Creature.BOMBER), "second creature locked");
            PactService.upgrade(p, Creature.POND.ordinal());
            helper.assertTrue(PlayerData.get(p).creatureLevel[0] == 1, "no upgrade");

            p.getInventory().add(new net.minecraft.world.item.ItemStack(Pact.TOAD.food, 12));
            PactService.task(p, 0);
            d = PlayerData.get(p);
            helper.assertTrue(d.pactStage[0] == 1 && p.getInventory().countItem(Pact.TOAD.food) == 4, "food task");
            for (int i = 0; i < PactService.KILLS_NEEDED; i++) {
                var prey = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
                prey.hurt(level.damageSources().mobAttack(frog), 1000.0f);
            }
            d = PlayerData.get(p);
            helper.assertTrue(d.pactStage[0] == 2, "kill task " + d.pactCount[0]);
            var champion = PactService.trial(p, Pact.TOAD);
            helper.assertTrue(champion != null && champion.creature() == Creature.ELDER_TOAD, "no champion");
            champion.hurt(level.damageSources().playerAttack(p), 100000.0f);
            d = PlayerData.get(p);
            helper.assertTrue(d.pactStage[0] == 3 && PactService.unlocked(d, Creature.ELDER_TOAD), "rare creature locked");
            PactService.dismiss(p, Creature.POND);
            helper.assertTrue(PactService.active(p).isEmpty(), "not dismissed");

            // каждое из существ: появляется и применяет умение
            d = PlayerData.get(p);
            d.pacts = 0x7F;
            for (int i = 0; i < d.pactBond.length; i++) {
                d.pactBond[i] = 100;
                d.pactStage[i] = 3;
            }
            d.save(p);
            for (Creature c : Creature.values()) {
                d = PlayerData.get(p);
                d.chakra = 500;
                d.save(p);
                PactService.rest(p.getUUID());
                p.teleportTo(level, center.x, center.y, center.z, -90.0f, 0.0f);
                var summoned = PactService.summon(p, c);
                helper.assertTrue(summoned != null && summoned.getMaxHealth() >= c.health, "not summoned: " + c);
                summoned.setNoAi(true);
                var husk = EntityType.HUSK.spawn(level, p.blockPosition().east(3), MobSpawnType.EVENT);
                husk.setBaby(false);
                husk.setNoAi(true);
                husk.moveTo(summoned.getX() + 1.5, summoned.getY(), summoned.getZ(), 90.0f, 0.0f);
                p.setHealth(10.0f);
                helper.assertTrue(PactSkills.perform(summoned, c, husk, p, e -> e == husk, 1.0f), "skill failed: " + c);
                PactService.dismiss(p, c);
                husk.discard();
                p.removeAllEffects();
            }
            PactService.forget(p.getUUID());
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(32.0), e -> e != p)
                    .forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "combat", timeoutTicks = 1500)
    public static void combatSystem(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var home = p.position();
        Runnable stand = () -> {
            p.teleportTo(level, home.x, home.y, home.z, -90.0f, 0.0f);
            p.setOnGround(true);
        };
        var foe = new Mob[1];
        java.util.function.Supplier<Mob> husk = () -> {
            if (foe[0] != null) foe[0].discard();
            Mob mob = EntityType.HUSK.create(level);
            mob.moveTo(home.x + 2.0, home.y, home.z, 90.0f, 0.0f);
            mob.setNoAi(true);
            level.addFreshEntity(mob);
            foe[0] = mob;
            return mob;
        };
        var state = CombatService.state(p);
        var seq = helper.startSequence().thenIdle(70).thenExecute(() -> {
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            stand.run();
            husk.get();
            CombatService.input(p, CombatService.LIGHT, 0);
            // второе нажатие во время удара запоминается
            CombatService.input(p, CombatService.LIGHT, 0);
        });
        seq.thenIdle(14).thenExecute(() -> {
            helper.assertTrue(state.chain().equals("LL") && state.hits() == 2, "buffered chain " + state.chain() + " hits " + state.hits());
            helper.assertTrue(foe[0].getHealth() < foe[0].getMaxHealth() && state.gauge > 0, "light attacks did nothing");
            stand.run();
            CombatService.input(p, CombatService.LIGHT, 0);
        });
        seq.thenIdle(10).thenExecute(() -> {
            stand.run();
            husk.get();
            CombatService.input(p, CombatService.LIGHT, 0);
        });
        seq.thenIdle(12).thenExecute(() -> {
            helper.assertTrue(state.chain().equals("LLLL"), "no fourth hit " + state.chain());
        });
        // тяжёлый удар тратит выносливость и бьёт сильнее
        seq.thenIdle(30).thenExecute(() -> {
            stand.run();
            husk.get();
            PlayerData d = PlayerData.get(p);
            d.stamina = 100;
            d.save(p);
            CombatService.input(p, CombatService.HEAVY, 0);
            helper.assertTrue(PlayerData.get(p).stamina == 92, "heavy is free");
        });
        seq.thenIdle(18).thenExecute(() -> helper.assertTrue(foe[0].getHealth() <= foe[0].getMaxHealth() - 3.5f, "heavy damage " + foe[0].getHealth()));
        // добивание раненого
        seq.thenIdle(20).thenExecute(() -> {
            stand.run();
            husk.get().setHealth(3.0f);
            CombatService.input(p, CombatService.HEAVY, 0);
        });
        seq.thenIdle(42).thenExecute(() -> helper.assertTrue(!foe[0].isAlive(), "finisher did not finish: " + foe[0].getHealth()));
        // идеальный блок и контратака
        seq.thenIdle(10).thenExecute(() -> {
            stand.run();
            husk.get();
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            CombatService.input(p, CombatService.GUARD, 1);
            p.hurt(level.damageSources().mobAttack(foe[0]), 5.0f);
            helper.assertTrue(p.getHealth() == p.getMaxHealth() && CombatService.counterReady(p), "no perfect block " + p.getHealth());
            CombatService.input(p, CombatService.LIGHT, 0);
        });
        seq.thenIdle(8).thenExecute(() -> {
            helper.assertTrue(p.getX() > foe[0].getX(), "counter did not step behind");
            helper.assertTrue(foe[0].getHealth() <= foe[0].getMaxHealth() - 5.0f, "weak counter " + foe[0].getHealth());
        });
        // обычный блок пропускает малую часть урона
        seq.thenIdle(30).thenExecute(() -> {
            stand.run();
            husk.get();
            CombatService.input(p, CombatService.GUARD, 1);
        });
        seq.thenIdle(15).thenExecute(() -> {
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            int stamina = PlayerData.get(p).stamina;
            p.hurt(level.damageSources().mobAttack(foe[0]), 6.0f);
            float lost = p.getMaxHealth() - p.getHealth();
            helper.assertTrue(lost > 0 && lost < 2.5f && PlayerData.get(p).stamina < stamina, "block passed " + lost);
            CombatService.input(p, CombatService.GUARD, 0);
        });
        // уклонение
        seq.thenIdle(30).thenExecute(() -> {
            stand.run();
            PlayerData d = PlayerData.get(p);
            d.stamina = 100;
            d.save(p);
            p.setHealth(p.getMaxHealth());
            p.invulnerableTime = 0;
            CombatService.input(p, CombatService.DODGE, 1);
            p.hurt(level.damageSources().mobAttack(foe[0]), 6.0f);
            helper.assertTrue(p.getHealth() == p.getMaxHealth() && PlayerData.get(p).stamina == 85, "dodge failed");
        });
        // в воздухе своя серия и удар о землю
        seq.thenIdle(50).thenExecute(() -> {
            stand.run();
            husk.get();
            p.setOnGround(false);
            CombatService.input(p, CombatService.LIGHT, 0);
            helper.assertTrue(state.chain().equals("aL"), "no air chain " + state.chain());
        });
        seq.thenIdle(10).thenExecute(() -> {
            p.setOnGround(false);
            husk.get();
            CombatService.input(p, CombatService.HEAVY, 0);
        });
        seq.thenIdle(5).thenExecute(() -> {
            helper.assertTrue(foe[0].getHealth() == foe[0].getMaxHealth(), "slam hit before landing");
            stand.run();
        });
        seq.thenIdle(5).thenExecute(() -> helper.assertTrue(foe[0].getHealth() < foe[0].getMaxHealth(), "slam did nothing"));
        // техника обрывает серию и усиливается
        seq.thenIdle(30).thenExecute(() -> {
            stand.run();
            husk.get();
            CombatService.input(p, CombatService.LIGHT, 0);
        });
        seq.thenIdle(5).thenExecute(() -> {
            CombatService.cancelInto(p);
            helper.assertTrue(CombatService.cancelBonus(p) > 1.2f, "no jutsu cancel");
        });
        // командный удар вместе с напарником
        seq.thenIdle(60).thenExecute(() -> {
            stand.run();
            Mob mob = husk.get();
            CompanionService.toggle(p);
            var friends = level.getEntitiesOfClass(Companion.class, p.getBoundingBox().inflate(8.0));
            helper.assertTrue(!friends.isEmpty(), "no companion");
            friends.get(0).setNoAi(true);
            mob.hurt(level.damageSources().playerAttack(p), 1.0f);
            mob.invulnerableTime = 0;
            mob.hurt(level.damageSources().mobAttack(friends.get(0)), 1.0f);
            helper.assertTrue(mob.getHealth() < mob.getMaxHealth() - 6.0f, "no team combo " + mob.getHealth());
            friends.forEach(net.minecraft.world.entity.Entity::discard);
        });
        // ультимейт каждой стихии
        for (String element : new String[]{"fire", "wind", "water", "earth", "lightning"}) {
            seq.thenIdle(50).thenExecute(() -> {
                stand.run();
                husk.get();
                PlayerData d = PlayerData.get(p);
                d.element = element;
                d.save(p);
                state.gauge = CombatService.GAUGE_FULL;
                CombatService.input(p, CombatService.ULTIMATE, 0);
                helper.assertTrue(state.gauge == 0, "gauge not spent");
            });
            seq.thenIdle(30).thenExecute(() -> helper.assertTrue(!foe[0].isAlive() || foe[0].getHealth() < 5.0f,
                    element + " ultimate: " + foe[0].getHealth()));
        }
        // декорации: манекен стоит, кувшин разбивается
        seq.thenIdle(30).thenExecute(() -> {
            foe[0].discard();
            stand.run();
            PropEntity dummy = Oath.PROP.get().create(level);
            dummy.setKind(PropEntity.Kind.DUMMY);
            dummy.moveTo(home.x + 2.0, home.y, home.z, 90.0f, 0.0f);
            level.addFreshEntity(dummy);
            foe[0] = dummy;
            CombatService.input(p, CombatService.LIGHT, 0);
        });
        seq.thenIdle(10).thenExecute(() -> {
            PropEntity dummy = (PropEntity) foe[0];
            helper.assertTrue(dummy.total() > 0 && dummy.isAlive() && dummy.getHealth() == dummy.getMaxHealth(), "dummy " + dummy.total());
            dummy.discard();
            PropEntity jar = Oath.PROP.get().create(level);
            jar.setKind(PropEntity.Kind.JAR);
            jar.moveTo(home.x + 2.0, home.y, home.z, 90.0f, 0.0f);
            level.addFreshEntity(jar);
            foe[0] = jar;
        });
        seq.thenIdle(20).thenExecute(() -> {
            stand.run();
            CombatService.input(p, CombatService.HEAVY, 0);
        });
        seq.thenIdle(20).thenExecute(() -> helper.assertTrue(!foe[0].isAlive(), "jar did not break"));
        // фазы босса
        var boss = new Mob[1];
        seq.thenIdle(5).thenExecute(() -> {
            boss[0] = Oath.WARDEN.get().create(level);
            boss[0].moveTo(home.x + 6.0, home.y, home.z, 90.0f, 0.0f);
            boss[0].setNoAi(true);
            level.addFreshEntity(boss[0]);
            boss[0].setHealth(boss[0].getMaxHealth() * 0.5f);
        });
        seq.thenIdle(12).thenExecute(() -> {
            helper.assertTrue(BossPhases.phase(boss[0]) == 2, "no second phase");
            boss[0].setHealth(boss[0].getMaxHealth() * 0.2f);
        });
        seq.thenIdle(12).thenExecute(() -> {
            helper.assertTrue(BossPhases.phase(boss[0]) == 3, "no third phase");
            level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, p.getBoundingBox().inflate(16.0), e -> e != p)
                    .forEach(net.minecraft.world.entity.Entity::discard);
            CombatService.forget(p.getUUID());
        });
        seq.thenSucceed();
    }

    /** Арена далеко от тестовой площадки, поэтому её чанки держим загруженными. */
    private static void forceArena(GameTestHelper helper, BossKind kind) {
        var c = Arena.center(kind);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) helper.getLevel().setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
    }

    private static void kage(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        d.ninjaXp = Rank.KAGE.xp;
        d.setRank(Rank.KAGE);
        d.chakra = d.maxChakra();
        d.save(p);
    }

    /** Все приёмы боссов, фазы, смерть в рейде, победа и награда. */
    @GameTest(template = "empty", batch = "raids", timeoutTicks = 4000)
    public static void raidSolo(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer p = player(helper);
        var home = p.position();
        kage(p);
        forceArena(helper, BossKind.GENSAI);
        var seq = helper.startSequence();
        seq.thenIdle(5).thenExecute(() -> {
            RaidService.create(p, BossKind.LEVIATHAN.ordinal(), true);
            helper.assertTrue(RaidService.of(p) == null, "leviathan must be locked");
            RaidService.create(p, BossKind.GENSAI.ordinal(), true);
            helper.assertTrue(RaidService.of(p) != null && RaidService.of(p).lives == 2, "solo raid not started");
            helper.assertTrue(p.position().distanceTo(Arena.entrance(BossKind.GENSAI, 0)) < 2, "not at the arena");
        });
        var boss = new RaidBoss[1];
        seq.thenIdle(RaidService.COUNTDOWN + 10).thenExecute(() -> {
            boss[0] = RaidService.of(p).boss;
            helper.assertTrue(boss[0] != null && boss[0].isAlive() && boss[0].victims().contains(p), "boss or victim missing");
            helper.assertTrue(level.getBlockState(Arena.center(BossKind.GENSAI)).isSolid(), "no arena floor");
        });
        seq.thenIdle(30).thenExecute(() -> {
            boss[0].invulnerableTime = 0;
            boss[0].hurt(p.damageSources().playerAttack(p), 100000.0f);
            float share = boss[0].getHealth() / boss[0].getMaxHealth();
            helper.assertTrue(share > 0.86f && share < 0.9f, "one hit must be capped: " + share);
            boss[0].setHealth(boss[0].getMaxHealth());
        });
        // каждый приём проходит от замаха до конца; круг обязан задеть стоящего игрока
        for (Atk atk : Atk.values()) {
            seq.thenExecute(() -> {
                p.setHealth(p.getMaxHealth());
                p.invulnerableTime = 0;
                p.removeAllEffects();
                Vec3 at = Arena.floor(BossKind.GENSAI);
                p.teleportTo(at.x, at.y, at.z + 5);
                boss[0].teleportTo(at.x, at.y, at.z);
                boss[0].cast(atk, boss[0].victims());
                helper.assertTrue(boss[0].casting() == atk, "cast not started: " + atk);
            });
            seq.thenIdle(atk.windup + 3).thenExecute(() -> {
                if (atk == Atk.CIRCLE || atk == Atk.PUSH) helper.assertTrue(p.getHealth() < p.getMaxHealth() || RaidService.of(p).lives < 2, atk + " did no damage");
                var raid = RaidService.of(p);
                helper.assertTrue(raid != null, "raid failed during " + atk);
                raid.lives = 2;
                boss[0].minions().forEach(Entity::discard);
            });
        }
        seq.thenExecute(() -> {
            p.setHealth(p.getMaxHealth());
            boss[0].setHealth(boss[0].getMaxHealth() * 0.5f);
        });
        seq.thenIdle(10).thenExecute(() -> {
            helper.assertTrue(boss[0].phase() == 2, "no second phase: " + boss[0].phase());
            boss[0].setHealth(boss[0].getMaxHealth() * 0.2f);
        });
        seq.thenIdle(50).thenExecute(() -> {
            helper.assertTrue(boss[0].phase() == 3, "no third phase");
            RaidService.of(p).lives = 2;
            p.removeAllEffects();
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().generic(), 100000.0f);
            helper.assertTrue(p.isAlive() && p.getHealth() == p.getMaxHealth() && RaidService.of(p).lives == 1, "raid death not prevented");
        });
        var jp = new int[1];
        seq.thenIdle(5).thenExecute(() -> {
            jp[0] = PlayerData.get(p).jp;
            boss[0].kill();
        });
        seq.thenIdle(50).thenExecute(() -> {
            PlayerData d = PlayerData.get(p);
            helper.assertTrue(d.bossKills[BossKind.GENSAI.ordinal()] == 1 && d.jp == jp[0] + BossKind.GENSAI.jp, "no reward");
            helper.assertTrue(p.getInventory().contains(new ItemStack(Oath.relic(BossKind.GENSAI))), "no relic");
            RaidService.leave(p);
            helper.assertTrue(RaidService.of(p) == null && p.position().distanceTo(home) < 2, "not returned home");
        });
        seq.thenSucceed();
    }

    /** Отряд из двоих, проигрыш по жизням и реликвии. */
    @GameTest(template = "empty", batch = "raids", timeoutTicks = 1200)
    public static void raidParty(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        ServerPlayer a = player(helper), b = player(helper);
        var home = a.position();
        kage(a);
        forceArena(helper, BossKind.MOTH);
        var seq = helper.startSequence();
        seq.thenIdle(5).thenExecute(() -> {
            RaidService.create(a, BossKind.MOTH.ordinal(), false);
            RaidService.join(b, BossKind.MOTH.ordinal());
            helper.assertTrue(RaidService.of(b) == null, "academy student must not join");
            PlayerData d = PlayerData.get(b);
            d.ninjaXp = Rank.GENIN.xp;
            d.setRank(Rank.GENIN);
            d.save(b);
            RaidService.start(a);
            helper.assertTrue(!RaidService.of(a).started, "started alone");
            RaidService.join(b, BossKind.MOTH.ordinal());
            RaidService.start(b);
            helper.assertTrue(!RaidService.of(a).started, "only the leader starts");
            RaidService.start(a);
            helper.assertTrue(RaidService.of(b).started && RaidService.of(b).lives == 4, "party raid not started");
        });
        seq.thenIdle(RaidService.COUNTDOWN + 10).thenExecute(() -> {
            var boss = RaidService.of(a).boss;
            helper.assertTrue(boss != null && Math.abs(boss.pool() - BossKind.MOTH.health * 1.7) < 1, "health not scaled for two");
            // реликвии: каждая применяется без ошибок
            for (BossKind kind : BossKind.values()) {
                ItemStack stack = new ItemStack(Oath.relic(kind));
                a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                kage(a);
                var result = stack.getItem().use(level, a, net.minecraft.world.InteractionHand.MAIN_HAND);
                helper.assertTrue(result.getResult().consumesAction(), "relic failed: " + kind);
            }
            a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            a.getPersistentData().remove(dev.shinobioath.raid.RelicItem.PHASED);
        });
        seq.thenIdle(20).thenExecute(() -> {
            for (int i = 0; i < 5; i++) {
                b.invulnerableTime = 0;
                b.removeAllEffects();
                b.hurt(b.damageSources().generic(), 100000.0f);
            }
            helper.assertTrue(RaidService.of(a) == null && RaidService.of(b) == null, "raid should fail with no lives");
            helper.assertTrue(a.position().distanceTo(home) < 3 && b.position().distanceTo(home) < 3, "not returned after failure");
        });
        seq.thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void allMissions(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        level.setDayTime(18000);
        ServerPlayer p = player(helper);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        helper.assertTrue(Missions.all().size() == 16, "expected 16 missions, got " + Missions.all().size());
        helper.assertTrue(Oath.MENTOR.get().spawn(level, at, MobSpawnType.EVENT) != null, "mentor did not spawn");
        for (int i = 0; i < Missions.all().size(); i++) {
            MissionService.talk(p);
            for (var o : Missions.all().get(i).objectives()) {
                PlayerData d = PlayerData.get(p);
                if (o.type().equals("reach") || o.type().equals("escort")) {
                    d.targetX = p.getBlockX();
                    d.targetZ = p.getBlockZ();
                    d.save(p);
                    MissionService.tick(p);
                    helper.assertTrue(PlayerData.get(p).step != d.step, "mission " + (i + 1) + ": " + o.type() + " not finished");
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

    /** Чистая война и чунин из первой деревни, чьи враги его не убьют. */
    private static ServerPlayer warrior(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        WarService.reset();
        WarData data = WarData.get(level.getServer());
        data.conflicts = false;
        data.story = 0;
        vacate(level.getServer());
        for (int a = 0; a < Faction.VILLAGES; a++) for (int b = 0; b < Faction.VILLAGES; b++) data.setRelation(a, b, WarData.NEUTRAL);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        for (int x = -5; x <= 5; x++) for (int z = -5; z <= 5; z++) level.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
        ServerPlayer p = player(helper);
        PlayerData d = PlayerData.get(p);
        d.created = true;
        d.village = 0;
        d.ninjaXp = Rank.CHUNIN.xp;
        d.setRank(Rank.CHUNIN);
        d.jp = 500;
        d.save(p);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 100000, 4));
        return p;
    }

    /** Игрок добивает всех живых бойцов стороны противника. */
    private static int defeat(ServerPlayer p, Battle battle) {
        int killed = 0;
        for (WarNinja w : new java.util.ArrayList<>(battle.army)) {
            if (!w.isAlive() || w.side() != 1) continue;
            for (int i = 0; i < 40 && w.isAlive(); i++) {
                w.invulnerableTime = 0;
                w.hurt(p.damageSources().playerAttack(p), 1000.0f);
            }
            if (!w.isAlive()) killed++;
        }
        return killed;
    }

    /** Стычка: свои неуязвимы для игрока, победа даёт награду и репутацию. */
    @GameTest(template = "empty", batch = "war_skirmish", timeoutTicks = 600)
    public static void warSkirmish(GameTestHelper helper) {
        ServerPlayer p = warrior(helper);
        var seq = helper.startSequence();
        var jp = new int[1];
        seq.thenIdle(20).thenExecute(() -> {
            WarService.take(p, WarService.Mission.PATROL.ordinal());
            jp[0] = PlayerData.get(p).jp;
            WarService.call(p, false);
            Battle battle = WarService.main();
            helper.assertTrue(battle != null && battle.kind == Battle.Kind.SKIRMISH, "no skirmish");
            helper.assertTrue(battle.alive(0) >= 5 && battle.alive(1) >= 5, "armies missing: " + battle.alive(0) + "/" + battle.alive(1));
            WarNinja own = battle.army.stream().filter(w -> w.side() == 0).findFirst().orElseThrow();
            WarNinja foe = battle.army.stream().filter(w -> w.side() == 1).findFirst().orElseThrow();
            helper.assertTrue(!own.hurt(p.damageSources().playerAttack(p), 5.0f), "ally was hurt");
            helper.assertTrue(!own.hostileTo(p) && foe.hostileTo(p) && own.hostileTo(foe), "wrong hostility");
            int killed = defeat(p, battle);
            helper.assertTrue(killed >= 5 && PlayerData.get(p).warProgress == killed, "mission progress " + PlayerData.get(p).warProgress + " of " + killed);
        });
        seq.thenIdle(60).thenExecute(() -> {
            PlayerData d = PlayerData.get(p);
            helper.assertTrue(WarService.main() == null, "skirmish did not end");
            helper.assertTrue(d.warWins == 1 && d.jp > jp[0] + Battle.Kind.SKIRMISH.jp && d.reputation[0] >= 5, "no reward: " + d.jp + " " + d.warWins);
            WarService.reset();
        });
        seq.thenSucceed();
    }

    /** Союзы, мир и война; оборона из трёх волн с подкреплением союзника. */
    @GameTest(template = "empty", batch = "war_defense", timeoutTicks = 1500)
    public static void warDefense(GameTestHelper helper) {
        ServerPlayer p = warrior(helper);
        var server = helper.getLevel().getServer();
        WarData data = WarData.get(server);
        var seq = helper.startSequence();
        var jp = new int[1];
        seq.thenIdle(20).thenExecute(() -> {
            WarService.ally(p, 1);
            helper.assertTrue(data.relation(0, 1) == WarData.NEUTRAL, "alliance without reputation");
            PlayerData d = PlayerData.get(p);
            d.reputation[1] = WarService.ALLY_REPUTATION;
            d.save(p);
            WarService.ally(p, 1);
            helper.assertTrue(data.relation(1, 0) == WarData.ALLY && PlayerData.get(p).jp == 500 - WarService.ALLY_JP, "no alliance");
            WarService.declare(p, 2);
            helper.assertTrue(data.relation(0, 2) == WarData.WAR && PlayerData.get(p).reputation[2] == -20, "no war");
            WarService.peace(p, 2);
            helper.assertTrue(data.relation(0, 2) == WarData.NEUTRAL && PlayerData.get(p).jp == 500 - WarService.ALLY_JP - WarService.PEACE_JP, "no peace");
            WarService.take(p, WarService.Mission.DEFEND.ordinal());
            jp[0] = PlayerData.get(p).jp;
            Battle battle = WarService.defense(server, p.blockPosition(), 0, Faction.ROGUES);
            helper.assertTrue(battle != null && battle.waves == 3, "no defense");
            helper.assertTrue(battle.army.stream().anyMatch(w -> w.side() == 0 && w.faction() == 1), "ally sent no help");
            defeat(p, battle);
        });
        seq.thenIdle(160).thenExecute(() -> {
            Battle battle = WarService.main();
            helper.assertTrue(battle != null && battle.wave == 2 && battle.alive(1) > 0, "no second wave");
            defeat(p, battle);
        });
        seq.thenIdle(160).thenExecute(() -> {
            Battle battle = WarService.main();
            helper.assertTrue(battle != null && battle.wave == 3, "no third wave");
            defeat(p, battle);
        });
        seq.thenIdle(60).thenExecute(() -> {
            PlayerData d = PlayerData.get(p);
            helper.assertTrue(WarService.main() == null, "defense did not end");
            helper.assertTrue(d.jp >= jp[0] + Battle.Kind.DEFENSE.jp + WarService.Mission.DEFEND.jp && d.warMission == -1, "no defense reward: " + d.jp);
            helper.assertTrue(p.getInventory().contains(new ItemStack(Oath.CHAKRA_PILL.get())), "no supplies");
            WarService.reset();
        });
        seq.thenSucceed();
    }

    /** Захват аванпоста и все четыре этапа большой войны. */
    @GameTest(template = "empty", batch = "war_story", timeoutTicks = 2000)
    public static void warPostsAndStory(GameTestHelper helper) {
        ServerPlayer p = warrior(helper);
        var level = helper.getLevel();
        var server = level.getServer();
        WarData data = WarData.get(server);
        data.posts.clear();
        WarService.ensurePosts(server);
        helper.assertTrue(data.posts.size() == WarService.POSTS, "no posts");
        WarData.Post post = data.posts.get(0);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        post.x = at.getX() + 30;
        post.z = at.getZ() + 30;
        var seq = helper.startSequence();
        var jp = new int[1];
        seq.thenIdle(60).thenExecute(() -> {
            helper.assertTrue(post.built() && WarService.garrison(post) != null, "post not built or empty");
            helper.assertTrue(WarService.protectedBlock(level, new net.minecraft.core.BlockPos(post.x, post.y, post.z)), "post not protected");
            WarService.take(p, WarService.Mission.CAPTURE.ordinal());
            jp[0] = PlayerData.get(p).jp;
            p.teleportTo(post.x + 1.5, post.y + 1, post.z + 1.5);
        });
        seq.thenIdle(40).thenExecute(() -> {
            helper.assertTrue(post.owner == Faction.ROGUES, "captured despite the garrison");
            var garrison = WarService.garrison(post);
            for (WarNinja w : new java.util.ArrayList<>(garrison.army)) w.kill();
        });
        seq.thenIdle(WarService.CAPTURE_TICKS + 80).thenExecute(() -> {
            helper.assertTrue(post.owner == 0, "not captured");
            helper.assertTrue(PlayerData.get(p).jp == jp[0] + 40 + WarService.Mission.CAPTURE.jp, "no capture reward: " + PlayerData.get(p).jp);
            Battle battle = WarService.postDefense(server, post, 2);
            helper.assertTrue(battle != null && battle.kind == Battle.Kind.POST_DEFENSE, "no post defense");
            WarService.win(server, battle, 1);
            helper.assertTrue(post.owner == 2, "lost post keeps the owner");
        });
        seq.thenIdle(5).thenExecute(() -> {
            p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            WarService.story(p);
            helper.assertTrue(data.story == 1 && WarService.main().kind == Battle.Kind.CLASH, "stage 1 did not start");
            defeat(p, WarService.main());
        });
        seq.thenIdle(60).thenExecute(() -> {
            helper.assertTrue(data.story == 2 && WarService.main() == null, "stage 1 not passed: " + data.story);
            WarService.story(p);
            helper.assertTrue(WarService.main().kind == Battle.Kind.SIEGE, "no siege");
            defeat(p, WarService.main());
        });
        for (int wave = 2; wave <= 3; wave++) seq.thenIdle(160).thenExecute(() -> defeat(p, WarService.main()));
        seq.thenIdle(60).thenExecute(() -> {
            helper.assertTrue(data.story == 3, "siege not passed: " + data.story);
            WarService.story(p);
            WarService.capture(server, data, post, p);
            helper.assertTrue(data.story == 4, "banner stage not passed");
        });
        seq.thenIdle(5).thenExecute(() -> {
            jp[0] = PlayerData.get(p).jp;
            WarService.story(p);
            Battle battle = WarService.main();
            helper.assertTrue(battle.kind == Battle.Kind.FINAL && battle.army.stream().anyMatch(w -> w.role() == Role.COMMANDER), "no marshal");
            defeat(p, battle);
        });
        seq.thenIdle(60).thenExecute(() -> {
            helper.assertTrue(data.story == WarData.STORY_DONE, "war not won");
            helper.assertTrue(PlayerData.get(p).jp >= jp[0] + 500, "no war reward");
            helper.assertTrue(p.getInventory().contains(new ItemStack(Oath.KATANA.get())) || p.getInventory().items.stream().anyMatch(x -> x.is(Oath.KATANA.get())), "no blade");
            WarService.reset();
        });
        seq.thenSucceed();
    }

    private static void vacate(net.minecraft.server.MinecraftServer server) {
        KageData data = KageData.get(server);
        for (KageData.Seat seat : data.seats) {
            seat.holder = null;
            seat.name = "";
            seat.treasury = 0;
            java.util.Arrays.fill(seat.upgrades, 0);
        }
        data.setDirty();
    }

    /** Шиноби первой деревни на тренировочной площадке. */
    private static ServerPlayer trainee(GameTestHelper helper) {
        var level = helper.getLevel();
        level.getServer().setDifficulty(Difficulty.NORMAL, true);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setChunkForced((at.getX() >> 4) + x, (at.getZ() >> 4) + z, true);
        ServerPlayer p = player(helper);
        PlayerData d = PlayerData.get(p);
        d.created = true;
        d.village = 0;
        d.save(p);
        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 100000, 4));
        return p;
    }

    private static void slay(ServerPlayer p, net.minecraft.world.entity.LivingEntity e) {
        for (int i = 0; i < 40 && e.isAlive(); i++) {
            e.invulnerableTime = 0;
            e.hurt(p.damageSources().playerAttack(p), 1000.0f);
        }
    }

    /** Один шаг «идеального ученика» на текущем этапе экзамена. */
    private static void solve(ServerPlayer p) {
        ExamService.Session s = ExamService.of(p);
        if (s == null) return;
        switch (s.step().stage()) {
            case QUIZ -> ExamService.answer(p, s.answer);
            case TARGETS -> {
                for (TargetPost post : new java.util.ArrayList<>(s.posts)) {
                    var shuriken = new dev.shinobioath.item.ThrownShuriken(p, p.serverLevel());
                    post.invulnerableTime = 0;
                    post.hurt(p.damageSources().thrown(shuriken, p), 2.0f);
                }
            }
            case STEALTH -> {
                Vec3 goal = dev.shinobioath.rank.ExamGround.at(s.slot, 0, -17);
                p.teleportTo(goal.x, goal.y, goal.z);
            }
            default -> {
                for (ExamNinja foe : new java.util.ArrayList<>(s.foes)) if (foe.isAlive()) slay(p, foe);
            }
        }
    }

    /** Четыре тренировки и миссии D и B. */
    @GameTest(template = "empty", batch = "rank_training", timeoutTicks = 900)
    public static void rankTrainingAndContracts(GameTestHelper helper) {
        ServerPlayer p = trainee(helper);
        var level = helper.getLevel();
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(4, 2, 4));
        var seq = helper.startSequence();
        seq.thenIdle(20).thenExecute(() -> {
            helper.assertTrue(TrainingService.start(p, TrainingService.Drill.THROW.ordinal()), "throw drill refused");
            helper.assertTrue(p.getInventory().contains(new ItemStack(Oath.SHURIKEN.get())), "no shuriken");
        });
        var hits = new int[1];
        seq.thenWaitUntil(() -> {
            var session = TrainingService.of(p);
            if (session != null) {
                for (TargetPost post : level.getEntitiesOfClass(TargetPost.class, p.getBoundingBox().inflate(24.0))) {
                    var shuriken = new dev.shinobioath.item.ThrownShuriken(p, level);
                    post.invulnerableTime = 0;
                    post.hurt(p.damageSources().thrown(shuriken, p), 2.0f);
                    hits[0]++;
                    break;
                }
            }
            helper.assertTrue(TrainingService.of(p) == null, "hitting targets, " + hits[0]);
        });
        seq.thenExecute(() -> {
            helper.assertTrue(PlayerData.get(p).drills[0] == 1, "throw drill not counted");
            TrainingService.start(p, TrainingService.Drill.TAIJUTSU.ordinal());
        });
        seq.thenWaitUntil(() -> {
            if (TrainingService.of(p) != null && level.getGameTime() % 7 == 0) {
                for (TargetPost post : level.getEntitiesOfClass(TargetPost.class, p.getBoundingBox().inflate(24.0))) {
                    post.hurt(p.damageSources().playerAttack(p), 1.0f);
                }
            }
            helper.assertTrue(TrainingService.of(p) == null, "punching");
        });
        seq.thenExecute(() -> {
            helper.assertTrue(PlayerData.get(p).drills[1] == 1, "taijutsu drill not counted");
            TrainingService.start(p, TrainingService.Drill.RUN.ordinal());
        });
        seq.thenWaitUntil(() -> {
            var session = TrainingService.of(p);
            if (session != null && session.progress < session.points.size()) {
                Vec3 next = session.points.get(session.progress);
                p.teleportTo(next.x, next.y, next.z);
            }
            helper.assertTrue(TrainingService.of(p) == null, "running");
        });
        seq.thenExecute(() -> {
            helper.assertTrue(PlayerData.get(p).drills[3] == 1, "run drill not counted");
            p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            p.setOnGround(true);
            TrainingService.start(p, TrainingService.Drill.CHAKRA.ordinal());
            ChakraService.concentrate(p, true);
            helper.assertTrue(ChakraService.concentrating(p), "cannot concentrate");
        });
        seq.thenWaitUntil(() -> helper.assertTrue(TrainingService.of(p) == null, "concentrating"));
        seq.thenExecute(() -> {
            PlayerData d = PlayerData.get(p);
            helper.assertTrue(d.drills[2] == 1 && d.ninjaXp == 80, "chakra drill not counted " + d.drills[2] + " xp " + d.ninjaXp);
            ChakraService.concentrate(p, false);

            // миссия D: отнести свиток и вернуться
            helper.assertTrue(!ContractService.take(p, ContractService.Contract.B.ordinal()), "B mission without rank");
            helper.assertTrue(ContractService.take(p, ContractService.Contract.D.ordinal()), "D mission refused");
            d = PlayerData.get(p);
            p.teleportTo(d.contractX + 0.5, at.getY(), d.contractZ + 0.5);
            ContractService.tick(p);
            helper.assertTrue(PlayerData.get(p).contractStep == 1, "scroll not delivered");
            p.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            ContractService.tick(p);
            d = PlayerData.get(p);
            helper.assertTrue(d.contract == -1 && d.contracts[0] == 1 && d.jp == ContractService.Contract.D.jp && d.reputation[0] == 1, "D mission not completed");

            // миссия B: банда отступников
            d.setRank(Rank.CHUNIN);
            d.save(p);
            helper.assertTrue(ContractService.take(p, ContractService.Contract.B.ordinal()), "B mission refused");
            d = PlayerData.get(p);
            d.contractX = at.getX();
            d.contractZ = at.getZ();
            d.save(p);
            ContractService.tick(p);
            var band = new java.util.ArrayList<>(ContractService.band(p));
            helper.assertTrue(band.size() == ContractService.Contract.B.enemies(), "band of " + band.size());
            band.forEach(n -> slay(p, n));
            d = PlayerData.get(p);
            helper.assertTrue(d.contract == -1 && d.contracts[2] == 1, "B mission not completed " + d.contractCount);
        });
        seq.thenSucceed();
    }

    /** Все шесть повышений: условия, испытание и экзамен каждого ранга. */
    @GameTest(template = "empty", batch = "rank_exams", timeoutTicks = 6000)
    public static void rankEveryExam(GameTestHelper helper) {
        ServerPlayer p = trainee(helper);
        var level = helper.getLevel();
        for (int slot = 0; slot < 2; slot++) {
            var c = dev.shinobioath.rank.ExamGround.center(slot);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
        }
        var home = p.position();
        var seq = helper.startSequence();
        seq.thenIdle(20).thenExecute(() -> helper.assertTrue(!ExamService.start(p, true), "trial without requirements"));
        for (Rank target : Rank.values()) {
            if (target == Rank.ACADEMY) continue;
            seq.thenExecute(() -> {
                var plan = ExamService.plan(target);
                PlayerData d = PlayerData.get(p);
                d.ninjaXp = target.xp;
                java.util.Arrays.fill(d.drills, plan.drill());
                d.contracts[plan.contract().ordinal()] = plan.count();
                d.reputation[0] = ExamService.KAGE_REPUTATION;
                d.save(p);
                helper.assertTrue(!ExamService.start(p, false), "exam before trial: " + target);
                helper.assertTrue(ExamService.start(p, true), "trial refused: " + target);
            });
            seq.thenWaitUntil(() -> {
                solve(p);
                helper.assertTrue(ExamService.of(p) == null, "trial " + target);
            });
            seq.thenExecute(() -> {
                helper.assertTrue(ExamService.trialPassed(PlayerData.get(p), target), "trial not passed: " + target);
                helper.assertTrue(p.position().distanceTo(home) < 3, "not returned after trial: " + target);
                helper.assertTrue(ExamService.start(p, false), "exam refused: " + target);
            });
            seq.thenWaitUntil(() -> {
                solve(p);
                helper.assertTrue(ExamService.of(p) == null, "exam " + target);
            });
            seq.thenExecute(() -> helper.assertTrue(PlayerData.get(p).rank() == target, "not promoted to " + target));
        }
        seq.thenExecute(() -> {
            helper.assertTrue(p.getInventory().items.stream().anyMatch(x -> x.is(Oath.ANBU_MASK.get())), "no mask");
            helper.assertTrue(p.getInventory().items.stream().anyMatch(x -> x.is(Oath.KAGE_MANTLE.get())), "no mantle");
        });
        seq.thenSucceed();
    }

    /** Провалы: неверные ответы, часовой, гибель на площадке, отказ. */
    @GameTest(template = "empty", batch = "rank_fail", timeoutTicks = 600)
    public static void rankExamFailures(GameTestHelper helper) {
        ServerPlayer p = trainee(helper);
        var level = helper.getLevel();
        var c = dev.shinobioath.rank.ExamGround.center(0);
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
        var home = p.position();
        PlayerData d = PlayerData.get(p);
        d.setRank(Rank.GENIN);
        d.ninjaXp = Rank.CHUNIN.xp;
        java.util.Arrays.fill(d.drills, 2);
        d.contracts[1] = 2;
        d.trials = 1 << Rank.CHUNIN.ordinal();
        d.save(p);
        var seq = helper.startSequence();
        seq.thenIdle(20).thenExecute(() -> {
            helper.assertTrue(ExamService.start(p, false), "exam refused");
            for (int i = 0; i < 2; i++) ExamService.answer(p, (ExamService.of(p).answer + 1) % 4);
            while (ExamService.of(p) != null) ExamService.answer(p, ExamService.of(p).answer);
            helper.assertTrue(PlayerData.get(p).rank() == Rank.GENIN, "promoted with two mistakes");

            // одна ошибка прощается, дальше — проникновение
            ExamService.start(p, false);
            ExamService.answer(p, (ExamService.of(p).answer + 1) % 4);
            while (ExamService.of(p) != null && ExamService.of(p).step().stage() == ExamService.Stage.QUIZ) ExamService.answer(p, ExamService.of(p).answer);
            helper.assertTrue(ExamService.of(p) != null && ExamService.of(p).step().stage() == ExamService.Stage.STEALTH, "no stealth stage");
            helper.assertTrue(p.position().distanceTo(home) > 1000, "not on the exam ground");
        });
        seq.thenIdle(15).thenExecute(() -> {
            var sentry = ExamService.of(p).foes.get(0);
            p.teleportTo(sentry.getX() + 1.0, sentry.getY(), sentry.getZ());
        });
        seq.thenIdle(5).thenExecute(() -> {
            helper.assertTrue(ExamService.of(p) == null && p.position().distanceTo(home) < 3, "sentry missed the intruder");
            ExamService.start(p, false);
            while (ExamService.of(p).step().stage() == ExamService.Stage.QUIZ) ExamService.answer(p, ExamService.of(p).answer);
        });
        seq.thenIdle(5).thenExecute(() -> {
            p.removeAllEffects();
            p.invulnerableTime = 0;
            // обычный урон первые секунды после входа не проходит, поэтому берём неотвратимый
            p.hurt(p.damageSources().genericKill(), 100000.0f);
            helper.assertTrue(p.isAlive() && p.getHealth() == p.getMaxHealth(), "death on the exam ground was real");
            helper.assertTrue(ExamService.of(p) == null && p.position().distanceTo(home) < 3, "exam not failed on death");
            ExamService.start(p, false);
            ExamService.cancel(p);
            helper.assertTrue(ExamService.of(p) == null && PlayerData.get(p).rank() == Rank.GENIN, "cancel failed");
        });
        seq.thenSucceed();
    }

    /** Пост Каге: занять, казна, улучшения, дипломатия, передача. */
    @GameTest(template = "empty", batch = "rank_kage", timeoutTicks = 400)
    public static void kageOffice(GameTestHelper helper) {
        ServerPlayer p = trainee(helper), q = trainee(helper);
        var server = helper.getLevel().getServer();
        vacate(server);
        WarService.reset();
        WarData war = WarData.get(server);
        war.conflicts = false;
        for (int a = 0; a < Faction.VILLAGES; a++) for (int b = 0; b < Faction.VILLAGES; b++) war.setRelation(a, b, WarData.NEUTRAL);
        var seq = helper.startSequence();
        seq.thenIdle(10).thenExecute(() -> {
            helper.assertTrue(!KageService.claim(p), "claimed without rank");
            for (ServerPlayer x : new ServerPlayer[]{p, q}) {
                PlayerData d = PlayerData.get(x);
                d.setRank(Rank.KAGE);
                d.chakra = d.maxChakra();
                d.save(x);
            }
            helper.assertTrue(!KageService.claim(p), "claimed without reputation");
            for (ServerPlayer x : new ServerPlayer[]{p, q}) {
                PlayerData d = PlayerData.get(x);
                d.reputation[0] = ExamService.KAGE_REPUTATION;
                d.jp = 300;
                d.save(x);
            }
            helper.assertTrue(KageService.claim(p) && KageService.holds(p), "claim failed");
            helper.assertTrue(!KageService.claim(q), "two Kage in one village");
            helper.assertTrue(p.getDisplayName().getString().contains("[Каге]"), "no title: " + p.getDisplayName().getString());

            // посторонний не решает, Каге решает; дары можно взять из казны
            WarService.declare(q, 1);
            helper.assertTrue(war.relation(0, 1) == WarData.NEUTRAL, "villager declared war over the Kage");
            WarService.declare(p, 1);
            helper.assertTrue(war.relation(0, 1) == WarData.WAR, "Kage could not declare war");
            KageService.donate(p);
            var seat = KageData.get(server).seats[0];
            helper.assertTrue(seat.treasury == 100 && PlayerData.get(p).jp == 200, "donation lost");
            KageService.upgrade(p, 0);
            helper.assertTrue(seat.upgrades[0] == 0, "built without money");
            seat.treasury = 1000;
            KageService.upgrade(q, 0);
            helper.assertTrue(seat.upgrades[0] == 0, "villager spent the treasury");
            KageService.upgrade(p, 0);
            KageService.upgrade(p, 2);
            helper.assertTrue(seat.upgrades[0] == 1 && seat.upgrades[2] == 1 && seat.treasury == 600, "upgrades " + seat.treasury);
            int xp = PlayerData.get(q).ninjaXp;
            ChakraService.addXp(q, 100);
            helper.assertTrue(PlayerData.get(q).ninjaXp == xp + 110, "academy bonus");
            int jp = PlayerData.get(q).jp;
            KageService.reward(p);
            helper.assertTrue(PlayerData.get(q).jp == jp + KageService.REWARD_JP && seat.treasury == 500, "no reward");
            KageService.income(server, 0);
            helper.assertTrue(seat.treasury >= 500 + KageService.INCOME, "no income");

            Battle battle = WarService.defense(server, p.blockPosition(), 0, Faction.ROGUES);
            helper.assertTrue(battle.army.stream().anyMatch(w -> w.side() == 0 && w.role() == Role.JONIN), "no guard captain");
            WarService.reset();

            int index = KageService.successors(p).indexOf(q);
            helper.assertTrue(index >= 0, "no successor");
            KageService.transfer(p, index);
            helper.assertTrue(KageService.holds(q) && !KageService.holds(p), "not transferred");
            KageService.resign(q);
            helper.assertTrue(KageData.get(server).seats[0].holder == null, "not resigned");
            vacate(server);
        });
        seq.thenSucceed();
    }

    /** У тестового игрока нет клиента, поэтому дальние площадки подгружаем сами. */
    private static void forceChallengeArenas(GameTestHelper helper) {
        for (int slot = dev.shinobioath.rank.ExamGround.SLOTS; slot < dev.shinobioath.rank.ExamGround.SLOTS + 4; slot++) {
            var c = dev.shinobioath.rank.ExamGround.center(slot);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) helper.getLevel().setChunkForced((c.getX() >> 4) + x, (c.getZ() >> 4) + z, true);
        }
    }

    /** Что сделал бы послушный игрок на текущем шаге задания. */
    private static void drive(ServerPlayer p, QuestService.Track track, int finalChoice) {
        p.setHealth(p.getMaxHealth());
        if (QuestService.inScene(p)) {
            QuestService.sceneDone(p);
            return;
        }
        PlayerData d = PlayerData.get(p);
        var step = QuestService.step(d, track);
        if (QuestService.talking(p)) {
            boolean last = track == QuestService.Track.SAGA && QuestService.state(d, track).getInt("id") == Saga.CHAPTERS.size() - 1;
            QuestService.answer(p, QuestService.choices(p) > 1 && last ? finalChoice : 0);
            return;
        }
        if (step == null) return;
        var s = QuestService.state(d, track);
        switch (step.type()) {
            case GO, HOME, SURVEY -> p.teleportTo(s.getInt("x") + 0.5, p.getY(), s.getInt("z") + 0.5);
            case ESCORT -> {
                p.teleportTo(s.getInt("x") + 0.5, p.getY(), s.getInt("z") + 0.5);
                var run = QuestService.run(p, track);
                if (run != null && run.ward != null) run.ward.teleportTo(p.getX() + 2, p.getY(), p.getZ());
            }
            case FIGHT, BOSS, DEFEND -> {
                var run = QuestService.run(p, track);
                if (p.distanceToSqr(s.getInt("x") + 0.5, p.getY(), s.getInt("z") + 0.5) > 100) {
                    p.teleportTo(s.getInt("x") + 0.5, p.getY(), s.getInt("z") + 0.5);
                } else if (run != null) {
                    if (step.type() == dev.shinobioath.quest.Step.Type.BOSS && run.ward != null) slay(p, run.ward);
                    else for (ExamNinja foe : new java.util.ArrayList<>(run.foes)) slay(p, foe);
                }
            }
            case HUNT -> QuestService.onMonster(p);
            case BRING -> {
                var item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(step.item()));
                p.getInventory().add(new ItemStack(item, step.count()));
                QuestService.handIn(p, track);
            }
            case TALK -> QuestService.talkAgain(p, track);
            case SCENE -> {}
        }
        QuestService.tick(p);
    }

    /** Все пять глав от первой реплики до концовки, с союзником в финале. */
    @GameTest(template = "empty", batch = "saga", timeoutTicks = 6000)
    public static void sagaFromStartToEnd(GameTestHelper helper) {
        ServerPlayer p = trainee(helper);
        var server = helper.getLevel().getServer();
        var world = WorldState.get(server);
        int finished = world.finished;
        QuestService.startSaga(p);
        var d = PlayerData.get(p);
        helper.assertTrue(QuestService.active(d, QuestService.Track.SAGA) && QuestService.talking(p), "chapter did not open with a talk");
        d.setRank(Rank.JONIN);
        d.save(p);
        boolean[] seen = new boolean[2];
        int[] wait = {0};
        helper.succeedWhen(() -> {
            if (++wait[0] % 3 == 0) {
                var run = QuestService.run(p, QuestService.Track.SAGA);
                if (run != null && run.ally != null) seen[0] = true;
                if (QuestService.inScene(p)) {
                    seen[1] = true;
                    float before = p.getHealth();
                    p.hurt(p.damageSources().generic(), 5.0f);
                    helper.assertTrue(p.getHealth() == before, "hurt during a cutscene");
                }
                var now = PlayerData.get(p);
                if (!QuestService.active(now, QuestService.Track.SAGA) && !QuestService.talking(p)
                        && QuestService.chapters(now) < Saga.CHAPTERS.size()) QuestService.startSaga(p);
                drive(p, QuestService.Track.SAGA, 1);
            }
            var now = PlayerData.get(p);
            var step = QuestService.step(now, QuestService.Track.SAGA);
            helper.assertTrue(QuestService.chapters(now) == Saga.CHAPTERS.size(), "chapter " + QuestService.chapters(now) + " step "
                    + (step == null ? "-" : QuestService.state(now, QuestService.Track.SAGA).getInt("step") + " " + step.type()));
            helper.assertTrue(seen[0], "spared rival did not come to help");
            helper.assertTrue(seen[1], "no cutscene was played");
            helper.assertTrue((QuestService.flags(now) & Saga.BROKEN) != 0, "final choice was lost");
            helper.assertTrue(world.finished == finished + 1 && world.ending == 1, "world did not notice the ending");
        });
    }

    @GameTest(template = "empty", batch = "quests", timeoutTicks = 2000)
    public static void sideQuestsFromVillagers(GameTestHelper helper) {
        ServerPlayer p = trainee(helper);
        var level = helper.getLevel();
        QuestService.settle(level, p.blockPosition().below());
        var npcs = level.getEntitiesOfClass(QuestNpc.class, p.getBoundingBox().inflate(24));
        helper.assertTrue(npcs.size() >= Side.Giver.values().length, "villagers missing: " + npcs.size());
        var herbalist = npcs.stream().filter(n -> n.giver() == Side.Giver.HERBALIST).findFirst().orElseThrow();
        herbalist.hurt(p.damageSources().playerAttack(p), 1000.0f);
        helper.assertTrue(herbalist.isAlive(), "villager was killed");
        helper.assertTrue(!level.getEntitiesOfClass(QuestNpc.class, p.getBoundingBox().inflate(24)).isEmpty(), "villagers vanished");
        QuestService.visit(p, Side.Giver.HERBALIST);
        QuestService.answer(p, 1);
        helper.assertTrue(!QuestService.active(PlayerData.get(p), QuestService.Track.SIDE), "refusal took the quest");
        QuestService.visit(p, Side.Giver.HERBALIST);
        QuestService.answer(p, 0);
        helper.assertTrue(QuestService.active(PlayerData.get(p), QuestService.Track.SIDE), "quest not taken");
        // без цветов задание не сдать
        QuestService.visit(p, Side.Giver.HERBALIST);
        helper.assertTrue(QuestService.state(PlayerData.get(p), QuestService.Track.SIDE).getInt("step") == 0, "handed in nothing");
        p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.DANDELION, 6));
        QuestService.visit(p, Side.Giver.HERBALIST);
        helper.assertTrue(QuestService.state(PlayerData.get(p), QuestService.Track.SIDE).getInt("step") == 1, "flowers not accepted");
        int jp = PlayerData.get(p).jp;
        for (int i = 0; i < 4; i++) QuestService.onMonster(p);
        var d = PlayerData.get(p);
        helper.assertTrue(QuestService.sideDone(d).contains("herb_1") && d.jp > jp, "first quest not rewarded");
        QuestService.answer(p, 0);

        // клановое поручение доходит до конца
        d = PlayerData.get(p);
        d.clan = "ember";
        d.save(p);
        QuestService.visit(p, Side.Giver.KEEPER);
        QuestService.answer(p, 0);
        helper.assertTrue(QuestService.state(PlayerData.get(p), QuestService.Track.SIDE).getString("key").equals("clan_ember_1"), "wrong clan quest");
        int[] wait = {0};
        helper.succeedWhen(() -> {
            if (++wait[0] % 3 == 0) drive(p, QuestService.Track.SIDE, 0);
            helper.assertTrue(QuestService.sideDone(PlayerData.get(p)).contains("clan_ember_1"), "clan quest unfinished");
        });
    }

    /** Все виды поручений генератора, розыск, защита и случайная миссия. */
    @GameTest(template = "empty", batch = "quests", timeoutTicks = 6000)
    public static void endlessMissions(GameTestHelper helper) {
        for (long seed = 0; seed < 300; seed++) {
            var plan = Generator.make(Generator.Kind.BOARD, seed, (int) (seed % 6), -1);
            var again = Generator.make(Generator.Kind.BOARD, seed, (int) (seed % 6), -1);
            helper.assertTrue(plan.equals(again) && !plan.steps().isEmpty() && plan.jp() > 0, "bad plan " + seed);
        }
        ServerPlayer p = trainee(helper);
        var server = helper.getLevel().getServer();
        var world = WorldState.get(server);
        String wanted = world.criminals.get(0).name;
        java.util.Deque<Runnable> queue = new java.util.ArrayDeque<>();
        for (int i = 0; i < 3; i++) {
            int index = i;
            queue.add(() -> QuestService.takeDaily(p, index));
        }
        queue.add(() -> QuestService.takeBoard(p, 0));
        queue.add(() -> QuestService.takeCriminal(p, 0));
        queue.add(() -> {
            // деревню мог построить другой тест — защищать её нужно на месте
            var village = dev.shinobioath.village.VillageData.get(helper.getLevel()).center();
            if (village != null) p.teleportTo(village.getX() + 0.5, village.getY() + 1, village.getZ() + 0.5);
            QuestService.takeDefense(p);
        });
        queue.add(() -> {
            QuestService.offerRandom(p, 12345L);
            QuestService.acceptRandom(p);
        });
        int total = queue.size();
        long[] firstOffer = {0};
        int[] wait = {0}, started = {0};
        String[] refused = {null};
        PlayerData before = PlayerData.get(p);
        firstOffer[0] = QuestService.board(p, before)[0];
        before.save(p);
        helper.succeedWhen(() -> {
            if (++wait[0] % 3 == 0) {
                if (QuestService.active(PlayerData.get(p), QuestService.Track.JOB)) {
                    drive(p, QuestService.Track.JOB, 0);
                } else if (!queue.isEmpty()) {
                    queue.poll().run();
                    started[0]++;
                    if (!QuestService.active(PlayerData.get(p), QuestService.Track.JOB)) refused[0] = "job " + started[0] + " not taken";
                }
            }
            var d = PlayerData.get(p);
            var step = QuestService.step(d, QuestService.Track.JOB);
            helper.assertTrue(refused[0] == null, String.valueOf(refused[0]));
            helper.assertTrue(d.quests.getInt("jobs") == total, "jobs " + d.quests.getInt("jobs") + "/" + total + " at "
                    + (step == null ? "-" : step.type() + " " + step.text()));
            helper.assertTrue(d.quests.getInt("dailyDone") == 7, "daily bits " + d.quests.getInt("dailyDone"));
            helper.assertTrue(QuestService.board(p, d)[0] != firstOffer[0], "board not refreshed");
            helper.assertTrue(!world.criminals.get(0).name.equals(wanted), "criminal still wanted");
            QuestService.takeDaily(p, 0);
            helper.assertTrue(!QuestService.active(PlayerData.get(p), QuestService.Track.JOB), "daily taken twice");
        });
    }

    @GameTest(template = "empty", batch = "quests", timeoutTicks = 200)
    public static void worldKeepsMoving(GameTestHelper helper) {
        var world = new WorldState();
        world.evolve(1);
        world.fill();
        int threat = world.threat;
        var first = world.criminals.get(0);
        int bounty = first.bounty;
        for (int day = 2; day <= 20; day++) world.evolve(day);
        helper.assertTrue(world.threat > threat && world.threat <= 100, "threat " + world.threat);
        helper.assertTrue(world.news.size() > 3 && world.news.size() <= WorldState.NEWS, "news " + world.news.size());
        helper.assertTrue(!world.criminals.get(0).name.equals(first.name) || world.criminals.get(0).bounty > bounty, "criminals stood still");
        var copy = WorldState.load(world.save(new net.minecraft.nbt.CompoundTag()));
        helper.assertTrue(copy.threat == world.threat && copy.news.equals(world.news) && copy.criminals.size() == world.criminals.size()
                && copy.day == 20, "world lost on save");
        helper.succeed();
    }

    /** Волна, пропавшая без боя, не засчитывается; прерванный разговор не мешает. */
    @GameTest(template = "empty", batch = "quests", timeoutTicks = 400)
    public static void lostWaveIsNotCounted(GameTestHelper helper) {
        ServerPlayer p = trainee(helper);
        var village = dev.shinobioath.village.VillageData.get(helper.getLevel()).center();
        if (village != null) p.teleportTo(village.getX() + 0.5, village.getY() + 1, village.getZ() + 0.5);
        QuestService.talk(p, java.util.List.of(dev.shinobioath.quest.Step.line("тест", "тест")), java.util.List.of(), x -> {});
        QuestService.dismiss(p);
        helper.assertTrue(!QuestService.talking(p), "closed talk still pending");
        var d = PlayerData.get(p);
        long[] board = QuestService.board(p, d);
        helper.assertTrue(Generator.template(board[0]) != Generator.template(board[1]) && Generator.template(board[1]) != Generator.template(board[2])
                && Generator.template(board[0]) != Generator.template(board[2]), "same kind twice on the board");
        QuestService.takeDefense(p);
        for (int i = 0; i < 6; i++) QuestService.tick(p);
        var run = QuestService.run(p, QuestService.Track.JOB);
        helper.assertTrue(run != null && run.ward != null && !run.foes.isEmpty(), "no wave");
        run.ward.discard();
        run.foes.forEach(ExamNinja::discard);
        QuestService.tick(p);
        helper.assertTrue(QuestService.state(PlayerData.get(p), QuestService.Track.JOB).getInt("count") == 0, "lost wave was counted");
        QuestService.abandon(p, QuestService.Track.JOB.ordinal());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "tower", timeoutTicks = 2000)
    public static void trialTower(GameTestHelper helper) {
        forceChallengeArenas(helper);
        ServerPlayer p = trainee(helper);
        var home = p.position();
        ChallengeService.startTrials(p);
        helper.assertTrue(ChallengeService.busy(p.getUUID()) && p.getY() > 150, "not in the tower");
        int[] wait = {0};
        helper.succeedWhen(() -> {
            p.setHealth(p.getMaxHealth());
            if (++wait[0] % 5 == 0) {
                for (ExamNinja foe : helper.getLevel().getEntitiesOfClass(ExamNinja.class, p.getBoundingBox().inflate(40),
                        n -> p.getUUID().equals(n.owner()))) slay(p, foe);
            }
            helper.assertTrue(ChallengeService.floor(p) >= 4 && PlayerData.get(p).quests.getInt("trialsBest") >= 3, "floor " + ChallengeService.floor(p));
            // смерть в башне не настоящая
            p.hurt(p.damageSources().genericKill(), 10000.0f);
            helper.assertTrue(p.isAlive() && !ChallengeService.busy(p.getUUID()), "died for real");
            helper.assertTrue(p.position().distanceTo(home) < 2, "not sent home");
        });
    }

    @GameTest(template = "empty", batch = "tournament", timeoutTicks = 4000)
    public static void tournamentOfTwoPlayers(GameTestHelper helper) {
        forceChallengeArenas(helper);
        ServerPlayer p = trainee(helper), q = trainee(helper);
        var home = p.position();
        ChallengeService.join(p);
        ChallengeService.join(q);
        helper.assertTrue(ChallengeService.lobby() == 2, "lobby " + ChallengeService.lobby());
        int[] wait = {0};
        boolean[] stuck = {false};
        helper.succeedWhen(() -> {
            p.setHealth(p.getMaxHealth());
            q.setHealth(q.getMaxHealth());
            if (++wait[0] % 10 == 0 && ChallengeService.running()) {
                for (ServerPlayer x : java.util.List.of(p, q)) {
                    if (!ChallengeService.busy(x.getUUID())) continue;
                    for (ExamNinja foe : helper.getLevel().getEntitiesOfClass(ExamNinja.class, x.getBoundingBox().inflate(40),
                            n -> x.getUUID().equals(n.owner()))) slay(x, foe);
                }
                // встретились друг с другом — второй сдаётся
                if (ChallengeService.busy(p.getUUID()) && ChallengeService.busy(q.getUUID()) && p.distanceTo(q) < 40) {
                    ChallengeService.lethal(q);
                    if (ChallengeService.busy(q.getUUID())) stuck[0] = true;
                }
            }
            int wins = PlayerData.get(p).quests.getInt("tourWins") + PlayerData.get(q).quests.getInt("tourWins");
            helper.assertTrue(!stuck[0], "loser still counted as a participant");
            helper.assertTrue(wins == 1, "no champion yet, lobby " + ChallengeService.lobby() + " running " + ChallengeService.running());
            helper.assertTrue(!ChallengeService.busy(p.getUUID()) && !ChallengeService.busy(q.getUUID()), "still in the arena");
            helper.assertTrue(p.position().distanceTo(home) < 3 && q.position().distanceTo(home) < 3, "not sent home");
        });
    }
}
