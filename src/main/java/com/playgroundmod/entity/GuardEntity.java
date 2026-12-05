package com.playgroundmod.entity;

import com.playgroundmod.item.Guns;
import com.playgroundmod.item.ModItems;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A masked guard in a crimson jumpsuit. Variant = mask suit: 0 spade (soldier), 1 club (worker), 2 diamond (manager).
 * Guards are puppets of the game ({@link #execute}) unless {@link #hostile} is set (the uprising), in which case they
 * hunt and shoot whatever is in {@link #huntTarget}.
 */
public class GuardEntity extends PathAwareEntity {
    private static final TrackedData<Integer> VARIANT = DataTracker.registerData(GuardEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Boolean> AIMING = DataTracker.registerData(GuardEntity.class, TrackedDataHandlerRegistry.BOOLEAN);

    /** Queued executions: a guard told to shoot several people shoots them one after another. */
    private final java.util.ArrayDeque<LivingEntity> queue = new java.util.ArrayDeque<>();
    @Nullable private LivingEntity pendingTarget;
    private int fireDelay;
    private int aimTicks;
    @Nullable public Vec3d post;
    /** Uprising mode: actively fights. */
    public boolean hostile;
    @Nullable public LivingEntity huntTarget;
    public float accuracy = 0.85f;
    private int shotCooldown;
    /** Ticks the current target has been in sight; guards must aim before the first shot. */
    private int sightTicks;

    public GuardEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        setPersistent();
        equipStack(EquipmentSlot.MAINHAND, new ItemStack(ModItems.GUARD_RIFLE));
        setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 30)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 64)
                .add(EntityAttributes.GENERIC_ARMOR, 6)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(VARIANT, 0);
        builder.add(AIMING, false);
    }

    public int getVariant() { return dataTracker.get(VARIANT); }
    public void setVariant(int v) { dataTracker.set(VARIANT, v); }
    public boolean isAiming() { return dataTracker.get(AIMING); }

    /** Raise the rifle and shoot {@code target} after a short aim (delay ticks). Kills contestants outright. */
    public void execute(LivingEntity target, int delay) {
        if (pendingTarget != null && pendingTarget != target) {
            if (!queue.contains(target)) queue.add(target);
            return;
        }
        pendingTarget = target;
        fireDelay = Math.max(1, delay);
        dataTracker.set(AIMING, true);
        aimTicks = fireDelay + 15;
    }

    public boolean busy() { return pendingTarget != null || !queue.isEmpty(); }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        if (shotCooldown > 0) shotCooldown--;
        if (pendingTarget != null) {
            getLookControl().lookAt(pendingTarget, 90, 90);
            faceTowards(pendingTarget.getEyePos());
            if (--fireDelay <= 0) {
                if (pendingTarget.isAlive()) {
                    Guns.fireAt((ServerWorld) getWorld(), this, pendingTarget, Guns.RIFLE, true);
                }
                pendingTarget = null;
                while (!queue.isEmpty()) {
                    LivingEntity next = queue.poll();
                    if (next.isAlive()) {
                        pendingTarget = next;
                        fireDelay = 4 + random.nextInt(4);
                        aimTicks = fireDelay + 15;
                        break;
                    }
                }
            }
        }
        if (aimTicks > 0 && --aimTicks == 0 && !hostile) dataTracker.set(AIMING, false);

        if (hostile) {
            LivingEntity t = huntTarget;
            if (t == null || !t.isAlive()) return;
            getLookControl().lookAt(t, 60, 60);
            double d = squaredDistanceTo(t);
            boolean sees = canSee(t);
            if (d > 14 * 14 || !sees) getNavigation().startMovingTo(t, 1.15);
            else if (d < 6 * 6) getNavigation().stop();
            dataTracker.set(AIMING, sees && d < 30 * 30);
            sightTicks = sees ? sightTicks + 1 : 0;
            if (sees && sightTicks > 18 && shotCooldown == 0 && d < 30 * 30) {
                faceTowards(t.getEyePos());
                Guns.fireAt((ServerWorld) getWorld(), this, t, Guns.RIFLE, random.nextFloat() < accuracy);
                // Short bursts with pauses: a window to pop out of cover and shoot back.
                shotCooldown = random.nextInt(4) == 0 ? 30 + random.nextInt(20) : 12 + random.nextInt(14);
            }
        } else if (post != null && pendingTarget == null && squaredDistanceTo(post) > 1.0) {
            getNavigation().startMovingTo(post.x, post.y, post.z, 1.0);
        }
    }

    private void faceTowards(Vec3d p) {
        double dx = p.x - getX(), dz = p.z - getZ();
        float yaw = (float) (MathHelper.atan2(dz, dx) * 57.2957763671875) - 90.0f;
        setYaw(yaw); setBodyYaw(yaw); setHeadYaw(yaw);
    }

    @Override public boolean shouldSave() { return false; }
    @Override public boolean cannotDespawn() { return true; }
    @Override protected boolean isDisallowedInPeaceful() { return false; }
    @Override public boolean isPushable() { return hostile; }
    @Override public boolean isInvulnerable() { return !hostile; }
}
