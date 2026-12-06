package com.example.hunter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class HunterNetwork {
    private static final String PROTOCOL_VERSION = "1";
    private static final int OPEN_SCREEN_PACKET = 0;
    private static final int MENU_ACTION_PACKET = 1;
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
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        ResourceLocation.fromNamespaceAndPath("hunter", "main"),
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals
    );

    public static void register() {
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
    }

    public static void openMenu(ServerPlayer hunter) {
        List<PlayerOption> players = hunter.server.getPlayerList().getPlayers().stream()
            .filter(player -> !player.getUUID().equals(hunter.getUUID()))
            .map(player -> new PlayerOption(player.getUUID(), player.getGameProfile().getName()))
            .toList();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> hunter), new OpenScreenPacket(
            players,
            HunterManager.chosenFor(hunter.getUUID()),
            HunterManager.appearsToEveryone(hunter.getUUID()),
            AngerData.get(hunter.server).get()
        ));
    }

    public static void sendMenuAction(int mode, UUID target) {
        CHANNEL.sendToServer(new MenuActionPacket(mode, target));
    }

    public record PlayerOption(UUID id, String name) {
    }

    private record OpenScreenPacket(List<PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, int points) {
        private void encode(FriendlyByteBuf buffer) {
            buffer.writeBoolean(chosen != null);
            if (chosen != null) {
                buffer.writeUUID(chosen);
            }
            buffer.writeBoolean(visibleToEveryone);
            buffer.writeVarInt(players.size());
            for (PlayerOption player : players) {
                buffer.writeUUID(player.id());
                buffer.writeUtf(player.name(), 64);
            }
            buffer.writeVarInt(points);
        }

        private static OpenScreenPacket decode(FriendlyByteBuf buffer) {
            UUID chosen = buffer.readBoolean() ? buffer.readUUID() : null;
            boolean visibleToEveryone = buffer.readBoolean();
            int playerCount = buffer.readVarInt();
            if (playerCount < 0 || playerCount > 256) {
                throw new IllegalArgumentException("Invalid hunter menu player count: " + playerCount);
            }
            List<PlayerOption> players = new ArrayList<>(playerCount);
            for (int i = 0; i < playerCount; i++) {
                players.add(new PlayerOption(buffer.readUUID(), buffer.readUtf(64)));
            }
            int points = buffer.readVarInt();
            return new OpenScreenPacket(players, chosen, visibleToEveryone, points);
        }

        private void handle(Supplier<NetworkEvent.Context> contextSupplier) {
            NetworkEvent.Context context = contextSupplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(
                net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> HunterClient.openHunterScreen(players, chosen, visibleToEveryone, points)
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
            context.enqueueWork(() -> apply(context.getSender()));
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
            } else if (mode == MODE_EVERYONE && target == null) {
                HunterManager.setVisibleToEveryone(hunter);
                hunter.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You now appear to everyone."
                ));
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
                if (HunterManager.deleteCurrentChunk(hunter)) {
                    hunter.sendSystemMessage(Component.literal(
                        "Deleted the chunk you were standing in for "
                            + HunterManager.DELETE_CHUNK_COST + " anger points."));
                } else {
                    hunter.sendSystemMessage(Component.literal(
                        "Not enough anger points (need " + HunterManager.DELETE_CHUNK_COST + ")."));
                }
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
