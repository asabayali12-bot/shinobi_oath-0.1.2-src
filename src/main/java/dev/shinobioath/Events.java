package dev.shinobioath;

import dev.shinobioath.command.OathCommand;
import dev.shinobioath.combat.BossPhases;
import dev.shinobioath.combat.CombatService;
import dev.shinobioath.combat.PropEntity;
import dev.shinobioath.combat.TeamCombos;
import dev.shinobioath.net.Net;
import dev.shinobioath.raid.Arena;
import dev.shinobioath.war.WarService;
import dev.shinobioath.rank.ContractService;
import dev.shinobioath.rank.ExamGround;
import dev.shinobioath.rank.ExamService;
import dev.shinobioath.rank.KageService;
import dev.shinobioath.rank.TrainingService;
import dev.shinobioath.raid.RaidService;
import dev.shinobioath.raid.RelicItem;
import dev.shinobioath.quest.ChallengeService;
import dev.shinobioath.quest.QuestService;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.network.chat.Component;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.companion.CompanionService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.StormEye;
import dev.shinobioath.eye.Doujutsu;
import dev.shinobioath.form.TransformService;
import dev.shinobioath.beast.BeastService;
import dev.shinobioath.pact.PactService;
import dev.shinobioath.jutsu.Jutsu;
import dev.shinobioath.skill.SkillService;
import dev.shinobioath.mission.MissionService;
import dev.shinobioath.mission.Missions;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.jutsu.TechniqueService;
import net.minecraft.world.entity.monster.Enemy;
import dev.shinobioath.ability.ClanAbility;
import dev.shinobioath.spirit.VesselService;
import dev.shinobioath.story.Story;
import dev.shinobioath.village.VillageService;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public class Events {
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        OathCommand.register(e.getDispatcher());
    }

    @SubscribeEvent
    public static void reload(AddReloadListenerEvent e) {
        e.addListener(new Missions());
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PlayerData d = PlayerData.get(p);
            if (!d.scrollGiven) {
                d.scrollGiven = true;
                d.save(p);
                ItemStack scroll = new ItemStack(Oath.FATE_SCROLL.get());
                if (!p.getInventory().add(scroll)) p.drop(scroll, false);
            }
        }
        sync(e.getEntity());
        if (e.getEntity() instanceof ServerPlayer p) {
            // вышел из игры на арене — возвращаем домой
            RaidService.login(p);
            ExamService.login(p);
            ChallengeService.login(p);
            Net.look(p);
            if (!PlayerData.get(p).created) {
                var open = PlayerData.get(p).write();
                open.putBoolean("openCreator", true);
                Net.sync(p, open);
            }
        }
    }

    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer seen) Net.lookTo(viewer, seen);
    }

    @SubscribeEvent
    public static void displayName(PlayerEvent.NameFormat e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            PlayerData d = PlayerData.get(p);
            if (d.created) e.setDisplayname(Component.literal((p.server != null && KageService.holds(p) ? "§6[Каге]§r " : "")
                    + d.name + " (" + e.getUsername().getString() + ")"));
        }
    }

    @SubscribeEvent
    public static void expire(LivingEvent.LivingTickEvent e) {
        LivingEntity entity = e.getEntity();
        if (!entity.level().isClientSide) BossPhases.tick(entity);
        var data = entity.getPersistentData();
        if (!entity.level().isClientSide && data.contains(ClanAbility.EXPIRES) && entity.level().getGameTime() >= data.getLong(ClanAbility.EXPIRES)) {
            entity.discard();
        }
    }

    @SubscribeEvent
    public static void board(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() == InteractionHand.MAIN_HAND && e.getEntity() instanceof ServerPlayer p
                && VillageService.isBoard(p.serverLevel(), e.getPos())) {
            VillageService.useBoard(p);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && p != e.getEntity()) e.setAmount(e.getAmount() * CombatService.cancelBonus(p));
        if (e.getEntity() instanceof ServerPlayer p) e.setAmount(CombatService.guard(p, e.getSource(), e.getAmount()));
        Entity direct = e.getSource().getDirectEntity();
        if (direct != null && direct.getPersistentData().contains(Jutsu.POWER)) {
            e.setAmount(e.getAmount() * direct.getPersistentData().getFloat(Jutsu.POWER));
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        sync(e.getEntity());
        if (e.getEntity() instanceof ServerPlayer p) Net.look(p);
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        sync(e.getEntity());
        if (e.getEntity() instanceof ServerPlayer p) Net.look(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        StormEye.forget(e.getEntity().getUUID());
        AbilityService.forget(e.getEntity().getUUID());
        ChakraService.forget(e.getEntity().getUUID());
        TechniqueService.forget(e.getEntity().getUUID());
        Doujutsu.forget(e.getEntity().getUUID());
        TransformService.forget(e.getEntity().getUUID());
        BeastService.forget(e.getEntity().getUUID());
        PactService.forget(e.getEntity().getUUID());
        CombatService.forget(e.getEntity().getUUID());
        if (e.getEntity() instanceof ServerPlayer p) {
            RaidService.logout(p);
            ExamService.logout(p);
            TrainingService.stop(p);
            ContractService.logout(p);
            ChallengeService.logout(p);
            QuestService.logout(p);
        }
    }

    /** В рейде смерть не настоящая: боец возвращается ко входу арены. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void raidDeath(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && (RaidService.lethal(p) || ExamService.lethal(p) || ChallengeService.lethal(p))) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        RaidService.reset();
        WarService.reset();
        ExamService.reset();
        TrainingService.reset();
        ContractService.reset();
        ChallengeService.reset();
        QuestService.reset();
    }

    @SubscribeEvent
    public static void arenaBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof net.minecraft.world.level.Level level && !e.getPlayer().isCreative()
                && (Arena.inside(level, e.getPos()) || ExamGround.inside(level, e.getPos()) || WarService.protectedBlock(level, e.getPos()))) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void arenaPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof net.minecraft.world.level.Level level && (Arena.inside(level, e.getPos()) || ExamGround.inside(level, e.getPos()))
                && e.getEntity() instanceof Player p && !p.isCreative()) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void arenaExplosion(ExplosionEvent.Detonate e) {
        e.getAffectedBlocks().removeIf(pos -> Arena.inside(e.getLevel(), pos) || ExamGround.inside(e.getLevel(), pos) || WarService.protectedBlock(e.getLevel(), pos));
    }

    @SubscribeEvent
    public static void arenaSpawn(MobSpawnEvent.FinalizeSpawn e) {
        if (e.getSpawnType() == MobSpawnType.NATURAL && (Arena.inside(e.getEntity().level(), e.getEntity().blockPosition())
                || ExamGround.inside(e.getEntity().level(), e.getEntity().blockPosition()))) e.setSpawnCancelled(true);
    }

    private static void sync(Player player) {
        if (player instanceof ServerPlayer p) PlayerData.get(p).save(p);
    }

    @SubscribeEvent
    public static void cloned(PlayerEvent.Clone e) {
        var tag = e.getOriginal().getPersistentData().getCompound(Oath.ID).copy();
        if (e.isWasDeath() && tag.contains("element")) tag.putInt("cloak", 0);
        e.getEntity().getPersistentData().put(Oath.ID, tag);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long time = e.getServer().overworld().getGameTime();
        TechniqueService.tick(time);
        CombatService.tick(time);
        RaidService.tick(e.getServer());
        WarService.tick(e.getServer());
        ExamService.tick(e.getServer());
        TrainingService.tick(e.getServer());
        KageService.tick(e.getServer());
        QuestService.serverTick(e.getServer());
        ChallengeService.serverTick(e.getServer());
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !p.isAlive()) return;
        if (p.tickCount % 5 == 0) ChakraService.pulse(p);
        if (p.tickCount % 20 != 0) return;
        StormEye.tick(p);
        VesselService.tick(p);
        SkillService.apply(p);
        MissionService.tick(p);
        VillageService.tick(p);
        ContractService.tick(p);
        QuestService.tick(p);
        KageService.second(p);
        // медик понемногу лечится
        PlayerData d = PlayerData.get(p);
        if (d.created && d.spec == 0 && p.tickCount % 100 == 0) p.heal(1.0f);
        ChakraService.second(p);
        Doujutsu.second(p);
        TransformService.second(p);
        BeastService.second(p);
    }

    @SubscribeEvent
    public static void attacked(LivingAttackEvent e) {
        // во время кат-сцены игрока не трогают
        if (e.getEntity() instanceof ServerPlayer watching && QuestService.inScene(watching)
                && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setCanceled(true);
            return;
        }
        if (e.getEntity() instanceof ServerPlayer phased && phased.getPersistentData().getLong(RelicItem.PHASED) > phased.level().getGameTime()
                && !e.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setCanceled(true);
            return;
        }
        if (e.getEntity() instanceof ServerPlayer p && (CombatService.intercept(p, e.getSource()) || TechniqueService.intercept(p, e.getSource()) || StormEye.tryEvade(p, e.getSource()) || TransformService.absorb(p, e.getSource()))) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void damaged(LivingDamageEvent e) {
        // опыт только за бой: урон от падения и лавы не считается
        if (e.getEntity() instanceof ServerPlayer p
                && e.getSource().getEntity() instanceof LivingEntity attacker && attacker != p) {
            StormEye.recordDanger(p, e.getAmount());
            CombatService.hurt(p, e.getAmount());
        }
        TeamCombos.onDamage(e.getEntity(), e.getSource().getEntity());
        // обычный удар игрока в форме
        if (e.getSource().getDirectEntity() instanceof ServerPlayer p && e.getEntity() != p) TransformService.melee(p, e.getEntity(), e.getAmount());
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        // разбитая декорация не считается победой
        if (e.getEntity() instanceof PropEntity) return;
        Story.onDeath(e.getEntity(), e.getSource());
        MissionService.onDeath(e.getEntity(), e.getSource());
        if (Companion.credit(e.getSource().getEntity()) instanceof ServerPlayer p) {
            VillageService.onKill(p, e.getEntity());
            CompanionService.onKill(p, e.getEntity());
            Doujutsu.onKill(p);
            BeastService.onKill(p, e.getEntity());
            PactService.onKill(p, e.getEntity(), e.getSource().getEntity());
            if (e.getEntity() instanceof Enemy) {
                ChakraService.addXp(p, Math.max(5, (int) (e.getEntity().getMaxHealth() / 2)));
                ContractService.onMonster(p);
                QuestService.onMonster(p);
            }
        }
        if (e.getEntity() instanceof ServerPlayer dead) {
            QuestService.dismiss(dead);
            ChakraService.forget(dead.getUUID());
            TechniqueService.forget(dead.getUUID());
            Doujutsu.forget(dead.getUUID());
            TransformService.forget(dead.getUUID());
            BeastService.forget(dead.getUUID());
            PactService.forget(dead.getUUID());
            CombatService.forget(dead.getUUID());
        }
    }
}
