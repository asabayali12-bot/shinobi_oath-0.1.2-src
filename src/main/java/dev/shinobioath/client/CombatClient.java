package dev.shinobioath.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.shinobioath.combat.CombatService;
import dev.shinobioath.combat.Move;
import dev.shinobioath.combat.PropEntity;
import dev.shinobioath.companion.Companion;
import dev.shinobioath.mission.Mentor;
import dev.shinobioath.mission.Scholar;
import dev.shinobioath.net.Net;
import dev.shinobioath.summon.Ally;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Боевая стойка: управление, захват цели, плавная камера и кинематографичные ракурсы. */
@Mod.EventBusSubscriber(modid = "shinobi_oath", value = Dist.CLIENT)
public final class CombatClient {
    public static final KeyMapping STANCE = key("stance", 75), GUARD = key("guard", 342);
    public static boolean stance;
    public static int lockId = -1;

    private static CameraType before = CameraType.FIRST_PERSON;
    private static boolean guarding, attackHeld, useHeld, explained;
    private static float shake, fovKick, roll;
    private static long lastFrame;

    // кинематографичный ракурс
    private static ArmorStand camera;
    private static int cineType, cineTime, cineLength;
    private static CameraType cineBefore;
    private static float cineYaw, cameraYaw;

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.shinobi_oath." + name, InputConstants.Type.KEYSYM, code, "category.shinobi_oath");
    }

    private static void send(int kind, int value) { Net.CHANNEL.sendToServer(new Net.Input(kind, value)); }

    public static void toggle(Minecraft mc) {
        stance = !stance;
        if (stance) {
            before = mc.options.getCameraType();
            if (before.isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (!explained) {
                explained = true;
                mc.player.displayClientMessage(Component.literal("§eБоевая стойка: §fЛКМ / ПКМ — удары, "
                        + GUARD.getTranslatedKeyMessage().getString() + " — блок, " + mc.options.keySwapOffhand.getTranslatedKeyMessage().getString()
                        + " — уклон, колесо мыши (нажать) — захват цели, присед + ПКМ — ультимейт. Все приёмы: меню M."), false);
            }
        } else {
            mc.options.setCameraType(before);
            setLock(-1);
            if (guarding) {
                guarding = false;
                send(CombatService.GUARD, 0);
            }
        }
    }

    private static void setLock(int id) {
        if (lockId == id) return;
        lockId = id;
        send(CombatService.LOCK, id);
    }

    public static boolean hostile(Entity e) {
        if (!(e instanceof LivingEntity living) || !living.isAlive() || e == Minecraft.getInstance().player) return false;
        // бойцы своей деревни — не цель
        if (e instanceof dev.shinobioath.war.WarNinja soldier && soldier.faction() == ClientState.data.village) return false;
        return !(e instanceof Ally || e instanceof Companion || e instanceof Mentor || e instanceof Scholar || e instanceof AbstractVillager
                || e instanceof ArmorStand || e instanceof TamableAnimal t && t.isTame());
    }

    private static void toggleLock(Minecraft mc) {
        if (lockId >= 0) {
            setLock(-1);
            return;
        }
        Vec3 eye = mc.player.getEyePosition(), look = mc.player.getLookAngle();
        Entity found = null;
        double best = Math.cos(Math.toRadians(40));
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!hostile(e) || e.distanceTo(mc.player) > 28 || !mc.player.hasLineOfSight(e)) continue;
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye).normalize();
            // манекены и декорации захватываются, только если нет живого противника
            double score = to.dot(look) - (e instanceof PropEntity ? 0.05 : 0);
            if (score > best) {
                best = score;
                found = e;
            }
        }
        if (found != null) setLock(found.getId());
    }

    private static void dodge(Minecraft mc) {
        var input = mc.player.input;
        int direction = input.forwardImpulse > 0.1f ? 0 : input.forwardImpulse < -0.1f ? 1 : input.leftImpulse > 0.1f ? 2 : input.leftImpulse < -0.1f ? 3 : 1;
        send(CombatService.DODGE, direction);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            stance = false;
            lockId = -1;
            camera = null;
            return;
        }
        if (e.phase == TickEvent.Phase.START) {
            // до того, как игра сама разберёт эти клавиши
            if (stance && mc.screen == null) {
                while (mc.options.keySwapOffhand.consumeClick()) dodge(mc);
                while (mc.options.keyPickItem.consumeClick()) toggleLock(mc);
            }
            return;
        }
        while (STANCE.consumeClick()) toggle(mc);
        if (!mc.options.keyAttack.isDown()) attackHeld = false;
        if (!mc.options.keyUse.isDown()) useHeld = false;
        boolean want = stance && mc.screen == null && GUARD.isDown();
        if (want != guarding) {
            guarding = want;
            send(CombatService.GUARD, want ? 1 : 0);
        }
        if (lockId >= 0) {
            Entity target = mc.level.getEntity(lockId);
            if (target == null || !hostile(target) || target.distanceTo(mc.player) > 32) setLock(-1);
        }
        if (ClientState.counter > 0) ClientState.counter--;
        if (ClientState.shake > 0) {
            shake = Math.max(shake, ClientState.shake);
            ClientState.shake = 0;
        }
        shake *= 0.78f;
        fovKick *= 0.82f;
        roll *= 0.8f;
        Integer move = ClientState.fresh.remove(mc.player.getId());
        if (move != null) moved(Move.values()[move]);
        ClientState.fresh.clear();
        cinematic(mc);
    }

    /** Новый приём своего игрока: лёгкие толчки камеры. */
    private static void moved(Move move) {
        if (move == Move.DASH) fovKick = 14;
        if (move == Move.DODGE_LEFT) roll = -5;
        if (move == Move.DODGE_RIGHT) roll = 5;
        if (move == Move.DODGE_BACK) fovKick = -6;
    }

    @SubscribeEvent
    public static void click(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (!stance || mc.player == null || mc.screen != null || mc.player.isSpectator()) return;
        if (camera != null) {
            e.setSwingHand(false);
            e.setCanceled(true);
            return;
        }
        HitResult hit = mc.hitResult;
        boolean block = hit != null && hit.getType() == HitResult.Type.BLOCK;
        if (e.isAttack()) {
            // без захвата цели блоки копаются как обычно
            if (lockId < 0 && block) return;
            e.setSwingHand(false);
            e.setCanceled(true);
            if (!block || !attackHeld) send(CombatService.LIGHT, 0);
            attackHeld = true;
        } else if (e.isUseItem()) {
            // двери, сундуки, разговоры и обычные предметы работают как прежде
            if (lockId < 0 && block) return;
            if (hit instanceof EntityHitResult entity && !hostile(entity.getEntity())) return;
            if (usable(mc.player.getMainHandItem()) || usable(mc.player.getOffhandItem())) return;
            e.setSwingHand(false);
            e.setCanceled(true);
            if (e.getHand() != InteractionHand.MAIN_HAND) return;
            if (!useHeld) send(mc.player.isShiftKeyDown() ? CombatService.ULTIMATE : CombatService.HEAVY, 0);
            useHeld = true;
        }
    }

    private static boolean usable(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var item = stack.getItem();
        return stack.getUseAnimation() != UseAnim.NONE || item instanceof dev.shinobioath.item.ShurikenItem
                || item instanceof dev.shinobioath.item.ChakraPill || item instanceof dev.shinobioath.skill.FateScroll
                || item instanceof dev.shinobioath.beast.SealingScroll
                // приём реликвии в стойке — с Shift, пока ультимейт не готов
                || item instanceof dev.shinobioath.raid.RelicItem && Minecraft.getInstance().player.isShiftKeyDown()
                        && ClientState.gauge < CombatService.GAUGE_FULL;
    }

    // ---------- камера ----------

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - lastFrame) / 1.0e9f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (lockId < 0 || mc.player == null || mc.level == null || mc.screen != null || camera != null) return;
        Entity target = mc.level.getEntity(lockId);
        if (target == null) return;
        Vec3 to = target.getPosition(e.renderTickTime).add(0, target.getBbHeight() * 0.5, 0).subtract(mc.player.getEyePosition(e.renderTickTime));
        float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0f;
        float pitch = (float) -(Mth.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)) * Mth.RAD_TO_DEG);
        // камера чуть сверху, чтобы своя спина не закрывала цель
        pitch = Mth.clamp(pitch + 14.0f, -45.0f, 55.0f);
        float follow = 1.0f - (float) Math.exp(-9.0 * seconds);
        float dy = Mth.wrapDegrees(yaw - mc.player.getYRot()) * follow, dx = (pitch - mc.player.getXRot()) * follow;
        mc.player.setYRot(mc.player.getYRot() + dy);
        mc.player.yRotO += dy;
        mc.player.setXRot(mc.player.getXRot() + dx);
        mc.player.xRotO += dx;
    }

    @SubscribeEvent
    public static void angles(ViewportEvent.ComputeCameraAngles e) {
        float t = ClientState.ticks + (float) e.getPartialTick();
        if (shake > 0.02f) {
            e.setYaw(e.getYaw() + Mth.sin(t * 2.9f) * shake * 1.3f);
            e.setPitch(e.getPitch() + Mth.cos(t * 3.7f) * shake);
            e.setRoll(e.getRoll() + Mth.sin(t * 4.3f) * shake);
        }
        if (Math.abs(roll) > 0.05f) e.setRoll(e.getRoll() + roll);
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        if (Math.abs(fovKick) > 0.1f) e.setFOV(e.getFOV() + fovKick);
    }

    private static void cinematic(Minecraft mc) {
        if (ClientState.cine > 0) {
            cineType = ClientState.cine;
            cineLength = ClientState.cineTicks;
            ClientState.cine = 0;
            cineTime = 0;
            if (camera == null) cineBefore = mc.options.getCameraType();
            camera = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            cineYaw = mc.player.getYRot();
            place(mc, true);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.setCameraEntity(camera);
            return;
        }
        if (camera == null) return;
        if (++cineTime >= cineLength || !mc.player.isAlive() || mc.screen != null || camera.level() != mc.level) {
            camera = null;
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(cineBefore);
            return;
        }
        place(mc, false);
    }

    /** Камера облетает игрока: сбоку при добивании, по кругу при ультимейте. */
    private static void place(Minecraft mc, boolean first) {
        boolean ultimate = cineType == 2;
        double angle = Math.toRadians(cineYaw + (ultimate ? 25 + cineTime * 5.0 : 75 + cineTime * 1.8));
        double far = ultimate ? 5.5 + cineTime * 0.04 : 4.2 - cineTime * 0.02;
        double high = ultimate ? 1.6 + cineTime * 0.05 : 1.7;
        Vec3 ahead = Vec3.directionFromRotation(0, cineYaw).scale(ultimate ? 0 : 0.7);
        Vec3 focus = mc.player.position().add(ahead).add(0, 1.1, 0);
        Vec3 want = focus.add(-Math.sin(angle) * far, high - 1.1, Math.cos(angle) * far);
        // не проходить сквозь стены
        var hit = mc.level.clip(new ClipContext(focus, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.MISS) want = focus.add(hit.getLocation().subtract(focus).scale(0.85));
        Vec3 look = focus.subtract(want);
        float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90.0f;
        float pitch = (float) -(Mth.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)) * Mth.RAD_TO_DEG);
        cameraYaw = first ? yaw : cameraYaw + Mth.wrapDegrees(yaw - cameraYaw);
        double y = want.y - camera.getEyeHeight();
        if (first) {
            camera.moveTo(want.x, y, want.z, cameraYaw, pitch);
            camera.setOldPosAndRot();
        } else {
            camera.setOldPosAndRot();
            camera.yHeadRotO = camera.yHeadRot;
            camera.setPos(want.x, y, want.z);
            camera.setYRot(cameraYaw);
            camera.setXRot(pitch);
        }
        camera.yHeadRot = cameraYaw;
        if (first) camera.yHeadRotO = cameraYaw;
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        if (camera != null) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void crosshair(RenderGuiOverlayEvent.Pre e) {
        if (camera != null && e.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) e.setCanceled(true);
    }

    /** Своё имя над головой в кадре не нужно. */
    @SubscribeEvent
    public static void nameTag(net.minecraftforge.client.event.RenderNameTagEvent e) {
        if (camera != null && e.getEntity() == Minecraft.getInstance().player) e.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }

    /** Красная метка над захваченной целью. */
    @SubscribeEvent
    public static void marker(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || lockId < 0 || mc.level == null) return;
        Entity target = mc.level.getEntity(lockId);
        if (target == null) return;
        Vec3 at = target.getPosition(e.getPartialTick()).subtract(e.getCamera().getPosition());
        var pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(at.x, at.y + target.getBbHeight() + 0.55 + Mth.sin((ClientState.ticks + e.getPartialTick()) * 0.25f) * 0.08, at.z);
        pose.mulPose(e.getCamera().rotation());
        pose.scale(-0.05f, -0.05f, 0.05f);
        var buffers = mc.renderBuffers().bufferSource();
        String mark = "▼";
        mc.font.drawInBatch(mark, -mc.font.width(mark) / 2.0f, -4, 0xFFFF4040, false, pose.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH, 0, 15728880);
        buffers.endBatch();
        pose.popPose();
    }

    // ---------- экранная информация ----------

    static void hud(GuiGraphics g, Font font, int width, int height) {
        int gauge = ClientState.gauge;
        if (stance || gauge >= CombatService.GAUGE_FULL) {
            int y = height - 24;
            boolean full = gauge >= CombatService.GAUGE_FULL;
            g.drawString(font, stance ? "§e⚔ Боевая стойка" : "§7Ультимейт готов", 8, y - 12, 0xFFFFFF);
            g.fill(8, y, 110, y + 11, 0xC0101018);
            int color = full ? (ClientState.ticks / 5 % 2 == 0 ? 0xFFFFC020 : 0xFFFF7020) : 0xFFB060E0;
            g.fill(9, y + 1, 9 + gauge, y + 10, color);
            g.drawString(font, full ? "Присед + ПКМ!" : "Ульта " + gauge + "%", 12, y + 2, 0xFFFFFF);
        }
        if (ClientState.hits > 1) {
            var pose = g.pose();
            pose.pushPose();
            pose.translate(width / 2.0f + 70, height / 2.0f - 46, 0);
            pose.scale(2.4f, 2.4f, 1);
            g.drawString(font, String.valueOf(ClientState.hits), 0, 0, ClientState.hits >= 10 ? 0xFF7020 : 0xFFD966);
            pose.popPose();
            g.drawString(font, "комбо", width / 2 + 71, height / 2 - 25, 0xFFFFFF);
        }
        if (ClientState.counter > 0) g.drawCenteredString(font, "§cКОНТРАТАКА — ЛКМ", width / 2, height / 2 + 22, 0xFFFFFF);
        else if (ClientState.blocking) g.drawCenteredString(font, "§bБЛОК", width / 2, height / 2 + 22, 0xFFFFFF);
    }

    private CombatClient() {}
}
