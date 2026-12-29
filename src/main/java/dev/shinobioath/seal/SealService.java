package dev.shinobioath.seal;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.jutsu.Jutsu;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.*;

public final class SealService {
    private static final int WINDOW = 80; // 4 секунды между печатями
    private static final Map<UUID, Buffer> BUFFERS = new HashMap<>();

    public static void forget(UUID id) { BUFFERS.remove(id); }

    public static void add(ServerPlayer p, int index) {
        if (index < 0 || index >= Seal.values().length) return;
        int now = p.server.getTickCount();
        Buffer old = BUFFERS.get(p.getUUID());
        if (old != null && now == old.lastTick()) return; // не больше одной печати за тик
        List<Seal> seals = old != null && now - old.lastTick() > 0 && now - old.lastTick() <= WINDOW
                ? new ArrayList<>(old.seals()) : new ArrayList<>();
        seals.add(Seal.values()[index]);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.4f, 0.6f + index * 0.08f);
        p.displayClientMessage(Component.literal("Печати: " + seals), true);
        Jutsu match = Jutsu.find(seals);
        if (match != null) {
            BUFFERS.remove(p.getUUID());
            match.cast(p);
        } else if (!Jutsu.isPrefix(seals)) {
            BUFFERS.remove(p.getUUID());
            PlayerData d = PlayerData.get(p);
            d.chakra = Math.max(0, d.chakra - 10);
            d.save(p);
            p.serverLevel().sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 30, 0.4, 0.6, 0.4, 0.02);
            p.displayClientMessage(Component.literal("Ошибка в печатях"), true);
        } else {
            BUFFERS.put(p.getUUID(), new Buffer(seals, now));
        }
    }

    private record Buffer(List<Seal> seals, int lastTick) {}
}
