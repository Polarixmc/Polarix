
package gg.arkogtag.polarix;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class PolarixScreen extends Screen {
    // Minecraft-inspired dark UI palette with icy POLARIX accents.
    private static final int PANEL = 0xF00A2440;
    private static final int PANEL_EDGE = 0xFF28618C;
    private static final int ICE = 0xFF8EDBFF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SLOT = 0xFF123A5C;
    private static final int SLOT_HIGHLIGHT = 0xFF4D9BCB;
    private static final int SLOT_SHADOW = 0xFF06172B;

    private static final String[] TABS = {
        "Combat", "Visuals", "HUD", "Modes", "Social", "Settings", "Cosmetics"
    };

    private int selectedTab = 1;
    private float openProgress = 0.0F;
    private float tabIndicatorX = -1.0F;
    private boolean closing = false;
    private int[] tabScroll = new int[TABS.length];
    private int socialPage = 0;
    private EditBox socialInput;
    private volatile JsonArray socialFriends = new JsonArray();
    private volatile JsonArray socialIncoming = new JsonArray();
    private volatile JsonArray socialOutgoing = new JsonArray();
    private volatile JsonArray socialMessages = new JsonArray();
    private volatile JsonArray socialAlerts = new JsonArray();
    private volatile JsonArray socialPartyMembers = new JsonArray();
    private volatile JsonArray socialPartyInvites = new JsonArray();
    private volatile JsonArray socialRanks = new JsonArray();
    private volatile JsonObject socialCurrentRank = null;
    private volatile boolean socialIsOwner = false;
    private int selectedRankIndex = 0;
    private volatile JsonObject socialParty = null;
    private volatile String socialFeedback = "Connect to load your POLARIX Social data.";
    private String selectedFriendUuid = "";
    private String selectedFriendName = "";
    private long lastSocialRefresh = 0L;

    public void closeAnimated() {
        closing = true;
    }

    @Override
    public void tick() {
        super.tick();
        if (selectedTab == 4 && PolarixSocialClient.isConnected()
                && (lastSocialRefresh == 0L || System.currentTimeMillis() - lastSocialRefresh > 5000L)) {
            refreshSocialPage();
        }
        float step = 0.16F;
        openProgress = Math.max(0.0F, Math.min(1.0F, openProgress + (closing ? -step : step)));
        if (closing && openProgress <= 0.0F) {
            net.minecraft.client.Minecraft.getInstance().setScreen(null);
        }
    }
    private boolean snowEnabled = true;
    private boolean compactHud = false;
    private int snowIntensity = 2;
    private int menuOpacity = 92;
    private static boolean hudKeystrokes = true;
    private static boolean hudFps = true;
    private static boolean hudCoordinates = false;
    private static boolean hudCps = true;
    private static boolean combatInfo = true;
    private static boolean armorDurability = true;
    private static boolean potionTimers = true;
    private static boolean customCrosshair = false;
    private static boolean fulbright = false;
    private static boolean hitboxes = false;
    private static int gameMode = 0;
    private int cosmeticsPage = 0;
    private static String selectedCape = "POLAR";
    private static boolean capeEnabled = true;
    private static String selectedCosmetic = "NONE";

    public static boolean showKeystrokes() { return hudKeystrokes; }
    public static boolean showFps() { return hudFps; }
    public static boolean showCoordinates() { return hudCoordinates; }
    public static boolean showCps() { return hudCps; }
    public static boolean showCombatInfo() { return combatInfo; }
    public static boolean showArmorDurability() { return armorDurability; }
    public static boolean showPotionTimers() { return potionTimers; }
    public static boolean showCustomCrosshair() { return customCrosshair; }
    public static boolean showHitboxes() { return hitboxes; }

    private static final String BRAND_SUBTITLE = "FROZEN BEYOND LIMITS";
    private static final String VERSION_LABEL = "1.21.11  •  FABRIC";
    private static volatile boolean preloaded;

    public static void preload() {
        PolarixCosmetics.load();
        selectedCape = PolarixCosmetics.cape();
        capeEnabled = PolarixCosmetics.capeEnabled();
        selectedCosmetic = PolarixCosmetics.cosmetic();
        int warmup = TABS.length + BRAND_SUBTITLE.length() + VERSION_LABEL.length();
        preloaded = warmup > 0;
    }

    protected PolarixScreen() {
        super(Component.literal("POLARIX"));
    }

    @Override
    protected void init() {
        super.init();
        socialInput = new EditBox(this.font, 0, 0, 190, 20, Component.literal("Social input"));
        socialInput.setMaxLength(1000);
        addRenderableWidget(socialInput);
        socialInput.setVisible(false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float eased = openProgress * openProgress * (3.0F - 2.0F * openProgress);
        float scale = 0.94F + 0.06F * eased;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(this.width / 2.0F, this.height / 2.0F);
        pose.scale(scale, scale);
        pose.translate(-this.width / 2.0F, -this.height / 2.0F);

        graphics.fill(0, 0, this.width, this.height, ((int)(0xB8 * eased) << 24) | 0x00081D31);
        graphics.fill(0, 0, this.width, this.height / 2, 0x180F5A83);
        drawScreenSnow(graphics);

        int panelWidth = panelWidth();
        int panelHeight = panelHeight();
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        int alpha = Math.max(90, Math.min(245, menuOpacity * 255 / 100));
        int panelColor = (alpha << 24) | 0x00102B46;

        // Recessed inventory-style window frame.
        graphics.fill(left - 2, top - 2, left + panelWidth + 2, top + panelHeight + 2, 0xFF041426);
        graphics.fill(left - 1, top - 1, left + panelWidth + 1, top + panelHeight + 1, 0xFF347AA8);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, panelColor);
        graphics.fill(left + 2, top + 2, left + panelWidth - 2, top + 3, 0xFF1B527B);
        graphics.fill(left + 2, top + 2, left + 3, top + panelHeight - 2, 0xFF1B527B);
        graphics.fill(left + panelWidth - 3, top + 2, left + panelWidth - 2, top + panelHeight - 2, 0xFF08213A);
        graphics.fill(left + 2, top + panelHeight - 3, left + panelWidth - 2, top + panelHeight - 2, 0xFF08213A);
        graphics.fill(left + 7, top + 7, left + panelWidth - 7, top + 49, 0xAA16466B);
        graphics.fill(left + 7, top + 49, left + panelWidth - 7, top + 50, 0xFF367CA8);

        graphics.drawString(this.font, "POLARIX", left + 18, top + 15, ICE, false);
        graphics.drawString(this.font, "FROZEN BEYOND LIMITS", left + 18, top + 31, 0xFFD5F1FF, false);
        graphics.drawString(this.font, "1.21.11  •  FABRIC", left + panelWidth - 116, top + 23, 0xFFD5F1FF, false);

        int tabGap = 5;
        int tabWidth = Math.max(1, (panelWidth - 40 - tabGap * (TABS.length - 1)) / TABS.length);

        float targetIndicatorX = left + 20 + selectedTab * (tabWidth + tabGap);
        if (tabIndicatorX < 0.0F) tabIndicatorX = targetIndicatorX;
        tabIndicatorX += (targetIndicatorX - tabIndicatorX) * 0.28F;
        graphics.fill((int) tabIndicatorX, top + 81, (int) tabIndicatorX + tabWidth, top + 83, ICE);

        for (int i = 0; i < TABS.length; i++) {
            int x = left + 20 + i * (tabWidth + tabGap);
            drawTab(graphics, x, top + 59, tabWidth, TABS[i], selectedTab == i);
        }

        graphics.fill(left + 20, top + 88, left + panelWidth - 20, top + 89, 0xFF08213A);
        graphics.fill(left + 20, top + 89, left + panelWidth - 20, top + 90, 0xFF347AA8);

        int contentTop = top + 96;
        int contentBottom = top + panelHeight - 34;
        graphics.enableScissor(left + 12, contentTop, left + panelWidth - 12, contentBottom);
        pose.pushMatrix();
        pose.translate(0.0F, -tabScroll[selectedTab]);
        drawSelectedPage(graphics, left, top, panelWidth);
        pose.popMatrix();
        graphics.disableScissor();

        // Scrollbar for the active section.
        int contentHeight = Math.max(1, contentBottom - contentTop);
        int scrollMax = maxScrollForTab(selectedTab);
        if (scrollMax > 0) {
            int trackX = left + panelWidth - 12;
            int trackY = contentTop + 4;
            int trackH = Math.max(12, contentHeight - 8);
            int thumbH = Math.max(18, trackH * contentHeight / (contentHeight + scrollMax));
            int thumbY = trackY + (trackH - thumbH) * tabScroll[selectedTab] / scrollMax;
            graphics.fill(trackX, trackY, trackX + 3, trackY + trackH, 0x55409BCB);
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, 0xFF8EDBFF);
        }

        if (snowEnabled) {
            drawSnow(graphics, left, top, panelWidth, panelHeight);
        }

        graphics.drawString(this.font, "Made by @Arkogtag", left + 20, top + panelHeight - 23, 0xFF9EDCFF, false);
        graphics.drawString(this.font, "RIGHT SHIFT  •  CLOSE", left + panelWidth - 137, top + panelHeight - 23, 0xFF79BFE8, false);

        if (selectedTab == 4 && socialInput != null) {
            int inputY = top + 109 + 145 - tabScroll[selectedTab];
            socialInput.setX(left + 22);
            socialInput.setY(inputY);
            socialInput.setVisible(socialPage == 0 || socialPage == 2 || (socialPage == 4 && socialParty != null) || socialPage == 5);
            if (socialPage == 0) socialInput.setHint(Component.literal("Minecraft username"));
            else if (socialPage == 2) socialInput.setHint(Component.literal("Write a message"));
            else if (socialPage == 4) socialInput.setHint(Component.literal("Friend's Minecraft username"));
            else if (socialPage == 5) socialInput.setHint(Component.literal("Rank name or player username"));
        } else if (socialInput != null) {
            socialInput.setVisible(false);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        pose.popMatrix();
    }

    private void drawScreenSnow(GuiGraphics g) {
        long tick = System.currentTimeMillis() / 120L;
        for (int i = 0; i < 36; i++) {
            int x = Math.floorMod(i * 83 + (int) tick, Math.max(1, this.width));
            int y = Math.floorMod(i * 47 + (int) (tick * (1 + i % 2)), Math.max(1, this.height));
            g.fill(x, y, x + 2, y + 2, 0x667CCFFF);
        }
    }

    private void drawSelectedPage(GuiGraphics g, int left, int top, int width) {
        int x = left + 22;
        int y = top + 109;

        switch (selectedTab) {
            case 0 -> {
                heading(g, "Combat", x, y);
                line(g, "Armor status", x, y + 25);
                button(g, x + 230, y + 18, 112, combatInfo ? "ON" : "OFF", combatInfo);
                line(g, "Shows your armor points and active effect count.", x, y + 58);
                line(g, "Armor durability HUD", x, y + 91);
                button(g, x + 230, y + 84, 112, armorDurability ? "ON" : "OFF", armorDurability);
                line(g, "Potion timers HUD", x, y + 124);
                button(g, x + 230, y + 117, 112, potionTimers ? "ON" : "OFF", potionTimers);
                line(g, "Custom crosshair", x, y + 157);
                button(g, x + 230, y + 150, 112, customCrosshair ? "ON" : "OFF", customCrosshair);
                line(g, "Visual-only combat HUD — no aim or attack automation.", x, y + 190);
            }
            case 1 -> {
                heading(g, "Visuals", x, y);
                line(g, "Falling snow effect", x, y + 25);
                button(g, x + 230, y + 18, 112, snowEnabled ? "ON" : "OFF", snowEnabled);
                line(g, "Snow amount", x, y + 58);
                button(g, x + 230, y + 51, 112, intensityName(), false);
                line(g, "Fulbright (brightens the world)", x, y + 91);
                button(g, x + 230, y + 84, 112, fulbright ? "ON" : "OFF", fulbright);
                line(g, "Hitboxes: use Minecraft's F3 + B debug toggle.", x, y + 124);
                line(g, "Visual-only options; no gameplay hitbox changes.", x, y + 157);
            }
            case 2 -> {
                heading(g, "HUD", x, y);
                line(g, "Keystrokes (WASD / Space / Shift)", x, y + 25);
                button(g, x + 230, y + 18, 112, hudKeystrokes ? "ON" : "OFF", hudKeystrokes);
                line(g, "FPS counter", x, y + 58);
                button(g, x + 230, y + 51, 112, hudFps ? "ON" : "OFF", hudFps);
                line(g, "Coordinates", x, y + 91);
                button(g, x + 230, y + 84, 112, hudCoordinates ? "ON" : "OFF", hudCoordinates);
                line(g, "Clicks per second (left mouse)", x, y + 124);
                button(g, x + 230, y + 117, 112, hudCps ? "ON" : "OFF", hudCps);
            }
            case 3 -> {
                heading(g, "Game Modes", x, y);
                line(g, "Current preset", x, y + 25);
                button(g, x + 230, y + 18, 112, modeName(), false);
                line(g, "Click the preset to cycle: General / BedWars / PvP.", x, y + 58);
                line(g, "Presets control which HUD widgets are enabled.", x, y + 76);
            }
            case 4 -> {
                heading(g, "Social", x, y);
                String[] pages = {"Friends", "Requests", "Messages", "Alerts", "Party", "Ranks"};
                int pageWidth = 62;
                for (int i = 0; i < pages.length; i++) {
                    button(g, x + i * 53, y + 20, 50, pages[i], socialPage == i);
                }
                var user = net.minecraft.client.Minecraft.getInstance().getUser();
                line(g, "Minecraft account: " + user.getName(), x, y + 57);
                line(g, "Identity is read from your signed-in game session.", x, y + 78);
                button(g, x + 230, y + 84, 112,
                        PolarixSocialClient.isConnecting() ? "CONNECTING" :
                        (PolarixSocialClient.isConnected() ? "CONNECTED" : "CONNECT"), PolarixSocialClient.isConnected());
                line(g, PolarixSocialClient.status(), x, y + 114);
                if (!PolarixSocialClient.lastError().isBlank()) {
                    line(g, PolarixSocialClient.lastError(), x, y + 132);
                }
                drawSocialPage(g, x, y);
                line(g, "No separate POLARIX password or account.", x, y + 295);
            }
            case 5 -> {
                heading(g, "Settings", x, y);
                line(g, "Menu opacity", x, y + 25);
                button(g, x + 230, y + 18, 112, menuOpacity + "%", false);
                line(g, "Click the value to cycle through 70%, 85%, 92%, 100%.", x, y + 58);
                line(g, "Menu key: RIGHT SHIFT", x, y + 91);
            }
            case 6 -> {
                heading(g, "Capes & Cosmetics", x, y);
                button(g, x, y + 20, 104, "CAPES", cosmeticsPage == 0);
                button(g, x + 112, y + 20, 120, "COSMETICS", cosmeticsPage == 1);
                if (cosmeticsPage == 0) {
                    heading(g, "Choose your cape", x, y + 62);
                    line(g, "Select a design for your player.", x, y + 82);
                    button(g, x, y + 101, 96, "POLAR", selectedCape.equals("POLAR"));
                    button(g, x + 104, y + 101, 96, "WAVE", selectedCape.equals("WAVE"));
                    button(g, x + 208, y + 101, 96, "CLASSIC", selectedCape.equals("CLASSIC"));
                    line(g, "Cape status", x, y + 141);
                    button(g, x + 208, y + 134, 112, capeEnabled ? "EQUIPPED" : "DISABLED", capeEnabled);
                    line(g, "Wave physics will be adjustable in cape settings.", x, y + 174);
                } else {
                    heading(g, "Cosmetic slots", x, y + 62);
                    line(g, "Choose a POLARIX cosmetic style.", x, y + 82);
                    button(g, x, y + 101, 96, "ICE HALO", selectedCosmetic.equals("ICE HALO"));
                    button(g, x + 104, y + 101, 96, "AURORA", selectedCosmetic.equals("AURORA"));
                    button(g, x + 208, y + 101, 96, "FROST", selectedCosmetic.equals("FROST"));
                    button(g, x, y + 134, 96, "NONE", selectedCosmetic.equals("NONE"));
                    line(g, "Cosmetic rendering and additional slots are being added.", x, y + 174);
                }
            }
        }
    }

    private void heading(GuiGraphics g, String text, int x, int y) {
        g.drawString(this.font, text, x, y, ICE, false);
        g.fill(x, y + 11, x + 150, y + 12, 0xFF367CA8);
    }

    private void line(GuiGraphics g, String text, int x, int y) {
        g.drawString(this.font, text, x, y, 0xFFC3E8FF, false);
    }

    private void button(GuiGraphics g, int x, int y, int width, String text, boolean active) {
        // Beveled, pixel-edged buttons inspired by Minecraft inventory controls.
        int face = active ? 0xFF176A9C : SLOT;
        g.fill(x - 1, y - 1, x + width + 1, y + 23, 0xFF041426);
        g.fill(x, y, x + width, y + 22, face);
        g.fill(x, y, x + width, y + 2, active ? 0xFFB5E9FF : SLOT_HIGHLIGHT);
        g.fill(x, y + 2, x + 2, y + 20, active ? 0xFF58B9E8 : 0xFF28658E);
        g.fill(x + width - 2, y + 2, x + width, y + 20, SLOT_SHADOW);
        g.fill(x, y + 20, x + width, y + 22, active ? 0xFF0B3558 : SLOT_SHADOW);
        g.drawCenteredString(this.font, text, x + width / 2, y + 7, WHITE);
    }

    private void drawTab(GuiGraphics g, int x, int y, int width, String label, boolean selected) {
        int face = selected ? 0xFF155B86 : 0xFF123A5C;
        g.fill(x - 1, y - 1, x + width + 1, y + 25, 0xFF041426);
        g.fill(x, y, x + width, y + 24, face);
        g.fill(x, y, x + width, y + 2, selected ? 0xFFB5E9FF : 0xFF4D9BCB);
        g.fill(x, y + 2, x + 2, y + 22, selected ? 0xFF65C5F2 : 0xFF28658E);
        g.fill(x + width - 2, y + 2, x + width, y + 22, 0xFF06172B);
        g.fill(x, y + 22, x + width, y + 24, selected ? ICE : 0xFF06172B);
        g.drawCenteredString(this.font, label, x + width / 2, y + 8, selected ? WHITE : 0xFFB9E4FA);
    }

    private String modeName() {
        return switch (gameMode) {
            case 1 -> "BEDWARS";
            case 2 -> "PVP";
            default -> "GENERAL";
        };
    }

    private String intensityName() {
        return switch (snowIntensity) {
            case 1 -> "LOW";
            case 2 -> "MEDIUM";
            default -> "HIGH";
        };
    }

    private void drawSnow(GuiGraphics g, int left, int top, int w, int h) {
        long tick = System.currentTimeMillis() / 90L;
        int count = snowIntensity * 12;
        int rangeX = Math.max(1, w - 24);
        int rangeY = Math.max(1, h - 18);

        for (int i = 0; i < count; i++) {
            int x = left + 12 + (i * 47 % rangeX);
            int y = (int) ((i * 31L + tick * (1 + i % 3)) % rangeY);
            g.fill(x, top + y, x + 2, top + y + 2, 0xBFEAF8FF);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (openProgress < 0.98F || closing) return true;
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();

        if (button != 0) {
            return super.mouseClicked(event, doubleClick);
        }

        int panelWidth = panelWidth();
        int panelHeight = panelHeight();
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;

        int tabGap = 5;
        int tabWidth = Math.max(1, (panelWidth - 40 - tabGap * (TABS.length - 1)) / TABS.length);

        if (mouseY >= top + 59 && mouseY <= top + 83) {
            for (int i = 0; i < TABS.length; i++) {
                int x = left + 20 + i * (tabWidth + tabGap);

                if (mouseX >= x && mouseX <= x + tabWidth) {
                    selectedTab = i;
                    return true;
                }
            }
        }

        // Content hit-testing follows the currently scrolled visual position.
        double pageMouseY = mouseY + tabScroll[selectedTab];
        int x = left + 22 + 230;
        int y = top + 109;

        if (selectedTab == 0 && inside(mouseX, pageMouseY, x, y + 18, 112, 22)) {
            combatInfo = !combatInfo;
            return true;
        }

        if (selectedTab == 0 && inside(mouseX, pageMouseY, x, y + 84, 112, 22)) {
            armorDurability = !armorDurability;
            return true;
        }
        if (selectedTab == 0 && inside(mouseX, pageMouseY, x, y + 117, 112, 22)) {
            potionTimers = !potionTimers;
            return true;
        }

        if (selectedTab == 0 && inside(mouseX, pageMouseY, x, y + 150, 112, 22)) {
            customCrosshair = !customCrosshair;
            return true;
        }

        if (selectedTab == 1) {
            if (inside(mouseX, pageMouseY, x, y + 18, 112, 22)) {
                snowEnabled = !snowEnabled;
            } else if (inside(mouseX, pageMouseY, x, y + 51, 112, 22)) {
                snowIntensity = snowIntensity % 3 + 1;
            } else if (inside(mouseX, pageMouseY, x, y + 84, 112, 22)) {
                fulbright = !fulbright;
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                mc.options.gamma().set(fulbright ? 16.0 : 1.0);
            } else {
                return super.mouseClicked(event, doubleClick);
            }
            return true;
        }

        if (selectedTab == 2) {
            if (inside(mouseX, pageMouseY, x, y + 18, 112, 22)) {
                hudKeystrokes = !hudKeystrokes;
                return true;
            }
            if (inside(mouseX, pageMouseY, x, y + 51, 112, 22)) {
                hudFps = !hudFps;
                return true;
            }
            if (inside(mouseX, pageMouseY, x, y + 84, 112, 22)) {
                hudCoordinates = !hudCoordinates;
                return true;
            }
            if (inside(mouseX, pageMouseY, x, y + 117, 112, 22)) {
                hudCps = !hudCps;
                return true;
            }
        }

        if (selectedTab == 3 && inside(mouseX, pageMouseY, x, y + 18, 112, 22)) {
            gameMode = (gameMode + 1) % 3;
            if (gameMode == 0) {
                hudKeystrokes = true; hudFps = true; hudCoordinates = false; combatInfo = true;
            } else if (gameMode == 1) {
                hudKeystrokes = true; hudFps = true; hudCoordinates = false; combatInfo = false;
            } else {
                hudKeystrokes = true; hudFps = true; hudCoordinates = true; combatInfo = true;
            }
            return true;
        }

        if (selectedTab == 4) {
            if (inside(mouseX, pageMouseY, x, y + 84, 112, 22)) {
                if (PolarixSocialClient.isConnected()) PolarixSocialClient.logout();
                else if (!PolarixSocialClient.isConnecting()) PolarixSocialClient.connect();
                return true;
            }
            int socialX = left + 22;
            if (pageMouseY >= y + 20 && pageMouseY <= y + 42) {
                for (int i = 0; i < 6; i++) {
                    if (inside(mouseX, pageMouseY, socialX + i * 53, y + 20, 50, 22)) {
                        socialPage = i;
                        tabScroll[selectedTab] = 0;
                        lastSocialRefresh = 0L;
                        if (socialInput != null) socialInput.setValue("");
                        return true;
                    }
                }
            }
            if (socialPage == 0 && inside(mouseX, pageMouseY, socialX + 220, y + 145, 112, 22)) {
                sendFriendRequest();
                return true;
            }
            if (socialPage == 0 && inside(mouseX, pageMouseY, socialX + 220, y + 170, 112, 22)
                    && !selectedFriendUuid.isBlank()) {
                JsonObject payload = new JsonObject();
                payload.addProperty("uuid", selectedFriendUuid);
                PolarixSocialClient.request("remove_friend", payload).thenAccept(result -> {
                    socialFeedback = "Friend removed.";
                    selectedFriendUuid = "";
                    selectedFriendName = "";
                    lastSocialRefresh = 0L;
                }).exceptionally(error -> { socialFeedback = message(error); return null; });
                return true;
            }
            if (socialPage == 0) {
                if (inside(mouseX, pageMouseY, socialX, y + 184, 205, 22)) {
                    int row = socialRowAt(pageMouseY, y + 184, socialFriends.size());
                    if (row >= 0) {
                        JsonObject friend = socialFriends.get(row).getAsJsonObject();
                        selectedFriendUuid = string(friend, "minecraft_uuid");
                        selectedFriendName = string(friend, "minecraft_name");
                        socialFeedback = "Selected " + selectedFriendName + ". Open Messages to chat.";
                        return true;
                    }
                }
            } else if (socialPage == 1) {
                int row = (int) ((pageMouseY - (y + 162)) / 26.0);
                if (row >= 0 && row < socialIncoming.size()) {
                    JsonObject request = socialIncoming.get(row).getAsJsonObject();
                    if (inside(mouseX, pageMouseY, socialX + 170, y + 162 + row * 26, 76, 22)) {
                        respondToRequest(string(request, "id"), true);
                        return true;
                    }
                    if (inside(mouseX, pageMouseY, socialX + 250, y + 162 + row * 26, 76, 22)) {
                        respondToRequest(string(request, "id"), false);
                        return true;
                    }
                }
            } else if (socialPage == 2) {
                if (inside(mouseX, pageMouseY, socialX + 220, y + 145, 112, 22)) {
                    sendSocialMessage();
                    return true;
                }
                for (int i = 0; i < Math.min(4, socialFriends.size()); i++) {
                    if (inside(mouseX, pageMouseY, socialX + i * 82, y + 166, 78, 22)) {
                        JsonObject friend = socialFriends.get(i).getAsJsonObject();
                        selectedFriendUuid = string(friend, "minecraft_uuid");
                        selectedFriendName = string(friend, "minecraft_name");
                        loadMessages();
                        return true;
                    }
                }
            } else if (socialPage == 3) {
                if (inside(mouseX, pageMouseY, socialX, y + 162, 310, 22)) {
                    int row = socialRowAt(pageMouseY, y + 162, socialAlerts.size());
                    if (row >= 0) {
                        JsonObject alert = socialAlerts.get(row).getAsJsonObject();
                        if (!alert.has("read_at") || alert.get("read_at").isJsonNull()) {
                            JsonObject payload = new JsonObject();
                            payload.addProperty("id", string(alert, "id"));
                            PolarixSocialClient.request("mark_notification_read", payload);
                            lastSocialRefresh = 0L;
                        }
                        return true;
                    }
                }
            } else if (socialPage == 5) {
                if (inside(mouseX, pageMouseY, socialX + 220, y + 145, 112, 22)) { createSocialRank(); return true; }
                if (inside(mouseX, pageMouseY, socialX + 220, y + 170, 112, 22)) { if (!socialRanks.isEmpty()) selectedRankIndex = (selectedRankIndex + 1) % socialRanks.size(); return true; }
                if (inside(mouseX, pageMouseY, socialX + 220, y + 195, 112, 22)) { assignSocialRank(); return true; }
                if (inside(mouseX, pageMouseY, socialX + 220, y + 220, 112, 22)) { removeSocialRank(); return true; }
            } else if (socialPage == 4) {
                if (socialParty == null && inside(mouseX, pageMouseY, socialX + 220, y + 145, 112, 22)) {
                    createParty();
                    return true;
                }
                if (socialParty != null && inside(mouseX, pageMouseY, socialX + 220, y + 145, 112, 22)) {
                    inviteParty();
                    return true;
                }
                if (socialParty != null && inside(mouseX, pageMouseY, socialX + 220, y + 170, 112, 22)) {
                    leaveParty();
                    return true;
                }
                if (socialParty == null) {
                    for (int i = 0; i < Math.min(6, socialPartyInvites.size()); i++) {
                        int rowY = y + 184 + i * 26;
                        JsonObject invite = socialPartyInvites.get(i).getAsJsonObject();
                        if (inside(mouseX, pageMouseY, socialX + 170, rowY, 76, 22)) {
                            respondPartyInvite(string(invite, "id"), true);
                            return true;
                        }
                        if (inside(mouseX, pageMouseY, socialX + 250, rowY, 76, 22)) {
                            respondPartyInvite(string(invite, "id"), false);
                            return true;
                        }
                    }
                }
                return true;
            }
        }

        if (selectedTab == 6) {
            int cosmeticsX = left + 22;
            if (inside(mouseX, pageMouseY, cosmeticsX, y + 20, 104, 22)) {
                cosmeticsPage = 0;
                tabScroll[selectedTab] = 0;
                return true;
            }
            if (inside(mouseX, pageMouseY, cosmeticsX + 112, y + 20, 120, 22)) {
                cosmeticsPage = 1;
                tabScroll[selectedTab] = 0;
                return true;
            }
            if (cosmeticsPage == 0) {
                if (inside(mouseX, pageMouseY, cosmeticsX, y + 101, 96, 22)) { selectedCape = "POLAR"; PolarixCosmetics.setCape(selectedCape); return true; }
                if (inside(mouseX, pageMouseY, cosmeticsX + 104, y + 101, 96, 22)) { selectedCape = "WAVE"; PolarixCosmetics.setCape(selectedCape); return true; }
                if (inside(mouseX, pageMouseY, cosmeticsX + 208, y + 101, 96, 22)) { selectedCape = "CLASSIC"; PolarixCosmetics.setCape(selectedCape); return true; }
                if (inside(mouseX, pageMouseY, cosmeticsX + 208, y + 134, 112, 22)) { capeEnabled = !capeEnabled; PolarixCosmetics.setCapeEnabled(capeEnabled); return true; }
            } else {
                if (inside(mouseX, pageMouseY, cosmeticsX, y + 101, 96, 22)) { selectedCosmetic = "ICE HALO"; PolarixCosmetics.setCosmetic(selectedCosmetic); return true; }
                if (inside(mouseX, pageMouseY, cosmeticsX + 104, y + 101, 96, 22)) { selectedCosmetic = "AURORA"; PolarixCosmetics.setCosmetic(selectedCosmetic); return true; }
                if (inside(mouseX, pageMouseY, cosmeticsX + 208, y + 101, 96, 22)) { selectedCosmetic = "FROST"; PolarixCosmetics.setCosmetic(selectedCosmetic); return true; }
                if (inside(mouseX, pageMouseY, cosmeticsX, y + 134, 96, 22)) { selectedCosmetic = "NONE"; PolarixCosmetics.setCosmetic(selectedCosmetic); return true; }
            }
            return true;
        }

        if (selectedTab == 5 && inside(mouseX, pageMouseY, x, y + 18, 112, 22)) {
            menuOpacity = switch (menuOpacity) {
                case 70 -> 85;
                case 85 -> 92;
                case 92 -> 100;
                default -> 70;
            };
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    private void drawSocialPage(GuiGraphics g, int x, int y) {
        int start = y + 137;
        if (!PolarixSocialClient.isConnected()) {
            line(g, "Connect your Minecraft account to use Social.", x, start);
            line(g, "Then add friends by their Minecraft username.", x, start + 22);
            return;
        }
        switch (socialPage) {
            case 0 -> {
                heading(g, "Your Friends", x, start - 21);
                button(g, x + 220, y + 145, 112, "ADD FRIEND", false);
                if (!selectedFriendUuid.isBlank()) button(g, x + 220, y + 170, 112, "REMOVE FRIEND", false);
                for (int i = 0; i < Math.min(12, socialFriends.size()); i++) {
                    JsonObject friend = socialFriends.get(i).getAsJsonObject();
                    String name = string(friend, "minecraft_name");
                    String presence = friend.has("presence") && friend.get("presence").isJsonObject()
                            ? string(friend.getAsJsonObject("presence"), "status") : "offline";
                    button(g, x, y + 184 + i * 25, 205, name + "  •  " + presence,
                            string(friend, "minecraft_uuid").equals(selectedFriendUuid));
                }
                if (socialFriends.isEmpty()) line(g, "No friends yet. Enter a username above and add one.", x, y + 184);
            }
            case 1 -> {
                heading(g, "Incoming Requests", x, start - 21);
                for (int i = 0; i < Math.min(10, socialIncoming.size()); i++) {
                    JsonObject request = socialIncoming.get(i).getAsJsonObject();
                    int rowY = start + 25 + i * 26;
                    line(g, string(request, "name"), x, rowY + 6);
                    button(g, x + 170, rowY, 76, "ACCEPT", true);
                    button(g, x + 250, rowY, 76, "DECLINE", false);
                }
                if (socialIncoming.isEmpty()) line(g, "No incoming requests.", x, start + 30);
                line(g, "Outgoing: " + socialOutgoing.size(), x, start + 25 + Math.min(10, socialIncoming.size()) * 26);
            }
            case 2 -> {
                heading(g, selectedFriendName.isBlank() ? "Messages" : "Chat • " + selectedFriendName, x, start - 21);
                for (int i = 0; i < Math.min(4, socialFriends.size()); i++) {
                    JsonObject friend = socialFriends.get(i).getAsJsonObject();
                    button(g, x + i * 82, y + 166, 78, string(friend, "minecraft_name"),
                            string(friend, "minecraft_uuid").equals(selectedFriendUuid));
                }
                if (!selectedFriendUuid.isBlank()) {
                    for (int i = 0; i < Math.min(5, socialMessages.size()); i++) {
                        JsonObject message = socialMessages.get(i).getAsJsonObject();
                        String author = string(message, "sender_uuid").equals(selectedFriendUuid) ? selectedFriendName : "You";
                        String body = string(message, "body");
                        if (body.length() > 42) body = body.substring(0, 42) + "…";
                        line(g, author + ": " + body, x, start + 60 + i * 15);
                    }
                    button(g, x + 220, y + 145, 112, "SEND", true);
                } else {
                    line(g, "Select a friend to load the conversation.", x, start + 60);
                }
            }
            case 3 -> {
                heading(g, "Alerts", x, start - 21);
                for (int i = 0; i < Math.min(12, socialAlerts.size()); i++) {
                    JsonObject alert = socialAlerts.get(i).getAsJsonObject();
                    String kind = string(alert, "kind").replace('_', ' ');
                    boolean unread = !alert.has("read_at") || alert.get("read_at").isJsonNull();
                    button(g, x, start + 25 + i * 25, 310, (unread ? "• " : "") + kind, unread);
                }
                if (socialAlerts.isEmpty()) line(g, "You're all caught up.", x, start + 30);
                line(g, "Click an alert to mark it as read.", x, start + 25 + Math.min(12, socialAlerts.size()) * 25);
            }
            case 5 -> {
                heading(g, "Staff Ranks", x, start - 21);
                String current = socialCurrentRank == null ? "Member" : string(socialCurrentRank, "name");
                line(g, "Your rank: " + (socialIsOwner ? "Owner" : current), x, start + 3);
                line(g, "Reserved Owner account: ArkoVrGtag", x, start + 22);
                button(g, x + 220, y + 145, 112, "CREATE RANK", socialIsOwner);
                String selected = socialRanks.isEmpty() ? "No ranks" : string(socialRanks.get(Math.floorMod(selectedRankIndex, socialRanks.size())).getAsJsonObject(), "name");
                button(g, x + 220, y + 170, 112, "RANK: " + selected, false);
                button(g, x + 220, y + 195, 112, "ASSIGN RANK", socialIsOwner);
                button(g, x + 220, y + 220, 112, "REMOVE RANK", socialIsOwner);
                for (int i = 0; i < Math.min(8, socialRanks.size()); i++) {
                    JsonObject rank = socialRanks.get(i).getAsJsonObject();
                    String label = string(rank, "prefix") + "  " + string(rank, "name");
                    int color = 0xFF8EDBFF;
                    try { color = 0xFF000000 | Integer.parseInt(string(rank, "color_hex").replace("#", ""), 16); } catch (Exception ignored) {}
                    g.drawString(this.font, label, x, start + 50 + i * 18, color, false);
                }
                line(g, "Enter a rank name to create, or a player name to assign.", x, start + 205);
            }
            case 4 -> {
                if (socialParty == null) {
                    heading(g, "Party Invites", x, start - 21);
                    button(g, x + 220, y + 145, 112, "CREATE PARTY", true);
                    for (int i = 0; i < Math.min(6, socialPartyInvites.size()); i++) {
                        JsonObject invite = socialPartyInvites.get(i).getAsJsonObject();
                        int rowY = y + 184 + i * 26;
                        String label = string(invite, "senderName") + " • " + string(invite, "partyName");
                        if (label.length() > 27) label = label.substring(0, 27) + "…";
                        line(g, label, x, rowY + 6);
                        button(g, x + 170, rowY, 76, "ACCEPT", true);
                        button(g, x + 250, rowY, 76, "DECLINE", false);
                    }
                    if (socialPartyInvites.isEmpty()) line(g, "No invites. Create a party to invite friends.", x, start + 30);
                } else {
                    heading(g, "Party • " + string(socialParty, "name"), x, start - 21);
                    button(g, x + 220, y + 145, 112, "INVITE FRIEND", true);
                    button(g, x + 220, y + 170, 112, "LEAVE PARTY", false);
                    for (int i = 0; i < Math.min(8, socialPartyMembers.size()); i++) {
                        JsonObject member = socialPartyMembers.get(i).getAsJsonObject();
                        String label = string(member, "name") + (member.has("leader") && member.get("leader").getAsBoolean() ? "  • LEADER" : "");
                        line(g, label, x, y + 184 + i * 18);
                    }
                    line(g, "Party size: " + socialPartyMembers.size() + "/8", x, y + 184 + Math.min(8, socialPartyMembers.size()) * 18);
                }
            }
        }
        if (!socialFeedback.isBlank()) line(g, socialFeedback, x, start + 190);
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    private int socialRowAt(double mouseY, int firstY, int count) {
        if (mouseY < firstY) return -1;
        int row = (int) ((mouseY - firstY) / 25.0);
        return row >= 0 && row < count ? row : -1;
    }

    private void refreshSocialPage() {
        lastSocialRefresh = System.currentTimeMillis();
        if (socialPage == 0 || socialPage == 2) {
            PolarixSocialClient.request("friends", new JsonObject()).thenAccept(result -> {
                if (result.has("friends")) socialFriends = result.getAsJsonArray("friends");
            }).exceptionally(error -> { socialFeedback = message(error); return null; });
        }
        if (socialPage == 1) {
            PolarixSocialClient.request("requests", new JsonObject()).thenAccept(result -> {
                socialIncoming = result.has("incoming") ? result.getAsJsonArray("incoming") : new JsonArray();
                socialOutgoing = result.has("outgoing") ? result.getAsJsonArray("outgoing") : new JsonArray();
            }).exceptionally(error -> { socialFeedback = message(error); return null; });
        }
        if (socialPage == 2 && !selectedFriendUuid.isBlank()) loadMessages();
        if (socialPage == 3) {
            PolarixSocialClient.request("notifications", new JsonObject()).thenAccept(result -> {
                if (result.has("notifications")) socialAlerts = result.getAsJsonArray("notifications");
            }).exceptionally(error -> { socialFeedback = message(error); return null; });
        }
        if (socialPage == 5) {
            PolarixSocialClient.request("ranks", new JsonObject()).thenAccept(result -> {
                socialRanks = result.has("ranks") ? result.getAsJsonArray("ranks") : new JsonArray();
                socialCurrentRank = result.has("currentRank") && result.get("currentRank").isJsonObject() ? result.getAsJsonObject("currentRank") : null;
                socialIsOwner = result.has("isOwner") && result.get("isOwner").getAsBoolean();
            }).exceptionally(error -> { socialFeedback = message(error); return null; });
        }
        if (socialPage == 4) {
            PolarixSocialClient.request("party", new JsonObject()).thenAccept(result -> {
                socialParty = result.has("party") && result.get("party").isJsonObject() ? result.getAsJsonObject("party") : null;
                socialPartyMembers = result.has("members") ? result.getAsJsonArray("members") : new JsonArray();
            }).exceptionally(error -> { socialFeedback = message(error); return null; });
            PolarixSocialClient.request("party_invites", new JsonObject()).thenAccept(result -> {
                socialPartyInvites = result.has("invites") ? result.getAsJsonArray("invites") : new JsonArray();
            }).exceptionally(error -> { socialFeedback = message(error); return null; });
        }
        JsonObject presence = new JsonObject();
        presence.addProperty("status", "online");
        PolarixSocialClient.request("presence", presence).exceptionally(error -> null);
    }

    private void loadMessages() {
        if (selectedFriendUuid.isBlank()) return;
        JsonObject payload = new JsonObject();
        payload.addProperty("withUuid", selectedFriendUuid);
        PolarixSocialClient.request("messages", payload).thenAccept(result -> {
            if (result.has("messages")) socialMessages = result.getAsJsonArray("messages");
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void sendFriendRequest() {
        if (socialInput == null || socialInput.getValue().isBlank()) {
            socialFeedback = "Enter a Minecraft username first.";
            return;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("name", socialInput.getValue().trim());
        PolarixSocialClient.request("send_request", payload).thenAccept(result -> {
            socialFeedback = result.has("message") ? result.get("message").getAsString() : "Friend request sent.";
            socialInput.setValue("");
            lastSocialRefresh = 0L;
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void respondToRequest(String id, boolean accept) {
        JsonObject payload = new JsonObject();
        payload.addProperty("requestId", id);
        payload.addProperty("accept", accept);
        PolarixSocialClient.request("respond_request", payload).thenAccept(result -> {
            socialFeedback = accept ? "Friend request accepted." : "Friend request declined.";
            lastSocialRefresh = 0L;
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void sendSocialMessage() {
        if (selectedFriendUuid.isBlank()) { socialFeedback = "Choose a friend first."; return; }
        if (socialInput == null || socialInput.getValue().isBlank()) { socialFeedback = "Type a message first."; return; }
        JsonObject payload = new JsonObject();
        payload.addProperty("receiverUuid", selectedFriendUuid);
        payload.addProperty("body", socialInput.getValue().trim());
        PolarixSocialClient.request("send_message", payload).thenAccept(result -> {
            socialInput.setValue("");
            socialFeedback = "Message sent.";
            lastSocialRefresh = 0L;
            loadMessages();
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void createSocialRank() {
        if (socialInput == null || socialInput.getValue().isBlank()) { socialFeedback = "Enter the new rank name first."; return; }
        JsonObject payload = new JsonObject();
        payload.addProperty("name", socialInput.getValue().trim());
        payload.addProperty("prefix", "[" + socialInput.getValue().trim().toUpperCase() + "]");
        payload.addProperty("color", "#8EDBFF");
        PolarixSocialClient.request("create_rank", payload).thenAccept(result -> { socialFeedback = "Rank created."; socialInput.setValue(""); lastSocialRefresh = 0L; }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }
    private void assignSocialRank() {
        if (socialInput == null || socialInput.getValue().isBlank() || socialRanks.isEmpty()) { socialFeedback = "Enter a Minecraft username and select a rank."; return; }
        JsonObject rank = socialRanks.get(Math.floorMod(selectedRankIndex, socialRanks.size())).getAsJsonObject();
        JsonObject payload = new JsonObject(); payload.addProperty("username", socialInput.getValue().trim()); payload.addProperty("rankName", string(rank, "name"));
        PolarixSocialClient.request("assign_rank", payload).thenAccept(result -> { socialFeedback = "Rank assigned."; socialInput.setValue(""); }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }
    private void removeSocialRank() {
        if (socialInput == null || socialInput.getValue().isBlank()) { socialFeedback = "Enter the player's Minecraft username."; return; }
        JsonObject payload = new JsonObject(); payload.addProperty("username", socialInput.getValue().trim());
        PolarixSocialClient.request("remove_rank", payload).thenAccept(result -> { socialFeedback = "Rank removed."; socialInput.setValue(""); }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void createParty() {
        PolarixSocialClient.request("create_party", new JsonObject()).thenAccept(result -> {
            socialFeedback = "Party created. Invite your friends!";
            lastSocialRefresh = 0L;
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void inviteParty() {
        if (socialInput == null || socialInput.getValue().isBlank()) {
            socialFeedback = "Enter a friend's Minecraft username first.";
            return;
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("name", socialInput.getValue().trim());
        PolarixSocialClient.request("invite_party", payload).thenAccept(result -> {
            socialFeedback = result.has("message") ? result.get("message").getAsString() : "Party invite sent.";
            socialInput.setValue("");
            lastSocialRefresh = 0L;
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void respondPartyInvite(String id, boolean accept) {
        JsonObject payload = new JsonObject();
        payload.addProperty("inviteId", id);
        payload.addProperty("accept", accept);
        PolarixSocialClient.request("respond_party_invite", payload).thenAccept(result -> {
            socialFeedback = accept ? "Joined the party!" : "Party invite declined.";
            lastSocialRefresh = 0L;
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private void leaveParty() {
        PolarixSocialClient.request("leave_party", new JsonObject()).thenAccept(result -> {
            boolean disbanded = result.has("disbanded") && result.get("disbanded").getAsBoolean();
            socialFeedback = disbanded ? "Party disbanded." : "You left the party.";
            lastSocialRefresh = 0L;
        }).exceptionally(error -> { socialFeedback = message(error); return null; });
    }

    private String message(Throwable error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        return cause.getMessage() == null ? "Social request failed." : cause.getMessage();
    }

    private int maxScrollForTab(int tab) {
        return switch (tab) {
            case 0 -> 110;
            case 1 -> 70;
            case 2 -> 130;
            case 3 -> 80;
            case 4 -> 300;
            case 5 -> 250;
            case 6 -> 90;
            default -> 0;
        };
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int panelWidth = panelWidth();
        int panelHeight = panelHeight();
        int left = (this.width - panelWidth) / 2;
        int top = (this.height - panelHeight) / 2;
        if (mouseX >= left && mouseX <= left + panelWidth
                && mouseY >= top + 96 && mouseY <= top + panelHeight - 34) {
            int max = maxScrollForTab(selectedTab);
            tabScroll[selectedTab] = Math.max(0, Math.min(max,
                    tabScroll[selectedTab] - (int) Math.signum(scrollY) * 24));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private int panelWidth() {
        return Math.max(1, Math.min(440, this.width - 24));
    }

    private int panelHeight() {
        return Math.min(360, Math.max(220, this.height - 16));
    }

    private boolean inside(double mx, double my, int x, int y, int w, int h) {
        // Half-open bounds match Minecraft's normal widget hit testing.
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
