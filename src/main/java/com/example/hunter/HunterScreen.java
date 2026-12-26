package com.example.hunter;

import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class HunterScreen extends Screen {
    private static final int PANEL_WIDTH = 420, PANEL_HEIGHT = 380, ROW_HEIGHT = 24;
    private enum Tab { VISIBILITY, PLAYERS, WORLD, AURA }
    private List<HunterNetwork.PlayerOption> players;
    private UUID chosen;
    private boolean visibleToEveryone, auraEnabled, stareAuraEnabled;
    private int points;
    private Tab tab = Tab.VISIBILITY;
    private int targetAction = -1, firstVisiblePlayer;

    public HunterScreen(List<HunterNetwork.PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points) {
        super(Component.literal("Hunter abilities"));
        this.players = List.copyOf(players);
        this.chosen = chosen;
        this.visibleToEveryone = visibleToEveryone;
        this.auraEnabled = auraEnabled;
        this.stareAuraEnabled = stareAuraEnabled;
        this.points = points;
    }

    public void updateState(List<HunterNetwork.PlayerOption> players, UUID chosen,
            boolean visibleToEveryone, boolean auraEnabled, boolean stareAuraEnabled, int points) {
        this.players = List.copyOf(players);
        this.chosen = chosen;
        this.visibleToEveryone = visibleToEveryone;
        this.auraEnabled = auraEnabled;
        this.stareAuraEnabled = stareAuraEnabled;
        this.points = points;
        firstVisiblePlayer = Math.min(firstVisiblePlayer, Math.max(0, players.size() - visibleRowCount()));
        rebuildWidgets();
    }

    @Override
    protected void init() {
        int left = panelLeft(), top = panelTop(), inner = panelWidth() - 32;
        String[] labels = {"Visibility", "Players", "World", "Aura"};
        Tab[] tabs = Tab.values();
        int tabWidth = (inner - 12) / 4;
        for (int i = 0; i < tabs.length; i++) {
            Tab destination = tabs[i];
            Button button = Button.builder(Component.literal(labels[i]), clicked -> {
                tab = destination;
                targetAction = -1;
                firstVisiblePlayer = 0;
                rebuildWidgets();
            }).bounds(left + 16 + i * (tabWidth + 4), top + 47, tabWidth, 20).build();
            button.active = tab != destination;
            addRenderableWidget(button);
        }
        if (tab == Tab.VISIBILITY) {
            int half = (inner - 4) / 2;
            addAction(chosen == null && !visibleToEveryone ? "Invisible (current)" : "Invisible to everyone",
                HunterNetwork.MODE_INVISIBLE, left + 16, top + 91, half, true);
            addAction(visibleToEveryone ? "Everyone (current)" : "Visible to everyone",
                HunterNetwork.MODE_EVERYONE, left + 20 + half, top + 91, half, true);
        } else if (tab == Tab.PLAYERS && targetAction == HunterNetwork.MODE_BLOOD_CURSE) {
            addTargetButton("Back to player abilities", HunterNetwork.MODE_BLOOD_CURSE,
                left + 16, top + 76, inner, true);
        } else if (tab == Tab.PLAYERS) {
            addAction("Blind nearest (5 pts, within 5 blocks)", HunterNetwork.MODE_BLIND_NEAREST,
                left + 16, top + 91, inner, points >= HunterManager.BLIND_COST);
            addTargetButton("Take over (" + HunterPossession.COST + " pts)", HunterNetwork.MODE_POSSESS,
                left + 16, top + 117, inner, points >= HunterPossession.COST);
            addTargetButton("Lightning (50 pts)", HunterNetwork.MODE_LIGHTNING,
                left + 16, top + 143, (inner - 4) / 2, points >= HunterManager.LIGHTNING_COST);
            addTargetButton("Red Block Hunt", HunterNetwork.MODE_RED_BLOCK_HUNT,
                left + 20 + (inner - 4) / 2, top + 143, (inner - 4) / 2, true);
            addAction("Zombie horde", HunterNetwork.MODE_ZOMBIES, left + 16, top + 169, (inner - 4) / 2, true);
            addTargetButton("Blood Curse (" + BloodCurse.COST + " pts)", HunterNetwork.MODE_BLOOD_CURSE,
                left + 20 + (inner - 4) / 2, top + 169, (inner - 4) / 2, points >= BloodCurse.COST);
        } else if (tab == Tab.WORLD) {
            int gap = 4, w = (inner - gap * 3) / 4;
            addAction("Dawn", HunterNetwork.MODE_SET_DAWN, left + 16, top + 102, w, points >= HunterManager.SET_TIME_COST);
            addAction("Noon", HunterNetwork.MODE_SET_NOON, left + 16 + (w + gap), top + 102, w, points >= HunterManager.SET_TIME_COST);
            addAction("Dusk", HunterNetwork.MODE_SET_DUSK, left + 16 + (w + gap) * 2, top + 102, w, points >= HunterManager.SET_TIME_COST);
            addAction("Midnight", HunterNetwork.MODE_SET_MIDNIGHT, left + 16 + (w + gap) * 3, top + 102, w, points >= HunterManager.SET_TIME_COST);
            addAction("Delete current chunk (100 pts)", HunterNetwork.MODE_DELETE_CHUNK,
                left + 16, top + 155, inner, points >= HunterManager.DELETE_CHUNK_COST);
        } else {
            addAction("Aura fog: " + (auraEnabled ? "ON" : "OFF"), HunterNetwork.MODE_TOGGLE_AURA,
                left + 16, top + 91, inner, true);
            addAction("Stare curse: " + (stareAuraEnabled ? "ON" : "OFF"), HunterNetwork.MODE_TOGGLE_STARE_AURA,
                left + 16, top + 117, inner, true);
        }
        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
            .bounds(left + panelWidth() - 76, top + panelHeight() - 28, 60, 20).build());
    }

    private void addAction(String label, int mode, int x, int y, int w, boolean enabled) {
        Button button = Button.builder(Component.literal(label), clicked -> choose(mode, null)).bounds(x, y, w, 20).build();
        button.active = enabled;
        addRenderableWidget(button);
    }

    private void addTargetButton(String label, int mode, int x, int y, int w, boolean enabled) {
        Button button = Button.builder(Component.literal((targetAction == mode ? "> " : "") + label), clicked -> {
            targetAction = targetAction == mode ? -1 : mode;
            firstVisiblePlayer = 0;
            rebuildWidgets();
        }).bounds(x, y, w, 20).build();
        button.active = enabled;
        addRenderableWidget(button);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX(), mouseY = graphics.mouseY();
        int left = panelLeft(), top = panelTop(), right = left + panelWidth(), bottom = top + panelHeight();
        graphics.fill(left - 2, top - 2, right + 2, bottom + 2, 0xB0000000);
        graphics.fill(left, top, right, bottom, 0xF0141B27);
        graphics.fill(left, top, right, top + 2, 0xFF58B7C7);
        graphics.centeredText(font, title, width / 2, top + 10, 0xFFFFFFFF);
        graphics.centeredText(font, "Anger: " + points, width / 2, top + 27, 0xFFE8A04A);
        if (tab == Tab.VISIBILITY) {
            graphics.text(font, currentSetting(), left + 16, top + 76, 0xFFB7C8D8);
            graphics.text(font, "Or choose one player who can see you:", left + 16, top + 122, 0xFFE0E8F0);
        } else if (tab == Tab.PLAYERS && targetAction == HunterNetwork.MODE_BLOOD_CURSE) {
            graphics.text(font, "Blood Curse: choose the attacker (" + BloodCurse.COST + " pts)",
                left + 16, top + 104, 0xFFFF8888);
            graphics.text(font, "Hunts the nearest visible PvP target.",
                left + 16, top + 118, 0xFFE0E8F0);
            graphics.text(font, "Ends on death or after " + BloodCurse.SECONDS + " seconds.",
                left + 16, top + 132, 0xFFB7C8D8);
        } else if (tab == Tab.PLAYERS) {
            graphics.text(font, "Player abilities", left + 16, top + 76, 0xFFB7C8D8);
            String hint = targetAction == -1 ? "Select an ability above, then choose a player." :
                targetAction == HunterNetwork.MODE_POSSESS ? "Choose a player to take over:" :
                targetAction == HunterNetwork.MODE_LIGHTNING ? "Choose a player to strike:" : "Choose a player for the hunt:";
            graphics.text(font, hint, left + 16, top + 199, 0xFFE0E8F0);
        
        } else if (tab == Tab.WORLD) {
            graphics.text(font, "Set time (5 anger points each)", left + 16, top + 82, 0xFFE0E8F0);
            graphics.text(font, "Chunk deletion", left + 16, top + 139, 0xFFE0E8F0);
            graphics.text(font, "Clears blocks and non-player entities in your current chunk.", left + 16, top + 181, 0xFFB7C8D8);
            graphics.text(font, "Players are preserved; the chunk remains empty afterward.", left + 16, top + 197, 0xFFB7C8D8);
        } else {
            graphics.text(font, "Fog fades in near the edge of your aura.", left + 16, top + 155, 0xFFB7C8D8);
            graphics.text(font, "Range: " + HunterMod.FOG_RANGE + " blocks. No anger cost.", left + 16, top + 171, 0xFFB7C8D8);
        }
        if (showPlayers()) {
            int rowTop = listTop(), rowBottom = listBottom();
            graphics.fill(left + 14, rowTop - 2, right - 14, rowBottom, 0xFF0D121B);
            if (players.isEmpty()) graphics.centeredText(font, "No other players are online", width / 2, rowTop + 10, 0xFF9BAAB9);
            for (int row = 0; row < visibleRowCount() && firstVisiblePlayer + row < players.size(); row++) {
                HunterNetwork.PlayerOption player = players.get(firstVisiblePlayer + row);
                int y = rowTop + row * ROW_HEIGHT;
                boolean selected = tab == Tab.VISIBILITY && !visibleToEveryone && player.id().equals(chosen);
                boolean hovered = mouseX >= left + 18 && mouseX <= right - 18 && mouseY >= y && mouseY < y + ROW_HEIGHT - 2;
                graphics.fill(left + 18, y, right - 18, y + ROW_HEIGHT - 2, selected ? 0xFF24493E : hovered ? 0xFF283749 : 0xFF1A2431);
                graphics.text(font, player.name() + (selected ? "  [current]" : ""), left + 28, y + 6, selected ? 0xFF8FE0B3 : 0xFFE0E8F0);
                graphics.text(font, ">", right - 34, y + 5, 0xFF7F9AAF);
            }
            if (firstVisiblePlayer > 0) graphics.centeredText(font, "^", right - 24, rowTop + 2, 0xFF9BAAB9);
            if (firstVisiblePlayer + visibleRowCount() < players.size()) graphics.centeredText(font, "v", right - 24, rowBottom - 12, 0xFF9BAAB9);
        }
        super.extractRenderState(graphics);
    }

    private String currentSetting() {
        if (visibleToEveryone) return "Current: visible to everyone";
        if (chosen != null) return players.stream().filter(player -> player.id().equals(chosen))
            .map(player -> "Current: visible only to " + player.name()).findFirst().orElse("Current: selected player is offline");
        return "Current: invisible to everyone";
    }
    private void choose(int mode, UUID target) {
        HunterNetwork.sendMenuAction(mode, target);
        if (mode == HunterNetwork.MODE_DELETE_CHUNK) onClose();
        if (mode == HunterNetwork.MODE_BLOOD_CURSE) {
            targetAction = -1;
            firstVisiblePlayer = 0;
            rebuildWidgets();
        }
    }
    private boolean showPlayers() { return tab == Tab.VISIBILITY || (tab == Tab.PLAYERS && targetAction != -1); }
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        int button = event.button();
        if (showPlayers() && button == 0 && x >= panelLeft() + 18 && x <= panelLeft() + panelWidth() - 18 && y >= listTop() && y < listBottom()) {
            int row = (int) (y - listTop()) / ROW_HEIGHT, index = firstVisiblePlayer + row;
            if (row < visibleRowCount() && index < players.size()) {
                choose(tab == Tab.VISIBILITY ? HunterNetwork.MODE_PLAYER : targetAction, players.get(index).id());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }
    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double delta) {
        if (showPlayers() && x >= panelLeft() && x <= panelLeft() + panelWidth() && y >= listTop() && y <= listBottom() && players.size() > visibleRowCount()) {
            firstVisiblePlayer = Math.max(0, Math.min(players.size() - visibleRowCount(), firstVisiblePlayer - (int) Math.signum(delta)));
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, delta);
    }
    private int visibleRowCount() { return Math.max(0, (listBottom() - listTop()) / ROW_HEIGHT); }
    private int panelWidth() { return Math.min(PANEL_WIDTH, width - 32); }
    private int panelHeight() { return Math.min(PANEL_HEIGHT, height - 24); }
    private int panelLeft() { return (width - panelWidth()) / 2; }
    private int panelTop() { return (height - panelHeight()) / 2; }
    private int listTop() {
        if (tab == Tab.VISIBILITY) return panelTop() + 139;
        return panelTop() + (targetAction == HunterNetwork.MODE_BLOOD_CURSE ? 150 : 216);
    }
    private int listBottom() { return panelTop() + panelHeight() - 40; }
    @Override public boolean isPauseScreen() { return false; }
}


