package com.example.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class HunterNetwork {
    private static final String PROTOCOL_VERSION = "6";
    private static final int OPEN_SCREEN_PACKET = 0;
    private static final int MENU_ACTION_PACKET = 1;
    private static final int CHUNK_INFECTION_PACKET = 5;
    private static final int CHUNK_DELETION_START_PACKET = 6;
    private static final int HUNTER_APPEARANCE_PACKET = 7;
    static final int MODE_INVISIBLE = 0;
    static final int MODE_EVERYONE = 1;
    static final int MODE_PLAYER = 2;
    static final int MODE_BLIND_NEAREST = 3;
    static final int MODE_SET_DAWN = 4;
    static final int MODE_SET_NOON = 5;
    static final int MODE_SET_DUSK = 6;
    static final int MODE_SET_MIDNIGHT = 7;

    static final int MODE_POSSESS = 8;
    static final int MODE_DELETE_CHUNK = 9;
    static final int MODE_LIGHTNING = 10;
    static final int MODE_TOGGLE_AURA = 11;
    static final int MODE_TOGGLE_STARE_AURA = 12;
    static final int MODE_RED_BLOCK_HUNT = 13;
    static final int MODE_ZOMBIES = 14;
    static final int MODE_BLOOD_CURSE = 15;
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        ResourceLocation.fromNamespaceAndPath("hunter", "main"),
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals
    );

    public static void register() {
        CHANNEL.messageBuilder(LimbPacket.class, 11, NetworkDirection.PLAY_TO_CLIENT)
            .encoder((packet, buffer) -> {
                buffer.writeUUID(packet.player);
                buffer.writeByte(packet.lost);
            })
            .decoder(buffer -> new LimbPacket(buffer.readUUID(), buffer.readUnsignedByte()))
            .consumerMainThread(LimbPacket::handle)
            .add();
        CHANNEL.messageBuilder(GrabThrowPacket.class, 10, NetworkDirection.PLAY_TO_SERVER)
            .encoder((packet, buffer) -> {})
            .decoder(buffer -> new GrabThrowPacket())
            .consumerMainThread(GrabThrowPacket::handle)
            .add();
        CHANNEL.messageBuilder(BloodCursePacket.class, 9, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(BloodCursePacket::encode)
            .decoder(BloodCursePacket::decode)
            .consumerMainThread(BloodCursePacket::handle)
            .add();
        CHANNEL.messageBuilder(HunterEffectsPacket.class, 8, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(HunterEffectsPacket::encode)
            .decoder(HunterEffectsPacket::decode)
            .consumerMainThread(HunterEffectsPacket::handle)
            .add();
        CHANNEL.messageBuilder(OpenScreenPacket.class, OPEN_SCREEN_PACKET, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(OpenScreenPacket::encode)
            .decoder(OpenScreenPacket::decode)
            .consumerMainThread(OpenScreenPacket::handle)
            .add();
        CHANNEL.messageBuilder(MenuActionPacket.class, MENU_ACTION_PACKET, NetworkDirection.PLAY_TO_SERVER)
            .encoder(MenuActionPacket::encode)
            .decoder(MenuActionPacket::decode)
            .consumerMainThread(MenuActionPacket::handle)
            .add();
        CHANNEL.messageBuilder(AuraStatePacket.class, 2, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(AuraStatePacket::encode)
            .decoder(AuraStatePacket::decode)
            .consumerMainThread(AuraStatePacket::handle)
            .add();
        CHANNEL.messageBuilder(FogStatePacket.class, 3, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(FogStatePacket::encode)
            .decoder(FogStatePacket::decode)
            .consumerMainThread(FogStatePacket::handle)
            .add();
        CHANNEL.messageBuilder(StareStatePacket.class, 4, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(StareStatePacket::encode)
            .decoder(StareStatePacket::decode)
            .consumerMainThread(StareStatePacket::handle)
            .add();
        CHANNEL.messageBuilder(ChunkInfectionPacket.class, CHUNK_INFECTION_PACKET,
                NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ChunkInfectionPacket::encode)
            .decoder(ChunkInfectionPacket::decode)
            .consumerMainThread(ChunkInfectionPacket::handle)
            .add();
        CHANNEL.messageBuilder(ChunkDeletionStartPacket.class, CHUNK_DELETION_START_PACKET,
                NetworkDirection.PLAY_TO_CLIENT)
            .encoder(ChunkDeletionStartPacket::encode)
            .decoder(ChunkDeletionStartPacket::decode)
            .consumerMainThread(ChunkDeletionStartPacket::handle)
            .add();
        CHANNEL.messageBuilder(HunterAppearancePacket.class, HUNTER_APPEARANCE_PACKET,
                NetworkDirection.PLAY_TO_CLIENT)
            .encoder(HunterAppearancePacket::encode)
            .decoder(HunterAppearancePacket::decode)
            .consumerMainThread(HunterAppearancePacket::handle)
            .add();
    }

    static void syncLimbs(ServerPlayer player) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> player),
            new LimbPacket(player.getUUID(), MadGodLimbs.lost(player)));
    }

    static void sendLimbs(ServerPlayer viewer, ServerPlayer player) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
            new LimbPacket(player.getUUID(), MadGodLimbs.lost(player)));
    }

    private record LimbPacket(UUID player, int lost) {
        private void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setLostLimbs(player, lost));
        }
    }

    static void sendGrabThrow() {
        CHANNEL.sendToServer(new GrabThrowPacket());
    }

    private record GrabThrowPacket() {
        private void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) MadGodGrab.activate(player);
            context.get().setPacketHandled(true);
        }
    }

    static void sendBloodCurse(ServerPlayer player, ServerPlayer quarry) {
        BloodCursePacket packet = quarry == null ? new BloodCursePacket(null, Vec3.ZERO)
            : new BloodCursePacket(quarry.getUUID(), quarry.getEyePosition());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    private record BloodCursePacket(UUID quarry, Vec3 destination) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeNullable(quarry, FriendlyByteBuf::writeUUID);
            if (quarry != null) {
                buffer.writeDouble(destination.x);
                buffer.writeDouble(destination.y);
                buffer.writeDouble(destination.z);
            }
        }

        private static BloodCursePacket decode(FriendlyByteBuf buffer) {
            UUID quarry = buffer.readNullable(FriendlyByteBuf::readUUID);
            return new BloodCursePacket(quarry, quarry == null ? Vec3.ZERO
                : new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
        }

        private void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setBloodCurse(quarry, destination));
        }
    }

    public static void openMenu(ServerPlayer hunter) {
        sendMenu(hunter, false);
    }

    private static void sendMenu(ServerPlayer hunter, boolean refresh) {
        List<PlayerOption> players = hunter.server.getPlayerList().getPlayers().stream()
            .filter(player -> !player.getUUID().equals(hunter.getUUID()))
            .map(player -> new PlayerOption(player.getUUID(), player.getGameProfile().getName()))
            .toList();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> hunter), new OpenScreenPacket(
            players,
            HunterManager.chosenFor(hunter.getUUID()),
            HunterManager.appearsToEveryone(hunter.getUUID()),
            HunterManager.isAuraEnabled(hunter),
            HunterManager.isStareAuraEnabled(hunter),
            AngerData.get(hunter.server).get(), refresh
        ));
    }

    public static void broadcastHunterAppearance(UUID playerId, boolean isHunter) {
        CHANNEL.send(PacketDistributor.ALL.noArg(),
            new HunterAppearancePacket(playerId, isHunter));
    }

    public static void sendHunterAppearancesTo(ServerPlayer viewer) {
        for (ServerPlayer hunter : viewer.server.getPlayerList().getPlayers()) {
            if (hunter != viewer && HunterManager.isHunter(hunter.getUUID())) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
                    new HunterAppearancePacket(hunter.getUUID(), true));
            }
        }
    }

    public static void sendFogState(ServerPlayer viewer, float intensity) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new FogStatePacket(intensity));
    }

    public static void sendHunterEffects(ServerPlayer player) {
        boolean hunter = HunterManager.isHunter(player.getUUID());
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new HunterEffectsPacket(
            hunter, hunter && HunterManager.isAuraEnabled(player),
            hunter && HunterManager.isStareAuraEnabled(player)));
    }

    private record HunterEffectsPacket(boolean hunter, boolean fog, boolean stare) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeBoolean(hunter);
            buffer.writeBoolean(fog);
            buffer.writeBoolean(stare);
        }

        private static HunterEffectsPacket decode(FriendlyByteBuf buffer) {
            return new HunterEffectsPacket(buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean());
        }

        private void handle(Supplier<NetworkEvent.Context> context) {
            context.get().setPacketHandled(true);
            DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setHunterEffects(hunter, fog, stare));
        }
    }

    public static void sendStareState(ServerPlayer viewer, float intensity, UUID hunterId) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer),
            new StareStatePacket(intensity, hunterId));
    }

    public static void broadcastChunkInfection(net.minecraft.server.level.ServerLevel level, int chunkX, int chunkZ) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension),
            new ChunkInfectionPacket(level.dimension().location(), chunkX, chunkZ));
    }

    public static void broadcastChunkDeletionStart(ServerPlayer source, int chunkX, int chunkZ,
            int durationTicks) {
        CHANNEL.send(PacketDistributor.DIMENSION.with(source.serverLevel()::dimension), new ChunkDeletionStartPacket(
            source.serverLevel().dimension().location(), chunkX, chunkZ, durationTicks));
    }

    public static void sendMenuAction(int mode, UUID target) {
        CHANNEL.sendToServer(new MenuActionPacket(mode, target));
    }

    public record PlayerOption(UUID id, String name) {
    }

    private record OpenScreenPacket(List<PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points, boolean refresh) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeBoolean(chosen != null);
            if (chosen != null) {
                buffer.writeUUID(chosen);
            }
            buffer.writeBoolean(visibleToEveryone);
            buffer.writeBoolean(auraEnabled);
            buffer.writeBoolean(stareAuraEnabled);
            buffer.writeVarInt(players.size());
            for (PlayerOption player : players) {
                buffer.writeUUID(player.id());
                buffer.writeUtf(player.name(), 64);
            }
            buffer.writeVarInt(points);
            buffer.writeBoolean(refresh);
        }

        private static OpenScreenPacket decode(FriendlyByteBuf buffer) {
            UUID chosen = buffer.readBoolean() ? buffer.readUUID() : null;
            boolean visibleToEveryone = buffer.readBoolean();
            boolean auraEnabled = buffer.readBoolean();
            boolean stareAuraEnabled = buffer.readBoolean();
            int playerCount = buffer.readVarInt();
            if (playerCount < 0 || playerCount > 256) {
                throw new IllegalArgumentException("Invalid hunter menu player count: " + playerCount);
            }
            List<PlayerOption> players = new ArrayList<>(playerCount);
            for (int i = 0; i < playerCount; i++) {
                players.add(new PlayerOption(buffer.readUUID(), buffer.readUtf(64)));
            }
            int points = buffer.readVarInt();
            return new OpenScreenPacket(
                players, chosen, visibleToEveryone, auraEnabled, stareAuraEnabled, points, buffer.readBoolean());
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.openHunterScreen(
                    players, chosen, visibleToEveryone, auraEnabled, stareAuraEnabled, points, refresh)
            ));
            context.setPacketHandled(true);
        }
    }

    private record AuraStatePacket(UUID hunterId, boolean enabled) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeUUID(hunterId);
            buffer.writeBoolean(enabled);
        }

        private static AuraStatePacket decode(FriendlyByteBuf buffer) {
            return new AuraStatePacket(buffer.readUUID(), buffer.readBoolean());
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setAuraEnabled(hunterId, enabled)
            ));
            context.setPacketHandled(true);
        }
    }

    private record HunterAppearancePacket(UUID playerId, boolean isHunter) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeUUID(playerId);
            buffer.writeBoolean(isHunter);
        }

        private static HunterAppearancePacket decode(FriendlyByteBuf buffer) {
            return new HunterAppearancePacket(buffer.readUUID(), buffer.readBoolean());
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setHunterAppearance(playerId, isHunter)
            ));
            context.setPacketHandled(true);
        }
    }

    private record ChunkInfectionPacket(ResourceLocation dimension, int chunkX, int chunkZ) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(dimension);
            buffer.writeInt(chunkX);
            buffer.writeInt(chunkZ);
        }

        private static ChunkInfectionPacket decode(FriendlyByteBuf buffer) {
            return new ChunkInfectionPacket(
                buffer.readResourceLocation(), buffer.readInt(), buffer.readInt());
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.addInfectedChunk(dimension, chunkX, chunkZ)
            ));
            context.setPacketHandled(true);
        }
    }

    private record ChunkDeletionStartPacket(ResourceLocation dimension, int chunkX, int chunkZ,
            int durationTicks) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(dimension);
            buffer.writeInt(chunkX);
            buffer.writeInt(chunkZ);
            buffer.writeVarInt(durationTicks);
        }

        private static ChunkDeletionStartPacket decode(FriendlyByteBuf buffer) {
            return new ChunkDeletionStartPacket(
                buffer.readResourceLocation(), buffer.readInt(), buffer.readInt(), buffer.readVarInt());
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.startChunkDeletion(dimension, chunkX, chunkZ, durationTicks)
            ));
            context.setPacketHandled(true);
        }
    }

    private record FogStatePacket(float intensity) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeFloat(intensity);
        }

        private static FogStatePacket decode(FriendlyByteBuf buffer) {
            return new FogStatePacket(buffer.readFloat());
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setFogIntensity(intensity)
            ));
            context.setPacketHandled(true);
        }
    }

    private record StareStatePacket(float intensity, UUID hunterId) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeFloat(intensity);
            buffer.writeBoolean(hunterId != null);
            if (hunterId != null) {
                buffer.writeUUID(hunterId);
            }
        }

        private static StareStatePacket decode(FriendlyByteBuf buffer) {
            float intensity = buffer.readFloat();
            UUID hunterId = buffer.readBoolean() ? buffer.readUUID() : null;
            return new StareStatePacket(intensity, hunterId);
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.setStareState(intensity, hunterId)
            ));
            context.setPacketHandled(true);
        }
    }

    private record MenuActionPacket(int mode, UUID target) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeVarInt(mode);
            buffer.writeBoolean(target != null);
            if (target != null) {
                buffer.writeUUID(target);
            }
        }

        private static MenuActionPacket decode(FriendlyByteBuf buffer) {
            int mode = buffer.readVarInt();
            UUID target = buffer.readBoolean() ? buffer.readUUID() : null;
            return new MenuActionPacket(mode, target);
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> {
                ServerPlayer sender = context.getSender();
                try {
                    apply(sender);
                } finally {
                    if (sender != null && HunterManager.isHunter(sender.getUUID())) sendMenu(sender, true);
                }
            });
            context.setPacketHandled(true);
        }

        private void apply(ServerPlayer hunter) {
            if (hunter == null) {
                return;
            }
            if (!HunterManager.isHunter(hunter.getUUID())) {
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You are not assigned as a hunter."
                ));
                return;
            }

            if (mode == MODE_INVISIBLE && target == null) {
                HunterManager.setChosen(hunter, null);
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You are now invisible to everyone."
                ));
                hunter.sendSystemMessage(Component.literal("Invisible to everyone"), true);
            } else if (mode == MODE_EVERYONE && target == null) {
                HunterManager.setVisibleToEveryone(hunter);
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You now appear to everyone."
                ));
                hunter.sendSystemMessage(Component.literal("Appearing to everyone"), true);
            } else if (mode == MODE_PLAYER && target != null) {
                ServerPlayer selected = hunter.server.getPlayerList().getPlayer(target);
                if (selected == null || selected == hunter) {
                    hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "That player is no longer available."
                    ));
                    return;
                }
                HunterManager.setChosen(hunter, selected.getUUID());
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You now appear to " + selected.getGameProfile().getName() + " only."
                ));
                hunter.sendSystemMessage(Component.literal(
                    "Appearing to " + selected.getGameProfile().getName()
                ), true);
            } else if (mode == MODE_BLIND_NEAREST && target == null) {
                if (AngerData.get(hunter.server).get() < HunterManager.BLIND_COST) {
                    hunter.sendSystemMessage(Component.literal(
                        "Not enough anger points (need " + HunterManager.BLIND_COST + ")."
                    ));
                    return;
                }
                ServerPlayer blinded = HunterManager.blindNearestPlayer(hunter);
                if (blinded == null) {
                    hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "No player within 5 blocks could be blinded."
                    ));
                    return;
                }
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You blinded " + blinded.getGameProfile().getName() + " for 2.5 seconds."
                ));
            } else if (target == null && timeOfDay(mode) >= 0) {
                if (HunterManager.setWorldTimeOfDay(hunter, timeOfDay(mode))) {
                    hunter.sendSystemMessage(Component.literal(
                        "You set the time to " + timeName(mode) + " for "
                            + HunterManager.SET_TIME_COST + " anger points."
                    ));
                } else {
                    hunter.sendSystemMessage(Component.literal(
                        "Not enough anger points (need " + HunterManager.SET_TIME_COST + ")."
                    ));
                }
            } else if (mode == MODE_BLOOD_CURSE && target != null) {
                BloodCurse.cast(hunter, hunter.server.getPlayerList().getPlayer(target));
            } else if (mode == MODE_POSSESS && target != null) {
                ServerPlayer selected = hunter.server.getPlayerList().getPlayer(target);
                if (selected == null) {
                    hunter.sendSystemMessage(Component.literal("That player is no longer available."));
                    return;
                }
                String error = HunterPossession.start(hunter, selected);
                if (error != null) {
                    hunter.sendSystemMessage(Component.literal(error));
                    return;
                }
                hunter.sendSystemMessage(Component.literal(
                    "You now control " + selected.getGameProfile().getName() + ". /hunter release to leave."));
            } else if (mode == MODE_DELETE_CHUNK && target == null) {
                if (HunterManager.beginChunkDeletion(hunter)) {
                    hunter.sendSystemMessage(Component.literal(
                        "Started deleting the chunk you were standing in for "
                            + HunterManager.DELETE_CHUNK_COST + " anger points."));
                } else {
                    hunter.sendSystemMessage(Component.literal(
                        "Chunk already queued or not enough anger points (need " + HunterManager.DELETE_CHUNK_COST + ")."));
                }
            } else if (mode == MODE_ZOMBIES && target == null) {
                HunterZombies.summon(hunter);
            } else if (mode == MODE_RED_BLOCK_HUNT && target != null) {
                RedBlockHunt.start(hunter, hunter.server.getPlayerList().getPlayer(target));
            } else if (mode == MODE_LIGHTNING && target != null) {
                ServerPlayer selected = hunter.server.getPlayerList().getPlayer(target);
                if (selected == null || selected == hunter
                        || !selected.isAlive() || selected.isSpectator()) {
                    hunter.sendSystemMessage(Component.literal("That player is no longer available."));
                    return;
                }
                if (HunterManager.strikeLightning(hunter, selected)) {
                    hunter.sendSystemMessage(Component.literal(
                        "Lightning struck " + selected.getGameProfile().getName() + " for "
                            + HunterManager.LIGHTNING_COST + " anger points."));
                } else {
                    hunter.sendSystemMessage(Component.literal(
                        "Not enough anger points (need " + HunterManager.LIGHTNING_COST + ")."));
                }
            } else if (mode == MODE_TOGGLE_AURA && target == null) {
                boolean enabled = !HunterManager.isAuraEnabled(hunter);
                HunterManager.setAuraEnabled(hunter, enabled);
                hunter.sendSystemMessage(Component.literal(
                    enabled ? "Hunter aura fog enabled." : "Hunter aura fog disabled."
                ));
            } else if (mode == MODE_TOGGLE_STARE_AURA && target == null) {
                boolean enabled = !HunterManager.isStareAuraEnabled(hunter);
                HunterManager.setStareAuraEnabled(hunter, enabled);
                hunter.sendSystemMessage(Component.literal(
                    enabled ? "Stare aura enabled." : "Stare aura disabled."
                ));
            } else {
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "That visibility option is invalid."
                ));
            }
        }

        private long timeOfDay(int mode) {
            return switch (mode) {
                case MODE_SET_DAWN -> 0;
                case MODE_SET_NOON -> 6_000;
                case MODE_SET_DUSK -> 12_000;
                case MODE_SET_MIDNIGHT -> 18_000;
                default -> -1;
            };
        }

        private String timeName(int mode) {
            return switch (mode) {
                case MODE_SET_DAWN -> "dawn";
                case MODE_SET_NOON -> "noon";
                case MODE_SET_DUSK -> "dusk";
                case MODE_SET_MIDNIGHT -> "midnight";
                default -> throw new IllegalArgumentException("Unknown time mode: " + mode);
            };
        }
    }

    private HunterNetwork() {
    }
}

