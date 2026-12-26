package sunshine;

import java.io.*;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class SunshineClient implements ClientModInitializer {
    static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("sunshine.properties");
    static final int[] COLORS = {0xFFFFFFFF, 0xFFFFC933, 0xFF55FF55, 0xFF55FFFF, 0xFFFF77CC};
    static final Properties CONFIG = new Properties();
    private final boolean[] held = new boolean[4];
    private boolean bright;
    private int ticks;

    static int get(String key, int fallback) {
        try { return Integer.parseInt(CONFIG.getProperty(key, "" + fallback)); }
        catch (NumberFormatException e) { return fallback; }
    }

    static boolean on(String key) { return get(key, 1) == 1; }

    static void set(String key, int value) {
        CONFIG.setProperty(key, "" + value);
        try (OutputStream out = Files.newOutputStream(FILE)) { CONFIG.store(out, "Sunshine"); }
        catch (IOException e) { System.err.println("Sunshine: could not save settings"); }
    }

    @Override
    public void onInitializeClient() {
        try (InputStream in = Files.newInputStream(FILE)) { CONFIG.load(in); }
        catch (IOException e) { /* first run */ }

        HudRenderCallback.EVENT.register((context, delta) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || mc.options.hudHidden || mc.getDebugHud().shouldShowDebugHud()) return;
            drawHud(context, mc);
        });
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    // True only on the tick a key goes down
    private boolean tapped(int index, int key) {
        boolean down = GLFW.glfwGetKey(GLFW.glfwGetCurrentContext(), key) == GLFW.GLFW_PRESS;
        boolean result = down && !held[index];
        held[index] = down;
        return result;
    }

    private void tick(MinecraftClient mc) {
        if (mc.player == null || mc.world == null) return;
        boolean g = tapped(0, GLFW.GLFW_KEY_G), h = tapped(1, GLFW.GLFW_KEY_H);
        boolean j = tapped(2, GLFW.GLFW_KEY_J), k = tapped(3, GLFW.GLFW_KEY_K);
        if (mc.currentScreen == null) {
            if (g) {
                bright = !bright;
                if (!bright) mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
            }
            if (h) set("wings", on("wings") ? 0 : 1);
            if (j) set("hat", on("hat") ? 0 : 1);
            if (k) mc.setScreen(new HudScreen());
        }
        if (bright && !mc.player.hasStatusEffect(StatusEffects.NIGHT_VISION)) {
            mc.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, -1, 0, false, false, false));
        }
        // Cosmetics are particles, hidden in first person so they don't block your view
        if (++ticks % 4 != 0 || mc.options.getPerspective().isFirstPerson() || mc.player.isInvisible()) return;
        double yaw = Math.toRadians(mc.player.bodyYaw);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);   // forward
        double sx = Math.cos(yaw), sz = Math.sin(yaw);    // sideways
        double x = mc.player.getX(), y = mc.player.getY(), z = mc.player.getZ();
        if (on("wings")) {
            for (int side = -1; side <= 1; side += 2) {
                for (int i = 1; i <= 6; i++) {
                    double out = side * i * 0.16;
                    double top = y + 1.2 + Math.sin(i / 6.0 * Math.PI) * 0.45;
                    for (double drop = 0; drop <= 0.4; drop += 0.2) {
                        mc.particleManager.addParticle(ParticleTypes.END_ROD,
                                x + sx * out - fx * 0.3, top - drop, z + sz * out - fz * 0.3, 0, 0, 0);
                    }
                }
            }
        }
        if (on("hat")) {
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5;
                mc.particleManager.addParticle(ParticleTypes.WAX_ON,
                        x + Math.cos(a) * 0.35, y + mc.player.getHeight() + 0.15, z + Math.sin(a) * 0.35, 0, 0, 0);
            }
        }
    }

    static void drawHud(DrawContext context, MinecraftClient mc) {
        int x = get("x", 4), y = get("y", 4), color = COLORS[Math.floorMod(get("color", 1), COLORS.length)];
        context.drawTextWithShadow(mc.textRenderer, "Sunshine Client", x, y, color);
        y += 12;
        if (on("fps")) {
            context.drawTextWithShadow(mc.textRenderer, "FPS: " + mc.getCurrentFps(), x, y, color);
            y += 12;
        }
        if (on("xyz")) {
            String xyz = "XYZ: " + mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ();
            context.drawTextWithShadow(mc.textRenderer, xyz, x, y, color);
            y += 12;
        }
        if (on("keys")) {
            String[] labels = {"W", "A", "S", "D"};
            boolean[] down = {mc.options.forwardKey.isPressed(), mc.options.leftKey.isPressed(),
                    mc.options.backKey.isPressed(), mc.options.rightKey.isPressed()};
            int[][] spot = {{22, 0}, {0, 22}, {22, 22}, {44, 22}};
            for (int i = 0; i < 4; i++) {
                int kx = x + spot[i][0], ky = y + spot[i][1];
                context.fill(kx, ky, kx + 20, ky + 20, down[i] ? 0xAAFFC933 : 0x88000000);
                context.drawCenteredTextWithShadow(mc.textRenderer, labels[i], kx + 10, ky + 6, color);
            }
        }
    }

    static class HudScreen extends Screen {
        HudScreen() { super(Text.literal("Edit HUD")); }

        @Override
        protected void init() {
            button("FPS on/off", 0, 0, () -> set("fps", on("fps") ? 0 : 1));
            button("XYZ on/off", 1, 0, () -> set("xyz", on("xyz") ? 0 : 1));
            button("Keys on/off", 0, 1, () -> set("keys", on("keys") ? 0 : 1));
            button("Next color", 1, 1, () -> set("color", get("color", 1) + 1));
            button("Left", 0, 2, () -> set("x", Math.max(0, get("x", 4) - 10)));
            button("Right", 1, 2, () -> set("x", Math.min(width - 90, get("x", 4) + 10)));
            button("Up", 0, 3, () -> set("y", Math.max(0, get("y", 4) - 10)));
            button("Down", 1, 3, () -> set("y", Math.min(height - 90, get("y", 4) + 10)));
            button("Reset position", 0, 4, () -> { set("x", 4); set("y", 4); });
            button("Done", 1, 4, () -> close());
        }

        private void button(String label, int column, int row, Runnable action) {
            addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> action.run())
                    .dimensions(width / 2 - 102 + column * 104, height / 2 - 40 + row * 24, 100, 20).build());
        }

        @Override
        public boolean shouldPause() { return false; }
    }
}
