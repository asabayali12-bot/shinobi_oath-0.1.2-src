package dev.shinobioath.net;

import dev.shinobioath.client.ClientState;
import dev.shinobioath.skill.SkillService;
import dev.shinobioath.story.Story;
import dev.shinobioath.eye.StormEye;
import dev.shinobioath.mission.MissionService;
import dev.shinobioath.ability.AbilityService;
import dev.shinobioath.spirit.VesselService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Net {
    private static final String V = "6";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("shinobi_oath", "main"), () -> V, V::equals, V::equals);

    public static void init() {
        CHANNEL.messageBuilder(Sync.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode)
                .consumerMainThread((msg, ctx) -> ClientState.accept(msg.tag())).add();
        CHANNEL.messageBuilder(Input.class, 1, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Input::encode).decoder(Input::decode)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer p = ctx.get().getSender();
                    if (p == null || p.isSpectator() || !p.isAlive()) return;
                    if (msg.kind() == 0) AbilityService.use(p, msg.value());
                    else if (msg.kind() == 1) StormEye.use(p, msg.value());
                    else if (msg.kind() == 2) VesselService.key(p, msg.value());
                    else if (msg.kind() == 3) menu(p, msg.value());
                    else if (msg.kind() == 4) SkillService.buy(p, msg.value());
                    else if (msg.kind() == 5) AbilityService.cycle(p, msg.value());
                }).add();
    }

    private static void menu(ServerPlayer p, int value) {
        if (value >= 1 && value <= 4) Story.start(p, value);
        else if (value == 20) MissionService.callMentor(p);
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
