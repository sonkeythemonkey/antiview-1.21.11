package net.antiview.mixin;

import net.antiview.AntiView;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void antiview$tick(CallbackInfo ci) {
        try {
            AntiView.get().onTick();
        } catch (RuntimeException e) {
            AntiView.LOG.error("tick failed", e);
        }
    }
}
