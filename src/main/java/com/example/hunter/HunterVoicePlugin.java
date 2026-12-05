package com.example.hunter;

import java.util.UUID;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;

@ForgeVoicechatPlugin
public class HunterVoicePlugin implements VoicechatPlugin {
    private VoicechatServerApi api;

    @Override public String getPluginId() { return "hunter"; }

    @Override
    public void registerEvents(EventRegistration reg) {
        reg.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        reg.registerEvent(MicrophonePacketEvent.class, this::onMic);
    }

    private void onMic(MicrophonePacketEvent e) {
        VoicechatConnection sender = e.getSenderConnection();
        if (sender == null || api == null) return;

        UUID hunterId = sender.getPlayer().getUuid();
        if (!HunterManager.isHunter(hunterId)) return;

        if (HunterManager.appearsToEveryone(hunterId)) return;

        e.cancel();                                   // no proximity broadcast
        UUID target = HunterManager.chosenFor(hunterId);
        if (target == null) return;                   // invisible = silent

        VoicechatConnection tc = api.getConnectionOf(target);
        if (tc != null) {
            api.sendStaticSoundPacketTo(tc,
                e.getPacket().staticSoundPacketBuilder().build());
        }
    }
}