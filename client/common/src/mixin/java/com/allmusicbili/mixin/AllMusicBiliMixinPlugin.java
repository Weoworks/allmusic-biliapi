package com.allmusicbili.mixin;

import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * AllMusic is an optional runtime dependency in practice: the mod's mixins
 * must not crash the game when AllMusic is missing. ScreenAccessor only needs
 * Minecraft and is always applied; the two AllMusic hooks are skipped when the
 * AllMusic classes are absent.
 */
public final class AllMusicBiliMixinPlugin implements IMixinConfigPlugin {
    private static final boolean ALLMUSIC_PRESENT = hasClass("com.coloryr.allmusic.client.core.AllMusicCore")
            && hasClass("com.coloryr.allmusic.client.core.AllMusicPlayer");

    private static boolean hasClass(String name) {
        try {
            Class.forName(name, false, AllMusicBiliMixinPlugin.class.getClassLoader());
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.endsWith(".ScreenAccessor")) {
            return true;
        }
        return ALLMUSIC_PRESENT;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                         String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, org.objectweb.asm.tree.ClassNode targetClass,
                          String mixinClassName, IMixinInfo mixinInfo) {
    }
}
