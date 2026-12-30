package dev.shinobioath.ability;

import dev.shinobioath.data.PlayerData;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Общие техники всех шиноби: тайдзюцу (12), гендзюцу (13), режим чакры (14), призыв (15). */
final class BasicTechniques {
    /** Перезарядки в секундах для умений 12–15. */
    static final int[] COOLDOWN = {5, 18, 2, 90};
    static final int[] CHAKRA = {5, 35, 20, 60};
    static final int TAIJUTSU_STAMINA = 30;

    /** false — применить не вышло, ничего не потрачено. */
    static boolean use(ServerPlayer p, int ability) {
        PlayerData d = PlayerData.get(p);
        if (ability == 14) {
            boolean done = ChakraService.toggleMode(p);
            if (!done) say(p, "Не хватает чакры");
            return done;
        }
        int cost = d.jutsuCost(CHAKRA[ability - 12]);
        if (d.chakra < cost) {
            say(p, "Не хватает чакры");
            return false;
        }
        if (ability == 12 && d.stamina < TAIJUTSU_STAMINA) {
            say(p, "Не хватает выносливости");
            return false;
        }
        if (ability == 15) {
            var beast = EntityType.WOLF.spawn(p.serverLevel(), p.blockPosition(), MobSpawnType.MOB_SUMMONED);
            if (beast == null) return false;
            beast.tame(p);
            beast.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60.0 + d.rank().ordinal() * 10);
            beast.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(6.0 + d.rank().ordinal() * 2);
            beast.setHealth(beast.getMaxHealth());
            beast.setCustomName(Component.literal("Призывной зверь"));
            beast.getPersistentData().putLong(ClanAbility.EXPIRES, p.serverLevel().getGameTime() + 1200L);
            LivingEntity target = Targets.lookAt(p, 20.0);
            if (target != null) beast.setTarget(target);
            p.serverLevel().sendParticles(ParticleTypes.EXPLOSION, p.getX(), p.getY() + 0.5, p.getZ(), 8, 0.8, 0.4, 0.8, 0.0);
            p.serverLevel().sendParticles(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.5, p.getZ(), 80, 1.0, 0.5, 1.0, 0.05);
        } else {
            LivingEntity t = Targets.lookAt(p, ability == 12 ? 4.0 : 18.0);
            if (t == null) {
                say(p, "Нет подходящей цели");
                return false;
            }
            if (ability == 12) {
                t.hurt(p.damageSources().playerAttack(p), (8.0f + d.rank().ordinal() * 2) * (d.created && d.style == 0 ? 1.25f : 1.0f));
                t.setDeltaMovement(t.getDeltaMovement().add(0.0, 0.7, 0.0));
                t.hurtMarked = true;
                p.serverLevel().sendParticles(ParticleTypes.SWEEP_ATTACK, t.getX(), t.getY() + 1.0, t.getZ(), 6, 0.4, 0.4, 0.4, 0.0);
            } else {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 140, 4));
                t.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 160, 0));
                t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
                if (t instanceof Mob m) m.setTarget(null);
                p.serverLevel().sendParticles(ParticleTypes.WITCH, t.getX(), t.getY() + 1.5, t.getZ(), 60, 0.5, 0.5, 0.5, 0.02);
            }
        }
        d = PlayerData.get(p);
        d.spend(cost);
        if (ability == 12) d.stamina -= TAIJUTSU_STAMINA;
        d.save(p);
        return true;
    }

    private static void say(ServerPlayer p, String text) { p.displayClientMessage(Component.literal(text), true); }

    private BasicTechniques() {}
}
