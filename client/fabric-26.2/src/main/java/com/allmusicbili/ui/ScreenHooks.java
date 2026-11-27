package com.allmusicbili.ui;

import com.allmusicbili.mixin.ScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.Predicate;

public final class ScreenHooks {
    private static SeekSlider slider;
    private static Screen screen;
    private static Predicate<Screen> soundScreenDetector = s -> false;

    private ScreenHooks() {
    }

    public static void setSoundScreenDetector(Predicate<Screen> detector) {
        soundScreenDetector = detector == null ? s -> false : detector;
    }

    public static void onScreenInit(Screen candidate) {
        if (!soundScreenDetector.test(candidate)) {
            return;
        }
        int doneLeft = candidate.width / 2 - 100;
        int sliderWidth = Math.min(180, Math.max(60, doneLeft - 20));
        SeekSlider created = new SeekSlider(10, candidate.height - 27, sliderWidth, 20);
        try {
            ((ScreenAccessor) (Object) candidate).allmusicbili$addRenderableWidget(created);
        } catch (Throwable e) {
            System.err.println("[allmusic-bili] could not add seek slider: " + e);
        }
        slider = created;
        screen = candidate;
    }

    public static void tick() {
        if (slider == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.screen() != screen) {
            slider = null;
            screen = null;
            return;
        }
        if (!slider.isDragging()) {
            slider.updateFromSession();
        }
    }
}