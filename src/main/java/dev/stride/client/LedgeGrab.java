package dev.stride.client;

import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Catch a high ledge in the air, hang from it, shimmy along it and round its corners, and climb up. */
final class LedgeGrab {
    /** How far below the lip the feet hang: hands just on top. */
    private static final double DROP = 1.95;

    static boolean hanging, climbing;
    /** Yaw facing the wall, distance shimmied, and progress of the climb from 0 to 1. */
    static float yaw, travelled, climb;

    private static Direction wall = Direction.SOUTH;
    private static double top, groundY;
    private static int climbTicks, cooldown;
    private static boolean freshJump, freshForward;
    private static Vec3 corner, round;
    private static Direction roundWall;

    static void release() {
        hanging = climbing = false;
        corner = round = null;
        cooldown = 8;
    }

    /** Called each tick before the player moves. True while the ledge owns the movement. */
    static boolean tick(LocalPlayer player, Input input) {
        if (cooldown > 0) cooldown--;
        if (player.onGround() && !hanging) groundY = player.getY();
        boolean usable = !player.getAbilities().flying && !player.isInWater() && !player.isInLava()
                && !player.isFallFlying() && !player.onClimbable() && !player.isPassenger()
                && !player.isSpectator() && !player.isDeadOrDying();
        if (!hanging) {
            if (usable && cooldown == 0 && !player.onGround() && !input.shiftKeyDown
                    && (input.jumping || input.up) && tryGrab(player)) {
                freshJump = freshForward = false;
            } else {
                return false;
            }
        }
        // Knocked or teleported away, or the ledge was mined.
        if (!usable || player.hurtTime > 0 || Math.abs(player.getY() - (top - DROP)) > 3
                || !climbing && corner == null && round == null && lip(player, player.position(), wall, top) == null) {
            release();
            return false;
        }

        boolean jump = input.jumping, forward = input.up, drop = input.shiftKeyDown || input.down;
        boolean left = input.left, right = input.right;
        input.forwardImpulse = input.leftImpulse = 0;
        input.jumping = input.shiftKeyDown = false;
        player.setSprinting(false);
        player.fallDistance = 0;
        yaw = wall.toYRot();

        Vec3 move;
        if (climbing) {
            climbTicks++;
            // Up until the feet clear the lip, then over it.
            if (player.getY() < top + 0.02 && climbTicks < 20) {
                move = new Vec3(0, Math.min(0.2, top + 0.05 - player.getY()), 0);
                climb = (float) Math.min(0.65, climbTicks / 12.0);
            } else {
                move = new Vec3(wall.getStepX() * 0.16, 0, wall.getStepZ() * 0.16);
                climb = Math.min(1, climb + 0.09f);
                if (climb >= 1 || climbTicks > 30) release();
            }
        } else if (corner != null || round != null) {
            // Two straight legs around an outer corner: sideways past it, then in to the new face.
            Vec3 goal = corner != null ? corner : round;
            Vec3 way = goal.subtract(player.position()).multiply(1, 0, 1);
            move = way.length() > 0.12 ? way.normalize().scale(0.12) : way;
            travelled += (float) move.length();
            if (way.length() <= 0.13) {
                if (corner != null) {
                    corner = null;
                    wall = roundWall;
                } else {
                    round = null;
                }
            }
        } else {
            if (drop) {
                release();
                return false;
            }
            if ((jump && freshJump || forward && freshForward) && roomOnTop(player)) {
                climbing = true;
                climbTicks = 0;
                climb = 0;
            }
            move = new Vec3(0, Math.max(-0.2, Math.min(0.2, top - DROP - player.getY())), 0);
            if (!climbing && left != right) move = shimmy(player, right ? wall.getClockWise() : wall.getCounterClockWise(), move);
        }
        freshJump = !jump;
        freshForward = !forward;
        player.setDeltaMovement(move);
        return true;
    }

    private static Vec3 shimmy(LocalPlayer player, Direction side, Vec3 move) {
        Vec3 step = new Vec3(side.getStepX() * 0.09, 0, side.getStepZ() * 0.09);
        Vec3 next = player.position().add(step);
        if (!player.level().noCollision(player, player.getBoundingBox().move(step))) {
            // Inner corner: take hold of the wall that is in the way.
            if (lip(player, player.position(), side, top) != null) wall = side;
            return move;
        }
        if (lip(player, next, wall, top) != null) {
            travelled += side == wall.getClockWise() ? 0.09f : -0.09f;
            return move.add(step);
        }
        // Outer corner: is there a lip on the face just round the end?
        Vec3 past = player.position().add(side.getStepX() * 0.65, 0, side.getStepZ() * 0.65);
        Vec3 in = past.add(wall.getStepX() * 0.65, 0, wall.getStepZ() * 0.65);
        Direction other = side.getOpposite();
        AABB there = player.getBoundingBox().move(in.subtract(player.position()));
        if (player.level().noCollision(player, there) && lip(player, in, other, top) != null) {
            corner = past;
            round = in;
            roundWall = other;
        }
        return move;
    }

    private static boolean tryGrab(LocalPlayer player) {
        Direction facing = Direction.fromYRot(player.getYRot());
        // Only when pushed up against it.
        AABB reach = player.getBoundingBox().move(facing.getStepX() * 0.3, 0, facing.getStepZ() * 0.3);
        if (player.level().noCollision(player, reach)) return false;
        double feet = player.getY();
        for (int y = (int) Math.floor(feet + 2.3); y >= (int) Math.floor(feet); y--) {
            Double found = lipIn(player, player.position(), facing, y);
            if (found == null) continue;
            double above = found - feet;
            // Ordinary one-block jumps are left alone.
            if (above < 0.8 || above > 2.3 || found - groundY < 1.6 && player.fallDistance < 1) continue;
            // Room for the body to hang there.
            if (!player.level().noCollision(player, player.getBoundingBox().move(0, found - DROP - feet, 0))
                    && found - DROP > groundY) continue;
            wall = facing;
            top = found;
            hanging = true;
            travelled = 0;
            return true;
        }
        return false;
    }

    /** The lip at height {@code top} against the wall in front of {@code at}, or null. */
    private static Double lip(LocalPlayer player, Vec3 at, Direction side, double top) {
        Double found = lipIn(player, at, side, (int) Math.floor(top - 0.01));
        return found != null && Math.abs(found - top) < 0.05 ? found : null;
    }

    private static Double lipIn(LocalPlayer player, Vec3 at, Direction side, int y) {
        Level level = player.level();
        double x = at.x + side.getStepX() * 0.5, z = at.z + side.getStepZ() * 0.5;
        BlockPos pos = BlockPos.containing(x, y, z);
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        if (shape.isEmpty()) return null;
        double lip = y + shape.max(Direction.Axis.Y);
        // Something for the fingers: open air just above.
        AABB hands = new AABB(x - 0.1, lip + 0.02, z - 0.1, x + 0.1, lip + 0.3, z + 0.1);
        return level.noCollision(player, hands) ? lip : null;
    }

    private static boolean roomOnTop(LocalPlayer player) {
        double x = player.getX() + wall.getStepX() * 0.65, z = player.getZ() + wall.getStepZ() * 0.65;
        return player.level().noCollision(player, new AABB(x - 0.3, top + 0.05, z - 0.3, x + 0.3, top + 1.8, z + 0.3));
    }
}
