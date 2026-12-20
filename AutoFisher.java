package com.litematicafixer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

import java.util.concurrent.atomic.AtomicBoolean;

/** Cast -> wait for the bar -> reel the instant the marker hits green -> cast again. */
public final class AutoFisher {

    public static final AutoFisher INSTANCE = new AutoFisher();

    private enum State { READY, WAITING, REELED }

    private static final int CAST_DELAY_TICKS = 8;      // pause before every cast
    private static final int RECAST_DELAY_TICKS = 14;   // pause after reeling before next cast
    private static final int GIVE_UP_TICKS = 20 * 120;  // no bar for 2 min -> reset the rod
    private static final long BAR_GONE_NANOS = 1_500_000_000L;

    private volatile boolean enabled;
    private volatile State state = State.READY;
    private volatile int leadMs = 50;                   // latency compensation, see /lfix lead

    private int ticks;
    private int frame;
    private volatile boolean barSeen;
    private volatile boolean fired;
    private volatile long lastBarNanos;

    private final BarDetector detector = new BarDetector();
    private final ReelTrigger trigger = new ReelTrigger();
    private final AtomicBoolean pending = new AtomicBoolean();

    private AutoFisher() {}

    public boolean isEnabled() { return enabled; }
    public int getLeadMs() { return leadMs; }
    public void setLeadMs(int ms) { leadMs = Math.max(0, Math.min(500, ms)); }

    public void toggle() {
        enabled = !enabled;
        resetCycle();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.literal("Litematica fixer: " + (enabled ? "ON" : "OFF")), true);
        }
    }

    private void resetCycle() {
        state = State.READY;
        ticks = 0;
        barSeen = false;
        fired = false;
        detector.reset();
        trigger.reset();
    }

    // ---- 20 Hz logic -----------------------------------------------------

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || mc.player == null || mc.gameMode == null || mc.screen != null) return;
        boolean hooked = mc.player.fishing != null;

        switch (state) {
            case READY -> {
                if (hooked) { state = State.WAITING; ticks = 0; return; }   // already cast by hand
                if (++ticks >= CAST_DELAY_TICKS) {
                    useRod(mc);
                    state = State.WAITING;
                    ticks = 0;
                    barSeen = false;
                    fired = false;
                }
            }
            case WAITING -> {
                ticks++;
                long now = System.nanoTime();
                if (!hooked && ticks > 10) { resetCycle(); return; }                      // hook vanished
                if (barSeen && !fired && now - lastBarNanos > BAR_GONE_NANOS) reel(mc);   // minigame failed
                else if (ticks > GIVE_UP_TICKS) reel(mc);                                 // nothing happened
            }
            case REELED -> {
                if (++ticks >= RECAST_DELAY_TICKS) resetCycle();
            }
        }
    }

    // ---- per-frame bar detection ----------------------------------------

    /** Called at the very end of GameRenderer.render, after the GUI is drawn. */
    public void onFrameEnd() {
        Minecraft mc = Minecraft.getInstance();
        if (!enabled || state != State.WAITING || fired || mc.player == null
                || mc.player.fishing == null || mc.screen != null) return;
        if (pending.get()) return;
        frame++;
        if (!detector.isLocked() && frame % 6 != 0) return;   // cheap idle polling until the bar shows up

        pending.set(true);
        try {
            Screenshot.takeScreenshot(mc.getMainRenderTarget(), image -> {
                try {
                    handle(image);
                } catch (Throwable t) {
                    t.printStackTrace();
                } finally {
                    image.close();
                    pending.set(false);
                }
            });
        } catch (Throwable t) {
            pending.set(false);
            throw t;
        }
    }

    private void handle(NativeImage image) {
        if (fired || state != State.WAITING) return;
        BarDetector.Result r = detector.scan(new BarDetector.Pixels() {
            @Override public int width() { return image.getWidth(); }
            @Override public int height() { return image.getHeight(); }
            @Override public int rgb(int x, int y) { return image.getPixel(x, y) & 0xFFFFFF; }
        });
        long now = System.nanoTime();
        if (r == null) { trigger.reset(); return; }

        barSeen = true;
        lastBarNanos = now;
        if (trigger.update(r, now, leadMs / 1000.0)) {
            fired = true;
            Minecraft mc = Minecraft.getInstance();
            if (mc.isSameThread()) reel(mc); else mc.execute(() -> reel(mc));
        }
    }

    // ---- actions -----------------------------------------------------------

    private void useRod(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) return;
        mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    private void reel(Minecraft mc) {
        useRod(mc);
        state = State.REELED;
        ticks = 0;
        barSeen = false;
        detector.reset();
        trigger.reset();
    }
}
