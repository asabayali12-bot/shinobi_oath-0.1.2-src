package dev.shinobioath.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.shinobioath.Oath;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.StormEye;
import dev.shinobioath.spirit.Spirit;
import dev.shinobioath.spirit.SpiritEntity;
import dev.shinobioath.spirit.VesselService;
import dev.shinobioath.story.Story;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class OathCommand {
    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("oath")
                .then(Commands.literal("story").then(number("chapter", 1, 4, Story::start)))
                .then(Commands.literal("eye").requires(s -> s.hasPermission(2)).then(number("stage", 0, 5, StormEye::setStage)))
                .then(Commands.literal("seal").requires(s -> s.hasPermission(2))
                        .then(number("spirit", 1, 9, (p, n) -> VesselService.seal(p, Spirit.byRank(n)))))
                .then(Commands.literal("cloak").then(number("level", 0, 4, VesselService::setCloak)))
                .then(action("burst", VesselService::burst))
                .then(action("shield", StormEye::toggleShield))
                .then(Commands.literal("element")
                        .then(action("fire", p -> element(p, "fire")))
                        .then(action("wind", p -> element(p, "wind"))))
                .then(Commands.literal("summon").requires(s -> s.hasPermission(2))
                        .then(action("warden", p -> Oath.WARDEN.get().spawn(p.serverLevel(), p.blockPosition().above(), MobSpawnType.COMMAND)))
                        .then(Commands.literal("spirit").then(number("rank", 1, 9, (p, n) -> {
                            SpiritEntity e = Oath.SPIRIT.get().spawn(p.serverLevel(), p.blockPosition().above(), MobSpawnType.COMMAND);
                            if (e != null) e.setKind(Spirit.byRank(n));
                        })))));
    }

    /** Стихия выбирается один раз; сменить её потом может только оператор. */
    public static void element(ServerPlayer p, String element) {
        PlayerData d = PlayerData.get(p);
        if (d.elementChosen && !p.hasPermissions(2)) {
            p.sendSystemMessage(Component.literal("Стихия уже выбрана"));
            return;
        }
        d.element = element;
        d.elementChosen = true;
        d.save(p);
        p.sendSystemMessage(Component.literal("Стихия: " + (element.equals("fire") ? "огонь" : "ветер")));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> action(String name, Consumer<ServerPlayer> a) {
        return Commands.literal(name).executes(c -> run(c, a));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> number(String name, int min, int max, BiConsumer<ServerPlayer, Integer> a) {
        return Commands.argument(name, IntegerArgumentType.integer(min, max))
                .executes(c -> run(c, p -> a.accept(p, IntegerArgumentType.getInteger(c, name))));
    }

    private static int run(CommandContext<CommandSourceStack> c, Consumer<ServerPlayer> a) throws CommandSyntaxException {
        a.accept(c.getSource().getPlayerOrException());
        return 1;
    }
}
