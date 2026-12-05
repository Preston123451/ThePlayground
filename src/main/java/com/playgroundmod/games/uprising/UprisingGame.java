package com.playgroundmod.games.uprising;

import com.playgroundmod.ModSounds;
import com.playgroundmod.block.ModBlocks;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.game.Arena;
import com.playgroundmod.game.Cast;
import com.playgroundmod.game.Choice;
import com.playgroundmod.game.Cutscene;
import com.playgroundmod.game.Game;
import com.playgroundmod.game.Roster;
import com.playgroundmod.game.Session;
import com.playgroundmod.item.Guns;
import com.playgroundmod.item.ModItems;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The uprising (optional: only if you vote REBEL). Fight from the holding hall down a corridor, through the
 * guards' barracks, up the stairwell and into the control room, where the Conductor waits with his pistol.
 * Rebels follow you and shoot back. Fall, and you're captured: try again, or accept it and go back to the games.
 */
public class UprisingGame extends Game {
    public static void commonInit() {}

    private final List<ContestantEntity> rebels = new ArrayList<>();
    private final boolean[] zoneSpawned = new boolean[4];
    private StaffEntity conductor;
    private boolean conductorAngry, won, captured;
    private int conductorCd, conductorMove;
    private int reinforceT;

    @Override public String title() { return "Uprising"; }
    @Override public String rules() { return "Take the control room. Bring down the Conductor."; }

    // Key positions (relative).
    private Vec3d start() { return at(15.5, 1, 8.5); }
    private Vec3d controlDesk() { return at(35.5, 12, 189.5); }

    @Override
    public void begin() {
        build();
        s.clearHud();
        s.hud().putString("game", "UPRISING");
        s.hud().putInt("time", 18000);
        s.markHud();
        for (ServerPlayerEntity p : s.players()) {
            s.dress(p);
            p.getInventory().insertStack(new ItemStack(ModItems.GUARD_RIFLE));
            p.getInventory().insertStack(new ItemStack(ModItems.RIFLE_MAGAZINE, 6));
            p.getInventory().insertStack(new ItemStack(Items.GOLDEN_APPLE, 6));
            p.equipStack(net.minecraft.entity.EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.RESISTANCE, 20 * 60 * 20, 0, false, false, true));
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.REGENERATION, 20 * 60 * 20, 0, false, false, true));
            s.teleport(p, start(), 0, 0);
        }
        // Volunteers: the Sergeant plus the angriest and strongest.
        int allies = switch (s.season) { case 1 -> 4; case 2 -> 6; default -> 5; };
        List<Roster.Member> pool = new ArrayList<>(s.roster.members);
        pool.sort(Comparator.comparingDouble((Roster.Member m) -> -(m.name.equals("Sergeant Okafor") ? 10 : m.aggression + m.strength)));
        for (int i = 0; i < Math.min(allies, pool.size()); i++) {
            Vec3d p = start().add((i % 3 - 1) * 2.0, 0, -2 - (i / 3) * 2.0);
            ContestantEntity c = s.spawn(pool.get(i), p, 0);
            c.equipStack(EquipmentSlot.MAINHAND, new ItemStack(ModItems.GUARD_RIFLE));
            c.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
            c.usePath = true;
            rebels.add(c);
        }
        spawnZone(0);
        ContestantEntity sarge = s.npcNamed("Sergeant Okafor");
        Vec3d st = start();
        Cutscene intro = new Cutscene()
                .shot(st.add(-8, 6, -6), st.add(-4, 4, 4), st, st.add(0, 1, 10), 100).fadeIn(20)
                .title("UPRISING", "Take the control room.")
                .during(5, () -> s.sound(ModSounds.ALARM, 1f, 1f));
        if (sarge != null) intro.hold(sarge.getPos().add(2, 1.8, 2.5), sarge.getPos().add(0, 1.5, 0), 150).lookAt(sarge, 1.6)
                .say("Sergeant Okafor", Cast.FRIEND, "Corridor. Barracks. Stairs. Control room. We don't stop moving.")
                .say("Sergeant Okafor", Cast.FRIEND, "Short bursts. Crouch to steady your aim. R to reload. Go!");
        else intro.hold(st.add(0, 3, 6), st.add(0, 1.5, 20), 100)
                .say("", Cast.YOU, "The masks are already coming. There's only one way to go: forward.");
        s.playCutscene(intro, this::play);
    }

    private void play() {
        s.hud().putString("objective", "Fight through the corridor and the barracks, up the stairs, into the control room.");
        s.markHud();
        reinforceT = 0;
    }

    // ------------------------------------------------------------------ build

    private void build() {
        Arena a = new Arena(s.world, origin);
        BlockState floor = ModBlocks.FACILITY_CONCRETE.getDefaultState();
        BlockState wall = ModBlocks.DORM_WALL.getDefaultState();
        BlockState ceil = ModBlocks.FACILITY_CONCRETE.getDefaultState();
        a.clear(-2, -1, -2, 64, 24, 200);
        // A: holding hall
        a.room(0, 0, 0, 30, 8, 20, ModBlocks.DORM_TILE.getDefaultState(), wall, ceil);
        // Corridor 1
        a.room(11, 0, 20, 19, 6, 70, floor, wall, ceil);
        // B: barracks
        a.room(0, 0, 70, 40, 8, 100, ModBlocks.DORM_TILE.getDefaultState(), wall, ceil);
        // Stairwell
        a.room(30, 0, 100, 40, 18, 112, floor, ModBlocks.PASTEL_PINK.getDefaultState(), ceil);
        // Upper corridor C
        a.room(30, 10, 112, 40, 16, 160, floor, wall, ceil);
        // D: control room
        a.room(10, 10, 160, 60, 20, 196, ModBlocks.FACILITY_CONCRETE.getDefaultState(), ModBlocks.FACILITY_CONCRETE.getDefaultState(), ceil);
        // Openings
        a.clear(13, 1, 20, 17, 4, 20);
        a.clear(13, 1, 70, 17, 4, 70);
        a.clear(31, 1, 100, 39, 6, 100);
        a.clear(31, 11, 112, 39, 14, 112);
        a.clear(31, 11, 160, 39, 15, 160);
        // Stairs up to y=10
        BlockState step = Blocks.QUARTZ_STAIRS.getDefaultState().with(net.minecraft.block.StairsBlock.FACING, net.minecraft.util.math.Direction.SOUTH);
        for (int k = 0; k < 10; k++) {
            if (k > 0) a.fill(31, 1, 101 + k, 39, k, 101 + k, ModBlocks.PASTEL_MINT.getDefaultState());
            a.fill(31, k + 1, 101 + k, 39, k + 1, 101 + k, step);
        }
        a.fill(31, 1, 111, 39, 10, 111, ModBlocks.PASTEL_MINT.getDefaultState());
        // Cover in corridor 1 and C
        for (int z = 28; z < 68; z += 8) {
            int x = (z / 8) % 2 == 0 ? 12 : 16;
            a.fill(x, 1, z, x + 2, 2, z, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        }
        for (int z = 120; z < 158; z += 9) {
            int x = (z / 9) % 2 == 0 ? 31 : 36;
            a.fill(x, 11, z, x + 3, 12, z, ModBlocks.FACILITY_CONCRETE.getDefaultState());
        }
        // Barracks: bunks and lockers
        for (int x = 2; x < 38; x += 6) {
            for (int z = 74; z < 97; z += 7) {
                if (x >= 12 && x <= 18 && z < 80) continue;
                a.fill(x, 1, z, x, 4, z, ModBlocks.BUNK_FRAME.getDefaultState());
                a.fill(x + 3, 1, z, x + 3, 4, z, ModBlocks.BUNK_FRAME.getDefaultState());
                a.fill(x, 1, z + 1, x + 3, 1, z + 2, ModBlocks.BUNK_MATTRESS.getDefaultState());
                a.fill(x, 4, z + 1, x + 3, 4, z + 2, ModBlocks.BUNK_MATTRESS.getDefaultState());
            }
        }
        a.fill(1, 1, 99, 28, 3, 99, Blocks.IRON_BLOCK.getDefaultState());
        // Lights + alarm strips
        for (int z = 4; z < 196; z += 6) {
            a.set(15, 8, Math.min(z, 19), ModBlocks.CEILING_LIGHT.getDefaultState());
            if (z > 20 && z < 70) { a.set(15, 6, z, ModBlocks.CEILING_LIGHT.getDefaultState()); a.set(11, 5, z, ModBlocks.NEON_PINK.getDefaultState()); a.set(19, 5, z, ModBlocks.NEON_PINK.getDefaultState()); }
            if (z > 70 && z < 100) for (int x = 6; x < 40; x += 10) a.set(x, 8, z, ModBlocks.CEILING_LIGHT.getDefaultState());
            if (z > 112 && z < 160) { a.set(35, 16, z, ModBlocks.CEILING_LIGHT.getDefaultState()); a.set(30, 15, z, ModBlocks.NEON_PINK.getDefaultState()); a.set(40, 15, z, ModBlocks.NEON_PINK.getDefaultState()); }
        }
        for (int z = 102; z < 112; z += 3) a.set(35, 18, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        // Control room: walls of screens, neon, the raised desk.
        for (int x = 11; x < 60; x++) {
            for (int y = 11; y < 19; y++) {
                BlockState st = (x + y) % 7 == 0 ? ModBlocks.NEON_TEAL.getDefaultState() : ModBlocks.CONTROL_PANEL.getDefaultState();
                a.set(x, y, 195, st);
                if (x < 25 || x > 45) a.set(x, y, 161, st);
            }
            a.set(x, 19, 178, ModBlocks.NEON_PINK.getDefaultState());
        }
        for (int z = 162; z < 195; z++) for (int y = 11; y < 19; y++) {
            a.set(11, y, z, (z + y) % 9 == 0 ? ModBlocks.NEON_TEAL.getDefaultState() : ModBlocks.CONTROL_PANEL.getDefaultState());
            a.set(59, y, z, (z + y) % 9 == 0 ? ModBlocks.NEON_TEAL.getDefaultState() : ModBlocks.CONTROL_PANEL.getDefaultState());
        }
        a.fill(22, 11, 185, 48, 11, 193, ModBlocks.GOLD_PANEL.getDefaultState());
        a.fill(24, 12, 186, 46, 12, 186, ModBlocks.CONTROL_PANEL.getDefaultState());
        for (int x = 16; x < 56; x += 8) for (int z = 166; z < 182; z += 8) a.fill(x, 11, z, x + 3, 12, z, ModBlocks.CONTROL_PANEL.getDefaultState());
        for (int x = 14; x < 58; x += 8) for (int z = 164; z < 194; z += 8) a.set(x, 20, z, ModBlocks.CEILING_LIGHT.getDefaultState());
        s.forceLoad(at(-2, 0, -2), at(64, 0, 200));
    }

    // ------------------------------------------------------------------ waves

    private GuardEntity hostileGuard(Vec3d pos, float yaw, int variant, float accuracy) {
        GuardEntity g = s.spawnGuard(pos, yaw, variant);
        g.hostile = true;
        g.post = null;
        g.accuracy = accuracy;
        return g;
    }

    private void spawnZone(int zone) {
        if (zoneSpawned[zone]) return;
        zoneSpawned[zone] = true;
        float acc = 0.2f + s.season * 0.02f;
        switch (zone) {
            case 0 -> { for (int i = 0; i < 4; i++) hostileGuard(at(13 + (i % 2) * 4, 1, 42 + i * 5), 180, i % 2, acc); }
            case 1 -> {
                for (int i = 0; i < 5; i++) hostileGuard(at(4 + i * 7, 1, 88 + (i % 3) * 3), 180, i % 2, acc);
                s.say("Loudspeaker", Cast.PA, "Security breach in Block C. All staff, lethal force authorised.", 70);
            }
            case 2 -> { for (int i = 0; i < 5; i++) hostileGuard(at(32 + (i % 3) * 3, 11, 132 + i * 4), 180, i % 3 == 2 ? 2 : 0, acc + 0.05f); }
            case 3 -> spawnControlRoom(acc + 0.07f);
            default -> {}
        }
    }

    private void spawnControlRoom(float acc) {
        conductor = s.spawnStaff(StaffEntity.CONDUCTOR, controlDesk(), 180);
        conductor.mortal = true;
        var hp = conductor.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (hp != null) hp.setBaseValue(110 + s.season * 20);
        conductor.setHealth(conductor.getMaxHealth());
        conductor.equipStack(EquipmentSlot.MAINHAND, new ItemStack(ModItems.CONDUCTOR_PISTOL));
        conductor.setEquipmentDropChance(EquipmentSlot.MAINHAND, 0);
        for (int i = 0; i < 4; i++) hostileGuard(at(16 + i * 9, 11, 175 + (i % 2) * 4), 180, i == 0 ? 2 : i % 2, acc);
        Vec3d d = controlDesk();
        Cutscene c = new Cutscene()
                .shot(d.add(-14, 4, -22), d.add(-6, 2, -12), d.add(0, 1.5, 0), d.add(0, 1.7, 0), 130).lookAt(conductor, 1.75)
                .title("THE CONTROL ROOM", "")
                .say("The Conductor", Cast.CONDUCTOR, "Player " + s.playerTag() + ". You came all this way to break my toys?")
                .say("The Conductor", Cast.CONDUCTOR, "Every screen in this room is a bet someone placed on you. Let's see who wins.");
        // Ceasefire while the camera is on him (the player can't move during a cutscene).
        for (GuardEntity g : s.guards) g.hostile = false;
        s.playCutscene(c, () -> { if (!captured && !won) for (GuardEntity g : s.guards) if (g.isAlive()) g.hostile = true; });
    }

    // ------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (won || captured) return;
        ServerPlayerEntity lead = s.activePlayers().isEmpty() ? null : s.activePlayers().get(0);
        if (lead == null) return;
        double rz = lead.getZ() - origin.getZ();
        double ry = lead.getY() - origin.getY();
        if (rz > 58) spawnZone(1);
        if (rz > 97) spawnZone(2);
        if (rz > 150 && ry > 9) spawnZone(3);
        if (t % 10 == 0) retarget();
        tickRebels(lead);
        if (conductor != null) tickConductor();
        // Reinforcements trickle in from behind if you dawdle.
        if (++reinforceT > 1400 && !zoneSpawned[3]) {
            reinforceT = 0;
            Vec3d from = rz < 70 ? at(15, 1, 3) : rz < 100 ? at(15, 1, 72) : at(35, 11, 114);
            for (int i = 0; i < 2; i++) hostileGuard(from.add(i, 0, 0), 0, 1, 0.3f);
            s.say("Loudspeaker", Cast.PA, "Reinforcements to the rebels' position.", 50);
        }
        if (conductor != null && (conductor.isDead() || conductor.isRemoved())) win();
        String status = "Rebels " + rebels.stream().filter(LivingEntity::isAlive).count() + " · Guards " + s.guards.stream().filter(g -> g.isAlive() && g.hostile).count();
        if (!status.equals(s.hud().getString("info"))) { s.hud().putString("info", status); s.markHud(); }
    }

    private void retarget() {
        List<LivingEntity> targets = new ArrayList<>(s.activePlayers());
        for (ContestantEntity r : rebels) if (r.isAlive()) targets.add(r);
        for (GuardEntity g : s.guards) {
            if (!g.isAlive() || !g.hostile) continue;
            LivingEntity best = null;
            double bd = Double.MAX_VALUE;
            for (LivingEntity tgt : targets) {
                double d = g.squaredDistanceTo(tgt) * (g.canSee(tgt) ? 1 : 3) * (tgt instanceof ServerPlayerEntity ? 1.4 : 1);
                if (d < bd) { bd = d; best = tgt; }
            }
            g.huntTarget = best;
        }
    }

    private void tickRebels(ServerPlayerEntity lead) {
        for (int i = 0; i < rebels.size(); i++) {
            ContestantEntity r = rebels.get(i);
            if (!r.isAlive()) continue;
            if (r.timer > 0) r.timer--;
            GuardEntity enemy = null;
            double bd = 28 * 28;
            for (GuardEntity g : s.guards) {
                if (!g.isAlive() || !g.hostile) continue;
                double d = r.squaredDistanceTo(g);
                if (d < bd && r.canSee(g)) { bd = d; enemy = g; }
            }
            LivingEntity foe = enemy;
            if (conductor != null && conductor.isAlive() && r.canSee(conductor) && r.squaredDistanceTo(conductor) < 30 * 30 && (foe == null || s.rng.nextFloat() < 0.4f)) foe = conductor;
            if (foe != null) {
                r.goal = null;
                r.lookTarget = foe;
                r.getLookControl().lookAt(foe, 90, 90);
                if (r.timer == 0) {
                    float skill = r.data != null ? r.data.skill : 0.5f;
                    boolean hit = s.rng.nextFloat() < 0.25f + skill * 0.3f;
                    Guns.fireAt(s.world, r, foe, Guns.RIFLE, hit);
                    r.timer = 5 + s.rng.nextInt(8);
                }
            } else {
                Vec3d off = new Vec3d(((i % 3) - 1) * 2.0, 0, -2.5 - (i / 3) * 1.5);
                Vec3d want = lead.getPos().add(off.rotateY((float) Math.toRadians(-lead.getYaw())));
                if (r.squaredDistanceTo(want) > 9) { r.goal = want; r.goalSpeed = 1.3; r.usePath = true; }
                else r.goal = null;
                r.lookTarget = lead;
            }
        }
    }

    private void tickConductor() {
        if (!conductor.isAlive()) return;
        ServerPlayerEntity tgt = null;
        double bd = Double.MAX_VALUE;
        for (ServerPlayerEntity p : s.activePlayers()) { double d = conductor.squaredDistanceTo(p); if (d < bd) { bd = d; tgt = p; } }
        LivingEntity target = tgt;
        if (target == null || !conductor.canSee(target)) {
            for (ContestantEntity r : rebels) if (r.isAlive() && conductor.canSee(r)) { target = r; break; }
        }
        if (target == null) return;
        conductor.getLookControl().lookAt(target, 90, 90);
        if (--conductorCd <= 0 && conductor.canSee(target) && conductor.squaredDistanceTo(target) < 45 * 45) {
            Guns.fireAt(s.world, conductor, target, Guns.PISTOL, s.rng.nextFloat() < (conductorAngry ? 0.42f : 0.32f));
            conductorCd = conductorAngry ? 9 : 14;
        }
        if (--conductorMove <= 0) {
            conductorMove = 40 + s.rng.nextInt(40);
            Vec3d d = controlDesk();
            Vec3d p = d.add(s.rng.nextDouble() * 20 - 10, 0, s.rng.nextDouble() * 4 - 2);
            conductor.getNavigation().startMovingTo(p.x, p.y, p.z, 1.2);
        }
        if (!conductorAngry && conductor.getHealth() < conductor.getMaxHealth() / 2) {
            conductorAngry = true;
            s.say("The Conductor", Cast.CONDUCTOR, "Enough. Bring everyone.", 50);
            s.sound(ModSounds.ALARM, 1f, 0.8f);
            for (int i = 0; i < 1 + s.season; i++) hostileGuard(at(12 + i * 3, 11, 194 - (i % 2)), 180, 0, 0.38f);
        }
    }

    // ------------------------------------------------------------------ outcomes

    private void win() {
        if (won) return;
        won = true;
        for (GuardEntity g : s.guards) { g.hostile = false; g.huntTarget = null; }
        s.hud().remove("objective");
        s.markHud();
        Vec3d d = controlDesk();
        ContestantEntity sarge = s.npcNamed("Sergeant Okafor");
        Cutscene c = new Cutscene()
                .shot(d.add(-10, 3, -16), d.add(10, 3, -16), d.add(0, 2, 6), d.add(0, 3, 6), 140).fadeIn(10)
                .title("THE CONDUCTOR IS DOWN", "")
                .say("", Cast.YOU, "The gold mask rolls across the floor. Under it: just a tired face.")
                .during(20, () -> s.sound(ModSounds.STING, 1f, 0.6f));
        if (sarge != null) c.hold(sarge.getPos().add(2, 1.8, 2.5), sarge.getPos().add(0, 1.5, 0), 130).lookAt(sarge, 1.6)
                .say("Sergeant Okafor", Cast.FRIEND, "Kill the screens. Open every door. Nobody plays tonight.");
        else c.hold(d.add(0, 3, -8), d.add(0, 4, 6), 100)
                .say("", Cast.YOU, "You find the switch that opens every door on the island.");
        c.fadeOut(30);
        s.playCutscene(c, () -> s.jumpTo("ending_rebel"));
    }

    @Override
    public boolean onPlayerEliminated(ServerPlayerEntity player, String reason) {
        if (captured || won) return true;
        captured = true;
        player.setHealth(player.getMaxHealth());
        for (GuardEntity g : s.guards) { g.hostile = false; g.huntTarget = null; }
        for (ContestantEntity r : rebels) if (r.isAlive()) { r.goal = null; r.setPoseId(1); r.frozen = true; }
        if (conductor != null) conductor.getNavigation().stop();
        Vec3d p = player.getPos();
        Cutscene c = new Cutscene()
                .hold(p.add(0, 3, 0), p.add(0.01, 0, 0.01), 50).red().shake(1f)
                .say("", Cast.YOU, "A rifle butt to the back of the head. Then the floor.")
                .hold(p, p.add(1, 0, 0), 90).black()
                .title("CAPTURED", "The uprising has failed.");
        s.playCutscene(c, () -> {
            ServerPlayerEntity pl = s.player();
            if (pl == null) { acceptCapture(); return; }
            Choice.ask(pl, "UPRISING", "You wake up zip-tied on the dormitory floor.\nThe guards are counting the rebels who are left.",
                    List.of("Try the uprising again", "Accept capture"), 0, i -> {
                        if (i == 0) s.retry();
                        else acceptCapture();
                    });
        });
        return true;
    }

    private void acceptCapture() {
        s.flags.putBoolean("rebel_failed", true);
        String resume = s.flags.getString("resume");
        s.jumpTo(resume.isEmpty() ? "wake_s3" : resume);
    }

    @Override
    public void cleanup() {
        ServerPlayerEntity p = s.player();
        if (p != null) Choice.cancel(p);
    }
}
