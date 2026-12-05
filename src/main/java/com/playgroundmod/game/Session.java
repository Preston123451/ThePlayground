package com.playgroundmod.game;

import com.playgroundmod.ModSounds;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.entity.DollEntity;
import com.playgroundmod.entity.GuardEntity;
import com.playgroundmod.entity.ModEntities;
import com.playgroundmod.entity.StaffEntity;
import com.playgroundmod.net.Net;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One run through the Playground: the players in it, the surviving contestants, the prize pot, and the
 * current {@link Step}. This is the API games use for everything (spawning, eliminating, dialog, HUD...).
 */
public final class Session {
    public static final long PRIZE_PER_HEAD = 100_000_000L;

    public final MinecraftServer server;
    public final ServerWorld world;
    public final UUID owner;
    public final int row;
    public final Random rng = Random.create();

    public Roster roster = new Roster();
    public long pot;
    public int season = 1;
    public int playerNumber;
    /** Story flags that persist across steps and saves (who you helped, how you voted, ...). */
    public NbtCompound flags = new NbtCompound();

    public final Set<UUID> members = new LinkedHashSet<>();
    private final Set<UUID> out = new HashSet<>();

    int index;
    @Nullable Step step;
    private boolean failed;
    private NbtCompound snapshot;
    /** Set by retry(): intro cutscenes are skipped until gameplay starts. */
    private boolean retrying;

    public final List<ContestantEntity> npcs = new ArrayList<>();
    public final List<GuardEntity> guards = new ArrayList<>();
    public final List<Entity> props = new ArrayList<>();
    private final List<ChunkPos> forced = new ArrayList<>();

    @Nullable private Cutscene cut;
    private int cutT, cutNext;
    @Nullable private Runnable cutDone;
    private final Set<UUID> skipVotes = new HashSet<>();

    private NbtCompound hud = new NbtCompound();
    private boolean hudDirty = true;

    Session(MinecraftServer server, UUID owner, int row) {
        this.server = server;
        this.world = Island.world(server);
        this.owner = owner;
        this.row = row;
        members.add(owner);
    }

    // ------------------------------------------------------------------ players

    public List<ServerPlayerEntity> players() {
        List<ServerPlayerEntity> l = new ArrayList<>();
        for (UUID u : members) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(u);
            if (p != null) l.add(p);
        }
        return l;
    }

    /** Players still in the current step (not eliminated). */
    public List<ServerPlayerEntity> activePlayers() {
        List<ServerPlayerEntity> l = players();
        l.removeIf(p -> out.contains(p.getUuid()));
        return l;
    }

    @Nullable
    public ServerPlayerEntity player() {
        return server.getPlayerManager().getPlayer(owner);
    }

    public boolean isOut(ServerPlayerEntity p) { return out.contains(p.getUuid()); }

    public String playerTag() { return String.format("%03d", playerNumber); }

    public void teleport(ServerPlayerEntity p, Vec3d pos, float yaw, float pitch) {
        p.stopRiding();
        p.teleport(world, pos.x, pos.y, pos.z, yaw, pitch);
        p.setVelocity(Vec3d.ZERO);
        p.velocityModified = true;
        p.fallDistance = 0;
    }

    /** Teleport every player, spreading them a little sideways so they don't stack. */
    public void teleportPlayers(Vec3d pos, float yaw) {
        int i = 0;
        for (ServerPlayerEntity p : players()) {
            teleport(p, pos.add(i * 1.2, 0, 0), yaw, 0);
            i++;
        }
    }

    /** Wipe inventory and dress the player in the numbered tracksuit. */
    public void dress(ServerPlayerEntity p) {
        p.getInventory().clear();
        p.equipStack(EquipmentSlot.CHEST, tracksuit(Items.LEATHER_CHESTPLATE, "Tracksuit"));
        p.equipStack(EquipmentSlot.LEGS, tracksuit(Items.LEATHER_LEGGINGS, "Tracksuit trousers"));
        p.equipStack(EquipmentSlot.FEET, tracksuit(Items.LEATHER_BOOTS, "Slip-on trainers"));
        p.setHealth(p.getMaxHealth());
        p.getHungerManager().setFoodLevel(20);
        p.getHungerManager().setSaturationLevel(10);
        p.clearStatusEffects();
        p.extinguish();
    }

    private ItemStack tracksuit(net.minecraft.item.Item item, String name) {
        ItemStack s = new ItemStack(item);
        int color = item == Items.LEATHER_BOOTS ? 0xEDEDED : 0x2C8C8A;
        s.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(color, false));
        s.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name + " · " + playerTag()).formatted(Formatting.AQUA).styled(st -> st.withItalic(false)));
        s.set(DataComponentTypes.UNBREAKABLE, new net.minecraft.component.type.UnbreakableComponent(false));
        return s;
    }

    // ------------------------------------------------------------------ spawning

    public ContestantEntity spawn(Roster.Member m, Vec3d pos, float yaw) {
        ContestantEntity c = ModEntities.CONTESTANT.create(world);
        c.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0);
        c.setHeadYaw(yaw);
        c.setBodyYaw(yaw);
        c.bind(m);
        world.spawnEntity(c);
        npcs.add(c);
        return c;
    }

    /** Spawn every roster member; {@code place} gives the position for the i-th one. */
    public List<ContestantEntity> spawnAll(java.util.function.IntFunction<Vec3d> place, float yaw) {
        List<ContestantEntity> l = new ArrayList<>();
        List<Roster.Member> ms = new ArrayList<>(roster.members);
        for (int i = 0; i < ms.size(); i++) l.add(spawn(ms.get(i), place.apply(i), yaw));
        return l;
    }

    @Nullable
    public ContestantEntity npc(Roster.Member m) {
        for (ContestantEntity c : npcs) if (c.data == m && c.isAlive()) return c;
        return null;
    }

    @Nullable
    public ContestantEntity npcNamed(String name) {
        for (ContestantEntity c : npcs) if (c.data != null && c.data.name.equals(name) && c.isAlive()) return c;
        return null;
    }

    public List<ContestantEntity> aliveNpcs() {
        npcs.removeIf(c -> !c.isAlive() || c.isRemoved());
        return npcs;
    }

    public GuardEntity spawnGuard(Vec3d pos, float yaw, int variant) {
        GuardEntity g = ModEntities.GUARD.create(world);
        g.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0);
        g.setHeadYaw(yaw);
        g.setBodyYaw(yaw);
        g.setVariant(variant);
        g.post = pos;
        world.spawnEntity(g);
        guards.add(g);
        return g;
    }

    public StaffEntity spawnStaff(int role, Vec3d pos, float yaw) {
        StaffEntity e = ModEntities.STAFF.create(world);
        e.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0);
        e.setHeadYaw(yaw);
        e.setBodyYaw(yaw);
        e.setRole(role);
        world.spawnEntity(e);
        props.add(e);
        return e;
    }

    public DollEntity spawnDoll(Vec3d pos, float yaw) {
        DollEntity d = ModEntities.DOLL.create(world);
        d.refreshPositionAndAngles(pos.x, pos.y, pos.z, yaw, 0);
        d.setHeadYaw(yaw);
        d.setBodyYaw(yaw);
        world.spawnEntity(d);
        props.add(d);
        return d;
    }

    /** Track any other entity so it is removed when the step ends. */
    public <T extends Entity> T prop(T e) {
        props.add(e);
        return e;
    }

    /** Keep chunks in a box loaded for the rest of the step (arenas far from the player). */
    public void forceLoad(Vec3d a, Vec3d b) {
        int x1 = ((int) Math.floor(Math.min(a.x, b.x))) >> 4, x2 = ((int) Math.floor(Math.max(a.x, b.x))) >> 4;
        int z1 = ((int) Math.floor(Math.min(a.z, b.z))) >> 4, z2 = ((int) Math.floor(Math.max(a.z, b.z))) >> 4;
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++) {
                world.setChunkForced(x, z, true);
                forced.add(new ChunkPos(x, z));
            }
    }

    @Nullable
    public GuardEntity nearestGuard(Entity e) {
        return guards.stream().filter(Entity::isAlive).min(Comparator.comparingDouble(g -> g.squaredDistanceTo(e))).orElse(null);
    }

    // ------------------------------------------------------------------ elimination

    /** A guard shoots this contestant. Pass null to use the nearest guard (or kill outright if there are none). */
    public void eliminate(ContestantEntity c, @Nullable GuardEntity shooter) {
        eliminate(c, shooter, 2 + rng.nextInt(10));
    }

    public void eliminate(ContestantEntity c, @Nullable GuardEntity shooter, int delay) {
        if (c.isDead() || c.doomed) return;
        c.doomed = true;
        c.frozen = true;
        GuardEntity g = shooter;
        if (g == null) {
            // Prefer a free guard within range, so mass eliminations happen in parallel.
            g = guards.stream().filter(x -> x.isAlive() && !x.busy() && x.squaredDistanceTo(c) < 60 * 60)
                    .min(Comparator.comparingDouble(x -> x.squaredDistanceTo(c))).orElse(nearestGuard(c));
        }
        if (g != null) g.execute(c, delay);
        else c.damage(world.getDamageSources().genericKill(), 1000f);
    }

    /** Eliminated off-screen (other tug-of-war teams, etc.): removed from the roster, pot grows. */
    public void eliminateQuietly(Roster.Member m) {
        if (roster.remove(m)) {
            pot += PRIZE_PER_HEAD;
            markHud();
        }
    }

    void onNpcDeath(ContestantEntity c) {
        if (c.data != null && roster.remove(c.data)) {
            pot += PRIZE_PER_HEAD;
            feed(c.data.display() + " eliminated");
            markHud();
        }
    }

    /** Is this contestant already marked for death (eliminate() was called)? */
    public static boolean marked(ContestantEntity c) {
        return c.doomed || c.isDead();
    }

    /** The player loses this game. {@code reason} is shown on the elimination screen. */
    public void eliminatePlayer(ServerPlayerEntity p, String reason) {
        if (out.contains(p.getUuid()) || failed) return;
        p.setHealth(p.getMaxHealth());
        p.fallDistance = 0;
        if (step != null && step.onPlayerEliminated(p, reason)) return;
        out.add(p.getUuid());
        p.changeGameMode(GameMode.SPECTATOR);
        boolean allOut = activePlayers().isEmpty();
        NbtCompound n = new NbtCompound();
        n.putString("reason", reason);
        n.putString("number", playerTag());
        n.putBoolean("allOut", allOut);
        Net.send(p, "eliminated", n);
        p.playSoundToPlayer(ModSounds.STING, SoundCategory.MASTER, 1f, 0.7f);
        for (ServerPlayerEntity o : players()) if (o != p) feed("Player " + playerTag() + " (" + o.getName().getString() + ") eliminated");
        if (allOut) {
            failed = true;
            for (ServerPlayerEntity o : players()) if (o != p) Net.send(o, "eliminated", n);
        }
    }

    // ------------------------------------------------------------------ presentation

    /** Subtitle-style dialog line at the bottom of the screen. */
    public void say(String speaker, int color, String text, int ticks) {
        NbtCompound n = new NbtCompound();
        n.putString("who", speaker);
        n.putInt("color", color);
        n.putString("text", text);
        n.putInt("ticks", ticks);
        for (ServerPlayerEntity p : players()) Net.send(p, "say", n);
    }

    public void say(String speaker, int color, String text) { say(speaker, color, text, 60 + text.length() * 2); }

    /** Big centred title. */
    public void title(String big, String small, int ticks) {
        NbtCompound n = new NbtCompound();
        n.putString("big", big);
        n.putString("small", small);
        n.putInt("ticks", ticks);
        for (ServerPlayerEntity p : players()) Net.send(p, "title", n);
    }

    /** Kill-feed line (top right). */
    public void feed(String text) {
        NbtCompound n = new NbtCompound();
        n.putString("text", text);
        for (ServerPlayerEntity p : players()) Net.send(p, "feed", n);
    }

    public void sound(SoundEvent sound, float volume, float pitch) {
        for (ServerPlayerEntity p : players()) p.playSoundToPlayer(sound, SoundCategory.MASTER, volume, pitch);
    }

    /** Send a UI message to every player (game-specific screens; see ClientUi on the client). */
    public void ui(String kind, NbtCompound data) {
        for (ServerPlayerEntity p : players()) Net.send(p, kind, data);
    }

    /** HUD fields: "game", "timer" (s), "light" ("red"/"green"), "info" (line under the header), "objective". */
    public NbtCompound hud() { return hud; }
    public void markHud() { hudDirty = true; }
    public void clearHud() { hud = new NbtCompound(); hudDirty = true; }

    /** Force the sky time players see on the island for this step (6000 noon, 13000 dusk, 18000 midnight). */
    public void skyTime(int time) { hud.putInt("time", time); hudDirty = true; }

    // ------------------------------------------------------------------ cutscenes

    public void playCutscene(Cutscene c, @Nullable Runnable then) {
        cut = c;
        cutT = 0;
        cutNext = 0;
        cutDone = then;
        skipVotes.clear();
        NbtCompound n = c.toNbt();
        for (ServerPlayerEntity p : players()) Net.send(p, "cutscene", n);
    }

    public boolean inCutscene() { return cut != null; }

    void requestSkip(ServerPlayerEntity p) {
        if (cut == null) return;
        skipVotes.add(p.getUuid());
        if (skipVotes.containsAll(players().stream().map(Entity::getUuid).toList())) {
            // Fire everything left on the timeline in order, then end.
            Cutscene c = cut;
            while (cutT < c.length()) { cutT++; fireCutEvents(c); }
            endCutscene();
        }
    }

    /** Smoke test: run the rest of the cutscene's events instantly. */
    void skipCutsceneForTest() {
        if (cut == null) return;
        Cutscene c = cut;
        while (cutT < c.length()) { cutT++; fireCutEvents(c); }
        endCutscene();
    }

    private void fireCutEvents(Cutscene c) {
        for (int i = 0; i < c.events.size(); i++) {
            if (c.eventTicks.get(i) == cutT) c.events.get(i).run();
        }
    }

    private void endCutscene() {
        cut = null;
        for (ServerPlayerEntity p : players()) Net.send(p, "cutscene_end");
        Runnable r = cutDone;
        cutDone = null;
        if (r != null) r.run();
    }

    // ------------------------------------------------------------------ flow

    void tick() {
        if (failed) return;
        if (step == null) return;
        // Void / fall check.
        for (ServerPlayerEntity p : activePlayers()) {
            if (p.getWorld() == world && p.getY() < step.voidY() && !p.isSpectator()) eliminatePlayer(p, "Fell");
        }
        if (cut != null) {
            Cutscene c = cut;
            if (retrying) { skipCutsceneForTest(); if (step != null && step.isFinished()) advance(); return; }
            if (cutT == 0) fireCutEvents(c);
            cutT++;
            fireCutEvents(c);
            step.cutsceneTick();
            if (cut == c && cutT >= c.length()) endCutscene();
        } else {
            retrying = false;
            step.advanceTick();
            step.tick();
        }
        if (step != null && step.isFinished()) advance();
        if (server.getTicks() % 10 == 0) {
            int alive = roster.size() + activePlayers().size();
            if (hud.getInt("alive") != alive || hud.getLong("pot") != pot) {
                hud.putInt("alive", alive);
                hud.putLong("pot", pot);
                hudDirty = true;
            }
            if (hudDirty) {
                hudDirty = false;
                for (ServerPlayerEntity p : players()) Net.send(p, "hud", hud.copy());
            }
        }
    }

    public Step step() { return step; }
    public String stepId() { return Flow.ENTRIES.get(index).id(); }

    void enterStep(int idx) {
        cleanupEntities();
        if (step != null) step.cleanup();
        cut = null;
        failed = false;
        out.clear();
        index = idx;
        Flow.Entry e = Flow.ENTRIES.get(idx);
        step = e.factory().get();
        step.attach(this, Island.origin(e.slot(), row));
        // Keep the whole set loaded: players get teleported away for cutscenes and contestants don't save to disk.
        net.minecraft.util.math.BlockPos o = Island.origin(e.slot(), row);
        forceLoad(Vec3d.of(o).add(-40, 0, -48), Vec3d.of(o).add(200, 0, 200));
        snapshot = saveProgress();
        Sessions.persist(this);
        String keepGame = "";
        hud = new NbtCompound();
        hud.putString("game", keepGame);
        hudDirty = true;
        for (ServerPlayerEntity p : players()) {
            if (p.isSpectator() || p.interactionManager.getGameMode() != GameMode.ADVENTURE) p.changeGameMode(GameMode.ADVENTURE);
            p.setHealth(p.getMaxHealth());
            p.getHungerManager().setFoodLevel(20);
            Net.send(p, "step", new NbtCompound());
        }
        step.begin();
    }

    /** Move on to the next non-optional step. */
    public void advance() {
        int i = index + 1;
        while (i < Flow.ENTRIES.size() && Flow.ENTRIES.get(i).optional()) i++;
        if (i >= Flow.ENTRIES.size()) { Sessions.end(this, true); return; }
        enterStep(i);
    }

    /** Jump to a named step (rebellion, alternate endings, debug). */
    public void jumpTo(String id) {
        enterStep(Flow.indexOf(id));
    }

    /** Id of the step after the current one (for "resume after the uprising"). */
    public String nextStepId() {
        int i = index + 1;
        while (i < Flow.ENTRIES.size() && Flow.ENTRIES.get(i).optional()) i++;
        return i < Flow.ENTRIES.size() ? Flow.ENTRIES.get(i).id() : "ending";
    }

    /** Restart the current step from its beginning with the roster as it was. */
    public void retry() {
        if (snapshot != null) loadProgress(snapshot);
        retrying = true;
        enterStep(index);
    }

    void cleanupEntities() {
        for (ContestantEntity c : npcs) c.discard();
        for (GuardEntity g : guards) g.discard();
        for (Entity e : props) e.discard();
        npcs.clear();
        guards.clear();
        props.clear();
        for (ChunkPos c : forced) world.setChunkForced(c.x, c.z, false);
        forced.clear();
    }

    void shutdown() {
        cleanupEntities();
        if (step != null) step.cleanup();
        step = null;
        for (ServerPlayerEntity p : players()) {
            Net.send(p, "cutscene_end");
            Net.send(p, "hud", new NbtCompound());
        }
    }

    NbtCompound saveProgress() {
        NbtCompound n = new NbtCompound();
        n.putInt("index", index);
        n.putString("stepId", Flow.ENTRIES.get(index).id());
        n.putInt("season", season);
        n.putLong("pot", pot);
        n.putInt("number", playerNumber);
        n.put("roster", roster.save());
        n.put("flags", flags.copy());
        n.putInt("row", row);
        return n;
    }

    void loadProgress(NbtCompound n) {
        String id = n.getString("stepId");
        index = id.isEmpty() ? n.getInt("index") : Math.max(0, Flow.indexOf(id));
        season = n.getInt("season");
        pot = n.getLong("pot");
        playerNumber = n.getInt("number");
        roster.load(Roster.list(n, "roster"));
        flags = n.getCompound("flags").copy();
    }
}
