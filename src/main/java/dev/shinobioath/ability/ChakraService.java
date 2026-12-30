package dev.shinobioath.ability;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.data.Rank;
import dev.shinobioath.net.Net;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.*;

/** Концентрация, режим чакры, выносливость, опыт и ранги. */
public final class ChakraService {
    private static final Map<UUID, Vec3> CONCENTRATING = new HashMap<>();
    private static final Set<UUID> MODE = new HashSet<>();

    public static boolean concentrating(ServerPlayer p) { return CONCENTRATING.containsKey(p.getUUID()); }

    public static boolean inMode(ServerPlayer p) { return MODE.contains(p.getUUID()); }

    public static void forget(UUID id) {
        CONCENTRATING.remove(id);
        MODE.remove(id);
    }

    public static void concentrate(ServerPlayer p, boolean on) {
        if (!on) {
            CONCENTRATING.remove(p.getUUID());
        } else if (p.onGround() && !concentrating(p)) {
            CONCENTRATING.put(p.getUUID(), p.position());
            Net.animate(p, AbilityEffects.CONCENTRATE);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8f, 1.6f);
        }
    }

    /** Включить или выключить режим чакры. Возвращает false, если не хватает чакры. */
    static boolean toggleMode(ServerPlayer p) {
        if (MODE.remove(p.getUUID())) {
            p.displayClientMessage(Component.literal("Режим чакры выключен"), true);
            return true;
        }
        PlayerData d = PlayerData.get(p);
        if (!d.spend(d.jutsuCost(20))) return false;
        d.save(p);
        MODE.add(p.getUUID());
        AbilityEffects.play(p, AbilityEffects.TRANSFORM, color(d));
        p.level().playSound(null, p.blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.PLAYERS, 0.4f, 1.8f);
        return true;
    }

    /** Цвет чакры по стихии. */
    static DustParticleOptions color(PlayerData d) {
        Vector3f rgb = switch (d.element) {
            case "fire" -> new Vector3f(1.0f, 0.45f, 0.1f);
            case "wind" -> new Vector3f(0.6f, 1.0f, 0.75f);
            case "water" -> new Vector3f(0.2f, 0.5f, 1.0f);
            case "earth" -> new Vector3f(0.75f, 0.55f, 0.25f);
            case "lightning" -> new Vector3f(0.8f, 0.8f, 1.0f);
            default -> new Vector3f(0.4f, 0.8f, 1.0f);
        };
        return new DustParticleOptions(rgb, 1.2f);
    }

    /** Поднимающаяся по спирали аура. */
    private static void aura(ServerPlayer p, DustParticleOptions dust, int strands) {
        for (int i = 0; i < strands * 6; i++) {
            double a = i * Math.PI * 2.0 / strands + p.tickCount * 0.25 + i * 0.12;
            double h = (i % 6) * 0.35;
            double r = 0.75 - h * 0.12;
            p.serverLevel().sendParticles(dust, p.getX() + Math.cos(a) * r, p.getY() + h, p.getZ() + Math.sin(a) * r, 1, 0.02, 0.08, 0.02, 0.0);
        }
    }

    /** Раз в 5 тиков: аура, поза и прерывание концентрации. */
    public static void pulse(ServerPlayer p) {
        Vec3 start = CONCENTRATING.get(p.getUUID());
        if (start != null) {
            if (p.hurtTime > 0 || p.position().distanceToSqr(start) > 0.09) {
                CONCENTRATING.remove(p.getUUID());
            } else {
                Net.animate(p, AbilityEffects.CONCENTRATE);
                aura(p, color(PlayerData.get(p)), 4);
            }
        }
        if (inMode(p)) aura(p, color(PlayerData.get(p)), 3);
    }

    /** Раз в секунду: выносливость, восстановление и расход режима. */
    public static void second(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        boolean focus = concentrating(p);
        int chakra = d.chakra, stamina = d.stamina, practice = d.practice;
        if (inMode(p)) {
            d.chakra = Math.max(0, d.chakra - 4);
            if (d.chakra == 0) {
                MODE.remove(p.getUUID());
                p.displayClientMessage(Component.literal("Чакра кончилась: режим выключен"), true);
            } else {
                p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 40, 0, false, false));
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 1, false, false));
                p.serverLevel().sendParticles(ParticleTypes.END_ROD, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.3, 0.6, 0.3, 0.02);
            }
        } else if (d.chakra < d.maxChakra()) {
            d.chakra = Math.min(d.maxChakra(), d.chakra + d.regen() * (focus ? 5 : 1));
        }
        d.stamina = Math.min(d.maxStamina(), d.stamina + (focus ? 15 : 5));
        if (focus) d.practice++;
        if (chakra != d.chakra || stamina != d.stamina || practice != d.practice) d.save(p);
    }

    /** Опыт шиноби. При новом ранге открытые техники встают в свободные слоты. */
    public static void addXp(ServerPlayer p, int amount) {
        PlayerData d = PlayerData.get(p);
        Rank before = d.rank();
        d.ninjaXp += amount;
        Rank after = d.rank();
        if (after != before) {
            for (int ability = 13; ability <= 15; ability++) {
                int id = ability, free = AbilityService.freeSlot(d);
                if (free >= 0 && d.learned(id) && Arrays.stream(d.slots).noneMatch(v -> v == id)) d.slots[free] = id;
            }
            p.sendSystemMessage(Component.literal("§6Новый ранг: " + after.title + "§r. Чакра и выносливость выросли."));
            p.level().playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 0.8f);
        }
        d.save(p);
    }

    private ChakraService() {}
}
