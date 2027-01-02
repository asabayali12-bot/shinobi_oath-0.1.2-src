package dev.shinobioath.net;

import dev.shinobioath.client.ClientState;
import dev.shinobioath.combat.CombatService;
import dev.shinobioath.character.CharacterService;
import dev.shinobioath.raid.RaidService;
import dev.shinobioath.quest.ChallengeService;
import dev.shinobioath.quest.QuestPanel;
import dev.shinobioath.quest.QuestService;
import dev.shinobioath.war.WarService;
import dev.shinobioath.rank.ContractService;
import dev.shinobioath.rank.ExamService;
import dev.shinobioath.rank.KageService;
import dev.shinobioath.rank.TrainingService;
import dev.shinobioath.data.PlayerData;
import java.util.UUID;
import dev.shinobioath.skill.SkillService;
import dev.shinobioath.story.Story;
import dev.shinobioath.companion.CompanionService;
import dev.shinobioath.village.VillageService;
import dev.shinobioath.mission.MissionService;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.ability.ChakraService;
import dev.shinobioath.jutsu.TechniqueService;
import dev.shinobioath.eye.Doujutsu;
import dev.shinobioath.form.TransformService;
import dev.shinobioath.pact.Creature;
import dev.shinobioath.pact.PactService;
import dev.shinobioath.beast.BeastService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
    private static final String V = "21";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("shinobi_oath", "main"), () -> V, V::equals, V::equals);

    /** Номера анимаций от этого значения — позы техник библиотеки. */
    public static final int JUTSU_ANIMATION = 16;
    /** Приёмы ближнего боя и сигнал «закончить позу». */
    public static final int COMBAT_ANIMATION = 200, COMBAT_STOP = 199;

    public static void init() {
        CHANNEL.messageBuilder(Sync.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode)
                .consumerMainThread((msg, ctx) -> ClientState.accept(msg.tag())).add();
        CHANNEL.messageBuilder(Anim.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Anim::encode).decoder(Anim::decode)
                .consumerMainThread((msg, ctx) -> ClientState.animate(msg.entity(), msg.animation())).add();
        CHANNEL.messageBuilder(Look.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Look::encode).decoder(Look::decode)
                .consumerMainThread((msg, ctx) -> ClientState.look(msg.player(), msg.tag())).add();
        CHANNEL.messageBuilder(Create.class, 4, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Create::encode).decoder(Create::decode)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p != null && p.isAlive() && !p.isSpectator() && msg.tag() != null) CharacterService.create(p, msg.tag());
                }).add();
        CHANNEL.messageBuilder(Combat.class, 5, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Combat::encode).decoder(Combat::decode)
                .consumerMainThread((msg, ctx) -> ClientState.combat(msg.tag())).add();
        CHANNEL.messageBuilder(Panel.class, 6, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Panel::encode).decoder(Panel::decode)
                .consumerMainThread((msg, ctx) -> ClientState.panel(msg.tag())).add();
        CHANNEL.messageBuilder(Input.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Input::encode).decoder(Input::decode)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p == null || p.isSpectator() || !p.isAlive()) return;
                    if (msg.kind() == 0) AbilityService.use(p, msg.value());
                    else if (msg.kind() == 3) menu(p, msg.value());
                    else if (msg.kind() == 4) SkillService.buy(p, msg.value());
                    else if (msg.kind() == 5) AbilityService.assign(p, msg.value() / 16, msg.value() % 16);
                    else if (msg.kind() == 6) AbilityService.clear(p, msg.value());
                    else if (msg.kind() == 15) BeastService.hunt(p, msg.value());
                    else if (msg.kind() == 16) BeastService.buyScroll(p);
                    else if (msg.kind() == 17) BeastService.key(p);
                    else if (msg.kind() == 18) {
                        if (msg.value() == 0) BeastService.talk(p);
                        else if (msg.value() == 1) BeastService.demand(p);
                        else if (msg.value() == 2) BeastService.release(p);
                        else BeastService.shape(p);
                    }
                    else if (msg.kind() >= CombatService.LOCK && msg.kind() <= CombatService.ULTIMATE) CombatService.input(p, msg.kind(), msg.value());
                    else if (msg.kind() == 40) RaidService.create(p, msg.value(), false);
                    else if (msg.kind() == 41) RaidService.join(p, msg.value());
                    else if (msg.kind() == 42) RaidService.start(p);
                    else if (msg.kind() == 43) RaidService.leave(p);
                    else if (msg.kind() == 44) RaidService.create(p, msg.value(), true);
                    else if (msg.kind() == 45) RaidService.panel(p);
                    else if (msg.kind() == 50) WarService.panel(p);
                    else if (msg.kind() == 51) WarService.ally(p, msg.value());
                    else if (msg.kind() == 52) WarService.declare(p, msg.value());
                    else if (msg.kind() == 53) WarService.peace(p, msg.value());
                    else if (msg.kind() == 54) WarService.take(p, msg.value());
                    else if (msg.kind() == 55) WarService.abandon(p);
                    else if (msg.kind() == 56) WarService.story(p);
                    else if (msg.kind() == 57) WarService.toggle(p);
                    else if (msg.kind() == 58) WarService.call(p, true);
                    else if (msg.kind() == 59) WarService.call(p, false);
                    else if (msg.kind() >= 60 && msg.kind() < 80) ranks(p, msg.kind(), msg.value());
                    else if (msg.kind() >= 80 && msg.kind() < 100) quests(p, msg.kind(), msg.value());
                    else if (msg.kind() == 19) PactService.sign(p, msg.value());
                    else if (msg.kind() == 20) { if (Creature.index(msg.value()) != null) PactService.key(p, Creature.index(msg.value())); }
                    else if (msg.kind() == 21) PactService.upgrade(p, msg.value());
                    else if (msg.kind() == 22) PactService.task(p, msg.value());
                    else if (msg.kind() == 12) TransformService.toggle(p);
                    else if (msg.kind() == 13) TransformService.unlock(p, msg.value());
                    else if (msg.kind() == 14) TransformService.select(p, msg.value());
                    else if (msg.kind() == 9) Doujutsu.improve(p, msg.value());
                    else if (msg.kind() == 10) Doujutsu.select(p, msg.value());
                    else if (msg.kind() == 11) Doujutsu.toggle(p);
                    else if (msg.kind() == 8) TechniqueService.upgrade(p, msg.value());
                    else if (msg.kind() == 7) ChakraService.concentrate(p, msg.value() == 1);
                }).add();
    }

    /** Меню ранга (60–69) и кабинет Каге (70–79). */
    private static void ranks(ServerPlayer p, int kind, int value) {
        switch (kind) {
            case 61 -> TrainingService.start(p, value);
            case 62 -> ContractService.take(p, value);
            case 63 -> ContractService.abandon(p);
            case 64 -> ExamService.start(p, true);
            case 65 -> ExamService.start(p, false);
            case 66 -> ExamService.answer(p, value);
            case 67 -> {
                ExamService.cancel(p);
                TrainingService.stop(p);
            }
            case 71 -> KageService.claim(p);
            case 72 -> KageService.resign(p);
            case 73 -> KageService.upgrade(p, value);
            case 74 -> KageService.reward(p);
            case 75 -> KageService.transfer(p, value);
            case 76 -> KageService.donate(p);
            default -> {}
        }
        if (kind >= 70) KageService.panel(p);
        else if (kind != 66) ExamService.panel(p);
    }

    /** Меню заданий, разговоры и кат-сцены (80–99). */
    private static void quests(ServerPlayer p, int kind, int value) {
        switch (kind) {
            case 81 -> QuestService.startSaga(p);
            case 82 -> QuestService.answer(p, value);
            case 83 -> {
                if (value >= 0 && value < QuestService.Track.values().length) QuestService.talkAgain(p, QuestService.Track.values()[value]);
            }
            case 84 -> QuestService.sceneDone(p);
            case 85 -> QuestService.takeDaily(p, value);
            case 86 -> QuestService.takeBoard(p, value);
            case 87 -> QuestService.takeCriminal(p, value);
            case 88 -> QuestService.abandon(p, value);
            case 89 -> QuestService.call(p, value);
            case 90 -> QuestService.takeDefense(p);
            case 91 -> QuestService.acceptRandom(p);
            case 92 -> ChallengeService.startTrials(p);
            case 93 -> ChallengeService.join(p);
            case 94 -> ChallengeService.leave(p);
            case 95 -> QuestService.handIn(p, QuestService.Track.JOB);
            case 96 -> QuestService.reroll(p);
            case 97 -> QuestService.dismiss(p);
            default -> {}
        }
        // разговор и кат-сцена меню не обновляют
        if (kind != 82 && kind != 84 && kind != 97) QuestPanel.send(p);
    }

    private static void menu(ServerPlayer p, int value) {
        if (value >= 1 && value <= 4) Story.start(p, value);
        else if (value == 20) MissionService.callMentor(p);
        else if (value == 21) VillageService.requestBuild(p);
        else if (value == 22) CompanionService.toggle(p);
    }

    private static Look lookOf(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        CompoundTag t = new CompoundTag();
        t.putBoolean("created", d.created);
        t.putString("name", d.name);
        t.putInt("village", d.village);
        t.putInt("hair", d.hair);
        t.putInt("hairColor", d.hairColor);
        t.putInt("form", TransformService.active(p) == null ? -1 : TransformService.active(p).ordinal());
        t.putInt("gate", TransformService.gate(p));
        t.putInt("vessel", BeastService.cloaked(p) ? d.beast : -1);
        t.putBoolean("shape", BeastService.shaped(p));
        t.putInt("eye", Doujutsu.active(p.getUUID()) ? d.dojutsu : -1);
        return new Look(p.getUUID(), t);
    }

    /** Внешность игрока всем, кто его видит. */
    public static void look(ServerPlayer p) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), lookOf(p));
    }

    public static void lookTo(ServerPlayer viewer, ServerPlayer seen) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), lookOf(seen));
    }

    public record Look(UUID player, CompoundTag tag) {
        void encode(FriendlyByteBuf b) {
            b.writeUUID(player);
            b.writeNbt(tag);
        }
        static Look decode(FriendlyByteBuf b) { return new Look(b.readUUID(), b.readNbt()); }
    }

    public record Create(CompoundTag tag) {
        void encode(FriendlyByteBuf b) { b.writeNbt(tag); }
        static Create decode(FriendlyByteBuf b) { return new Create(b.readNbt()); }
    }

    public static void animate(ServerPlayer p, int animation) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p), new Anim(p.getId(), animation));
    }

    public record Anim(int entity, int animation) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(entity);
            b.writeVarInt(animation);
        }
        static Anim decode(FriendlyByteBuf b) { return new Anim(b.readVarInt(), b.readVarInt()); }
    }

    public static void combat(ServerPlayer p, CompoundTag tag) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Combat(tag));
    }

    public record Combat(CompoundTag tag) {
        void encode(FriendlyByteBuf b) { b.writeNbt(tag); }
        static Combat decode(FriendlyByteBuf b) { return new Combat(b.readNbt()); }
    }

    public static void panel(ServerPlayer p, CompoundTag tag) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Panel(tag));
    }

    public record Panel(CompoundTag tag) {
        void encode(FriendlyByteBuf b) { b.writeNbt(tag); }
        static Panel decode(FriendlyByteBuf b) { return new Panel(b.readNbt()); }
    }

    public static void sync(ServerPlayer p, CompoundTag tag) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Sync(tag));
    }

    public record Sync(CompoundTag tag) {
        void encode(FriendlyByteBuf b) { b.writeNbt(tag); }
        static Sync decode(FriendlyByteBuf b) { return new Sync(b.readNbt()); }
    }

    public record Input(int kind, int value) {
        void encode(FriendlyByteBuf b) {
            b.writeVarInt(kind);
            b.writeVarInt(value);
        }
        static Input decode(FriendlyByteBuf b) { return new Input(b.readVarInt(), b.readVarInt()); }
    }
}
