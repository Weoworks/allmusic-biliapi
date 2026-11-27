package com.allmusicbili.ui;

import com.allmusicbili.BiliSync;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

public class SeekSlider extends AbstractSliderButton {
    private boolean dragging;

    public SeekSlider(int x, int y, int width, int height) {
        super(x, y, width, height, Component.empty(), 0.0);
        updateFromSession();
    }

    public void updateFromSession() {
        BiliSync sync = BiliSync.get();
        BiliSync.Snapshot snap = sync == null ? null : sync.snapshot();
        if (snap == null || !snap.active || snap.durationMs <= 0) {
            this.active = false;
            setMessage(Component.literal("AllMusic: --:-- / --:--"));
            return;
        }
        this.active = true;
        double value = snap.positionMs / (double) snap.durationMs;
        if (!dragging) {
            this.value = Math.max(0.0, Math.min(1.0, value));
        }
        setMessage(Component.literal("AllMusic  " + format(snap.positionMs) + " / " + format(snap.durationMs)));
    }

    @Override
    protected void updateMessage() {
        // Message is refreshed by updateFromSession with the live position.
    }

    @Override
    protected void applyValue() {
        // Dragging fires applyValue for every mouse movement; seeking that often
        // would tear down and reconnect AllMusic's stream continuously. The
        // actual seek happens once, when the drag is released.
        if (this.dragging) return;
        BiliSync sync = BiliSync.get();
        if (sync != null) {
            sync.seekToFraction(this.value);
        }
    }

    @Override
    public void onDrag(double mouseX, double mouseY, double deltaX, double deltaY) {
        this.dragging = true;
        super.onDrag(mouseX, mouseY, deltaX, deltaY);
    }

    @Override
    public void onRelease(double mouseX, double mouseY) {
        this.dragging = false;
        // AbstractSliderButton#onRelease updates the value from the mouse and
        // calls applyValue() again, which now performs exactly one seek.
        super.onRelease(mouseX, mouseY);
    }

    public boolean isDragging() {
        return dragging;
    }

    private static String format(long ms) {
        long total = Math.max(0, ms) / 1000L;
        long m = total / 60L;
        long s = total % 60L;
        return String.format("%d:%02d", m, s);
    }
}
