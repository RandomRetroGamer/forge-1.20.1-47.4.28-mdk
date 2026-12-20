package com.example.hunter;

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

    static boolean isLookingAt(Player viewer, LivingEntity hunter) {
        Vec3 start = viewer.getEyePosition();
        Vec3 look = viewer.getViewVector(1.0F);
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
