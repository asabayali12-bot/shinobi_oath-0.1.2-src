package dev.shinobioath.rank;

import dev.shinobioath.war.Faction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.UUID;

/** Кто возглавляет деревни этого мира, что у них в казне и что построено. */
public class KageData extends SavedData {
    public static final class Seat {
        public UUID holder;
        public String name = "";
        public int treasury;
        /** Уровни улучшений в порядке KageService.Upgrade. */
        public final int[] upgrades = new int[3];
        /** Когда Каге последний раз был в игре (мс реального времени). */
        public long seen;
    }

    public final Seat[] seats = new Seat[Faction.VILLAGES];

    public KageData() {
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
    }

    public static KageData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(KageData::load, KageData::new, "shinobi_oath_kage");
    }

    public static KageData load(CompoundTag t) {
        KageData data = new KageData();
        for (int i = 0; i < data.seats.length; i++) {
            CompoundTag x = t.getCompound("v" + i);
            Seat seat = data.seats[i];
            seat.holder = x.hasUUID("holder") ? x.getUUID("holder") : null;
            seat.name = x.getString("name");
            seat.treasury = x.getInt("treasury");
            int[] saved = x.getIntArray("upgrades");
            System.arraycopy(saved, 0, seat.upgrades, 0, Math.min(saved.length, seat.upgrades.length));
            seat.seen = x.getLong("seen");
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        for (int i = 0; i < seats.length; i++) {
            Seat seat = seats[i];
            CompoundTag x = new CompoundTag();
            if (seat.holder != null) x.putUUID("holder", seat.holder);
            x.putString("name", seat.name);
            x.putInt("treasury", seat.treasury);
            x.putIntArray("upgrades", seat.upgrades.clone());
            x.putLong("seen", seat.seen);
            t.put("v" + i, x);
        }
        return t;
    }
}
