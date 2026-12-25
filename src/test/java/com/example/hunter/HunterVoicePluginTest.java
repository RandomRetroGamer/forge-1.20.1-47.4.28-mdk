package com.example.hunter;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EntitySoundPacketEvent;
import de.maxhenkel.voicechat.api.events.Event;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.LocationalSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.StaticSoundPacketEvent;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HunterVoicePluginTest {
    @Test
    void registersVoiceRoutingWithTheForgeApi() {
        var plugin = new HunterVoicePlugin();
        assertEquals("hunter", plugin.getPluginId());
        assertTrue(plugin.getClass().isAnnotationPresent(ForgeVoicechatPlugin.class));
        var events = new HashSet<Class<?>>();
        plugin.registerEvents(new EventRegistration() {
            @Override
            public <T extends Event> void registerEvent(Class<T> type, Consumer<T> handler, int priority) {
                assertTrue(events.add(type), "Duplicate handler for " + type);
            }
        });
        assertEquals(Set.of(VoicechatServerStartedEvent.class, MicrophonePacketEvent.class,
            EntitySoundPacketEvent.class, LocationalSoundPacketEvent.class, StaticSoundPacketEvent.class), events);
    }
}
