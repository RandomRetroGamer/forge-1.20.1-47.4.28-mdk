package com.example.hunter;

import java.util.UUID;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.SoundPacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;

@ForgeVoicechatPlugin
public class HunterVoicePlugin implements VoicechatPlugin {
    private volatile VoicechatServerApi api;

    @Override public String getPluginId() { return "hunter"; }

    @Override
    public void registerEvents(EventRegistration reg) {
        reg.registerEvent(VoicechatServerStartedEvent.class, e -> api = e.getVoicechat());
        reg.registerEvent(MicrophonePacketEvent.class, this::onMic);
        reg.registerEvent(EntitySoundPacketEvent.class, this::onSound);
        reg.registerEvent(LocationalSoundPacketEvent.class, this::onSound);
        reg.registerEvent(StaticSoundPacketEvent.class, this::onSound);
    }

    private void onSound(SoundPacketEvent<?> event) {
        VoicechatConnection receiver = event.getReceiverConnection();
        if (receiver != null && BloodCurse.isCursed(receiver.getPlayer().getUuid())) event.cancel();
    }

    private void onMic(MicrophonePacketEvent e) {
        VoicechatConnection sender = e.getSenderConnection();
        if (sender == null) return;

        UUID senderId = sender.getPlayer().getUuid();

        // Victim is muted while someone else drives their body
        // This must happen before checking the API reference: cancellation does not
        // require the server API and should work during voice-chat initialization too.
        if (BloodCurse.isCursed(senderId) || HunterPossession.isPossessed(senderId)) {
            e.cancel();
            return;
        }

        if (api == null) return;

        if (!HunterManager.isHunter(senderId)) return;

        // Hunter speaks normally from the body's position (same coordinates as the victim)
        if (HunterPossession.isPossessing(senderId)) return;

        if (HunterManager.appearsToEveryone(senderId)) return;

        e.cancel();
        UUID target = HunterManager.chosenFor(senderId);
        if (target == null || BloodCurse.isCursed(target)) return;

        VoicechatConnection tc = api.getConnectionOf(target);
        if (tc != null) {
            api.sendStaticSoundPacketTo(tc, e.getPacket().staticSoundPacketBuilder().build());
        }
    }
}
