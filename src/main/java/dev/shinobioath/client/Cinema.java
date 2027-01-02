package dev.shinobioath.client;

import dev.shinobioath.net.Net;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Кат-сцены сюжета: своя камера, чёрные полосы и субтитры. Shift пропускает. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class Cinema {
    private static ListTag shots;
    private static ArmorStand camera;
    private static CameraType before;
    private static int shot, time;
    private static float yaw;
    private static boolean sneaked;

    public static boolean playing() { return camera != null; }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            camera = null;
            ClientState.scene = null;
            return;
        }
        if (ClientState.scene != null) {
            start(mc, ClientState.scene);
            ClientState.scene = null;
            return;
        }
        if (camera == null) return;
        boolean sneak = mc.options.keyShift.isDown();
        boolean skip = sneak && !sneaked;
        sneaked = sneak;
        if (skip || !mc.player.isAlive() || camera.level() != mc.level) {
            stop(mc);
            return;
        }
        if (++time >= shots.getCompound(shot).getInt("t")) {
            if (++shot >= shots.size()) {
                stop(mc);
                return;
            }
            time = 0;
            place(mc, true);
            return;
        }
        place(mc, false);
    }

    private static void start(Minecraft mc, CompoundTag t) {
        shots = t.getList("shots", Tag.TAG_COMPOUND);
        if (shots.isEmpty()) {
            Net.CHANNEL.sendToServer(new Net.Input(84, 0));
            return;
        }
        if (camera == null) before = mc.options.getCameraType();
        mc.setScreen(null);
        yaw = t.getFloat("yaw");
        shot = 0;
        time = 0;
        sneaked = mc.options.keyShift.isDown();
        camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
        place(mc, true);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
    }

    private static void stop(Minecraft mc) {
        camera = null;
        mc.setCameraEntity(mc.player);
        mc.options.setCameraType(before);
        Net.CHANNEL.sendToServer(new Net.Input(84, 0));
    }

    /** Общий план облетает место, крупный — медленно подъезжает к говорящему. */
    private static void place(Minecraft mc, boolean cut) {
        CompoundTag s = shots.getCompound(shot);
        boolean close = s.getBoolean("close");
        float length = Math.max(1, s.getInt("t"));
        float progress = time / length;
        float size = s.getFloat("size");
        Vec3 focus = new Vec3(s.getDouble("fx"), s.getDouble("fy") + (close ? 1.45 : 1.1) * size, s.getDouble("fz"));
        // камера со стороны игрока: актёры стоят к нему лицом
        double side = shot % 2 == 0 ? 1 : -1;
        double angle = Math.toRadians(yaw + side * (close ? 18 + progress * 10 : 55 - progress * 35));
        double far = close ? (3.6 - progress * 0.6) * size : 8.5 - progress * 2.0;
        double high = close ? 0.25 : 2.4 - progress;
        Vec3 want = focus.add(Math.sin(angle) * far, high, -Math.cos(angle) * far);
        var hit = mc.level.clip(new ClipContext(focus, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.MISS) want = focus.add(hit.getLocation().subtract(focus).scale(0.85));
        Vec3 look = focus.subtract(want);
        float y = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0f;
        float pitch = (float) -(Mth.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)) * Mth.RAD_TO_DEG);
        double eye = want.y - camera.getEyeHeight();
        if (cut) {
            camera.moveTo(want.x, eye, want.z, y, pitch);
            camera.setOldPosAndRot();
            camera.yHeadRot = camera.yHeadRotO = y;
        } else {
            camera.setOldPosAndRot();
            camera.yHeadRotO = camera.yHeadRot;
            camera.setPos(want.x, eye, want.z);
            float turned = camera.getYRot() + Mth.wrapDegrees(y - camera.getYRot());
            camera.setYRot(turned);
            camera.setXRot(pitch);
            camera.yHeadRot = turned;
        }
    }

    @SubscribeEvent
    public static void still(MovementInputUpdateEvent e) {
        if (camera == null) return;
        var input = e.getInput();
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = input.shiftKeyDown = false;
    }

    /** Весь игровой интерфейс, включая крупные заголовки, на время сцены убирается. */
    @SubscribeEvent
    public static void gui(RenderGuiOverlayEvent.Pre e) {
        if (camera != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        if (camera != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void clicks(InputEvent.InteractionKeyMappingTriggered e) {
        if (camera != null) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
    }

    /** Полосы и субтитры поверх всего интерфейса. */
    @SubscribeEvent
    public static void overlay(RenderGuiEvent.Post e) {
        if (camera == null) return;
        GuiGraphics g = e.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int width = g.guiWidth(), height = g.guiHeight(), bar = height / 7;
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        g.fill(0, 0, width, bar, 0xFF000000);
        g.fill(0, height - bar - 14, width, height, 0xFF000000);
        CompoundTag s = shots.getCompound(shot);
        g.drawCenteredString(font, s.getString("who"), width / 2, height - bar - 10, 0xFFD966);
        int row = height - bar + 2;
        for (FormattedCharSequence line : font.split(Component.literal(s.getString("text")), Math.min(width - 20, 360))) {
            g.drawCenteredString(font, line, width / 2, row, 0xFFFFFF);
            row += 11;
        }
        g.drawString(font, "Shift — пропустить", width - font.width("Shift — пропустить") - 6, 6, 0x777777);
        g.pose().popPose();
    }
}
