package dev.shinobioath;

import dev.shinobioath.boss.DarkExaminer;
import dev.shinobioath.boss.MireWarden;
import dev.shinobioath.boss.Reigo;
import dev.shinobioath.mission.Mentor;
import dev.shinobioath.mission.Scholar;
import dev.shinobioath.net.Net;
import dev.shinobioath.jutsu.JutsuEffect;
import dev.shinobioath.summon.ShadowClone;
import dev.shinobioath.summon.ShellBeast;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.item.*;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import dev.shinobioath.skill.FateScroll;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import dev.shinobioath.spirit.SpiritEntity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(Oath.ID)
public class Oath {
    public static final String ID = "shinobi_oath";
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final RegistryObject<EntityType<MireWarden>> WARDEN = ENTITIES.register("mire_warden",
            () -> EntityType.Builder.of(MireWarden::new, MobCategory.MONSTER).sized(0.6f, 1.95f).build("mire_warden"));
    public static final RegistryObject<EntityType<SpiritEntity>> SPIRIT = ENTITIES.register("spirit",
            () -> EntityType.Builder.of(SpiritEntity::new, MobCategory.MONSTER).sized(1.5f, 4.5f).build("spirit"));

    public static final RegistryObject<EntityType<Mentor>> MENTOR = ENTITIES.register("mentor",
            () -> EntityType.Builder.of(Mentor::new, MobCategory.MISC).sized(0.6f, 1.95f).build("mentor"));
    public static final RegistryObject<EntityType<DarkExaminer>> EXAMINER = ENTITIES.register("dark_examiner",
            () -> EntityType.Builder.of(DarkExaminer::new, MobCategory.MONSTER).sized(0.6f, 1.95f).build("dark_examiner"));

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final RegistryObject<Item> FATE_SCROLL = ITEMS.register("fate_scroll",
            () -> new FateScroll(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<EntityType<Scholar>> SCHOLAR = ENTITIES.register("scholar",
            () -> EntityType.Builder.of(Scholar::new, MobCategory.MISC).sized(0.6f, 1.95f).build("scholar"));
    public static final RegistryObject<EntityType<Reigo>> REIGO = ENTITIES.register("reigo",
            () -> EntityType.Builder.of(Reigo::new, MobCategory.MONSTER).sized(0.6f, 1.95f).build("reigo"));

    public static final RegistryObject<Item> KUNAI = ITEMS.register("kunai", () -> new SwordItem(Tiers.IRON, 1, -1.6f, new Item.Properties()));
    public static final RegistryObject<Item> KATANA = ITEMS.register("katana", () -> new SwordItem(Tiers.IRON, 4, -2.0f, new Item.Properties().durability(700)));
    public static final RegistryObject<Item> CLEAVER = ITEMS.register("cleaver", () -> new SwordItem(Tiers.IRON, 8, -3.2f, new Item.Properties().durability(900)));
    public static final RegistryObject<Item> SHURIKEN = ITEMS.register("shuriken", () -> new ShurikenItem(new Item.Properties()));
    public static final RegistryObject<Item> CHAKRA_PILL = ITEMS.register("chakra_pill", () -> new ChakraPill(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> HEADBAND = ITEMS.register("ninja_headband", () -> new ArmorItem(NinjaArmor.INSTANCE, ArmorItem.Type.HELMET, new Item.Properties()));
    public static final RegistryObject<Item> VEST = ITEMS.register("ninja_vest", () -> new ArmorItem(NinjaArmor.INSTANCE, ArmorItem.Type.CHESTPLATE, new Item.Properties()));
    public static final RegistryObject<Item> SANDALS = ITEMS.register("ninja_sandals", () -> new ArmorItem(NinjaArmor.INSTANCE, ArmorItem.Type.BOOTS, new Item.Properties()));
    public static final RegistryObject<EntityType<Companion>> COMPANION = ENTITIES.register("companion",
            () -> EntityType.Builder.of(Companion::new, MobCategory.MISC).sized(0.6f, 1.95f).build("companion"));
    public static final RegistryObject<EntityType<ThrownShuriken>> THROWN_SHURIKEN = ENTITIES.register("shuriken",
            () -> EntityType.Builder.<ThrownShuriken>of(ThrownShuriken::new, MobCategory.MISC).sized(0.3f, 0.3f).clientTrackingRange(4).updateInterval(10).build("shuriken"));

    public static final RegistryObject<EntityType<JutsuEffect>> JUTSU_EFFECT = ENTITIES.register("jutsu_effect",
            () -> EntityType.Builder.<JutsuEffect>of(JutsuEffect::new, MobCategory.MISC).sized(0.8f, 0.8f).clientTrackingRange(8)
                    .updateInterval(2).build("jutsu_effect"));
    public static final RegistryObject<EntityType<ShadowClone>> SHADOW_CLONE = ENTITIES.register("shadow_clone",
            () -> EntityType.Builder.<ShadowClone>of(ShadowClone::new, MobCategory.MISC).sized(0.6f, 1.8f).build("shadow_clone"));
    public static final RegistryObject<EntityType<ShellBeast>> SHELL_BEAST = ENTITIES.register("shell_beast",
            () -> EntityType.Builder.<ShellBeast>of(ShellBeast::new, MobCategory.MISC).sized(1.8f, 1.6f).build("shell_beast"));

    public static final RegistryObject<EntityType<dev.shinobioath.form.FormAvatar>> FORM_AVATAR = ENTITIES.register("form_avatar",
            () -> EntityType.Builder.<dev.shinobioath.form.FormAvatar>of(dev.shinobioath.form.FormAvatar::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f).clientTrackingRange(8).updateInterval(20).build("form_avatar"));

    public static final RegistryObject<EntityType<dev.shinobioath.beast.BeastEntity>> BEAST = ENTITIES.register("tailed_beast",
            () -> EntityType.Builder.<dev.shinobioath.beast.BeastEntity>of(dev.shinobioath.beast.BeastEntity::new, MobCategory.MONSTER)
                    .sized(3.0f, 2.5f).clientTrackingRange(10).build("tailed_beast"));
    public static final RegistryObject<Item> SEALING_SCROLL = ITEMS.register("sealing_scroll",
            () -> new dev.shinobioath.beast.SealingScroll(new Item.Properties().stacksTo(16)));

    public static final RegistryObject<EntityType<dev.shinobioath.pact.PactEntity>> PACT = ENTITIES.register("pact_creature",
            () -> EntityType.Builder.<dev.shinobioath.pact.PactEntity>of(dev.shinobioath.pact.PactEntity::new, MobCategory.MISC)
                    .sized(1.0f, 1.2f).clientTrackingRange(8).build("pact_creature"));
    public static final RegistryObject<EntityType<dev.shinobioath.pact.PactChampion>> PACT_CHAMPION = ENTITIES.register("pact_champion",
            () -> EntityType.Builder.<dev.shinobioath.pact.PactChampion>of(dev.shinobioath.pact.PactChampion::new, MobCategory.MONSTER)
                    .sized(2.0f, 2.4f).clientTrackingRange(10).build("pact_champion"));

    public static final RegistryObject<EntityType<dev.shinobioath.combat.PropEntity>> PROP = ENTITIES.register("prop",
            () -> EntityType.Builder.<dev.shinobioath.combat.PropEntity>of(dev.shinobioath.combat.PropEntity::new, MobCategory.MISC)
                    .sized(0.8f, 1.9f).clientTrackingRange(8).build("prop"));
    private static final java.util.List<RegistryObject<Item>> PROPS = java.util.Arrays.stream(dev.shinobioath.combat.PropEntity.Kind.values())
            .map(kind -> ITEMS.register(kind.id, () -> (Item) new dev.shinobioath.combat.PropItem(kind, new Item.Properties()))).toList();

    public static Item prop(dev.shinobioath.combat.PropEntity.Kind kind) { return PROPS.get(kind.ordinal()).get(); }

    public static final RegistryObject<EntityType<dev.shinobioath.raid.RaidBoss>> RAID_BOSS = ENTITIES.register("raid_boss",
            () -> EntityType.Builder.<dev.shinobioath.raid.RaidBoss>of(dev.shinobioath.raid.RaidBoss::new, MobCategory.MONSTER)
                    .sized(0.8f, 2.4f).clientTrackingRange(10).fireImmune().build("raid_boss"));
    public static final RegistryObject<EntityType<dev.shinobioath.raid.RaidMinion>> RAID_MINION = ENTITIES.register("raid_minion",
            () -> EntityType.Builder.<dev.shinobioath.raid.RaidMinion>of(dev.shinobioath.raid.RaidMinion::new, MobCategory.MONSTER)
                    .sized(0.7f, 1.8f).clientTrackingRange(8).build("raid_minion"));
    public static final RegistryObject<EntityType<dev.shinobioath.war.WarNinja>> WAR_NINJA = ENTITIES.register("war_ninja",
            () -> EntityType.Builder.<dev.shinobioath.war.WarNinja>of(dev.shinobioath.war.WarNinja::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("war_ninja"));
    public static final RegistryObject<EntityType<dev.shinobioath.rank.ExamNinja>> EXAM_NINJA = ENTITIES.register("exam_ninja",
            () -> EntityType.Builder.<dev.shinobioath.rank.ExamNinja>of(dev.shinobioath.rank.ExamNinja::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("exam_ninja"));
    public static final RegistryObject<EntityType<dev.shinobioath.rank.TargetPost>> TARGET_POST = ENTITIES.register("target_post",
            () -> EntityType.Builder.<dev.shinobioath.rank.TargetPost>of(dev.shinobioath.rank.TargetPost::new, MobCategory.MISC)
                    .sized(0.7f, 1.8f).clientTrackingRange(8).build("target_post"));
    public static final RegistryObject<EntityType<dev.shinobioath.quest.QuestNpc>> QUEST_NPC = ENTITIES.register("quest_npc",
            () -> EntityType.Builder.<dev.shinobioath.quest.QuestNpc>of(dev.shinobioath.quest.QuestNpc::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f).clientTrackingRange(8).build("quest_npc"));
    public static final RegistryObject<Item> ANBU_MASK = ITEMS.register("anbu_mask",
            () -> new ArmorItem(RankArmor.ANBU, ArmorItem.Type.HELMET, new Item.Properties()));
    public static final RegistryObject<Item> KAGE_MANTLE = ITEMS.register("kage_mantle",
            () -> new ArmorItem(RankArmor.KAGE, ArmorItem.Type.CHESTPLATE, new Item.Properties().fireResistant()));
    /** Урон и скорость реликвий по порядку боссов. */
    private static final float[][] RELIC_STATS = {{6, -2.8f}, {3, -2.0f}, {4, -2.6f}, {3, -1.8f}, {3, -1.8f},
            {2, -1.4f}, {4, -2.4f}, {4, -2.2f}, {8, -3.2f}, {7, -2.6f}};
    private static final java.util.List<RegistryObject<Item>> RELICS = java.util.Arrays.stream(dev.shinobioath.raid.BossKind.values())
            .map(kind -> ITEMS.register("relic_" + kind.id, () -> (Item) new dev.shinobioath.raid.RelicItem(kind,
                    (int) RELIC_STATS[kind.ordinal()][0], RELIC_STATS[kind.ordinal()][1], new Item.Properties()))).toList();

    public static Item relic(dev.shinobioath.raid.BossKind kind) { return RELICS.get(kind.ordinal()).get(); }

    public Oath() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener(this::creativeTab);
        bus.addListener(this::attributes);
        Net.init();
        MinecraftForge.EVENT_BUS.register(Events.class);
    }

    private void creativeTab(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) e.accept(FATE_SCROLL);
        if (e.getTabKey() == CreativeModeTabs.COMBAT) {
            for (var item : java.util.List.of(KUNAI, KATANA, CLEAVER, SHURIKEN, SEALING_SCROLL, HEADBAND, VEST, SANDALS, CHAKRA_PILL, ANBU_MASK, KAGE_MANTLE)) e.accept(item);
            for (var item : PROPS) e.accept(item);
            for (var item : RELICS) e.accept(item);
        }
    }

    private void attributes(EntityAttributeCreationEvent e) {
        e.put(WARDEN.get(), MireWarden.attributes().build());
        e.put(MENTOR.get(), Mentor.attributes().build());
        e.put(COMPANION.get(), Companion.attributes().build());
        e.put(SHADOW_CLONE.get(), ShadowClone.attributes().build());
        e.put(SHELL_BEAST.get(), ShellBeast.attributes().build());
        e.put(SCHOLAR.get(), Scholar.attributes().build());
        e.put(REIGO.get(), Reigo.attributes().build());
        e.put(EXAMINER.get(), DarkExaminer.attributes().build());
        e.put(SPIRIT.get(), SpiritEntity.attributes().build());
        e.put(PACT.get(), dev.shinobioath.pact.PactEntity.attributes().build());
        e.put(PACT_CHAMPION.get(), dev.shinobioath.pact.PactChampion.attributes().build());
        e.put(PROP.get(), dev.shinobioath.combat.PropEntity.attributes().build());
        e.put(RAID_BOSS.get(), dev.shinobioath.raid.RaidBoss.attributes().build());
        e.put(RAID_MINION.get(), dev.shinobioath.raid.RaidMinion.attributes().build());
        e.put(WAR_NINJA.get(), dev.shinobioath.war.WarNinja.attributes().build());
        e.put(EXAM_NINJA.get(), dev.shinobioath.rank.ExamNinja.attributes().build());
        e.put(TARGET_POST.get(), dev.shinobioath.rank.TargetPost.attributes().build());
        e.put(QUEST_NPC.get(), dev.shinobioath.quest.QuestNpc.attributes().build());
        e.put(BEAST.get(), dev.shinobioath.beast.BeastEntity.attributes().build());
    }
}
