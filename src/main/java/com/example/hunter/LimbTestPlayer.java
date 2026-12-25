package com.example.hunter;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// A temporary player-sized target, never added to the server's list of online players.
final class LimbTestPlayer extends Mob {
    private static final EntityDataAccessor<Integer> LOST =
        SynchedEntityData.defineId(LimbTestPlayer.class, EntityDataSerializers.INT);

    LimbTestPlayer(EntityType<? extends LimbTestPlayer> type, Level level) {
        super(type, level);
        // This base Mob has no movement goals. Keep physics enabled so it can fall.
        setPersistenceRequired();
        setCustomName(Component.literal("Test Player"));
        setCustomNameVisible(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOST, 0);
    }

    int lost() {
        return entityData.get(LOST);
    }

    void setLost(int count) {
        entityData.set(LOST, count);
        if (count == 4) setPose(Pose.SWIMMING);
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return pose == Pose.SWIMMING ? EntityDimensions.scalable(0.6F, 0.6F) : super.getDefaultDimensions(pose);
    }

    static int spawn(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var level = player.level();
        var target = new LimbTestPlayer(HunterMod.TEST_PLAYER.get(), level);
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 pos = player.position().add(forward.scale(3));
        float yaw = player.getYRot() + 180;
        target.snapTo(pos.x, pos.y, pos.z, yaw, 0);
        target.setYHeadRot(yaw);
        target.setYBodyRot(yaw);
        if (!level.noCollision(target) || !level.addFreshEntity(target)) {
            source.sendFailure(Component.literal("Could not spawn the test player. Try facing an open area."));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(
            "As the Mad God, grab the Test Player and attack five times. /hunter test player remove clears nearby targets."), false);
        return 1;
    }

    static int removeNearby(CommandSourceStack source) throws CommandSyntaxException {
        var player = source.getPlayerOrException();
        var targets = player.level().getEntitiesOfClass(LimbTestPlayer.class, player.getBoundingBox().inflate(64));
        targets.forEach(Entity::discard);
        source.sendSuccess(() -> Component.literal("Removed " + targets.size() + " nearby test player(s)."), false);
        return targets.size();
    }
}
