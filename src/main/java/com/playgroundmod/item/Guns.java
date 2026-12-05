package com.playgroundmod.item;

import com.playgroundmod.ModSounds;
import com.playgroundmod.net.Net;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.joml.Vector3f;

/** Hitscan gunplay shared by players and guards. */
public final class Guns {
    public record Spec(String name, float damage, double range, float spread, int magazine, int fireInterval,
                       int reloadTicks, SoundEvent sound, float recoil, boolean automatic) {}

    public static final Spec RIFLE = new Spec("rifle", 6f, 72, 1.6f, 30, 3, 36, ModSounds.RIFLE_SHOT, 1.6f, true);
    public static final Spec PISTOL = new Spec("pistol", 11f, 56, 0.6f, 8, 7, 28, ModSounds.PISTOL_SHOT, 4.5f, false);

    private static final DustParticleEffect TRACER = new DustParticleEffect(new Vector3f(1.0f, 0.9f, 0.55f), 0.45f);
    private static final DustParticleEffect BLOOD = new DustParticleEffect(new Vector3f(0.55f, 0.02f, 0.04f), 1.2f);

    public static void init() {
        Net.onAction("reload", (player, data) -> {
            ItemStack stack = player.getMainHandStack();
            if (stack.getItem() instanceof GunItem gun) gun.reload(player, stack);
        });
    }

    /** A guard (or any mob) fires at a target. {@code hit} decides whether the shot connects. */
    public static void fireAt(ServerWorld world, LivingEntity shooter, LivingEntity target, Spec spec, boolean hit) {
        Vec3d from = shooter.getEyePos().add(shooter.getRotationVector().multiply(0.6)).add(0, -0.15, 0);
        Vec3d aim = target.getPos().add(0, target.getHeight() * 0.65, 0);
        Vec3d dir = aim.subtract(from).normalize();
        if (!hit) dir = dir.add(world.random.nextGaussian() * 0.08, world.random.nextGaussian() * 0.05, world.random.nextGaussian() * 0.08).normalize();
        fire(world, shooter, from, dir, spec, hit ? target : null);
    }

    /** Fire one bullet. If {@code guaranteed} is set, that entity is hit regardless of the trace (executions). */
    public static void fire(ServerWorld world, LivingEntity shooter, Vec3d from, Vec3d dir, Spec spec, Entity guaranteed) {
        Vec3d to = from.add(dir.multiply(spec.range()));
        BlockHitResult bhit = world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, shooter));
        Vec3d end = bhit.getType() == HitResult.Type.MISS ? to : bhit.getPos();
        Entity victim = guaranteed;
        Vec3d hitPos = victim != null ? victim.getPos().add(0, victim.getHeight() * 0.65, 0) : null;
        if (victim == null) {
            EntityHitResult ehit = ProjectileUtil.raycast(shooter, from, end, new Box(from, end).expand(1.0),
                    e -> e.isAlive() && e.canHit() && e != shooter && !e.isSpectator(), from.squaredDistanceTo(end));
            if (ehit != null) { victim = ehit.getEntity(); hitPos = ehit.getPos(); end = hitPos; }
        } else {
            end = hitPos;
        }

        world.playSound(null, from.x, from.y, from.z, spec.sound(), SoundCategory.HOSTILE, spec == PISTOL ? 3.5f : 4.0f,
                0.92f + world.random.nextFloat() * 0.16f);
        // Muzzle flash + smoke.
        Vec3d muzzle = from.add(dir.multiply(0.8));
        world.spawnParticles(ParticleTypes.FLAME, muzzle.x, muzzle.y, muzzle.z, 2, 0.03, 0.03, 0.03, 0.01);
        world.spawnParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 3, 0.04, 0.04, 0.04, 0.01);
        world.spawnParticles(ParticleTypes.WAX_OFF, muzzle.x, muzzle.y, muzzle.z, 2, 0.05, 0.05, 0.05, 0.0);
        // Tracer.
        double len = end.distanceTo(muzzle);
        for (double d = 1.2; d < len; d += 0.9) {
            Vec3d p = muzzle.add(dir.multiply(d));
            world.spawnParticles(TRACER, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }

        if (victim != null) {
            DamageSource src = shooter instanceof PlayerEntity pl ? world.getDamageSources().playerAttack(pl) : world.getDamageSources().mobAttack(shooter);
            float dmg = guaranteed != null ? 1000f : spec.damage();
            if (guaranteed == null && victim instanceof PlayerEntity) {
                if (shooter instanceof com.playgroundmod.entity.GuardEntity) dmg *= 0.35f;      // ~2 per rifle hit
                else if (shooter instanceof com.playgroundmod.entity.StaffEntity) dmg *= 0.55f; // ~6 per pistol hit
            }
            if (guaranteed != null && victim instanceof LivingEntity le) le.timeUntilRegen = 0;
            victim.damage(src, dmg);
            if (victim instanceof LivingEntity le) {
                le.timeUntilRegen = Math.min(le.timeUntilRegen, 4);
                le.takeKnockback(guaranteed != null ? 0.6 : 0.15, -dir.x, -dir.z);
            }
            world.spawnParticles(BLOOD, end.x, end.y, end.z, 14, 0.18, 0.22, 0.18, 0.05);
        } else if (bhit.getType() == HitResult.Type.BLOCK) {
            BlockState state = world.getBlockState(bhit.getBlockPos());
            Vec3d p = bhit.getPos();
            world.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state), p.x, p.y, p.z, 8, 0.05, 0.05, 0.05, 0.1);
            world.spawnParticles(ParticleTypes.SMOKE, p.x, p.y, p.z, 2, 0.02, 0.02, 0.02, 0.01);
        }
    }

    /** Player trigger pull (server side). */
    public static void playerFire(ServerPlayerEntity player, Spec spec) {
        Vec3d from = player.getEyePos();
        float spread = spec.spread() * (player.isSneaking() ? 0.35f : 1f) * (player.isSprinting() ? 2f : 1f);
        Vec3d dir = Vec3d.fromPolar(player.getPitch() + (float) player.getRandom().nextGaussian() * spread * 0.5f,
                player.getYaw() + (float) player.getRandom().nextGaussian() * spread * 0.5f);
        fire(player.getServerWorld(), player, from.add(dir.multiply(0.2)), dir, spec, null);
        NbtCompound kick = new NbtCompound();
        kick.putFloat("recoil", spec.recoil());
        Net.send(player, "recoil", kick);
        player.swingHand(Hand.MAIN_HAND, true);
    }
}
