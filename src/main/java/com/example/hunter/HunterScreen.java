package com.example.hunter;

import java.util.List;
import java.util.UUID;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class HunterScreen extends Screen {
    private static final int PANEL_WIDTH = 420;
    private static final int PANEL_HEIGHT = 380;
    private static final int ROW_HEIGHT = 24;
    private final List<HunterNetwork.PlayerOption> players;
    private final UUID chosen;
    private final boolean visibleToEveryone;
    private final boolean auraEnabled;
    private final boolean stareAuraEnabled;
    private final int points;
    private int firstVisiblePlayer;

    private boolean possessMode;
    private boolean worldMode;
    private boolean auraMode;
    private int worldTargetAction = -1;

    public HunterScreen(List<HunterNetwork.PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points) {
        super(Component.literal("Hunter visibility"));
        this.players = List.copyOf(players);
        this.chosen = chosen;
        this.visibleToEveryone = visibleToEveryone;
        this.auraEnabled = auraEnabled;
        this.stareAuraEnabled = stareAuraEnabled;
        this.points = points;
    }

    @Override
    protected void init() {
        int left = panelLeft();
        int top = panelTop();

        if (auraMode) {
            addRenderableWidget(Button.builder(
                Component.literal(auraEnabled ? "Aura fog: ON" : "Aura fog: OFF"),
                button -> choose(HunterNetwork.MODE_TOGGLE_AURA, null)
            ).bounds(left + 16, top + 70, panelWidth() - 32, 20).build());
            addRenderableWidget(Button.builder(
                Component.literal(stareAuraEnabled ? "Stare curse: ON" : "Stare curse: OFF"),
                button -> choose(HunterNetwork.MODE_TOGGLE_STARE_AURA, null)
            ).bounds(left + 16, top + 96, panelWidth() - 32, 20).build());
        } else if (worldMode) {
            Button deleteChunkButton = Button.builder(
                Component.literal("Delete current chunk (100 pts)"),
                button -> choose(HunterNetwork.MODE_DELETE_CHUNK, null)
            ).bounds(left + 16, top + 70, panelWidth() - 32, 20).build();
            deleteChunkButton.active = points >= HunterManager.DELETE_CHUNK_COST;
            addRenderableWidget(deleteChunkButton);
            Button lightningButton = Button.builder(
                Component.literal("Lightning (50 pts)"),
                button -> selectWorldAction(HunterNetwork.MODE_LIGHTNING)
            ).bounds(left + 16, top + 96, (panelWidth() - 36) / 2, 20).build();
            lightningButton.active = points >= HunterManager.LIGHTNING_COST;
            addRenderableWidget(lightningButton);
            addRenderableWidget(Button.builder(Component.literal("Red Block Hunt"),
                button -> selectWorldAction(HunterNetwork.MODE_RED_BLOCK_HUNT)
            ).bounds(left + 20 + (panelWidth() - 36) / 2, top + 96, (panelWidth() - 36) / 2, 20).build());
        } else {
        int buttonWidth = (panelWidth() - 48) / 2;
        int buttonY = top + 56;

        String invisibleLabel = chosen == null && !visibleToEveryone
            ? "Invisible (current)" : "Invisible to everyone";
        String everyoneLabel = visibleToEveryone
            ? "Everyone (current)" : "Visible to everyone";

        addRenderableWidget(Button.builder(Component.literal(invisibleLabel), button ->
            choose(HunterNetwork.MODE_INVISIBLE, null)
        ).bounds(left + 16, buttonY, buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.literal(everyoneLabel), button ->
            choose(HunterNetwork.MODE_EVERYONE, null)
        ).bounds(left + 32 + buttonWidth, buttonY, buttonWidth, 20).build());
        Button blindButton = Button.builder(
            Component.literal("Blind nearest (5 pts, within 5 blocks)"),
            button -> choose(HunterNetwork.MODE_BLIND_NEAREST, null)
        ).bounds(left + 16, top + 82, panelWidth() - 32, 20).build();
        blindButton.active = points >= HunterManager.BLIND_COST;
        addRenderableWidget(blindButton);
        int timeButtonY = top + 121;
        int timeButtonGap = 4;
        int timeButtonWidth = (panelWidth() - 32 - timeButtonGap * 3) / 4;
        addTimeButton("Dawn", HunterNetwork.MODE_SET_DAWN, left + 16,
            timeButtonY, timeButtonWidth);
        addTimeButton("Noon", HunterNetwork.MODE_SET_NOON,
            left + 16 + timeButtonWidth + timeButtonGap, timeButtonY, timeButtonWidth);
        addTimeButton("Dusk", HunterNetwork.MODE_SET_DUSK,
            left + 16 + (timeButtonWidth + timeButtonGap) * 2, timeButtonY, timeButtonWidth);
        addTimeButton("Midnight", HunterNetwork.MODE_SET_MIDNIGHT,
            left + 16 + (timeButtonWidth + timeButtonGap) * 3, timeButtonY, timeButtonWidth);
        addRenderableWidget(Button.builder(
                Component.literal(possessMode
                    ? "Click: take over (" + HunterPossession.COST + " pts)"
                    : "Click: set visibility"),
                button -> { possessMode = !possessMode; rebuildWidgets(); }
            ).bounds(left + panelWidth() - 176, top + 145, 160, 20).build());
        }
        addRenderableWidget(Button.builder(
                Component.literal(worldMode ? "Back to hunter abilities" : "World abilities"),
                button -> { worldMode = !worldMode; auraMode = false; rebuildWidgets(); }
            ).bounds(left + 16, top + panelHeight() - 28, 180, 20).build());
        addRenderableWidget(Button.builder(
                Component.literal(auraMode ? "Back to hunter abilities" : "Aura"),
                button -> { auraMode = !auraMode; worldMode = false; rebuildWidgets(); }
            ).bounds(left + 202, top + panelHeight() - 28, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
            .bounds(left + panelWidth() - 76, top + panelHeight() - 28, 60, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);

        int left = panelLeft();
        int top = panelTop();
        int right = left + panelWidth();
        int bottom = top + panelHeight();

        graphics.fill(left - 2, top - 2, right + 2, bottom + 2, 0xB0000000);
        graphics.fill(left, top, right, bottom, 0xF0141B27);
        graphics.fill(left, top, right, top + 2, 0xFF58B7C7);
        graphics.drawCenteredString(font, title, width / 2, top + 13, 0xFFFFFFFF);
        graphics.drawCenteredString(font, currentSetting(), width / 2, top + 34, 0xFFB7C8D8);
        graphics.drawCenteredString(font, "Anger: " + points, width / 2, top + 46, 0xFFE8A04A);
        if (auraMode) {
            graphics.drawString(font, "Aura fog", left + 16, top + 132, 0xFFE0E8F0);
            graphics.drawString(font, "Fog fades in near the edge of your aura.",
                left + 16, top + 156, 0xFFB7C8D8);
            graphics.drawString(font, "Range: " + HunterMod.FOG_RANGE + " blocks. This costs no anger points.",
                left + 16, top + 172, 0xFFB7C8D8);
            graphics.drawString(font, "Stare curse: " + (stareAuraEnabled ? "ON" : "OFF"),
                left + 16, top + 188, 0xFFB7C8D8);
        } else if (worldMode) {
            if (worldTargetAction != -1) {
                graphics.drawString(font, worldTargetAction == HunterNetwork.MODE_LIGHTNING
                    ? "Choose a player to strike with lightning." : "Choose a player for the Red Block Hunt.",
                    left + 16, top + 124, 0xFFE0E8F0);
            } else {
                graphics.drawString(font, "World abilities", left + 16, top + 132, 0xFFE0E8F0);
                graphics.drawString(font, "Clears every block and non-player entity in your current chunk.",
                    left + 16, top + 156, 0xFFB7C8D8);
                graphics.drawString(font, "Players are preserved; the chunk remains empty afterward.",
                    left + 16, top + 172, 0xFFB7C8D8);
            }
        } else {
            graphics.drawString(font, "Set time (5 anger points each)", left + 16, top + 108, 0xFFE0E8F0);
            graphics.drawString(font, possessMode ? "Choose a body to take over" : "Choose who can see you",
                left + 16, top + 151, 0xFFE0E8F0);
        }

        if (!auraMode && (!worldMode || worldTargetAction != -1)) {
            int rowTop = listTop();
            int rowBottom = listBottom();
            graphics.fill(left + 14, rowTop - 2, right - 14, rowBottom, 0xFF0D121B);

            int rowCount = visibleRowCount();
            if (players.isEmpty()) {
                graphics.drawCenteredString(font, "No other players are online", width / 2,
                    rowTop + 10, 0xFF9BAAB9);
            } else {
                for (int row = 0; row < rowCount; row++) {
                    int playerIndex = firstVisiblePlayer + row;
                    if (playerIndex >= players.size()) {
                        break;
                    }
                    HunterNetwork.PlayerOption player = players.get(playerIndex);
                    int y = rowTop + row * ROW_HEIGHT;
                    boolean selected = !worldMode && player.id().equals(chosen);
                    boolean hovered = mouseX >= left + 18 && mouseX <= right - 18
                        && mouseY >= y && mouseY < y + ROW_HEIGHT - 2;
                    int color = selected ? 0xFF24493E : hovered ? 0xFF283749 : 0xFF1A2431;
                    graphics.fill(left + 18, y, right - 18, y + ROW_HEIGHT - 2, color);
                    String label = selected ? player.name() + "  [current]" : player.name();
                    graphics.drawString(font, label, left + 28, y + 6,
                        selected ? 0xFF8FE0B3 : 0xFFE0E8F0);
                    graphics.drawString(font, ">", right - 34, y + 5, 0xFF7F9AAF);
                }
            }

            if (firstVisiblePlayer > 0) {
                graphics.drawCenteredString(font, "^", right - 24, rowTop + 2, 0xFF9BAAB9);
            }
            if (firstVisiblePlayer + rowCount < players.size()) {
                graphics.drawCenteredString(font, "v", right - 24, rowBottom - 12, 0xFF9BAAB9);
            }
        }

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private String currentSetting() {
        if (visibleToEveryone) {
            return "Current: visible to everyone";
        }
        if (chosen != null) {
            return players.stream()
                .filter(player -> player.id().equals(chosen))
                .map(player -> "Current: visible only to " + player.name())
                .findFirst()
                .orElse("Current: invisible to everyone");
        }
        return "Current: invisible to everyone";
    }

    private void selectWorldAction(int action) {
        worldTargetAction = worldTargetAction == action ? -1 : action;
        firstVisiblePlayer = 0;
        rebuildWidgets();
    }

    private void choose(int mode, UUID target) {
        HunterNetwork.sendMenuAction(mode, target);
        onClose();
    }

    private void addTimeButton(String label, int mode, int x, int y, int buttonWidth) {
        Button button = Button.builder(Component.literal(label), clicked -> choose(mode, null))
            .bounds(x, y, buttonWidth, 20).build();
        button.active = points >= HunterManager.SET_TIME_COST;
        addRenderableWidget(button);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (auraMode) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (worldMode) {
            if (worldTargetAction == -1) {
                return super.mouseClicked(mouseX, mouseY, button);
            }
            int rowTop = listTop();
            int rowBottom = listBottom();
            if (button == 0 && mouseX >= panelLeft() + 18
                    && mouseX <= panelLeft() + panelWidth() - 18
                    && mouseY >= rowTop && mouseY < rowBottom) {
                int row = (int) (mouseY - rowTop) / ROW_HEIGHT;
                int playerIndex = firstVisiblePlayer + row;
                if (row < visibleRowCount() && playerIndex < players.size()) {
                    choose(worldTargetAction, players.get(playerIndex).id());
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int rowTop = listTop();
        int rowBottom = listBottom();
        if (button == 0 && mouseX >= panelLeft() + 18 && mouseX <= panelLeft() + panelWidth() - 18
                && mouseY >= rowTop && mouseY < rowBottom) {
            int row = (int) (mouseY - rowTop) / ROW_HEIGHT;
            int playerIndex = firstVisiblePlayer + row;
            if (row < visibleRowCount() && playerIndex < players.size()) {
                choose(possessMode ? HunterNetwork.MODE_POSSESS : HunterNetwork.MODE_PLAYER,
                    players.get(playerIndex).id());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (!auraMode && (!worldMode || worldTargetAction != -1) && mouseX >= panelLeft()
                && mouseX <= panelLeft() + panelWidth()
                && mouseY >= listTop() && mouseY <= listBottom() && players.size() > visibleRowCount()) {
            int maxOffset = players.size() - visibleRowCount();
            firstVisiblePlayer = Math.max(0, Math.min(maxOffset,
                firstVisiblePlayer - (int) Math.signum(delta)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    private int visibleRowCount() {
        return Math.max(1, (listBottom() - listTop()) / ROW_HEIGHT);
    }

    private int panelWidth() {
        return Math.min(PANEL_WIDTH, width - 32);
    }

    private int panelHeight() {
        return Math.min(PANEL_HEIGHT, height - 24);
    }

    private int panelLeft() {
        return (width - panelWidth()) / 2;
    }

    private int panelTop() {
        return (height - panelHeight()) / 2;
    }

    private int listTop() {
        return panelTop() + (worldMode ? 140 : 168);
    }

    private int listBottom() {
        return panelTop() + panelHeight() - 40;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
