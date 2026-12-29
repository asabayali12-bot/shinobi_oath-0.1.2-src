package dev.shinobioath.skill;

import dev.shinobioath.data.PlayerData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Свиток судьбы: один раз выдаёт случайные клан и стихию. */
public class FateScroll extends Item {
    public FateScroll(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            // в творческом режиме свиток можно использовать повторно
            if (Clan.byId(PlayerData.get(p).clan) != null && !p.isCreative()) {
                p.sendSystemMessage(Component.literal("Ваша судьба уже определена"));
                return InteractionResultHolder.fail(stack);
            }
            SkillService.roll(p);
            level.playSound(null, p.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0f, 1.0f);
            if (!p.isCreative()) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
