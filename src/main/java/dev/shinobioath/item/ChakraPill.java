package dev.shinobioath.item;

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

public class ChakraPill extends Item {
    public ChakraPill(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer p) {
            PlayerData d = PlayerData.get(p);
            if (d.chakra >= d.maxChakra()) return InteractionResultHolder.fail(stack);
            d.chakra = Math.min(d.maxChakra(), d.chakra + 50);
            d.save(p);
            p.getCooldowns().addCooldown(this, 200);
            level.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.8f, 1.2f);
            p.displayClientMessage(Component.literal("+50 чакры"), true);
            if (!p.getAbilities().instabuild) stack.shrink(1);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
