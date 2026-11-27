package com.allmusicbili.mixin;

import com.allmusicbili.BiliSync;
import com.coloryr.allmusic.codec.MusicPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.coloryr.allmusic.client.core.AllMusicCore", remap = false)
public class AllMusicCoreMixin {
    @Inject(method = "packDo(Lcom/coloryr/allmusic/codec/MusicPack;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private static void allmusicbili$packDo(MusicPack pack, CallbackInfo ci) {
        BiliSync sync = BiliSync.get();
        if (sync != null && sync.onPacket(pack)) {
            ci.cancel();
        }
    }

    @Inject(method = "stopPlaying()V", at = @At("HEAD"), remap = false)
    private static void allmusicbili$stopPlaying(CallbackInfo ci) {
        BiliSync sync = BiliSync.get();
        if (sync != null) {
            sync.onStop();
        }
    }
}
