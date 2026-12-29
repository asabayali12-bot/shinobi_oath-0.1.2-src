package dev.shinobioath.story;

import dev.shinobioath.Oath;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.boss.MireWarden;
import dev.shinobioath.data.PlayerData;
import dev.shinobioath.eye.StormEye;
import dev.shinobioath.spirit.Spirit;
import dev.shinobioath.spirit.SpiritEntity;
import dev.shinobioath.spirit.VesselService;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Vindicator;

public final class Story {
    private static final String TRIAL = "shinobi_oath_trial";
    private static final String[] TITLES = {"Туман над топями", "Испытание учеников", "Раскол дозора", "Война духов"};

    public static void start(ServerPlayer p, int chapter) {
        PlayerData d = PlayerData.get(p);
        if (chapter > 1 && (d.completed & 1 << chapter - 2) == 0) {
            p.sendSystemMessage(Component.literal("Сначала пройдите предыдущую главу"));
            return;
        }
        if (p.serverLevel().getDifficulty() == Difficulty.PEACEFUL) {
            p.sendSystemMessage(Component.literal("На мирной сложности противники не появляются"));
            return;
        }
        if (d.chapter != chapter) d.trial = 0;
        d.chapter = chapter;
        d.save(p);
        title(p, "Глава " + chapter + ": " + TITLES[chapter - 1]);
        summon(p, chapter, d.trial);
    }

    /** Противники главы: появляются, только если поблизости их ещё нет. */
    private static void summon(ServerPlayer p, int chapter, int done) {
        var level = p.serverLevel();
        var area = p.getBoundingBox().inflate(64.0);
        var at = p.blockPosition().above();
        if (chapter == 1) {
            if (level.getEntitiesOfClass(MireWarden.class, area).isEmpty()) Oath.WARDEN.get().spawn(level, at, MobSpawnType.EVENT);
        } else if (chapter == 2) {
            int alive = level.getEntitiesOfClass(Vindicator.class, area, v -> v.getPersistentData().getBoolean(TRIAL)).size();
            for (int i = alive + done; i < 3; i++) {
                Vindicator rival = EntityType.VINDICATOR.spawn(level, at, MobSpawnType.EVENT);
                if (rival == null) continue;
                rival.getPersistentData().putBoolean(TRIAL, true);
                rival.setCustomName(Component.literal("Ученик-соперник"));
                rival.setPersistenceRequired();
                rival.setTarget(p);
            }
        } else {
            int rank = chapter == 4 ? 9 : 1;
            if (level.getEntitiesOfClass(SpiritEntity.class, area, s -> chapter == 3 || s.kind().rank() == 9).isEmpty()) {
                SpiritEntity spirit = Oath.SPIRIT.get().spawn(level, at, MobSpawnType.EVENT);
                if (spirit != null) spirit.setKind(Spirit.byRank(rank));
            }
        }
    }

    public static void onDeath(LivingEntity dead, DamageSource source) {
        // getKillCredit учитывает убийства огнём и иссушением
        LivingEntity killer = Companion.credit(source.getEntity()) instanceof LivingEntity l ? l : dead.getKillCredit();
        if (!(killer instanceof ServerPlayer p) || dead == p) return;
        if (dead instanceof ServerPlayer) {
            StormEye.addXp(p, 3);
            PlayerData d = PlayerData.get(p);
            ++d.duelWins;
            d.save(p);
            trialWin(p);
        } else if (dead.getPersistentData().getBoolean(TRIAL)) {
            StormEye.addXp(p, 1);
            trialWin(p);
        } else if (dead instanceof MireWarden) {
            StormEye.addXp(p, 10);
            if (PlayerData.get(p).chapter == 1) complete(p, 1);
        } else if (dead instanceof SpiritEntity spirit) {
            StormEye.addXp(p, 15);
            if (PlayerData.get(p).spirit == 0) {
                VesselService.seal(p, spirit.kind());
                p.sendSystemMessage(Component.literal("Дух запечатан: " + spirit.kind().title));
            }
            int chapter = PlayerData.get(p).chapter;
            if (chapter == 3) complete(p, 3);
            else if (chapter == 4 && spirit.kind().rank() == 9) complete(p, 4);
        }
    }

    private static void trialWin(ServerPlayer p) {
        PlayerData d = PlayerData.get(p);
        if (d.chapter != 2) return;
        d.trial++;
        d.save(p);
        if (d.trial >= 3) complete(p, 2);
        else p.displayClientMessage(Component.literal("Побед в испытании: " + d.trial + "/3"), true);
    }

    private static void complete(ServerPlayer p, int chapter) {
        PlayerData d = PlayerData.get(p);
        boolean first = (d.completed & 1 << chapter - 1) == 0;
        d.completed |= 1 << chapter - 1;
        d.chapter = 0;
        if (first) d.jp += 100 * chapter;
        d.save(p);
        title(p, first ? "Глава пройдена: +" + 100 * chapter + " JP" : "Глава пройдена повторно");
    }

    private static void title(ServerPlayer p, String text) {
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text)));
    }
}
