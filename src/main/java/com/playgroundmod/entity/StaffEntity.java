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
 * Story characters who aren't contestants or guards. Role picks the texture:
 * 0 = The Conductor (the host: white suit, gold mask), 1 = The Gentleman (the recruiter, grey suit),
 * 2 = a VIP (golden animal mask, silk robe), 3 = a driver (black cap).
 * Invulnerable unless {@link #mortal} (the Conductor can be fought in the uprising).
 */
public class StaffEntity extends PathAwareEntity {
    public static final int CONDUCTOR = 0, GENTLEMAN = 1, VIP = 2, DRIVER = 3;
    private static final TrackedData<Integer> ROLE = DataTracker.registerData(StaffEntity.class, TrackedDataHandlerRegistry.INTEGER);
    public boolean mortal;

    public StaffEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 60)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 8);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(ROLE, 0);
    }

    public int getRole() { return dataTracker.get(ROLE); }
    public void setRole(int r) { dataTracker.set(ROLE, r); }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return mortal && super.damage(source, amount);
    }

    @Override public boolean shouldSave() { return false; }
    @Override public boolean cannotDespawn() { return true; }
    @Override protected boolean isDisallowedInPeaceful() { return false; }
    @Override public boolean isPushable() { return false; }
}
