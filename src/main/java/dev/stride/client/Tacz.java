package dev.stride.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;

/** Reads gun state from TaCZ by reflection, so the mod stays optional. */
final class Tacz {
    /** What the player is doing with a gun. kind: 0 none, 1 long gun, 2 pistol, 3 minigun. */
    static final class Gun {
        int kind;
        String id = "", type = "";
        float zoom = 1;
        float aim;
        boolean reloading, bolting, shells;
        long shot, melee, draw, fired, reloadLeft;
    }

    private static boolean usable = ModList.get().isLoaded("tacz");
    private static final ClassValue<Map<String, Method>> METHODS = new ClassValue<>() {
        @Override
        protected Map<String, Method> computeValue(Class<?> type) {
            return new HashMap<>();
        }
    };
    private static Method gunOf, gunId, index, operator, displayOf, zoomOf;
    private static Field shots, holder;

    /** A private or public static field that older or newer TaCZ versions may not have. */
    private static Field field(String type, String name) {
        try {
            Field field = Class.forName(type).getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (ReflectiveOperationException | RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Stride: no TaCZ field " + name, e);
            return null;
        }
    }

    /**
     * Tells TaCZ whose gun is about to be drawn, as its own hook on the vanilla item layer does.
     * Without this it draws no third-person muzzle flash. Pass null afterwards.
     */
    static void drawingFor(LivingEntity entity) {
        if (holder == null) return;
        try {
            holder.set(null, entity);
        } catch (IllegalAccessException e) {
            holder = null;
        }
    }

    /**
     * TaCZ drops your own muzzle particles in first person, since it expects its own hands to show them.
     * With a first-person body they belong on the body's gun, so queue them as it would in third person.
     */
    @SuppressWarnings("unchecked")
    static void flashFirstPerson(LivingEntity player) {
        try {
            Class<?> particles = Class.forName("com.tacz.guns.client.particle.MuzzleParticleManager");
            Object shot = particles.getMethod("resolveShot", ItemStack.class).invoke(null, player.getMainHandItem());
            if (shot == null) return;
            String manager = "com.tacz.guns.client.particle.ThirdPersonMuzzleParticleManager";
            Field pending = field(manager, "PENDING"), params = field(manager, "FLASH_PARAMS"),
                    start = field(manager, "FLASH_START");
            if (pending == null || params == null || start == null) return;
            Object now = Class.forName("com.tacz.guns.util.time.GunTime").getMethod("nowMillis").invoke(null);
            ((java.util.Map<Object, Object>) pending.get(null)).put(player, shot);
            ((java.util.Map<Object, Object>) params.get(null)).put(player, shot);
            ((java.util.Map<Object, Object>) start.get(null)).put(player, now);
        } catch (ReflectiveOperationException e) {
            // Older TaCZ without these particles: its plain flash needs no help.
        }
    }

    static Gun read(AbstractClientPlayer player) {
        Gun gun = new Gun();
        if (!usable) return gun;
        try {
            if (gunOf == null) {
                Class<?> item = Class.forName("com.tacz.guns.api.item.IGun");
                gunOf = item.getMethod("getIGunOrNull", ItemStack.class);
                gunId = item.getMethod("getGunId", ItemStack.class);
                index = Class.forName("com.tacz.guns.api.TimelessAPI").getMethod("getClientGunIndex", ResourceLocation.class);
                displayOf = Class.forName("com.tacz.guns.api.TimelessAPI").getMethod("getGunDisplay", ItemStack.class);
                shots = field("com.tacz.guns.client.model.functional.MuzzleFlashRender", "TP_SHOOT_TIMESTAMPS");
                holder = field("com.tacz.guns.client.particle.ThirdPersonMuzzleParticleManager", "currentEntity");
                operator = Class.forName("com.tacz.guns.api.entity.IGunOperator")
                        .getMethod("fromLivingEntity", LivingEntity.class);
            }
            ItemStack stack = player.getMainHandItem();
            Object iGun = gunOf.invoke(null, stack);
            if (iGun == null) return gun;
            gun.kind = 1;
            Object id = gunId.invoke(iGun, stack);
            gun.id = String.valueOf(id);
            Optional<?> found = (Optional<?>) index.invoke(null, id);
            if (found.isPresent()) {
                String type = (String) call(found.get(), "getType");
                gun.type = String.valueOf(type);
                if (zoomOf == null) zoomOf = Class.forName("com.tacz.guns.api.item.IGun").getMethod("getAimingZoom", ItemStack.class);
                gun.zoom = (Float) zoomOf.invoke(iGun, stack);
                if ("pistol".equals(type)) gun.kind = 2;
                gun.shells = "shotgun".equals(type);
            }
            // TaCZ says how each gun is meant to be carried; miniguns hang at the hip.
            Optional<?> display = (Optional<?>) displayOf.invoke(null, stack);
            if (display.isPresent() && "minigun".equals(call(display.get(), "getThirdPersonAnimation"))) gun.kind = 3;
            Long fired = shots == null ? null : (Long) ((java.util.Map<?, ?>) shots.get(null)).get(player);
            if (fired != null) gun.fired = fired;
            Object state = operator.invoke(null, player);
            gun.aim = (Float) call(state, "getSynAimingProgress");
            gun.bolting = (Boolean) call(state, "getSynIsBolting");
            gun.shot = (Long) call(state, "getSynShootCoolDown");
            gun.melee = (Long) call(state, "getSynMeleeCoolDown");
            gun.draw = (Long) call(state, "getSynDrawCoolDown");
            Object reloadState = call(state, "getSynReloadState");
            gun.reloadLeft = (Long) call(reloadState, "getCountDown");
            Object reload = call(reloadState, "getStateType");
            gun.reloading = (Boolean) call(reload, "isReloading");
        } catch (ReflectiveOperationException | RuntimeException e) {
            usable = false; // a TaCZ version with a different API: guns just look like other items
            com.mojang.logging.LogUtils.getLogger().warn("Stride: TaCZ support switched off", e);
        }
        return gun;
    }

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        Map<String, Method> known = METHODS.get(target.getClass());
        Method method = known.get(name);
        if (method == null) known.put(name, method = target.getClass().getMethod(name));
        return method.invoke(target);
    }
}
