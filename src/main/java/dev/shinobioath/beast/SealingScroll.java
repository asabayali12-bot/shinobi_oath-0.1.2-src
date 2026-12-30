package dev.shinobioath.beast;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Свиток печати: правой кнопкой по ослабевшему хвостатому. */
public class SealingScroll extends Item {
    public SealingScroll(Properties properties) { super(properties); }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof BeastEntity beast)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) BeastService.trySeal(p, beast, p.getItemInHand(hand));
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("§7ПКМ по хвостатому, у которого меньше четверти здоровья"));
    }
}
