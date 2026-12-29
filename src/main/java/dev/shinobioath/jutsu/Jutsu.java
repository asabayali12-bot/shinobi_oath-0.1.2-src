package dev.shinobioath.jutsu;

import dev.shinobioath.data.PlayerData;
import dev.shinobioath.seal.Seal;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

public enum Jutsu {
    EMBER_SPHERE("fire", 25, Seal.SNAKE, Seal.SHEEP, Seal.TIGER) {
        @Override
        protected void run(ServerPlayer p) {
            Vec3 dir = p.getLookAngle();
            LargeFireball ball = new LargeFireball(p.serverLevel(), p, dir.x, dir.y, dir.z, 0);
            Vec3 at = p.getEyePosition().add(dir.scale(1.5));
            ball.setPos(at.x, at.y, at.z);
            p.serverLevel().addFreshEntity(ball);
        }
    },
    GALE_PALM("wind", 20, Seal.DOG, Seal.BOAR) {
        @Override
        protected void run(ServerPlayer p) {
            Vec3 dir = p.getLookAngle();
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class,
                    p.getBoundingBox().expandTowards(dir.scale(8.0)).inflate(1.5), x -> x != p && p.hasLineOfSight(x))) {
                e.hurt(p.damageSources().playerAttack(p), 6.0f);
                e.knockback(1.6, -dir.x, -dir.z);
                e.hurtMarked = true;
            }
        }
    };

    private final String element;
    private final int cost;
    private final List<Seal> sequence;

    Jutsu(String element, int cost, Seal... seals) {
        this.element = element;
        this.cost = cost;
        this.sequence = List.of(seals);
    }

    protected abstract void run(ServerPlayer p);

    public void cast(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.element.equals(element)) {
            p.displayClientMessage(Component.literal("Чужая стихия"), true);
            return;
        }
        if (!d.spend(cost)) {
            p.displayClientMessage(Component.literal("Не хватает чакры"), true);
            return;
        }
        d.save(p);
        run(p);
        for (ServerPlayer other : p.serverLevel().players()) {
            if (other == p || other.distanceTo(p) >= 20.0f || !other.hasLineOfSight(p)) continue;
            PlayerData o = PlayerData.get(other);
            if (o.eyeStage < 3) continue;
            o.copied = name();
            o.save(other);
        }
    }

    public void replay(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (!d.spend(cost * 2)) return;
        d.save(p);
        run(p);
    }

    public static Jutsu find(List<Seal> s) {
        return Arrays.stream(values()).filter(j -> j.sequence.equals(s)).findFirst().orElse(null);
    }

    public static boolean isPrefix(List<Seal> s) {
        return Arrays.stream(values()).anyMatch(j -> j.sequence.size() >= s.size() && j.sequence.subList(0, s.size()).equals(s));
    }
}
