package net.livaddons.gui.clickgui;

/** Time-based ease-out animation (ported from NoammAddons' Animation, CC0). */
public final class Anim {
    private final long duration;
    private float value;
    private float start;
    private float target;
    private long startTime;

    public Anim(long duration) {
        this(duration, 0f);
    }

    public Anim(long duration, float initial) {
        this.duration = duration;
        this.value = this.start = this.target = initial;
    }

    public float value() {
        return value;
    }

    public void update(float newTarget) {
        if (newTarget != target) {
            target = newTarget;
            start = value;
            startTime = System.currentTimeMillis();
        }
        long elapsed = System.currentTimeMillis() - startTime;
        double progress = Math.max(0, Math.min(1, elapsed / (double) duration));
        value = progress >= 1 ? target : start + (target - start) * (float) (1 - (1 - progress) * (1 - progress));
    }

    public void set(float v) {
        value = start = target = v;
        startTime = 0;
    }
}
