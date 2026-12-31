package dev.shinobioath.ability;

import dev.shinobioath.combat.CombatService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.Jutsu;
import dev.shinobioath.jutsu.Technique;
import dev.shinobioath.jutsu.TechniqueService;
import dev.shinobioath.eye.StormEye;
import dev.shinobioath.form.Form;
import dev.shinobioath.beast.BeastKind;
import dev.shinobioath.pact.Creature;
import dev.shinobioath.pact.PactService;
import dev.shinobioath.beast.BeastService;
import dev.shinobioath.form.TransformService;
import dev.shinobioath.eye.Doujutsu;
import dev.shinobioath.eye.EyeAbility;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.spirit.VesselService;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** Умения: 1 — техника стихии, 2–4 — способности клана. Клавиши хранят номер умения. */
public final class AbilityService {
    private static final int ELEMENT_COOLDOWN = 3;
    private static final Map<UUID, long[]> READY = new HashMap<>();

    public static void forget(UUID id) { READY.remove(id); }

    public static void use(ServerPlayer p, int slot) {
        if (slot < 0 || slot >= Ability.SLOTS) return;
        // пока форма активна, две последние клавиши принадлежат ей
        if (slot >= Form.FIRST_SLOT && TransformService.active(p) != null) {
            TransformService.use(p, slot - Form.FIRST_SLOT);
            return;
        }
        PlayerData d = PlayerData.get(p);
        int ability = d.slots[slot];
        if (ability == 0) {
            say(p, "На эту клавишу ничего не назначено");
            return;
        }
        if (!d.learned(ability)) {
            say(p, "Умение ещё не изучено");
            return;
        }
        // техника обрывает восстановление после удара
        CombatService.cancelInto(p);
        if (Creature.of(ability) != null) {
            PactService.key(p, Creature.of(ability));
            return;
        }
        if (BeastKind.ofAbility(ability) != null) {
            BeastService.use(p, ability);
            return;
        }
        if (EyeAbility.of(ability) != null) {
            Doujutsu.use(p, EyeAbility.of(ability));
            return;
        }
        if (ability >= Technique.BASE) {
            TechniqueService.use(p, ability - Technique.BASE);
            return;
        }
        if (ability >= 12) {
            long time = p.serverLevel().getGameTime();
            long[] waits = READY.computeIfAbsent(p.getUUID(), id -> new long[16]);
            long wait = waits[ability] - time;
            if (wait > 0 && wait <= 20L * 120) {
                say(p, "Перезарядка: " + (wait + 19) / 20 + " с");
                return;
            }
            if (!BasicTechniques.use(p, ability)) return;
            waits[ability] = time + BasicTechniques.COOLDOWN[ability - 12] * 20L;
            practised(p);
            if (ability != 14) AbilityEffects.play(p, ability == 15 ? AbilityEffects.SLAM : AbilityEffects.THRUST, ParticleTypes.CLOUD);
            return;
        }
        if (ability >= 10) {
            VesselService.key(p, ability - 10);
            AbilityEffects.play(p, AbilityEffects.GUARD, ParticleTypes.SOUL_FIRE_FLAME);
            return;
        }
        if (ability >= 5) {
            if (StormEye.use(p, ability - 5)) AbilityEffects.play(p, ability <= 6 ? AbilityEffects.THRUST : AbilityEffects.GUARD, ParticleTypes.WITCH);
            return;
        }
        long now = p.serverLevel().getGameTime();
        long[] ready = READY.computeIfAbsent(p.getUUID(), id -> new long[16]);
        long left = ready[ability] - now;
        if (left > 0 && left <= 20L * 120) {
            say(p, "Перезарядка: " + (left + 19) / 20 + " с");
            return;
        }
        int cooldown;
        if (ability == 1) {
            Jutsu j = Jutsu.of(d.element);
            if (j == null || !j.cast(p)) return;
            d = PlayerData.get(p);
            cooldown = ELEMENT_COOLDOWN;
            AbilityEffects.play(p, AbilityEffects.THRUST, ParticleTypes.END_ROD);
        } else {
            ClanAbility a = ClanAbility.of(Clan.byId(d.clan), ability - 1);
            int cost = d.jutsuCost(a.cost);
            if (d.chakra < cost) {
                say(p, "Не хватает чакры");
                return;
            }
            if (!a.run(p, d.jutsuPower())) {
                say(p, "Нет подходящей цели");
                return;
            }
            d = PlayerData.get(p);
            d.spend(cost);
            cooldown = d.created && d.style == 3 ? a.cooldownSeconds * 4 / 5 : a.cooldownSeconds;
            say(p, a.title);
            AbilityEffects.play(p, a.animation(), a.particle());
        }
        ready[ability] = now + cooldown * 20L;
        d.practice++;
        d.save(p);
    }

    /** Поставить умение в слот; если оно уже стоит в другом, слоты меняются местами. */
    public static void assign(ServerPlayer p, int ability, int slot) {
        if (ability < 1 || ability > Ability.TOTAL || slot < 0 || slot >= Ability.SLOTS) return;
        PlayerData d = PlayerData.get(p);
        if (!d.learned(ability)) return;
        for (int i = 0; i < Ability.SLOTS; i++) if (d.slots[i] == ability) d.slots[i] = d.slots[slot];
        d.slots[slot] = ability;
        d.save(p);
    }

    public static void clear(ServerPlayer p, int slot) {
        if (slot < 0 || slot >= Ability.SLOTS) return;
        PlayerData d = PlayerData.get(p);
        d.slots[slot] = 0;
        d.save(p);
    }

    /** Первый свободный слот или -1. */
    public static int freeSlot(PlayerData d) {
        for (int i = 0; i < Ability.SLOTS; i++) if (d.slots[i] == 0) return i;
        return -1;
    }

    /** Остаток перезарядки для экрана, в тиках. */
    public static void cooldowns(ServerPlayer p, CompoundTag out) {
        long[] ready = READY.get(p.getUUID());
        if (ready == null) return;
        long now = p.serverLevel().getGameTime();
        for (int i = 1; i < 16; i++) out.putInt("cd" + i, (int) Math.max(0, ready[i] - now));
    }

    private static void practised(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        d.practice++;
        d.save(p);
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Component.literal(text), true);
    }
}
