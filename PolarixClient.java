package gg.arkogtag.polarix;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

public final class PolarixClient implements ClientModInitializer {
    private static KeyMapping openMenuKey;

    @Override
    public void onInitializeClient() {
        // Initialize static menu data before the player opens POLARIX.
        PolarixScreen.preload();

        openMenuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.polarix.open_menu",
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.MISC
        ));

        // Keep the vanilla title screen and buttons, adding only a frosted visual layer.
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterBackground(screen).register(PolarixClient::renderTitleFrost);
                ScreenEvents.afterRender(screen).register(PolarixClient::renderTitleBrand);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                if (client.screen instanceof PolarixScreen) {
                    client.setScreen(null);
                } else if (client.screen == null || client.screen instanceof TitleScreen) {
                    client.setScreen(new PolarixScreen());
                }
            }
        });
    }

    private static void renderTitleFrost(Screen screen, GuiGraphics graphics,
                                         int mouseX, int mouseY, float tickDelta) {
        int width = screen.width;
        int height = screen.height;

        // A transparent blue tint leaves the vanilla panorama visible.
        graphics.fill(0, 0, width, height, 0x260B3150);
        graphics.fill(0, 0, width, 2, 0x887CCFFF);
        graphics.fill(0, height - 2, width, height, 0x667CCFFF);

        long tick = System.currentTimeMillis() / 110L;
        for (int i = 0; i < 42; i++) {
            int x = Math.floorMod(i * 97 + (int) (tick * (1 + i % 2)), Math.max(1, width));
            int y = Math.floorMod(i * 53 + (int) (tick * (1 + i % 3)), Math.max(1, height));
            if (x < 24 || x > width - 24 || y < 24 || y > height - 24) {
                graphics.fill(x, y, x + 2, y + 2, 0xBFEAF8FF);
            }
        }
    }

    private static void renderTitleBrand(Screen screen, GuiGraphics graphics,
                                         int mouseX, int mouseY, float tickDelta) {
        int width = screen.width;
        int top = screen.height - 25;
        int barWidth = Math.min(230, Math.max(120, width - 24));
        int left = (width - barWidth) / 2;

        graphics.fill(left, top, left + barWidth, top + 15, 0x99304F6B);
        graphics.fill(left, top, left + barWidth, top + 1, 0xFF79CFFF);
        graphics.drawCenteredString(screen.getFont(), "P O L A R I X  •  FROSTED CLIENT",
                width / 2, top + 4, 0xFFEAF8FF);
    }
}
