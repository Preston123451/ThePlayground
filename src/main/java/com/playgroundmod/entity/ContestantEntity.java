package com.playgroundmod.entity;

import com.playgroundmod.game.Roster;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * A contestant NPC. It has no goals of its own: the running game drives it through the public
 * "directive" fields every tick (where to go, how fast, whether to freeze, whom to fight).
 * Its personality lives in {@link #data} (skill, reaction time, aggression) which games read to make
 * decisions, so the same character plays consistently from game to game.
 */
public class ContestantEntity extends PathAwareEntity {
    private static final TrackedData<Integer> VARIANT = DataTracker.registerData(ContestantEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> NUMBER = DataTracker.registerData(ContestantEntity.class, TrackedDataHandlerRegistry.INTEGER);
    /** 0 = normal, 1 = hands raised (surrender / cheering), 2 = pulling (tug of war), 3 = cowering. */
    private static final TrackedData<Integer> POSE = DataTracker.registerData(ContestantEntity.class, TrackedDataHandlerRegistry.INTEGER);

    public Roster.Member data;

    // ---- directives, set by the running game ----
    /** Walk/run here (straight line, no pathfinding). Null = stand. */
    @Nullable public Vec3d goal;
    /** Speed multiplier for {@link #goal}; 1.0 = walk, ~1.5 = sprint. */
    public double goalSpeed = 1.0;
    /** Use the pathfinder for {@link #goal} instead of a straight line (indoors, mazes). */
    public boolean usePath;
    /** Freeze completely: no movement, no head turning. */
    public boolean frozen;
    /** Chase and punch this entity. */
    @Nullable public LivingEntity fightTarget;
    /** Look at this entity while idle. */
    @Nullable public Entity lookTarget;
    /** Jump whenever on the ground (set for one tick to hop). */
    public boolean wantJump;
    /** Free-form per-game scratch values. */
    public double memoA, memoB;
    /** Marked for elimination (a guard is about to shoot). Set by Session.eliminate; games should leave it alone. */
    public boolean doomed;
    public int timer;

    private int attackCooldown;

    public ContestantEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 20)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.27)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 3)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48)
                .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(VARIANT, 0);
        builder.add(NUMBER, 0);
        builder.add(POSE, 0);
    }

    public void bind(Roster.Member member) {
        this.data = member;
        dataTracker.set(VARIANT, member.variant);
        dataTracker.set(NUMBER, member.number);
        setCustomName(Text.literal(String.format("%03d", member.number)).formatted(member.named() ? Formatting.GOLD : Formatting.WHITE)
                .append(member.named() ? Text.literal(" " + member.name).formatted(Formatting.YELLOW) : Text.empty()));
        setCustomNameVisible(false);
        var speed = getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(0.25 + member.speed * 0.06);
        var dmg = getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        if (dmg != null) dmg.setBaseValue(2 + member.strength * 4);
        var hp = getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) { hp.setBaseValue(16 + member.strength * 16); setHealth(getMaxHealth()); }
    }

    public int getVariant() { return dataTracker.get(VARIANT); }
    public int getNumber() { return dataTracker.get(NUMBER); }
    public int getPoseId() { return dataTracker.get(POSE); }
    public void setPoseId(int p) { dataTracker.set(POSE, p); }

    public String tag() {
        return data != null ? data.tag() : String.format("%03d", getNumber());
    }

    /** Clear every directive (call when a game hands control over). */
    public void resetDirectives() {
        goal = null; goalSpeed = 1.0; usePath = false; frozen = false; fightTarget = null; lookTarget = null;
        wantJump = false; memoA = memoB = 0; timer = 0;
        setPoseId(0);
        getNavigation().stop();
    }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient || isDead()) return;
        if (attackCooldown > 0) attackCooldown--;
        if (frozen) {
            getNavigation().stop();
            getMoveControl().moveTo(getX(), getY(), getZ(), 0);
            setVelocity(0, Math.min(getVelocity().y, 0), 0);
            setSprinting(false);
            return;
        }
        if (fightTarget != null) {
            if (!fightTarget.isAlive() || fightTarget.isRemoved()) { fightTarget = null; return; }
            getLookControl().lookAt(fightTarget, 40, 40);
            double d = squaredDistanceTo(fightTarget);
            if (d > 2.2 * 2.2) {
                if (usePath) getNavigation().startMovingTo(fightTarget, goalSpeed);
                else getMoveControl().moveTo(fightTarget.getX(), fightTarget.getY(), fightTarget.getZ(), goalSpeed);
            } else if (attackCooldown == 0) {
                swingHand(Hand.MAIN_HAND);
                tryAttack(fightTarget);
                attackCooldown = 12 + (data != null ? (int) ((1 - data.skill) * 10) : 6);
            }
            setSprinting(goalSpeed > 1.2);
            return;
        }
        if (goal != null) {
            double dx = goal.x - getX(), dz = goal.z - getZ();
            if (dx * dx + dz * dz < 0.3 * 0.3 && Math.abs(goal.y - getY()) < 1.5) {
                getNavigation().stop();
                getMoveControl().moveTo(getX(), getY(), getZ(), 0);
                setSprinting(false);
            } else if (usePath) {
                if (getNavigation().isIdle() || age % 20 == 0) getNavigation().startMovingTo(goal.x, goal.y, goal.z, goalSpeed);
                setSprinting(goalSpeed > 1.2);
            } else {
                getMoveControl().moveTo(goal.x, goal.y, goal.z, goalSpeed);
                float yaw = (float) (MathHelper.atan2(dz, dx) * 57.2957763671875) - 90.0f;
                setYaw(yaw); setHeadYaw(yaw); setBodyYaw(yaw);
                setSprinting(goalSpeed > 1.2);
            }
        } else {
            setSprinting(false);
        }
        if (wantJump && isOnGround()) {
            getJumpControl().setActive();
            wantJump = false;
        }
        if (lookTarget != null && goal == null) getLookControl().lookAt(lookTarget, 30, 30);
    }

    /** Shove another entity away from this one (used by aggressive players: pushing during red light, off bridges...). */
    public void shove(Entity other, double strength) {
        swingHand(Hand.MAIN_HAND);
        Vec3d dir = other.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (dir.lengthSquared() < 1e-4) dir = getRotationVector();
        dir = dir.normalize().multiply(strength);
        other.addVelocity(dir.x, 0.18 * strength, dir.z);
        other.velocityModified = true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        // Contestants don't fall-damage each other to death in the dorm etc.; the game decides who dies.
        return super.damage(source, amount);
    }

    @Override public boolean shouldSave() { return false; }
    @Override public boolean cannotDespawn() { return true; }
    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
    @Override protected boolean isDisallowedInPeaceful() { return false; }
    @Override public boolean isPushable() { return true; }
    @Override public boolean canBeLeashed() { return false; }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (getWorld() instanceof ServerWorld sw) com.playgroundmod.game.Sessions.onContestantDeath(sw, this);
    }
}
