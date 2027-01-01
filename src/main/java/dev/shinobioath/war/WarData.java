package dev.shinobioath.war;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/** Отношения деревень, аванпосты и ход большой войны этого мира. */
public class WarData extends SavedData {
    public static final int ALLY = 1, NEUTRAL = 0, WAR = -1, STORY_DONE = 5;

    /** Захватываемый пост. y = -1, пока место ещё не обустроено. */
    public static final class Post {
        public int x, y = -1, z, owner = Faction.ROGUES;
        public String name = "";

        public boolean built() { return y >= 0; }
    }

    private final int[] relations = new int[Faction.VILLAGES * Faction.VILLAGES];
    public final List<Post> posts = new ArrayList<>();
    /** Этап большой войны: 0 не начата, 1–4 идёт, 5 выиграна. */
    public int story;
    public long nextConflict;
    public boolean conflicts = true;

    public static WarData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WarData::load, WarData::new, "shinobi_oath_war");
    }

    public static WarData load(CompoundTag t) {
        WarData data = new WarData();
        int[] saved = t.getIntArray("relations");
        System.arraycopy(saved, 0, data.relations, 0, Math.min(saved.length, data.relations.length));
        ListTag list = t.getList("posts", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag p = list.getCompound(i);
            Post post = new Post();
            post.x = p.getInt("x");
            post.y = p.getInt("y");
            post.z = p.getInt("z");
            post.owner = p.getInt("owner");
            post.name = p.getString("name");
            data.posts.add(post);
        }
        data.story = t.getInt("story");
        data.nextConflict = t.getLong("next");
        data.conflicts = !t.getBoolean("quiet");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putIntArray("relations", relations.clone());
        ListTag list = new ListTag();
        for (Post post : posts) {
            CompoundTag p = new CompoundTag();
            p.putInt("x", post.x);
            p.putInt("y", post.y);
            p.putInt("z", post.z);
            p.putInt("owner", post.owner);
            p.putString("name", post.name);
            list.add(p);
        }
        t.put("posts", list);
        t.putInt("story", story);
        t.putLong("next", nextConflict);
        t.putBoolean("quiet", !conflicts);
        return t;
    }

    /** Отношения двух сторон; своя деревня всегда союзник, отступники всегда враги. */
    public int relation(int a, int b) {
        if (a == b) return ALLY;
        if (!Faction.village(a) || !Faction.village(b)) return WAR;
        return relations[a * Faction.VILLAGES + b];
    }

    public void setRelation(int a, int b, int value) {
        if (a == b || !Faction.village(a) || !Faction.village(b)) return;
        relations[a * Faction.VILLAGES + b] = value;
        relations[b * Faction.VILLAGES + a] = value;
        setDirty();
    }
}
