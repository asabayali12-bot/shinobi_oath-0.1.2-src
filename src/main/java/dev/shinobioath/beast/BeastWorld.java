package dev.shinobioath.beast;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Кто в этом мире носит какого зверя: у каждого зверя только один джинчурики. */
public class BeastWorld extends SavedData {
    private final UUID[] holders = new UUID[BeastKind.values().length];

    public static BeastWorld get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(BeastWorld::load, BeastWorld::new, "shinobi_oath_beasts");
    }

    private static BeastWorld load(CompoundTag tag) {
        BeastWorld world = new BeastWorld();
        for (int i = 0; i < world.holders.length; i++) if (tag.hasUUID("b" + i)) world.holders[i] = tag.getUUID("b" + i);
        return world;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        for (int i = 0; i < holders.length; i++) if (holders[i] != null) tag.putUUID("b" + i, holders[i]);
        return tag;
    }

    public UUID holder(BeastKind kind) { return holders[kind.ordinal()]; }

    public void set(BeastKind kind, UUID holder) {
        holders[kind.ordinal()] = holder;
        setDirty();
    }
}
