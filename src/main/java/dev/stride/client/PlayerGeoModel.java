package dev.stride.client;

import dev.stride.Poser;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animatable.model.CoreGeoBone;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;

/** Reads the player's state and lets Poser set every bone. */
public final class PlayerGeoModel extends GeoModel<AnimatedPlayer> {
    private final ResourceLocation geometry;

    public PlayerGeoModel(boolean slim) {
        geometry = new ResourceLocation("stride", slim ? "geo/player_slim.geo.json" : "geo/player.geo.json");
    }

    @Override
    public ResourceLocation getModelResource(AnimatedPlayer animatable) {
        return geometry;
    }

    @Override
    public ResourceLocation getTextureResource(AnimatedPlayer animatable) {
        return new ResourceLocation("textures/entity/player/wide/steve.png");
    }

    @Override
    public ResourceLocation getAnimationResource(AnimatedPlayer animatable) {
        return new ResourceLocation("stride", "animations/player.animation.json");
    }

    @Override
    public void setCustomAnimations(AnimatedPlayer animatable, long instanceId, AnimationState<AnimatedPlayer> state) {
        Entity entity = state.getData(DataTickets.ENTITY);
        if (!(entity instanceof AbstractClientPlayer player)) return;
        float partial = state.getPartialTick();
        MotionState motion = MotionState.get(player);

        Poser.State s = new Poser.State();
        // Same rhythm as vanilla: driven by the distance walked.
        s.phase = player.walkAnimation.position(partial) * 0.6662f;
        s.amount = Math.min(1f, player.walkAnimation.speed(partial));
        s.age = player.tickCount + partial;
        s.sprint = motion.sprint;
        s.crouch = motion.crouch;
        s.air = motion.air;
        s.flying = motion.flying;
        s.land = motion.land;
        s.rise = motion.rise;
        s.direction = motion.direction;
        s.groundRight = motion.groundRight;
        s.groundLeft = motion.groundLeft;
        boolean own = !PlayerRenderHandler.preview && FirstPersonBody.drawing(player);
        // Tipping the torso would push it into a first-person camera.
        if (own) s.sprint *= 0.3f;
        if (!PlayerRenderHandler.preview && !own) {
            s.lean = motion.lean;
            s.bank = motion.bank;
            s.roll = motion.roll;
        }

        EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
        if (look != null) {
            s.headPitch = look.headPitch() * Mth.DEG_TO_RAD;
            s.headYaw = look.netHeadYaw() * Mth.DEG_TO_RAD;
        }

        boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
        if (PlayerRenderHandler.preview) {
            s.attack = player.getAttackAnim(partial);
            s.attackRight = (player.swingingArm != InteractionHand.OFF_HAND) == rightMain;
        } else {
            s.attack = MotionState.attack(player, partial);
            s.swing = motion.swingKind;
            s.attackRight = (motion.swingHand != InteractionHand.OFF_HAND) == rightMain;
            s.hang = motion.hang;
            s.climb = motion.climb;
            s.shimmy = motion.shimmy;
        }
        s.right = hold(player, rightMain ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
        s.left = hold(player, rightMain ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (s.right == Poser.Hold.CROSSBOW_CHARGE || s.left == Poser.Hold.CROSSBOW_CHARGE) {
            s.charge = Math.min(1f, (player.getTicksUsingItem() + partial)
                    / CrossbowItem.getChargeDuration(player.getUseItem()));
        }

        if (s.right == Poser.Hold.SPEAR || s.left == Poser.Hold.SPEAR) {
            s.charge = Math.min(1f, (player.getTicksUsingItem() + partial) / 10f);
        }

        s.gun = s.hang > 0.5f ? 0 : motion.gun.kind;
        if (s.gun > 0) {
            s.aim = motion.aim;
            s.recoil = motion.recoil;
            s.reload = motion.reload;
            s.reloadTime = motion.reloadTime;
            s.reloadProgress = motion.reloadProgress;
            s.shells = motion.gun.shells;
            s.side = motion.side;
            s.oneHand = s.gun == 2 && PistolMenu.oneHanded(motion.gun.id);
            s.bolt = motion.bolt;
            s.draw = motion.draw;
            s.stab = motion.stab;
            s.style = motion.style;
            s.boltTime = motion.boltTime;
            // Seen from your own eyes, hold it higher so it stays in view.
            if (own && s.gun != 3) s.aim = Math.max(s.aim, 0.55f * (1 - motion.sprint));
        }
        if (own) {
            s.viewGrip = PlayerRenderHandler.viewGrip;
            s.viewAim = PlayerRenderHandler.viewAim;
        }
        float[][] pose = Poser.pose(s);
        // Bones are shared between players, so set these on every draw.
        boolean hands = own && FirstPersonBody.vanillaHands();
        for (int i = 0; i < pose.length; i++) {
            CoreGeoBone bone = getAnimationProcessor().getBone(Poser.BONES[i]);
            if (bone == null) continue;
            String name = Poser.BONES[i];
            if (name.equals("head")) bone.setHidden(own);
            // So close to the eyes, full-width arms swallow the gun: slim the forearms while aiming.
            if (name.endsWith("_forearm")) {
                float slim = own && s.viewGrip != null ? 1 - 0.3f * s.viewAim : 1;
                bone.setScaleX(slim);
                bone.setScaleZ(slim);
            }
            if (name.equals("right_arm") || name.equals("left_arm")) bone.setHidden(hands);
            bone.setRotX(pose[i][0]);
            bone.setRotY(pose[i][1]);
            bone.setRotZ(pose[i][2]);
            bone.setPosX(pose[i][3]);
            bone.setPosY(pose[i][4]);
            bone.setPosZ(pose[i][5]);
        }
    }

    /** The arm pose for one hand, chosen the way vanilla does, plus eating. */
    private static Poser.Hold hold(AbstractClientPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty()) return Poser.Hold.EMPTY;
        if (player.getUsedItemHand() == hand && player.getUseItemRemainingTicks() > 0) {
            return switch (stack.getUseAnimation()) {
                case EAT, DRINK -> Poser.Hold.EAT;
                case BLOCK -> Poser.Hold.BLOCK;
                case BOW -> Poser.Hold.BOW;
                case SPEAR -> Poser.Hold.SPEAR;
                case CROSSBOW -> Poser.Hold.CROSSBOW_CHARGE;
                case SPYGLASS -> Poser.Hold.SPYGLASS;
                case TOOT_HORN -> Poser.Hold.HORN;
                case BRUSH -> Poser.Hold.BRUSH;
                default -> Poser.Hold.ITEM;
            };
        }
        if (!player.swinging && stack.getItem() instanceof CrossbowItem && CrossbowItem.isCharged(stack)) {
            return Poser.Hold.CROSSBOW_HOLD;
        }
        return Poser.Hold.ITEM;
    }
}
