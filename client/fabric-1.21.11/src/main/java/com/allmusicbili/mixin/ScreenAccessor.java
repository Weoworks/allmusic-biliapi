package com.allmusicbili.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Accessor for Screen#addRenderableWidget. The method is protected, so the
 * mixin accessor is the version-safe way to add our slider to a vanilla screen.
 */
@Mixin(Screen.class)
public interface ScreenAccessor {
    @Invoker("addRenderableWidget")
    GuiEventListener allmusicbili$addRenderableWidget(GuiEventListener widget);
}
