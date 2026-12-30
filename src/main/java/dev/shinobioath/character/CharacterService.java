package dev.shinobioath.character;

import dev.shinobioath.Oath;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.net.Net;
import dev.shinobioath.skill.Clan;
import dev.shinobioath.skill.SkillService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class CharacterService {
    public static String cleanName(String name) {
        String clean = name.replaceAll("[^\\p{L}\\p{N} _-]", "").trim();
        return clean.length() > 16 ? clean.substring(0, 16).trim() : clean;
    }

    /** Создание один раз; после него меняется только внешность. В творческом режиме можно всё заново. */
    public static void create(ServerPlayer p, CompoundTag t) {
        PlayerData d = PlayerData.get(p);
        boolean first = !d.created;
        boolean free = p.isCreative();
        d.hair = Choices.index(t.getInt("hair"), Choices.HAIR.length);
        d.hairColor = Choices.index(t.getInt("hairColor"), Choices.HAIR_COLORS.length);
        if (first || free) {
            Clan clan = Clan.byId(t.getString("clan"));
            String name = cleanName(t.getString("name"));
            if (clan == null || name.isEmpty()) {
                p.sendSystemMessage(Component.literal("Укажите имя и клан"));
                return;
            }
            // клан, полученный из свитка раньше, сохраняется
            if (Clan.byId(d.clan) == null || free) {
                d.clan = clan.id;
                d.copied = "";
            }
            d.name = name;
            d.village = Choices.index(t.getInt("village"), Choices.VILLAGES.length);
            d.style = Choices.index(t.getInt("style"), Choices.STYLES.length);
            d.spec = Choices.index(t.getInt("spec"), Choices.SPECS.length);
            if (!d.elementChosen) {
                d.element = new String[]{"fire", "wind", "water", "earth", "lightning"}[p.getRandom().nextInt(5)];
                d.elementChosen = true;
            }
            d.created = true;
        }
        d.save(p);
        if (first) {
            give(p, Choices.index(t.getInt("kit"), Choices.KITS.length), d.style);
            p.sendSystemMessage(Component.literal("§6" + d.name + ", клан " + Clan.byId(d.clan).title + ".§r Ваш путь шиноби начался."));
        }
        SkillService.apply(p);
        p.refreshDisplayName();
        Net.look(p);
    }

    private static void give(ServerPlayer p, int kit, int style) {
        add(p, Oath.HEADBAND.get(), 1);
        if (kit == 0) {
            add(p, Oath.KUNAI.get(), 1);
            add(p, Oath.SHURIKEN.get(), 16);
            add(p, Oath.CHAKRA_PILL.get(), 4);
        } else if (kit == 1) {
            add(p, Oath.VEST.get(), 1);
            add(p, Oath.KATANA.get(), 1);
        } else {
            add(p, Oath.SANDALS.get(), 1);
            add(p, Oath.CHAKRA_PILL.get(), 12);
        }
        if (style == 2 && kit != 1) add(p, Oath.KATANA.get(), 1);
    }

    private static void add(ServerPlayer p, Item item, int count) {
        ItemStack stack = new ItemStack(item, count);
        if (!p.getInventory().add(stack)) p.drop(stack, false);
    }

    private CharacterService() {}
}
