package com.playgroundmod.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A drivable car. Right-click to get in, W/S for throttle and brake/reverse, A/D to steer, sneak to get out.
 * Driven client-side like a horse, so it feels responsive.
 */
public class CarEntity extends MobEntity {
    private float speed;
    /** Client: wheel spin for the renderer. */
    public float wheelSpin, prevWheelSpin;

    public CarEntity(EntityType<? extends MobEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 100)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.0)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (!hasPassengers() && !player.isSneaking()) {
            if (!getWorld().isClient) player.startRiding(this);
            return ActionResult.success(getWorld().isClient);
        }
        return ActionResult.PASS;
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }

    @Override
    protected void tickControlled(PlayerEntity driver, Vec3d input) {
        super.tickControlled(driver, input);
        float fwd = driver.forwardSpeed;
        float side = driver.sidewaysSpeed;
        if (fwd > 0) speed = Math.min(0.62f, speed + 0.018f);
        else if (fwd < 0) speed = speed > 0.02f ? speed - 0.04f : Math.max(-0.2f, speed - 0.01f);
        else speed *= 0.97f;
        if (Math.abs(speed) < 0.003f) speed = 0;
        if (Math.abs(speed) > 0.01f) {
            float turn = side * 4.2f * Math.signum(speed) * Math.min(1f, Math.abs(speed) / 0.25f);
            setYaw(getYaw() - turn);
            driver.setYaw(driver.getYaw() - turn);
        }
        prevYaw = getYaw();
        bodyYaw = getYaw();
        headYaw = getYaw();
    }

    @Override
    protected Vec3d getControlledMovementInput(PlayerEntity driver, Vec3d input) {
        return new Vec3d(0, 0, Math.signum(speed));
    }

    @Override
    protected float getSaddledSpeed(PlayerEntity driver) {
        return Math.abs(speed);
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) {
            prevWheelSpin = wheelSpin;
            Vec3d v = getVelocity();
            wheelSpin += (float) Math.sqrt(v.x * v.x + v.z * v.z) * 2.5f * (speed >= 0 ? 1 : -1);
        }
        if (!hasPassengers()) speed *= 0.9f;
        if (!getWorld().isClient && Math.abs(speed) > 0.25f && age % 6 == 0) {
            getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_MINECART_RIDING, SoundCategory.NEUTRAL, 0.15f, 0.5f + Math.abs(speed));
        }
    }

    @Override
    protected Vec3d getPassengerAttachmentPos(Entity passenger, EntityDimensions dimensions, float scaleFactor) {
        // Driver's seat: front-left.
        float yawRad = getYaw() * MathHelper.RADIANS_PER_DEGREE;
        double sx = 0.45, sz = 0.2;
        return new Vec3d(sx * MathHelper.cos(yawRad) - sz * MathHelper.sin(yawRad), 0.35,
                sx * MathHelper.sin(yawRad) + sz * MathHelper.cos(yawRad));
    }

    public float speed() { return speed; }

    @Override public boolean damage(DamageSource source, float amount) { return false; }
    @Override public boolean shouldSave() { return false; }
    @Override public boolean cannotDespawn() { return true; }
    @Override protected boolean isDisallowedInPeaceful() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isCollidable() { return true; }
    @Override protected void initGoals() {}
}
