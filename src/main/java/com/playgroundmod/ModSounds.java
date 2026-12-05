package com.playgroundmod;

import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;

public final class ModSounds {
    public static final SoundEvent RIFLE_SHOT = reg("rifle_shot");
    public static final SoundEvent PISTOL_SHOT = reg("pistol_shot");
    public static final SoundEvent RELOAD = reg("reload");
    public static final SoundEvent DRY_FIRE = reg("dry_fire");
    /** Miss Pip's song: "Pip-pip, stand still... Pip-pip, don't you move" (one full phrase, ~4.5 s at normal pitch). */
    public static final SoundEvent PIP_SONG = reg("pip_song");
    public static final SoundEvent PIP_SCAN = reg("pip_scan");
    public static final SoundEvent BELL = reg("bell");
    public static final SoundEvent ALARM = reg("alarm");
    public static final SoundEvent ANNOUNCE = reg("announce");
    public static final SoundEvent MUSIC_BOX = reg("music_box");
    public static final SoundEvent WALTZ = reg("waltz");
    public static final SoundEvent DRUM = reg("drum");
    public static final SoundEvent COIN_RAIN = reg("coin_rain");
    public static final SoundEvent HEARTBEAT = reg("heartbeat");
    public static final SoundEvent WHOOSH = reg("whoosh");
    public static final SoundEvent STING = reg("sting");

    private static SoundEvent reg(String name) {
        return Registry.register(Registries.SOUND_EVENT, Playground.id(name), SoundEvent.of(Playground.id(name)));
    }

    public static void init() {}
}
