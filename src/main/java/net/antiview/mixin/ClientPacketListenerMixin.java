package net.antiview.mixin;

import java.util.UUID;
import net.antiview.AntiView;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.BossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// TAIL runs only on the main thread: the network-thread pass exits early to reschedule.
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @Inject(method = "handleSystemChat", at = @At("TAIL"))
    private void antiview$handleSystemChat(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        AntiView.get().onText(packet.overlay() ? "actionbar" : "system", packet.content().getString());
    }

    @Inject(method = "setActionBarText", at = @At("TAIL"))
    private void antiview$setActionBarText(ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
        AntiView.get().onText("actionbar", packet.text().getString());
    }

    @Inject(method = "setTitleText", at = @At("TAIL"))
    private void antiview$setTitleText(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        AntiView.get().onText("title", packet.text().getString());
    }

    @Inject(method = "setSubtitleText", at = @At("TAIL"))
    private void antiview$setSubtitleText(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        AntiView.get().onText("subtitle", packet.text().getString());
    }

    @Inject(method = "handleBossUpdate", at = @At("TAIL"))
    private void antiview$handleBossUpdate(ClientboundBossEventPacket packet, CallbackInfo ci) {
        packet.dispatch(new ClientboundBossEventPacket.Handler() {
            @Override
            public void add(UUID id, Component name, float progress, BossEvent.BossBarColor color,
                    BossEvent.BossBarOverlay overlay, boolean darken, boolean music, boolean fog) {
                AntiView.get().onText("bossbar", name.getString());
            }

            @Override
            public void updateName(UUID id, Component name) {
                AntiView.get().onText("bossbar", name.getString());
            }
        });
    }

    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void antiview$handleLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        AntiView.get().onJoin();
    }

    @Inject(method = "handleRespawn", at = @At("TAIL"))
    private void antiview$handleRespawn(ClientboundRespawnPacket packet, CallbackInfo ci) {
        AntiView.get().onWorldSwitch();
    }

    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void antiview$command(String command, CallbackInfo ci) {
        if (AntiView.get().onCommand(command)) ci.cancel();
    }
}
