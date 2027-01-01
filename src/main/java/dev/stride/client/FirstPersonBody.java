package dev.stride.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;

/** Optional support for tr7zw's First-person Model, reached by reflection. */
final class FirstPersonBody {
    private static boolean usable = ModList.get().isLoaded("firstperson");
    private static Method rendering, logic, vanillaHands;
    private static Object core;
    private static boolean paused;

    /**
     * Steps that mod aside while a gun is aimed, so TaCZ draws its own sights and scopes. A gun on the body
     * sits right in front of the camera, and looking down a sniper's sight that way is just black.
     */
    static void aiming(boolean aiming) {
        if (!usable || aiming == paused) return;
        try {
            Class<?> api = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI");
            // Leave it alone if the player has switched it off themselves.
            if (aiming && !(boolean) api.getMethod("isEnabled").invoke(null)) return;
            api.getMethod("setEnabled", boolean.class).invoke(null, !aiming);
            paused = aiming;
        } catch (ReflectiveOperationException e) {
            usable = false;
            com.mojang.logging.LogUtils.getLogger().warn("Stride: First-person Model support switched off", e);
        }
    }

    /** True while that mod is drawing your own body under the first-person camera. */
    static boolean drawing(Entity entity) {
        if (!usable || entity != Minecraft.getInstance().getCameraEntity()) return false;
        try {
            if (rendering == null) {
                rendering = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI").getMethod("isRenderingPlayer");
            }
            return (boolean) rendering.invoke(null);
        } catch (ReflectiveOperationException e) {
            usable = false;
            com.mojang.logging.LogUtils.getLogger().warn("Stride: First-person Model support switched off", e);
            return false;
        }
    }

    /** True when that mod leaves the normal hands on screen, so the body must not draw arms as well. */
    static boolean vanillaHands() {
        try {
            if (vanillaHands == null) {
                Class<?> type = Class.forName("dev.tr7zw.firstperson.FirstPersonModelCore");
                core = type.getField("instance").get(null);
                logic = type.getMethod("getLogicHandler");
                vanillaHands = logic.getReturnType().getMethod("showVanillaHands");
            }
            return (boolean) vanillaHands.invoke(logic.invoke(core));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
