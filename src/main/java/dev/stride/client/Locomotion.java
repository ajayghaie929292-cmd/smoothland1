package dev.stride.client;

import dev.stride.Momentum;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Momentum for the local player, done by easing the push of the movement keys. */
@Mod.EventBusSubscriber(modid = "stride", value = Dist.CLIENT)
public final class Locomotion {
    private static final String CATEGORY = "key.categories.stride";
    private static final KeyMapping WALK = new KeyMapping("key.stride.walk", GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);
    private static final KeyMapping TOGGLE = new KeyMapping("key.stride.toggle", GLFW.GLFW_KEY_K, CATEGORY);
    private static final KeyMapping PISTOLS = new KeyMapping("key.stride.pistols", GLFW.GLFW_KEY_O, CATEGORY);
    private static final Momentum MOMENTUM = new Momentum();

    private static boolean enabled = true, wasLocal;
    private static float sprint, fallen;
    private static int stagger;

    public static float gunAim(AbstractClientPlayer player) {
        return MotionState.get(player).aim;
    }

    public static boolean enabled() {
        return enabled;
    }

    @Mod.EventBusSubscriber(modid = "stride", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Keys {
        @SubscribeEvent
        public static void onRegister(RegisterKeyMappingsEvent event) {
            event.register(WALK);
            event.register(TOGGLE);
            event.register(PISTOLS);
        }
    }

    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer player)) return;
        while (TOGGLE.consumeClick()) {
            enabled = !enabled;
            player.displayClientMessage(Component.literal("Stride movement " + (enabled ? "on" : "off")), true);
        }
        while (PISTOLS.consumeClick()) Minecraft.getInstance().setScreen(new PistolMenu());
        Input input = event.getInput();
        Scope.tick(player);
        FirstPersonBody.aiming(Tacz.read(player).aim > 0.02f);
        if (!enabled) {
            if (LedgeGrab.hanging) LedgeGrab.release();
        } else if (LedgeGrab.tick(player, input)) {
            MOMENTUM.x = MOMENTUM.z = 0;
            sprint = fallen = 0;
            return;
        }
        float f = input.forwardImpulse, l = input.leftImpulse;
        if (enabled && WALK.isDown() && !player.isSprinting()) {
            f *= 0.45f;
            l *= 0.45f;
        }
        // In first person the momentum turns with the view; in third person it keeps its heading in the world.
        boolean local = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        float yaw = local ? 0 : player.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw), cos = Mth.cos(yaw);
        float wantX = -sin * f + cos * l, wantZ = cos * f + sin * l;

        // Only on foot: flying, swimming, climbing and riding stay as they were.
        boolean onFoot = !player.getAbilities().flying && !player.isInWater() && !player.isInLava()
                && !player.isFallFlying() && !player.onClimbable() && !player.isPassenger() && !player.isSpectator();
        if (!enabled || !onFoot || local != wasLocal) {
            wasLocal = local;
            MOMENTUM.x = wantX;
            MOMENTUM.z = wantZ;
            sprint = fallen = 0;
            stagger = 0;
            if (!enabled || !onFoot) return;
        }

        if (!player.onGround()) {
            fallen = Math.max(fallen, player.fallDistance);
        } else {
            // A hard landing from standing costs a moment; at a run the player rolls through it.
            if (fallen > 3.2f && player.getDeltaMovement().horizontalDistance() < 0.1) stagger = 8;
            fallen = 0;
        }

        MOMENTUM.step(wantX, wantZ);
        boolean sprinting = player.isSprinting();
        sprint = sprinting ? Math.min(1, sprint + 0.07f) : 0;
        // Sprinting starts at running speed and winds up from there.
        float push = (sprinting ? 0.77f + 0.23f * sprint : 1) * (stagger > 0 ? 0.45f : 1);
        if (stagger > 0) stagger--;

        float forward = -sin * MOMENTUM.x + cos * MOMENTUM.z;
        float left = cos * MOMENTUM.x + sin * MOMENTUM.z;
        // A sharp turn of the camera must not end a sprint.
        if (sprinting && f > 0) forward = Math.max(forward, 0.05f);
        input.forwardImpulse = forward * push;
        input.leftImpulse = left * push;
    }
}
