package com.playgroundmod.game;

import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtHelper;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

/**
 * Display-entity props: scaled blocks and floating text that can move smoothly (vans, ropes, rotating
 * platforms, giant signs). Spawned through {@link Session#prop} so they vanish when the step ends.
 */
public final class Props {
    /** A block scaled by (sx, sy, sz), its min corner at {@code pos}. {@code lerp} = teleport interpolation ticks. */
    public static DisplayEntity.BlockDisplayEntity block(Session s, Vec3d pos, BlockState state, float sx, float sy, float sz, int lerp) {
        NbtCompound n = new NbtCompound();
        n.putString("id", "minecraft:block_display");
        n.put("block_state", NbtHelper.fromBlockState(state));
        n.put("transformation", transform(0, 0, 0, sx, sy, sz));
        n.putInt("teleport_duration", lerp);
        n.putFloat("view_range", 4f);
        Entity e = EntityType.getEntityFromNbt(n, s.world).orElseThrow();
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0, 0);
        s.world.spawnEntity(e);
        return s.prop((DisplayEntity.BlockDisplayEntity) e);
    }

    /** Same, but the block is offset by (ox, oy, oz) from the entity origin (so it rotates around the origin). */
    public static DisplayEntity.BlockDisplayEntity blockOffset(Session s, Vec3d pos, BlockState state, float ox, float oy, float oz,
                                                               float sx, float sy, float sz, int lerp) {
        NbtCompound n = new NbtCompound();
        n.putString("id", "minecraft:block_display");
        n.put("block_state", NbtHelper.fromBlockState(state));
        n.put("transformation", transform(ox, oy, oz, sx, sy, sz));
        n.putInt("teleport_duration", lerp);
        n.putFloat("view_range", 4f);
        Entity e = EntityType.getEntityFromNbt(n, s.world).orElseThrow();
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0, 0);
        s.world.spawnEntity(e);
        return s.prop((DisplayEntity.BlockDisplayEntity) e);
    }

    /** Floating text, always facing the camera. {@code argb} background (0 = none). */
    public static DisplayEntity.TextDisplayEntity text(Session s, Vec3d pos, Text text, float scale, int argb) {
        NbtCompound n = new NbtCompound();
        n.putString("id", "minecraft:text_display");
        n.putString("text", Text.Serialization.toJsonString(text, s.world.getRegistryManager()));
        n.putString("billboard", "center");
        n.putInt("background", argb);
        n.putInt("line_width", 400);
        n.putString("alignment", "center");
        n.put("transformation", transform(0, 0, 0, scale, scale, scale));
        n.putFloat("view_range", 4f);
        Entity e = EntityType.getEntityFromNbt(n, s.world).orElseThrow();
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0, 0);
        s.world.spawnEntity(e);
        return s.prop((DisplayEntity.TextDisplayEntity) e);
    }

    /** Same as text() but fixed (not billboarded), facing {@code yaw}. For wall signs. */
    public static DisplayEntity.TextDisplayEntity sign(Session s, Vec3d pos, float yaw, Text text, float scale, int argb) {
        DisplayEntity.TextDisplayEntity e = text(s, pos, text, scale, argb);
        NbtCompound n = new NbtCompound();
        e.writeNbt(n);
        n.putString("billboard", "fixed");
        e.readNbt(n);
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0);
        return e;
    }

    /** Move a display smoothly (uses its teleport_duration). */
    public static void move(Entity e, Vec3d pos, float yaw) {
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, e.getPitch());
    }

    static NbtCompound transform(float tx, float ty, float tz, float sx, float sy, float sz) {
        NbtCompound t = new NbtCompound();
        t.put("translation", new NbtFloatArrayCompat(tx, ty, tz).list());
        t.put("left_rotation", new NbtFloatArrayCompat(0, 0, 0, 1).list());
        t.put("scale", new NbtFloatArrayCompat(sx, sy, sz).list());
        t.put("right_rotation", new NbtFloatArrayCompat(0, 0, 0, 1).list());
        return t;
    }

    /** Vanilla's transformation codec accepts lists of floats. */
    private record NbtFloatArrayCompat(float... v) {
        NbtList list() {
            NbtList l = new NbtList();
            for (float f : v) l.add(net.minecraft.nbt.NbtFloat.of(f));
            return l;
        }
    }

}
