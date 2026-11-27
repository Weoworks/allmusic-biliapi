package com.allmusicbili.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Accessor for Screen#addRenderableWidget, which is protected and whose
 * descriptor is remapped at runtime. Using a mixin accessor keeps the call
 * working in production instead of relying on a Mojang-mapped method name.
 */
@Mixin(Screen.class)
public interface ScreenAccessor {
    @Invoker("addRenderableWidget")
    GuiEventListener allmusicbili$addRenderableWidget(GuiEventListener widget);
}
