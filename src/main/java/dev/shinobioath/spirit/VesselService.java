package dev.shinobioath.spirit;

import dev.shinobioath.data.PlayerData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class VesselService {
    public static void seal(ServerPlayer p, Spirit s) {
        PlayerData d = PlayerData.get(p);
        d.spirit = s.rank();
        d.control = 50.0f;
        d.cloak = 0;
        d.save(p);
    }

    /** 0 — следующий уровень покрова, 1 — взрыв. */
    public static void key(ServerPlayer p, int action) {
        if (action == 0) setCloak(p, (PlayerData.get(p).cloak + 1) % 5);
        else if (action == 1) burst(p);
    }

    public static void setCloak(ServerPlayer p, int level) {
        PlayerData d = PlayerData.get(p);
        if (d.spirit == 0) {
            p.displayClientMessage(Component.literal("Нет запечатанного духа"), true);
            return;
        }
        int wanted = Math.max(0, Math.min(4, level));
        // без 80 контроля четвёртый уровень недоступен: клавиша тогда выключает покров
        if (wanted == 4 && d.control < 80.0f) wanted = d.cloak == 3 ? 0 : 3;
        d.cloak = wanted;
        d.save(p);
    }

    public static void tick(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.spirit == 0) return;
        if (d.cloak == 0) {
            if (d.control < 100.0f) {
                d.control = Math.min(100.0f, d.control + 0.5f);
                d.save(p);
            }
            return;
        }
        int level = d.cloak;
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, level - 1));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, Math.min(level - 1, 2)));
        d.control = Math.max(0.0f, d.control - level * 0.8f);
        p.serverLevel().sendParticles(Spirit.byRank(d.spirit).particle, p.getX(), p.getY() + 1.0, p.getZ(), 12 * level, 0.6, 1.0, 0.6, 0.02);
        boolean hurt = d.control < 20.0f;
        if (d.control == 0.0f) {
            d.cloak = 0;
            p.displayClientMessage(Component.literal("Печать сорвала покров"), true);
        }
        d.save(p);
        // урон после сохранения, чтобы не затереть опыт, начисленный при уроне
        if (hurt) p.hurt(p.damageSources().generic(), level);
    }

    public static void burst(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.cloak < 3 || !d.spend(80)) {
            p.displayClientMessage(Component.literal("Нужны покров 3+ и 80 чакры"), true);
            return;
        }
        d.save(p);
        Vec3 at = p.pick(32.0, 1.0f, false).getLocation();
        p.serverLevel().explode(p, at.x, at.y, at.z, 3.0f + d.cloak, Level.ExplosionInteraction.NONE);
    }
}
