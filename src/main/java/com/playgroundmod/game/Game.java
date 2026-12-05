package com.playgroundmod.game;

import com.playgroundmod.ModSounds;

/**
 * A numbered game. Adds the title-card intro and a helper countdown timer on top of {@link Step}.
 * <p>Typical begin(): build the arena, spawn everyone, then
 * {@code s.playCutscene(introCutscene(), this::startPlay)}.
 */
public abstract class Game extends Step {
    /** "Red Light, Green Light" etc. */
    public abstract String title();

    /** One-line rules shown on the title card. */
    public abstract String rules();

    /** Remaining time for {@link #timerTick()} in ticks, or -1 when no timer runs. */
    protected int timeLeft = -1;

    protected void startTimer(int seconds) {
        timeLeft = seconds * 20;
    }

    /** Call every tick while the timer should run; updates the HUD. Returns true the tick it hits zero. */
    protected boolean timerTick() {
        if (timeLeft < 0) return false;
        timeLeft--;
        if (timeLeft % 20 == 0) {
            s.hud().putInt("timer", Math.max(0, timeLeft / 20));
            s.markHud();
            if (timeLeft > 0 && timeLeft <= 200) s.sound(ModSounds.HEARTBEAT, 0.6f, 1.0f + (200 - timeLeft) / 400f);
        }
        if (timeLeft == 0) { timeLeft = -1; s.hud().putInt("timer", 0); s.markHud(); return true; }
        return false;
    }

    protected void stopTimer() {
        timeLeft = -1;
        s.hud().remove("timer");
        s.markHud();
    }

    /** Sets the HUD header to this game. */
    protected void hudHeader(int number) {
        s.hud().putString("game", "GAME " + number + " · " + title().toUpperCase());
        s.markHud();
    }
}
