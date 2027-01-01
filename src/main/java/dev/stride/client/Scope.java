package dev.stride.client;

import net.minecraft.client.CameraType;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * In first person, a full-screen scope for sniper rifles and high zoom sights: the gun gets out of the way
 * and a round sight takes over. In third person you stay behind the shoulder with a crosshair. Drawn flat on the screen, so it works where TaCZ's lens shows only black.
 */
@Mod.EventBusSubscriber(modid = "stride", value = Dist.CLIENT)
public final class Scope {
    private static final float LEAST_ZOOM = 4;
    private static Tacz.Gun gun = new Tacz.Gun();
    private static double shownFov = 70;

    /** Each tick: note what is in hand. The view is never switched for the player. */
    static void tick(LocalPlayer player) {
        gun = Tacz.read(player);
    }

    /** Aiming from behind the shoulder: zoom in a little, keeping yourself in the picture. */
    private static boolean shoulder() {
        return gun.kind > 0 && gun.aim > 0.05f && !looking()
                && Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_BACK;
    }

    private static boolean scopeGun() {
        return gun.kind > 0 && ("sniper".equals(gun.type) || gun.zoom >= 3.5f);
    }

    public static boolean looking() {
        return scopeGun() && gun.aim > 0.6f
                && Minecraft.getInstance().options.getCameraType() != CameraType.THIRD_PERSON_FRONT;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (looking()) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        if (!event.usedConfiguredFov()) return;
        shownFov = event.getFOV();
        if (shoulder()) {
            // A fixed, modest zoom: a sight's full power would push you out of frame.
            double normal = Minecraft.getInstance().options.fov().get();
            double half = Math.tan(Math.toRadians(normal) / 2) / (1 + 0.6 * gun.aim);
            shownFov = Math.toDegrees(Math.atan(half)) * 2;
            event.setFOV(shownFov);
            return;
        }
        // TaCZ zooms by the sight fitted; a bare rifle still gets a usable scope.
        if (!looking() || gun.zoom >= LEAST_ZOOM) return;
        double half = Math.tan(Math.toRadians(event.getFOV()) / 2) * Math.max(1, gun.zoom) / LEAST_ZOOM;
        event.setFOV(Math.toDegrees(Math.atan(half)) * 2);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCrosshair(RenderGuiOverlayEvent.Pre event) {
        if (looking() && event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        GuiGraphics graphics = event.getGuiGraphics();
        if (shoulder() && gun.aim > 0.4f) crosshair(graphics);
        if (!looking()) return;
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int x = width / 2, y = height / 2, radius = (int) (height * 0.47f);
        graphics.drawManaged(() -> drawScope(graphics, width, height, x, y, radius));
    }

    private static void drawScope(GuiGraphics graphics, int width, int height, int x, int y, int radius) {
        for (int row = 0; row < height; row++) {
            int from = row - y;
            int half = Math.abs(from) >= radius ? 0 : (int) Math.sqrt(radius * radius - from * from);
            graphics.fill(0, row, x - half, row + 1, 0xFF000000);
            graphics.fill(x + half, row, width, row + 1, 0xFF000000);
        }
        int black = 0xFF101010, thick = radius / 3;
        graphics.fill(x - radius, y, x - 2, y + 1, black);
        graphics.fill(x + 3, y, x + radius, y + 1, black);
        graphics.fill(x, y - radius, x + 1, y - 2, black);
        graphics.fill(x, y + 3, x + 1, y + radius, black);
        graphics.fill(x - radius, y - 1, x - thick, y + 2, black);
        graphics.fill(x + thick, y - 1, x + radius, y + 2, black);
        graphics.fill(x - 1, y + thick, x + 2, y + radius, black);
        graphics.fill(x, y, x + 1, y + 1, 0xFFE02020);
    }

    /** Drawn where the shot will land, which from over the shoulder is not quite the middle of the screen. */
    private static void crosshair(GuiGraphics graphics) {
        Minecraft game = Minecraft.getInstance();
        if (game.player == null || game.level == null) return;
        Vec3 eye = game.player.getEyePosition(game.getFrameTime());
        Vec3 far = eye.add(game.player.getViewVector(game.getFrameTime()).scale(120));
        HitResult hit = game.level.clip(new ClipContext(eye, far, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, game.player));
        Camera camera = game.gameRenderer.getMainCamera();
        Vec3 to = hit.getLocation().subtract(camera.getPosition());
        double ahead = dot(to, camera.getLookVector());
        if (ahead < 0.1) return;
        double scale = graphics.guiHeight() / 2.0 / Math.tan(Math.toRadians(shownFov) / 2) / ahead;
        int x = (int) Math.round(graphics.guiWidth() / 2.0 - dot(to, camera.getLeftVector()) * scale);
        int y = (int) Math.round(graphics.guiHeight() / 2.0 - dot(to, camera.getUpVector()) * scale);
        int white = 0xFFFFFFFF;
        graphics.fill(x - 7, y, x - 2, y + 1, white);
        graphics.fill(x + 3, y, x + 8, y + 1, white);
        graphics.fill(x, y - 7, x + 1, y - 2, white);
        graphics.fill(x, y + 3, x + 1, y + 8, white);
        graphics.fill(x, y, x + 1, y + 1, 0xFFE02020);
    }

    private static double dot(Vec3 a, Vector3f b) {
        return a.x * b.x() + a.y * b.y() + a.z * b.z();
    }
}
