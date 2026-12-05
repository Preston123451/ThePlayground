package com.playgroundmod.game;

import com.playgroundmod.Playground;
import com.playgroundmod.entity.ContestantEntity;
import com.playgroundmod.item.ModItems;
import com.playgroundmod.net.Net;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.world.GameMode;
import net.minecraft.world.PersistentState;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** All running sessions, plus save data (progress and the inventory you had before you were taken). */
public final class Sessions {
    private static final Map<UUID, Session> BY_OWNER = new HashMap<>();
    private static final String CARD_TAG = "playground_card";

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (Session s : new ArrayList<>(BY_OWNER.values())) {
                try {
                    s.tick();
                } catch (Exception e) {
                    Playground.LOGGER.error("Playground session crashed; ending it", e);
                    end(s, false);
                }
            }
        });
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity p) {
                Session s = of(p);
                if (s != null && p.getWorld() == s.world) {
                    s.eliminatePlayer(p, source.getAttacker() != null ? "Shot" : "Eliminated");
                    return false;
                }
            }
            return true;
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.player;
            if (!p.getCommandTags().contains(CARD_TAG)) {
                p.addCommandTag(CARD_TAG);
                p.giveItemStack(new ItemStack(ModItems.INVITATION_CARD));
                p.sendMessage(Text.literal("A card was slipped into your pocket. There's a phone number on it.").formatted(Formatting.GOLD, Formatting.ITALIC));
            }
            if (p.getWorld().getRegistryKey() == Island.KEY && of(p) == null) {
                // Logged back in on the island: pick up where the save left off.
                server.execute(() -> startOrResume(p));
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Session s = BY_OWNER.get(handler.player.getUuid());
            if (s != null) {
                s.shutdown();
                BY_OWNER.remove(s.owner);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (Session s : BY_OWNER.values()) s.shutdown();
            BY_OWNER.clear();
        });
        Net.onAction("retry", (p, d) -> { Session s = of(p); if (s != null) s.retry(); });
        Net.onAction("leave", (p, d) -> { Session s = of(p); if (s != null) end(s, false); });
        Net.onAction("skip", (p, d) -> { Session s = of(p); if (s != null) s.requestSkip(p); });
    }

    @Nullable
    public static Session of(ServerPlayerEntity p) {
        for (Session s : BY_OWNER.values()) if (s.members.contains(p.getUuid())) return s;
        return null;
    }

    public static Iterable<Session> all() { return BY_OWNER.values(); }

    public static void onContestantDeath(ServerWorld world, ContestantEntity c) {
        for (Session s : BY_OWNER.values()) if (s.world == world && s.npcs.contains(c)) { s.onNpcDeath(c); return; }
    }

    /** Use the card: start a new run, or resume a saved one. */
    public static void startOrResume(ServerPlayerEntity p) {
        if (of(p) != null) {
            p.sendMessage(Text.literal("You're already playing.").formatted(Formatting.GRAY), true);
            return;
        }
        MinecraftServer server = p.getServer();
        if (Island.world(server) == null) {
            p.sendMessage(Text.literal("The island dimension is missing.").formatted(Formatting.RED), false);
            return;
        }
        State st = State.get(server);
        NbtCompound prog = st.progress.get(p.getUuid());
        Session s;
        if (prog != null && !prog.getBoolean("finished")) {
            s = new Session(server, p.getUuid(), prog.getInt("row"));
            s.loadProgress(prog);
        } else {
            s = new Session(server, p.getUuid(), st.nextRow++);
            s.playerNumber = 100 + p.getRandom().nextInt(356);
            s.season = 1;
            st.markDirty();
        }
        if (p.getWorld().getRegistryKey() != Island.KEY && !st.inventories.containsKey(p.getUuid())) {
            // Bank the overworld inventory and position until the player comes home.
            NbtCompound inv = new NbtCompound();
            inv.put("items", p.getInventory().writeNbt(new NbtList()));
            inv.putString("dim", p.getWorld().getRegistryKey().getValue().toString());
            inv.putDouble("x", p.getX()); inv.putDouble("y", p.getY()); inv.putDouble("z", p.getZ());
            inv.putInt("xp", p.totalExperience);
            inv.putString("mode", p.interactionManager.getGameMode().asString());
            st.inventories.put(p.getUuid(), inv);
            st.markDirty();
        }
        BY_OWNER.put(p.getUuid(), s);
        s.enterStep(s.index);
    }

    /** Let another player join the owner's run (co-op). */
    public static boolean join(ServerPlayerEntity owner, ServerPlayerEntity other) {
        Session s = of(owner);
        if (s == null || of(other) != null) return false;
        State st = State.get(owner.getServer());
        if (!st.inventories.containsKey(other.getUuid()) && other.getWorld().getRegistryKey() != Island.KEY) {
            NbtCompound inv = new NbtCompound();
            inv.put("items", other.getInventory().writeNbt(new NbtList()));
            inv.putString("dim", other.getWorld().getRegistryKey().getValue().toString());
            inv.putDouble("x", other.getX()); inv.putDouble("y", other.getY()); inv.putDouble("z", other.getZ());
            inv.putString("mode", other.interactionManager.getGameMode().asString());
            st.inventories.put(other.getUuid(), inv);
            st.markDirty();
        }
        s.members.add(other.getUuid());
        s.retry();
        return true;
    }

    static void persist(Session s) {
        State st = State.get(s.server);
        st.progress.put(s.owner, s.saveProgress());
        st.markDirty();
    }

    /** End a run and send everyone home. {@code completed} = the story is finished (the next card starts over). */
    public static void end(Session s, boolean completed) {
        s.shutdown();
        BY_OWNER.remove(s.owner);
        State st = State.get(s.server);
        if (completed) {
            NbtCompound done = s.saveProgress();
            done.putBoolean("finished", true);
            st.progress.put(s.owner, done);
            st.markDirty();
        }
        for (ServerPlayerEntity p : s.players()) sendHome(p, completed ? s.pot : 0);
    }

    public static void sendHome(ServerPlayerEntity p, long winnings) {
        State st = State.get(p.getServer());
        NbtCompound inv = st.inventories.remove(p.getUuid());
        st.markDirty();
        ServerWorld home = p.getServer().getOverworld();
        double x, y, z;
        if (inv != null) {
            for (ServerWorld w : p.getServer().getWorlds())
                if (w.getRegistryKey().getValue().toString().equals(inv.getString("dim"))) home = w;
            x = inv.getDouble("x"); y = inv.getDouble("y"); z = inv.getDouble("z");
        } else {
            var sp = home.getSpawnPos();
            x = sp.getX() + 0.5; y = sp.getY(); z = sp.getZ() + 0.5;
        }
        if (home.getRegistryKey() == Island.KEY) home = p.getServer().getOverworld();
        p.changeGameMode(inv != null ? GameMode.byName(inv.getString("mode"), GameMode.SURVIVAL) : GameMode.SURVIVAL);
        p.teleport(home, x, y, z, p.getYaw(), p.getPitch());
        p.getInventory().clear();
        if (inv != null) p.getInventory().readNbt(inv.getList("items", NbtElement.COMPOUND_TYPE));
        p.setHealth(p.getMaxHealth());
        if (!p.getInventory().containsAny(s -> s.isOf(ModItems.INVITATION_CARD))) p.giveItemStack(new ItemStack(ModItems.INVITATION_CARD));
        if (winnings > 0) {
            int chips = (int) Math.min(64 * 9, winnings / 1_000_000_000L);
            while (chips > 0) {
                int n = Math.min(64, chips);
                p.giveItemStack(new ItemStack(ModItems.GOLD_CHIP, n));
                chips -= n;
            }
        }
        Net.send(p, "hud", new NbtCompound());
        Net.send(p, "cutscene_end");
    }

    /** Forget a player's saved progress (/playground reset). */
    public static void reset(ServerPlayerEntity p) {
        Session s = of(p);
        if (s != null) end(s, false);
        State st = State.get(p.getServer());
        st.progress.remove(p.getUuid());
        st.markDirty();
    }

    // ------------------------------------------------------------------ save data

    public static final class State extends PersistentState {
        final Map<UUID, NbtCompound> progress = new HashMap<>();
        final Map<UUID, NbtCompound> inventories = new HashMap<>();
        int nextRow = 0;

        static final Type<State> TYPE = new Type<>(State::new, State::read, null);

        static State get(MinecraftServer server) {
            return server.getWorld(World.OVERWORLD).getPersistentStateManager().getOrCreate(TYPE, "playground");
        }

        static State read(NbtCompound n, RegistryWrapper.WrapperLookup lookup) {
            State s = new State();
            NbtCompound pr = n.getCompound("progress");
            for (String k : pr.getKeys()) s.progress.put(UUID.fromString(k), pr.getCompound(k));
            NbtCompound inv = n.getCompound("inventories");
            for (String k : inv.getKeys()) s.inventories.put(UUID.fromString(k), inv.getCompound(k));
            s.nextRow = n.getInt("nextRow");
            return s;
        }

        @Override
        public NbtCompound writeNbt(NbtCompound n, RegistryWrapper.WrapperLookup lookup) {
            NbtCompound pr = new NbtCompound();
            progress.forEach((k, v) -> pr.put(k.toString(), v));
            n.put("progress", pr);
            NbtCompound inv = new NbtCompound();
            inventories.forEach((k, v) -> inv.put(k.toString(), v));
            n.put("inventories", inv);
            n.putInt("nextRow", nextRow);
            return n;
        }
    }
}
