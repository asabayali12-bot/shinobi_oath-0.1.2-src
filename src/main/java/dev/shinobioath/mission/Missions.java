package dev.shinobioath.mission;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.*;

/** Миссии читаются из data/shinobi_oath/missions/*.json в порядке имён файлов. */
public class Missions extends SimpleJsonResourceReloadListener {
    private static List<Mission> all = List.of();

    public Missions() { super(new Gson(), "missions"); }

    public static List<Mission> all() { return all; }

    public record Objective(String type, String target, int count, String name, String text, boolean night, int distance) {}

    public record Mission(String id, String title, boolean together, List<String> start, List<String> end,
                          List<Objective> objectives, int xp, int jp) {}

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<Mission> list = new ArrayList<>();
        new TreeMap<>(files).forEach((id, json) -> {
            JsonObject m = json.getAsJsonObject();
            List<Objective> objectives = new ArrayList<>();
            for (JsonElement el : m.getAsJsonArray("objectives")) {
                JsonObject o = el.getAsJsonObject();
                String type = GsonHelper.getAsString(o, "type");
                String target = GsonHelper.getAsString(o, "kill".equals(type) ? "entity" : "item", "");
                objectives.add(new Objective(type, target, GsonHelper.getAsInt(o, "count", 1), GsonHelper.getAsString(o, "name", ""),
                        GsonHelper.getAsString(o, "text"), GsonHelper.getAsBoolean(o, "night", false), GsonHelper.getAsInt(o, "distance", 0)));
            }
            list.add(new Mission(id.getPath(), GsonHelper.getAsString(m, "title"), GsonHelper.getAsBoolean(m, "together", false),
                    lines(m, "start"), lines(m, "end"), List.copyOf(objectives), GsonHelper.getAsInt(m, "xp", 0), GsonHelper.getAsInt(m, "jp", 0)));
        });
        all = List.copyOf(list);
    }

    private static List<String> lines(JsonObject m, String key) {
        List<String> out = new ArrayList<>();
        m.getAsJsonArray(key).forEach(e -> out.add(e.getAsString()));
        return out;
    }
}
