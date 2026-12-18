package gg.arkogtag.polarix;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import java.util.ArrayDeque;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

public final class PolarixClient implements ClientModInitializer {
    private static KeyMapping openMenuKey;
    private static final ArrayDeque<Long> LEFT_CLICKS = new ArrayDeque<>();

    private static void recordLeftClicks(int count) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < Math.max(0, count); i++) LEFT_CLICKS.addLast(now);
        trimClicks(now);
    }

    private static void trimClicks(long now) {
        while (!LEFT_CLICKS.isEmpty() && now - LEFT_CLICKS.peekFirst() > 1000L) LEFT_CLICKS.removeFirst();
    }

    private static int currentCps() {
        long now = System.currentTimeMillis();
        trimClicks(now);
        return LEFT_CLICKS.size();
    }

    @Override
    public void onInitializeClient() {
        PolarixScreen.preload();
        // Count real left-button click events without changing vanilla attack behavior.
        ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> {
            if (client.screen == null && player != null && clickCount > 0) recordLeftClicks(clickCount);
            return false;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("polarix", "main_hud"), PolarixClient::renderHud);

        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.polarix.open_menu",
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.MISC
        ));

        // Replace the panorama visually, then restyle the real vanilla widgets
        // after they render. Their original click actions remain intact.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterBackground(screen).register(PolarixClient::renderTitleBackground);
            }
            if (!(screen instanceof PolarixScreen)) {
                ScreenEvents.afterRender(screen).register(PolarixClient::renderClientScreen);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                if (client.screen instanceof PolarixScreen polarix) {
                    polarix.closeAnimated();
                } else if (client.screen == null || client.screen instanceof TitleScreen) {
                    client.setScreen(new PolarixScreen());
                }
            }
        });
    }

    private static void renderHud(GuiGraphics g, net.minecraft.client.DeltaTracker tickCounter) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null) return;

        int white = 0xFFEAF8FF;
        int muted = 0xFFB8DDF2;

        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int hotbarX = screenW / 2 - 91;
        int hotbarY = screenH - 22;
        g.fill(hotbarX - 2, hotbarY - 2, hotbarX + 184, hotbarY, 0xFF071D32);
        g.fill(hotbarX - 2, hotbarY, hotbarX, hotbarY + 22, 0xFF55BCEB);
        g.fill(hotbarX + 182, hotbarY, hotbarX + 184, hotbarY + 22, 0xFF174F77);
        g.fill(hotbarX - 2, hotbarY + 22, hotbarX + 184, hotbarY + 24, 0xFF071D32);
        int selectedX = hotbarX + mc.player.getInventory().getSelectedSlot() * 20;
        g.fill(selectedX - 1, hotbarY - 1, selectedX + 17, hotbarY + 1, 0xFFB8EDFF);
        g.fill(selectedX - 1, hotbarY + 19, selectedX + 17, hotbarY + 21, 0xFFB8EDFF);
        g.fill(selectedX - 1, hotbarY, selectedX + 1, hotbarY + 20, 0xFFB8EDFF);
        g.fill(selectedX + 15, hotbarY, selectedX + 17, hotbarY + 20, 0xFFB8EDFF);

        if (PolarixScreen.showKeystrokes()) {
            int x = 10, y = 10, size = 20, gap = 3;
            drawKey(g, x + size + gap, y, size, "W", mc.options.keyUp.isDown());
            drawKey(g, x, y + size + gap, size, "A", mc.options.keyLeft.isDown());
            drawKey(g, x + size + gap, y + size + gap, size, "S", mc.options.keyDown.isDown());
            drawKey(g, x + (size + gap) * 2, y + size + gap, size, "D", mc.options.keyRight.isDown());
            drawKey(g, x, y + (size + gap) * 2, size * 2 + gap, "SPACE", mc.options.keyJump.isDown());
            drawKey(g, x + (size + gap) * 2, y + (size + gap) * 2, size, "SHIFT", mc.options.keyShift.isDown());
        }

        if (PolarixScreen.showCps()) {
            String cps = "CPS  " + currentCps();
            int textWidth = mc.font.width(cps);
            int right = mc.getWindow().getGuiScaledWidth() - 8;
            g.fill(right - textWidth - 10, 50, right, 65, 0xA90A2945);
            g.fill(right - textWidth - 10, 50, right, 51, 0xFF69C9F2);
            g.drawString(mc.font, cps, right - textWidth - 5, 54, white, false);
        }

        if (PolarixScreen.showFps()) {
            String fps = "FPS " + mc.getFps();
            int width = mc.getWindow().getGuiScaledWidth();
            int textWidth = mc.font.width(fps);
            g.fill(width - textWidth - 18, 10, width - 8, 25, 0xA90A2945);
            g.drawString(mc.font, fps, width - textWidth - 13, 14, white, false);
        }

        if (PolarixScreen.showCoordinates()) {
            String coords = String.format(java.util.Locale.ROOT, "XYZ  %d  %d  %d",
                    mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ());
            g.fill(8, mc.getWindow().getGuiScaledHeight() - 23,
                    mc.font.width(coords) + 18, mc.getWindow().getGuiScaledHeight() - 8, 0xA90A2945);
            g.drawString(mc.font, coords, 13, mc.getWindow().getGuiScaledHeight() - 19, white, false);
        }

        if (PolarixScreen.showCustomCrosshair()) {
            int cx = mc.getWindow().getGuiScaledWidth() / 2;
            int cy = mc.getWindow().getGuiScaledHeight() / 2;
            int color = 0xFFEAF8FF;
            g.fill(cx - 7, cy, cx - 2, cy + 1, color);
            g.fill(cx + 2, cy, cx + 7, cy + 1, color);
            g.fill(cx, cy - 7, cx + 1, cy - 2, color);
            g.fill(cx, cy + 2, cx + 1, cy + 7, color);
        }

        if (PolarixScreen.showArmorDurability()) {
            String[] slots = {"BOOTS", "LEGS", "CHEST", "HELM"};
            int y = 132;
            int i = 0;
            var armorSlots = new EquipmentSlot[] {
                    EquipmentSlot.FEET, EquipmentSlot.LEGS,
                    EquipmentSlot.CHEST, EquipmentSlot.HEAD
            };
            for (var slot : armorSlots) {
                var stack = mc.player.getItemBySlot(slot);
                if (stack.isEmpty()) { i++; continue; }
                int max = stack.getMaxDamage();
                int remaining = max > 0 ? max - stack.getDamageValue() : 0;
                int percent = max > 0 ? Math.max(0, remaining * 100 / max) : 100;
                int color = percent > 60 ? 0xFF72E6B0 : percent > 25 ? 0xFFFFD166 : 0xFFFF7777;
                String label = slots[i] + "  " + (max > 0 ? remaining + " / " + max : "UNBREAKABLE");
                g.fill(8, y, 151, y + 22, 0xA90A2945);
                g.drawString(mc.font, label, 13, y + 3, white, false);
                g.fill(13, y + 15, 145, y + 18, 0x884D6A80);
                g.fill(13, y + 15, 13 + (132 * percent / 100), y + 18, color);
                y += 25;
                i++;
            }
        }

        if (PolarixScreen.showPotionTimers()) {
            int y = 10;
            int x = 164;
            for (var effect : mc.player.getActiveEffects()) {
                String name = effect.getEffect().value().getDisplayName().getString();
                int ticks = effect.getDuration();
                String timer = String.format(java.util.Locale.ROOT, "%d:%02d", ticks / 1200, (ticks / 20) % 60);
                String level = effect.getAmplifier() > 0 ? " " + (effect.getAmplifier() + 1) : "";
                String label = name + level + "  " + timer;
                int width = mc.font.width(label);
                g.fill(x, y, x + width + 10, y + 15, 0xA90A2945);
                g.drawString(mc.font, label, x + 5, y + 4, muted, false);
                y += 18;
            }
        }

        if (PolarixScreen.showCombatInfo()) {
            String armor = "ARMOR  " + mc.player.getArmorValue();
            String effects = "EFFECTS  " + mc.player.getActiveEffects().size();
            int left = 8;
            int top = 86;
            g.fill(left, top, left + 124, top + 38, 0xA90A2945);
            g.drawString(mc.font, armor, left + 5, top + 5, muted, false);
            g.drawString(mc.font, effects, left + 5, top + 20, muted, false);

            var connection = mc.getConnection();
            if (connection != null) {
                var info = connection.getPlayerInfo(mc.player.getUUID());
                if (info != null) {
                    String ping = "PING  " + info.getLatency() + " ms";
                    int textWidth = mc.font.width(ping);
                    g.fill(mc.getWindow().getGuiScaledWidth() - textWidth - 18, 30,
                            mc.getWindow().getGuiScaledWidth() - 8, 45, 0xA90A2945);
                    g.drawString(mc.font, ping,
                            mc.getWindow().getGuiScaledWidth() - textWidth - 13, 34, muted, false);
                }
            }
        }
    }

    private static void drawKey(GuiGraphics g, int x, int y, int w, String label, boolean pressed) {
        int fill = pressed ? 0xE83D83AC : 0xB80A2945;
        g.fill(x, y, x + w, y + 20, fill);
        g.fill(x, y, x + w, y + 1, pressed ? 0xFFB7F0FF : 0xFF69C9F2);
        g.drawCenteredString(Minecraft.getInstance().font, label, x + w / 2, y + 6, 0xFFEAF8FF);
    }

    private static void renderTitleBackground(Screen screen, GuiGraphics g,
                                              int mouseX, int mouseY, float tickDelta) {
        int w = screen.width;
        int h = screen.height;

        // Opaque layered night-sky background: the vanilla panorama is fully covered.
        for (int y = 0; y < h; y += 4) {
            float t = (float) y / Math.max(1, h);
            int r = (int) (5 + 8 * t);
            int green = (int) (17 + 22 * t);
            int b = (int) (39 + 35 * t);
            int color = 0xFF000000 | (r << 16) | (green << 8) | b;
            g.fill(0, y, w, Math.min(h, y + 4), color);
        }

        // Soft aurora bands.
        long tick = System.currentTimeMillis() / 90L;
        for (int band = 0; band < 5; band++) {
            int baseY = h / 5 + band * 11;
            for (int x = -30; x < w + 30; x += 3) {
                int wave = (int) (Math.sin((x + tick * (1 + band % 2)) / 34.0 + band) * 9);
                int y = baseY + wave;
                g.fill(x, y, x + 4, y + 2, band % 2 == 0 ? 0x183DDAFF : 0x183E9EFF);
            }
        }

        // Distant icy mountain silhouettes.
        for (int x = 0; x < w; x += 8) {
            int ridge = h * 2 / 3 + (int) (Math.sin(x * 0.021) * 13)
                    + (int) (Math.sin(x * 0.057) * 7);
            g.fill(x, ridge, x + 8, h, 0xFF102D4B);
            g.fill(x, ridge + 8, x + 8, h, 0xFF183D5B);
        }

        // Snowy foreground.
        g.fill(0, h * 4 / 5, w, h, 0xFFB8D8EA);
        g.fill(0, h * 4 / 5, w, h * 4 / 5 + 2, 0xFFE5F7FF);
        for (int x = 0; x < w; x += 17) {
            int drift = (int) (Math.sin(x * 0.035) * 5);
            g.fill(x, h * 4 / 5 + 9 + drift, x + 17, h * 4 / 5 + 11 + drift, 0xFF91BBD5);
        }

        // Animated snow across the full scene.
        for (int i = 0; i < 85; i++) {
            int x = Math.floorMod(i * 97 + (int) (tick * (1 + i % 2)), Math.max(1, w));
            int y = Math.floorMod(i * 53 + (int) (tick * (1 + i % 3)), Math.max(1, h));
            int size = i % 7 == 0 ? 3 : 2;
            g.fill(x, y, x + size, y + size, 0xDDEBFAFF);
        }

        g.fill(0, 0, w, 2, 0xFF79D8FF);
        g.fill(0, h - 2, w, h, 0x8879D8FF);
    }

    private static void renderClientScreen(Screen screen, GuiGraphics g,
                                              int mouseX, int mouseY, float tickDelta) {
        int w = screen.width;
        int h = screen.height;

        if (screen instanceof TitleScreen) {
            int logoWidth = Math.min(360, w - 24);
            int logoLeft = (w - logoWidth) / 2;
            int logoTop = Math.max(12, h / 4 - 34);
            g.fill(logoLeft, logoTop, logoLeft + logoWidth, logoTop + 68, 0xB80A2945);
            g.fill(logoLeft, logoTop, logoLeft + logoWidth, logoTop + 2, 0xFF83DFFF);
            g.fill(logoLeft, logoTop + 66, logoLeft + logoWidth, logoTop + 68, 0x8879CFFF);
            g.drawCenteredString(screen.getFont(), "P O L A R I X", w / 2, logoTop + 13, 0xFFFFFFFF);
            g.drawCenteredString(screen.getFont(), "F R O S T E D   C L I E N T", w / 2,
                    logoTop + 31, 0xFFB9E8FF);
            g.drawCenteredString(screen.getFont(), "1.21.11  •  FABRIC", w / 2,
                    logoTop + 48, 0xFF83B9D8);
        } else if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
            int headerW = Math.min(220, w - 20);
            int headerX = (w - headerW) / 2;
            g.fill(headerX, 8, headerX + headerW, 30, 0xB80A2945);
            g.fill(headerX, 8, headerX + headerW, 10, 0xFF83DFFF);
            g.fill(headerX, 28, headerX + headerW, 30, 0x8879CFFF);
            g.drawCenteredString(screen.getFont(), "P O L A R I X  •  CLIENT", w / 2, 15, 0xFFEAF8FF);
        }

        if (screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) {
            // Standard inventory-style frame. Slot contents and vanilla click logic remain untouched.
            int panelLeft = (w - 176) / 2;
            int panelTop = (h - 166) / 2;
            g.fill(panelLeft - 3, panelTop - 3, panelLeft + 179, panelTop, 0xFF071D32);
            g.fill(panelLeft - 3, panelTop, panelLeft, panelTop + 166, 0xFF55BCEB);
            g.fill(panelLeft + 176, panelTop, panelLeft + 179, panelTop + 166, 0xFF174F77);
            g.fill(panelLeft - 3, panelTop + 166, panelLeft + 179, panelTop + 169, 0xFF071D32);
            g.fill(panelLeft + 3, panelTop + 3, panelLeft + 173, panelTop + 5, 0xFF8EDBFF);
        }

        // Repaint actual vanilla buttons in place; their click handling is unchanged.
        for (var child : screen.children()) {
            if (!(child instanceof Button widget)) {
                continue;
            }

            int x = widget.getX();
            int y = widget.getY();
            int bw = widget.getWidth();
            int bh = widget.getHeight();
            boolean hovered = mouseX >= x && mouseX < x + bw && mouseY >= y && mouseY < y + bh;

            int fill = hovered ? 0xE83D83AC : 0xD91A4567;
            int edge = hovered ? 0xFFB7F0FF : 0xFF69C9F2;
            g.fill(x, y, x + bw, y + bh, 0xA9082037);
            g.fill(x + 1, y + 1, x + bw - 1, y + bh - 1, fill);
            g.fill(x, y, x + bw, y + 1, edge);
            g.fill(x, y + bh - 1, x + bw, y + bh, 0xAA9DE4FF);
            g.fill(x, y, x + 1, y + bh, 0xAA9DE4FF);
            g.fill(x + bw - 1, y, x + bw, y + bh, 0x6679CFFF);

            String label = widget.getMessage().getString();
            g.drawCenteredString(screen.getFont(), label, x + bw / 2,
                    y + (bh - 8) / 2, hovered ? 0xFFFFFFFF : 0xFFEAF8FF);
        }

        if (!(screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)) {
            g.fill(0, h - 13, w, h, 0x8A09243B);
            g.drawCenteredString(screen.getFont(), "P O L A R I X   •   F R O S T E D   C L I E N T",
                    w / 2, h - 10, 0xFFEAF8FF);
        }
    }
}
