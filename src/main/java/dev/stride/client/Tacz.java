package dev.stride.client;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.Optional;

/** Reads gun state from TaCZ by reflection, so the mod stays optional. */
final class Tacz {
    /** What the player is doing with a gun. kind: 0 none, 1 long gun, 2 pistol. */
    static final class Gun {
        int kind;
        float aim;
        boolean reloading, bolting;
        long shot, melee, draw;
    }

    private static boolean usable = ModList.get().isLoaded("tacz");
    private static Method gunOf, gunId, index, operator;

    static Gun read(AbstractClientPlayer player) {
        Gun gun = new Gun();
        if (!usable) return gun;
        try {
            if (gunOf == null) {
                Class<?> item = Class.forName("com.tacz.guns.api.item.IGun");
                gunOf = item.getMethod("getIGunOrNull", ItemStack.class);
                gunId = item.getMethod("getGunId", ItemStack.class);
                index = Class.forName("com.tacz.guns.api.TimelessAPI").getMethod("getClientGunIndex", ResourceLocation.class);
                operator = Class.forName("com.tacz.guns.api.entity.IGunOperator")
                        .getMethod("fromLivingEntity", LivingEntity.class);
            }
            ItemStack stack = player.getMainHandItem();
            Object iGun = gunOf.invoke(null, stack);
            if (iGun == null) return gun;
            gun.kind = 1;
            Optional<?> found = (Optional<?>) index.invoke(null, gunId.invoke(iGun, stack));
            if (found.isPresent() && "pistol".equals(call(found.get(), "getType"))) gun.kind = 2;
            Object state = operator.invoke(null, player);
            gun.aim = (Float) call(state, "getSynAimingProgress");
            gun.bolting = (Boolean) call(state, "getSynIsBolting");
            gun.shot = (Long) call(state, "getSynShootCoolDown");
            gun.melee = (Long) call(state, "getSynMeleeCoolDown");
            gun.draw = (Long) call(state, "getSynDrawCoolDown");
            Object reload = call(call(state, "getSynReloadState"), "getStateType");
            gun.reloading = (Boolean) call(reload, "isReloading");
        } catch (ReflectiveOperationException | RuntimeException e) {
            usable = false; // a TaCZ version with a different API: guns just look like other items
            com.mojang.logging.LogUtils.getLogger().warn("Stride: TaCZ support switched off", e);
        }
        return gun;
    }

    private static Object call(Object target, String name) throws ReflectiveOperationException {
        return target.getClass().getMethod(name).invoke(target);
    }
}
