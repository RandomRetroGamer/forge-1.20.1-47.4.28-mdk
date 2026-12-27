package com.example.hunter;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Shared by server-side curse detection and client-side camera targeting.
final class MadGodStare {
    static final float PLAYER_SCALE = 0.9375F;
    static final double RENDER_ORIGIN_Y = 1.501D;
    static final float HEAD_PIVOT_Y = -15.0F;
    static final float FACE_Z = -1.25F;
    static final float HOLD_ANGLE = 55.0F;

    private MadGodStare() {}

    private static double scale(LivingEntity hunter) {
        return hunter instanceof Player ? PLAYER_SCALE : 1.0D;
    }

    private static Vec3 neck(LivingEntity hunter) {
        return hunter.position().add(0, (RENDER_ORIGIN_Y - HEAD_PIVOT_Y / 16.0D) * scale(hunter), 0);
    }

    static Vec3 eyes(LivingEntity hunter) {
        // The mask's eye line is 5.5 model units above the pivot, on its front face.
        float pitch = hunter.getXRot();
        float yaw = hunter.getYHeadRot();
        double unit = scale(hunter) / 16.0D;
        return neck(hunter)
            .add(Vec3.directionFromRotation(pitch - 90.0F, yaw).scale(5.5D * unit))
            .add(Vec3.directionFromRotation(pitch, yaw).scale(-FACE_Z * unit));
    }

    // Acquisition stays narrow; an established curse grips a much wider angle.
    static boolean isWithinHold(Player viewer, LivingEntity hunter) {
        Vec3 delta = eyes(hunter).subtract(viewer.getEyePosition());
        return delta.lengthSqr() > 1.0E-10
            && viewer.getLookAngle().dot(delta.normalize()) >= Math.cos(Math.toRadians(HOLD_ANGLE));
    }

    static double mouseScale(float intensity, double sustainedTurn) {
        double grip = 0.14D - 0.06D * Math.clamp(intensity, 0.0F, 1.0F);
        // A consistent sweep gradually regains leverage; small corrections do not.
        double leverage = Math.clamp((sustainedTurn - 25.0D) / 100.0D, 0.0D, 1.0D);
        return grip + (0.8D - grip) * leverage;
    }

    // Cover, range and a decisive turn beyond the hold cone still release the player.
    static boolean focus(Player viewer, LivingEntity hunter, float intensity) {
        if (!viewer.isAlive() || !hunter.isAlive() || viewer.level() != hunter.level()
                || viewer.distanceToSqr(hunter) > HunterMod.STARE_RANGE * HunterMod.STARE_RANGE) return false;
        Vec3 target = eyes(hunter);
        Vec3 delta = target.subtract(viewer.getEyePosition());
        if (delta.lengthSqr() < 1.0E-10 || !canSee(viewer, target)
                || !isWithinHold(viewer, hunter)) return false;

        if (delta.horizontalDistanceSqr() > 1.0E-10) {
            float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
            viewer.setYRot(pullRotation(viewer.getYRot(), yaw, intensity));
        }
        float pitch = (float) Math.toDegrees(Math.atan2(-delta.y, delta.horizontalDistance()));
        viewer.setXRot(Math.clamp(pullRotation(viewer.getXRot(), pitch, intensity), -90.0F, 90.0F));
        return true;
    }

    static float pullRotation(float current, float target, float intensity) {
        // Bounded even at full strength so deliberate input can outrun it.
        float strength = Math.clamp(intensity, 0.0F, 1.0F);
        float maxStep = 8.0F + 4.0F * strength;
        float offset = Mth.wrapDegrees(target - current) * (0.72F + 0.16F * strength);
        return current + Math.clamp(offset, -maxStep, maxStep);
    }

    static boolean isLookingAt(Player viewer, LivingEntity hunter) {
        Vec3 start = viewer.getEyePosition();
        // Server head animation can lag behind the rotation sent by the local player.
        Vec3 look = viewer.getLookAngle();
        Vec3 end = start.add(look.scale(HunterMod.STARE_RANGE + 3.0D));
        double unit = scale(hunter) / 16.0D;
        Vec3 neck = neck(hunter);
        // Overlap at the neck so the pull from the torso to the moving mask never crosses a gap.
        AABB body = new AABB(neck.add(-6 * unit, -18 * unit, -6 * unit),
                             neck.add(6 * unit, 2 * unit, 6 * unit));
        AABB head = new AABB(neck, eyes(hunter)).inflate(5 * unit);
        if (visibleHit(viewer, start, end, body) || visibleHit(viewer, start, end, head)) {
            return true;
        }

        // Retain the original angular tolerance for distant hunters.
        Vec3 toHunter = hunter.getEyePosition().subtract(start);
        return look.dot(toHunter.normalize()) >= 0.985D && viewer.hasLineOfSight(hunter);
    }

    private static boolean visibleHit(Player viewer, Vec3 start, Vec3 end, AABB box) {
        Vec3 hit = box.clip(start, end).orElse(null);
        return hit != null && canSee(viewer, hit);
    }

    static boolean canSee(Player viewer, Vec3 point) {
        return viewer.level().clip(new ClipContext(viewer.getEyePosition(), point,
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.MISS;
    }
}
