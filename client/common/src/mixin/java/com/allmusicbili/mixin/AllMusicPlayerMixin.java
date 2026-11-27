package com.allmusicbili.mixin;

import com.allmusicbili.BiliSync;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.coloryr.allmusic.client.core.AllMusicPlayer", remap = false)
public class AllMusicPlayerMixin {
    @Inject(method = "setMusic(Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void allmusicbili$setMusic(String url, CallbackInfo ci) {
        BiliSync sync = BiliSync.get();
        if (sync != null && sync.onSetMusic(this, url)) {
            ci.cancel();
        }
    }
}
