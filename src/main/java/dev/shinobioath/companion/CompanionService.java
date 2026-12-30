package dev.shinobioath.companion;

import dev.shinobioath.Oath;
import dev.shinobioath.anim.ShinobiAnims;
import dev.shinobioath.data.PlayerData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;

public final class CompanionService {
    public static final int MAX_LEVEL = 20;

    public static boolean isCurrent(ServerPlayer p, Companion c) {
        return c.getStringUUID().equals(PlayerData.get(p).companionId);
    }

    private static Companion find(ServerPlayer p) {
        var found = p.serverLevel().getEntitiesOfClass(Companion.class, p.getBoundingBox().inflate(128.0),
                c -> c.isAlive() && isCurrent(p, c));
        return found.isEmpty() ? null : found.get(0);
    }

    /** Кнопка меню: рядом — отпустить, далеко — подозвать, нет — позвать. */
    public static void toggle(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        Companion existing = find(p);
        if (existing != null) {
            if (existing.distanceTo(p) < 6.0f) {
                existing.discard();
                d.companionId = "";
                d.save(p);
                say(p, "Напарник отпущен");
            } else {
                existing.teleportTo(p.getX(), p.getY(), p.getZ());
            }
            return;
        }
        long wait = d.companionDownUntil - p.serverLevel().getGameTime();
        if (wait > 0 && wait <= 1200) {
            say(p, "Напарник восстанавливается: " + (wait + 19) / 20 + " с");
            return;
        }
        Companion c = Oath.COMPANION.get().spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.EVENT);
        if (c == null) return;
        c.setOwner(p.getUUID());
        d.companionLevel = Math.max(1, d.companionLevel);
        d.companionId = c.getStringUUID();
        d.save(p);
        c.applyLevel(d.companionLevel, true);
        say(p, "Рэн: «Я прикрою тебя».");
    }

    public static int needed(int level) { return 20 + level * 10; }

    /** Опыт за победы хозяина и напарника, пока напарник рядом. */
    public static void onKill(ServerPlayer p, LivingEntity dead) {
        if (!(dead instanceof Enemy)) return;
        Companion c = find(p);
        if (c == null || c.distanceTo(dead) > 24.0f) return;
        addXp(p, c, Math.max(5, (int) (dead.getMaxHealth() / 4)));
    }

    public static void addXp(ServerPlayer p, Companion c, int xp) {
        PlayerData d = PlayerData.get(p);
        if (d.companionLevel >= MAX_LEVEL) return;
        d.companionXp += xp;
        boolean up = false;
        while (d.companionLevel < MAX_LEVEL && d.companionXp >= needed(d.companionLevel)) {
            d.companionXp -= needed(d.companionLevel);
            d.companionLevel++;
            up = true;
        }
        d.save(p);
        if (up) {
            c.applyLevel(d.companionLevel, true);
            ShinobiAnims.play(c, "transform");
            say(p, "Напарник достиг уровня " + d.companionLevel);
        }
    }

    public static void onDeath(ServerPlayer p, Companion c) {
        if (!isCurrent(p, c)) return;
        PlayerData d = PlayerData.get(p);
        d.companionId = "";
        d.companionDownUntil = p.serverLevel().getGameTime() + 1200;
        d.save(p);
        say(p, "Напарник тяжело ранен и вернётся через минуту");
    }

    private static void say(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
    }
}
