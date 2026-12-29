package dev.shinobioath.item;

import dev.shinobioath.Oath;
import dev.shinobioath.companion.Companion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public class ThrownShuriken extends ThrowableItemProjectile {
    public ThrownShuriken(EntityType<? extends ThrownShuriken> type, Level level) { super(type, level); }

    public ThrownShuriken(LivingEntity owner, Level level) { super(Oath.THROWN_SHURIKEN.get(), owner, level); }

    @Override
    protected Item getDefaultItem() { return Oath.SHURIKEN.get(); }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        Entity target = hit.getEntity();
        // напарник не задевает игроков и других напарников
        if (getOwner() instanceof Companion && (target instanceof Player || target instanceof Companion)) return;
        target.hurt(damageSources().thrown(this, getOwner()), 5.0f);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide) discard();
    }
}
