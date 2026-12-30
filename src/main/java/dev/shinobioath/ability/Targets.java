package dev.shinobioath.ability;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class Targets {
    static List<LivingEntity> around(ServerPlayer p, double radius) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius, 2.0, radius),
                x -> x != p && x.isAlive() && p.hasLineOfSight(x));
    }

    public static LivingEntity lookAt(ServerPlayer p, double range) {
        Vec3 start = p.getEyePosition();
        Vec3 reach = p.getLookAngle().scale(range);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, start, start.add(reach),
                p.getBoundingBox().expandTowards(reach).inflate(1.0), e -> e instanceof LivingEntity && e.isAlive(), range * range);
        return hit != null && p.hasLineOfSight(hit.getEntity()) ? (LivingEntity) hit.getEntity() : null;
    }
}
