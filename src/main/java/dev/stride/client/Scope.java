package dev.stride.client;

import net.minecraft.client.CameraType;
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
 * A full-screen scope for sniper rifles and high zoom sights, as in shooters: the gun gets out of the way
 * and a round sight takes over. Drawn flat on the screen, so it works where TaCZ's lens shows only black.
 */
@Mod.EventBusSubscriber(modid = "stride", value = Dist.CLIENT)
public final class Scope {
    private static final float LEAST_ZOOM = 4;
    private static Tacz.Gun gun = new Tacz.Gun();
    private static CameraType before;

    /** Each tick: look through the scope from the eyes, and go back to the old view afterwards. */
    static void tick(LocalPlayer player) {
        gun = Tacz.read(player);
        var options = Minecraft.getInstance().options;
        boolean raising = scopeGun() && gun.aim > 0.05f;
        if (raising && !options.getCameraType().isFirstPerson()) {
            before = options.getCameraType();
            options.setCameraType(CameraType.FIRST_PERSON);
        } else if (!raising && before != null) {
            options.setCameraType(before);
            before = null;
        }
    }

    private static boolean scopeGun() {
        return gun.kind > 0 && ("sniper".equals(gun.type) || gun.zoom >= 3.5f);
    }

    private static boolean looking() {
        return scopeGun() && gun.aim > 0.6f && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHand(RenderHandEvent event) {
        if (looking()) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFov(ViewportEvent.ComputeFov event) {
        // TaCZ zooms by the sight fitted; a bare rifle still gets a usable scope.
        if (!event.usedConfiguredFov() || !looking() || gun.zoom >= LEAST_ZOOM) return;
        double half = Math.tan(Math.toRadians(event.getFOV()) / 2) * Math.max(1, gun.zoom) / LEAST_ZOOM;
        event.setFOV(Math.toDegrees(Math.atan(half)) * 2);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCrosshair(RenderGuiOverlayEvent.Pre event) {
        if (looking() && event.getOverlay() == VanillaGuiOverlay.CROSSHAIR.type()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        if (!looking()) return;
        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int x = width / 2, y = height / 2, radius = (int) (height * 0.47f);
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
}
