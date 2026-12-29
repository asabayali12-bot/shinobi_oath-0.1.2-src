package dev.shinobioath.village;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Где стоит деревня этого мира. */
public class VillageData extends SavedData {
    private BlockPos center;

    public static VillageData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(VillageData::load, VillageData::new, "shinobi_oath_village");
    }

    private static VillageData load(CompoundTag tag) {
        VillageData data = new VillageData();
        if (tag.contains("center")) data.center = BlockPos.of(tag.getLong("center"));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (center != null) tag.putLong("center", center.asLong());
        return tag;
    }

    public BlockPos center() { return center; }

    public void setCenter(BlockPos pos) {
        center = pos;
        setDirty();
    }
}
