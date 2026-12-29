package dev.shinobioath;

import dev.shinobioath.command.OathCommand;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.StormEye;
import dev.shinobioath.mission.MissionService;
import dev.shinobioath.mission.Missions;
import dev.shinobioath.seal.SealService;
import dev.shinobioath.spirit.VesselService;
import dev.shinobioath.story.Story;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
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
    public static void login(PlayerEvent.PlayerLoggedInEvent e) { sync(e.getEntity()); }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent e) { sync(e.getEntity()); }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) { sync(e.getEntity()); }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        StormEye.forget(e.getEntity().getUUID());
        SealService.forget(e.getEntity().getUUID());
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
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !p.isAlive()) return;
        StormEye.tick(p);
        VesselService.tick(p);
        MissionService.tick(p);
        PlayerData d = PlayerData.get(p);
        if (d.chakra < d.maxChakra()) {
            d.chakra = Math.min(d.maxChakra(), d.chakra + d.regen());
            d.save(p);
        }
    }

    @SubscribeEvent
    public static void attacked(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && StormEye.tryEvade(p, e.getSource())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void damaged(LivingDamageEvent e) {
        // опыт только за бой: урон от падения и лавы не считается
        if (e.getEntity() instanceof ServerPlayer p
                && e.getSource().getEntity() instanceof LivingEntity attacker && attacker != p) {
            StormEye.recordDanger(p, e.getAmount());
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        Story.onDeath(e.getEntity(), e.getSource());
        MissionService.onDeath(e.getEntity(), e.getSource());
    }
}
