package dev.shinobioath.combat;

import dev.shinobioath.Oath;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Ставит декорацию на блок, лицом к игроку. */
public class PropItem extends Item {
    private final PropEntity.Kind kind;

    public PropItem(PropEntity.Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        if (level.isClientSide) return InteractionResult.SUCCESS;
        BlockPos at = context.getClickedPos().relative(context.getClickedFace());
        PropEntity prop = Oath.PROP.get().create(level);
        if (prop == null) return InteractionResult.FAIL;
        prop.setKind(kind);
        float yaw = context.getPlayer() == null ? 0 : context.getPlayer().getYRot() + 180.0f;
        prop.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, yaw, 0);
        prop.yBodyRot = yaw;
        prop.yHeadRot = yaw;
        if (!level.noCollision(prop)) return InteractionResult.FAIL;
        level.addFreshEntity(prop);
        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
