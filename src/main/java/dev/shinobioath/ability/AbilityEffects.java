package dev.shinobioath.ability;

import dev.shinobioath.net.Net;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerPlayer;

/** Анимация тела (у всех, кто видит игрока) и объёмные эффекты из частиц. */
public final class AbilityEffects {
    public static final int THRUST = 0, RAISE = 1, SLAM = 2, GUARD = 3, CONCENTRATE = 4, TRANSFORM = 5;

    public static void play(ServerPlayer p, int animation, ParticleOptions particle) {
        Net.animate(p, animation);
        var level = p.serverLevel();
        for (int i = 0; i < 48; i++) {
            double a = i * Math.PI / 8.0;
            double radius = animation == SLAM ? 0.6 + i * 0.07 : 1.0;
            double height = animation == SLAM ? 0.1 : animation == GUARD ? (i % 16) * 0.13 : i * 0.045;
            level.sendParticles(particle, p.getX() + Math.cos(a) * radius, p.getY() + height, p.getZ() + Math.sin(a) * radius,
                    1, 0.0, 0.0, 0.0, 0.0);
        }
    }
}
