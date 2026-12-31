package dev.shinobioath.combat;

import dev.shinobioath.companion.Companion;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.summon.Ally;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.*;

/** Командные комбинации: двое разных бойцов команды бьют одну цель почти одновременно. */
public final class TeamCombos {
    public static final int WINDOW = 40, REST = 100;

    private record Hit(long time, UUID fighter, ServerPlayer owner, boolean player) {}

    private static final Map<UUID, List<Hit>> HITS = new HashMap<>();
    private static final Map<UUID, Long> USED = new HashMap<>();
    private static boolean bursting;

    public static void forget() {
        HITS.clear();
        USED.clear();
    }

    public static void onDamage(LivingEntity target, Entity attacker) {
        if (bursting || attacker == null || target.level().isClientSide || target instanceof net.minecraft.world.entity.player.Player
                || target instanceof PropEntity) return;
        ServerPlayer owner = attacker instanceof ServerPlayer p ? p
                : attacker instanceof Ally ally ? ally.ownerPlayer()
                : Companion.credit(attacker) instanceof ServerPlayer p ? p : null;
        if (owner == null) return;
        long now = target.level().getServer().overworld().getGameTime();
        List<Hit> hits = HITS.computeIfAbsent(target.getUUID(), id -> new ArrayList<>());
        hits.removeIf(h -> now - h.time > WINDOW || h.fighter.equals(attacker.getUUID()));
        hits.add(new Hit(now, attacker.getUUID(), owner, attacker instanceof ServerPlayer));
        if (HITS.size() > 200) HITS.values().removeIf(list -> list.isEmpty() || now - list.get(list.size() - 1).time > WINDOW);
        Long used = USED.get(target.getUUID());
        if (hits.size() < 2 || used != null && now - used < REST) return;
        if (USED.size() > 200) USED.values().removeIf(t -> now - t > REST);
        USED.put(target.getUUID(), now);
        burst(target, new ArrayList<>(hits));
        hits.clear();
    }

    /** Название по стихиям двух игроков; без второго игрока — общее. */
    public static String name(List<String> elements) {
        if (elements.size() < 2) return "Командный удар";
        String a = elements.get(0), b = elements.get(1);
        String pair = a.compareTo(b) < 0 ? a + "+" + b : b + "+" + a;
        return switch (pair) {
            case "fire+wind" -> "Огненный смерч";
            case "lightning+water" -> "Грозовой потоп";
            case "earth+water" -> "Грязевой плен";
            case "earth+fire" -> "Лавовый разлом";
            case "water+wind" -> "Ледяной шквал";
            case "lightning+wind" -> "Громовой вихрь";
            case "fire+water" -> "Паровой взрыв";
            case "fire+lightning" -> "Плазменный удар";
            case "earth+lightning" -> "Магнитная буря";
            case "earth+wind" -> "Песчаная мельница";
            default -> "Двойной резонанс";
        };
    }

    private static void burst(LivingEntity target, List<Hit> hits) {
        Set<ServerPlayer> owners = new LinkedHashSet<>();
        List<String> elements = new ArrayList<>();
        for (Hit h : hits) {
            owners.add(h.owner);
            if (h.player) elements.add(PlayerData.get(h.owner).element);
        }
        ServerPlayer first = owners.iterator().next();
        float bonus = (4.0f + 3.0f * hits.size()) * (elements.size() >= 2 ? 2.0f : 1.0f);
        String title = name(elements);
        bursting = true;
        try {
            target.invulnerableTime = 0;
            target.hurt(first.damageSources().indirectMagic(first, first), bonus);
        } finally {
            bursting = false;
        }
        var level = first.serverLevel();
        JutsuEffect.slash(first, JutsuEffect.SHOCK, target.position().add(0, target.getBbHeight() * 0.5, 0), 10, 2.0f, 0xFFD040, 0);
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, target.getX(), target.getY() + 1, target.getZ(), 30, 0.4, 0.6, 0.4, 0.3);
        level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 1.8f);
        for (ServerPlayer p : owners) {
            p.displayClientMessage(Component.literal("§6" + title + " ×" + hits.size()), true);
            CombatService.State s = CombatService.state(p);
            CombatService.charge(s, 15);
            CombatService.sync(p, 0.6f, 0, 0);
        }
    }

    private TeamCombos() {}
}
