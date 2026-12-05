package com.playgroundmod.entity;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.world.World;

/**
 * Miss Pip: a ten-block-tall wind-up music-box girl. She stands with her back to the field while she sings
 * and spins her head around to watch. {@code watching} drives the head turn and her glowing eyes on the client.
 */
public class DollEntity extends PathAwareEntity {
    private static final TrackedData<Boolean> WATCHING = DataTracker.registerData(DollEntity.class, TrackedDataHandlerRegistry.BOOLEAN);
    /** Client-side head turn, 0 = facing the tree (away), 1 = facing the field. */
    public float turn, prevTurn;

    public DollEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setPersistent();
        setNoGravity(true);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 1000);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(WATCHING, false);
    }

    public boolean isWatching() { return dataTracker.get(WATCHING); }
    public void setWatching(boolean w) { dataTracker.set(WATCHING, w); }

    @Override
    public void tick() {
        super.tick();
        setVelocity(0, 0, 0);
        if (getWorld().isClient) {
            prevTurn = turn;
            float target = isWatching() ? 1f : 0f;
            // Snappy, slightly mechanical turn: fast with a small overshoot-free ease.
            turn += (target - turn) * 0.28f;
            if (Math.abs(target - turn) < 0.01f) turn = target;
        }
    }

    @Override public boolean damage(DamageSource source, float amount) { return false; }
    @Override public boolean shouldSave() { return false; }
    @Override public boolean cannotDespawn() { return true; }
    @Override protected boolean isDisallowedInPeaceful() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isCollidable() { return true; }
}
