package dev.shinobioath;

import dev.shinobioath.boss.DarkExaminer;
import dev.shinobioath.boss.MireWarden;
import dev.shinobioath.boss.Reigo;
import dev.shinobioath.mission.Mentor;
import dev.shinobioath.mission.Scholar;
import dev.shinobioath.net.Net;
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
    }

    private void attributes(EntityAttributeCreationEvent e) {
        e.put(WARDEN.get(), MireWarden.attributes().build());
        e.put(MENTOR.get(), Mentor.attributes().build());
        e.put(SCHOLAR.get(), Scholar.attributes().build());
        e.put(REIGO.get(), Reigo.attributes().build());
        e.put(EXAMINER.get(), DarkExaminer.attributes().build());
        e.put(SPIRIT.get(), SpiritEntity.attributes().build());
    }
}
