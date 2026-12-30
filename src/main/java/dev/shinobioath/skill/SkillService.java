package dev.shinobioath.skill;

import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.character.Choices;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Arrays;
import java.util.UUID;

public final class SkillService {
    private static final UUID HEALTH = UUID.fromString("5b0c1a52-6c1d-4a9e-9d55-0d2a6f1b7a01");
    private static final UUID SPEED = UUID.fromString("5b0c1a52-6c1d-4a9e-9d55-0d2a6f1b7a02");
    private static final UUID ARMOR = UUID.fromString("5b0c1a52-6c1d-4a9e-9d55-0d2a6f1b7a03");
    private static final UUID DAMAGE = UUID.fromString("5b0c1a52-6c1d-4a9e-9d55-0d2a6f1b7a04");
    private static final UUID SWING = UUID.fromString("5b0c1a52-6c1d-4a9e-9d55-0d2a6f1b7a05");
    private static final String[] ELEMENTS = {"fire", "wind", "water", "earth", "lightning"};

    public static void buy(ServerPlayer p, int index) {
        if (index < 0 || index >= Skill.values().length) return;
        Skill s = Skill.values()[index];
        PlayerData d = PlayerData.get(p);
        if (s.owned(d.skills) || !s.unlocked(d.skills) || d.jp < s.cost) return;
        if (s.branch >= 3 && Clan.byId(d.clan) == null) {
            p.sendSystemMessage(Component.literal("Сначала откройте свиток клана"));
            return;
        }
        d.jp -= s.cost;
        d.skills |= 1 << index;
        int ability = s == Skill.ABILITY_2 ? 3 : s == Skill.ABILITY_3 ? 4 : 0;
        int free = AbilityService.freeSlot(d);
        if (ability > 0 && free >= 0 && Arrays.stream(d.slots).noneMatch(v -> v == ability)) d.slots[free] = ability;
        d.save(p);
        apply(p);
    }

    /** Случайные клан и стихия из свитка. */
    public static void roll(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        Clan clan = Clan.roll(p.getRandom().nextInt(100));
        d.clan = clan.id;
        d.element = ELEMENTS[p.getRandom().nextInt(ELEMENTS.length)];
        d.elementChosen = true;
        d.copied = "";
        d.save(p);
        apply(p);
        p.sendSystemMessage(Component.literal("§6Свиток судьбы:§r клан " + clan.title + " (" + clan.bonus + "), стихия "
                + elementName(d.element)));
    }

    public static String elementName(String element) {
        return switch (element) {
            case "wind" -> "ветер";
            case "water" -> "вода";
            case "earth" -> "земля";
            case "lightning" -> "молния";
            default -> "огонь";
        };
    }

    /** Пассивные бонусы клана и дерева. Вызывается раз в секунду. */
    public static void apply(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        int clanRank = d.clanRank();
        double health = (Skill.BODY_1.owned(d.skills) ? 4 : 0) + (Skill.BODY_4.owned(d.skills) ? 6 : 0)
                + (d.clan.equals("stone") ? 8 + clanRank * 4 : 0);
        double speed = (Skill.BODY_2.owned(d.skills) ? 0.10 : 0) + (d.clan.equals("gale") ? 0.15 + clanRank * 0.05 : 0);
        Clan clan = d.clanData();
        health += clan.health * d.clanScale();
        speed += clan.speed * d.clanScale();
        double damage = clan.damage * d.clanScale();
        double armor = (Skill.BODY_3.owned(d.skills) ? 4 : 0) + clan.armor * d.clanScale();
        double swing = 0;
        if (d.created) {
            var village = Choices.VILLAGES[Choices.index(d.village, Choices.VILLAGES.length)];
            health += village.health();
            speed += village.speed() + (d.style == 0 ? 0.05 : 0) + (d.spec == 1 ? 0.08 : 0);
            damage += village.damage() + (d.style == 0 ? 2 : 0);
            armor += village.armor() + (d.spec == 2 ? 3 : 0);
            swing = d.style == 2 ? 0.10 : 0;
        }
        set(p, Attributes.ATTACK_DAMAGE, DAMAGE, damage, AttributeModifier.Operation.ADDITION);
        set(p, Attributes.ATTACK_SPEED, SWING, swing, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(p, Attributes.MAX_HEALTH, HEALTH, health, AttributeModifier.Operation.ADDITION);
        set(p, Attributes.MOVEMENT_SPEED, SPEED, speed, AttributeModifier.Operation.MULTIPLY_TOTAL);
        set(p, Attributes.ARMOR, ARMOR, armor, AttributeModifier.Operation.ADDITION);
        if (d.clan.equals("shade") && p.serverLevel().isNight() && d.cloak == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 40, clanRank, false, false));
        }
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void set(ServerPlayer p, Attribute attribute, UUID id, double amount, AttributeModifier.Operation op) {
        var instance = p.getAttribute(attribute);
        if (instance == null) return;
        var old = instance.getModifier(id);
        if (old != null && old.getAmount() == amount) return;
        instance.removeModifier(id);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(id, "shinobi_oath", amount, op));
    }
}
