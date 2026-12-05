package com.example.hunter;

import java.util.UUID;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod("hunter")
public class HunterMod {
    public HunterMod() {
        MinecraftForge.EVENT_BUS.register(this);
        HunterNetwork.register();
    }

    @SubscribeEvent
    public void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(
            Commands.literal("hunter")
                .then(Commands.literal("add").requires(s -> s.hasPermission(2))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        HunterManager.addHunter(EntityArgument.getPlayer(c, "player"));
                        c.getSource().sendSuccess(() -> Component.literal("Hunter added"), true);
                        return 1;
                    })))
                .then(Commands.literal("remove").requires(s -> s.hasPermission(2))
                    .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                        ServerPlayer p = EntityArgument.getPlayer(c, "player");
                        HunterManager.setChosen(p, null);
                        HunterManager.removeHunter(p);
                        return 1;
                    })))
                .then(Commands.literal("menu").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (HunterManager.isHunter(p.getUUID())) HunterNetwork.openMenu(p);
                    return 1;
                }))
                .then(Commands.literal("release").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    boolean ended = HunterPossession.end(p);
                    c.getSource().sendSuccess(() -> Component.literal(
                        ended ? "You left the body." : "You aren't controlling anyone."), false);
                    return 1;
                }))
                .then(Commands.literal("points")
                    .executes(c -> showAngerPoints(c.getSource()))
                    .then(Commands.literal("get").executes(c -> showAngerPoints(c.getSource())))
                    .then(Commands.literal("add")
                        .requires(s -> s.hasPermission(2))
                        .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                            .executes(c -> {
                                int amount = IntegerArgumentType.getInteger(c, "amount");
                                AngerData.get(c.getSource().getServer()).add(amount);
                                c.getSource().sendSuccess(
                                    () -> Component.literal("Added " + amount + " anger points."),
                                    true
                                );
                                return 1;
                            }))))
        );
    }

    private static int showAngerPoints(CommandSourceStack source) {
        int points = AngerData.get(source.getServer()).get();
        source.sendSuccess(() -> Component.literal("Anger: " + points), false);
        return points;
    }

    @SubscribeEvent
    public void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer player) {
            HunterManager.restoreHunter(player);
            if (HunterManager.isHunter(player.getUUID())) {
                player.sendSystemMessage(Component.literal(
                    "The world's anger: " + AngerData.get(player.server).get() + " points."
                ));
            }
        }
    }

    @SubscribeEvent
    public void onClone(PlayerEvent.Clone e) {
        if (e.getOriginal() instanceof ServerPlayer original
                && e.getEntity() instanceof ServerPlayer clone) {
            HunterManager.copyHunterStatus(original, clone);
        }
    }

    // If the chosen player leaves, go back to invisible/silent
    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID leaving = e.getEntity().getUUID();
        for (UUID h : HunterManager.huntersChoosing(leaving)) {
            ServerPlayer hp = e.getEntity().getServer().getPlayerList().getPlayer(h);
            if (hp != null) HunterManager.setChosen(hp, null);
        }
    }
}