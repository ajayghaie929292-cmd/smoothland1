package dev.stride.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Which pistols are fired with one hand, and the small menu that sets it. */
final class PistolMenu extends Screen {
    private static final Path FILE = FMLPaths.CONFIGDIR.get().resolve("stride-pistols.txt");
    private static final String ALL = "all";
    /** Heavy pistols and revolvers start out one-handed. */
    private static final String[] DEFAULTS = {"tacz:deagle", "tacz:deagle_golden", "tacz:rhino357",
            "tacz:taurus500", "tacz:taurus943"};
    private static Map<String, String> choices;

    PistolMenu() {
        super(Component.literal("Stride: pistol grip"));
    }

    static boolean oneHanded(String id) {
        String all = choices().get(ALL);
        if (all != null && !all.equals("each")) return all.equals("one");
        String own = choices().get(id);
        if (own != null) return own.equals("one");
        for (String gun : DEFAULTS) if (gun.equals(id)) return true;
        return false;
    }

    private static Map<String, String> choices() {
        if (choices == null) {
            choices = new HashMap<>();
            try {
                if (Files.exists(FILE)) {
                    for (String line : Files.readAllLines(FILE)) {
                        int split = line.indexOf('=');
                        if (split > 0) choices.put(line.substring(0, split), line.substring(split + 1));
                    }
                }
            } catch (IOException e) {
                com.mojang.logging.LogUtils.getLogger().warn("Stride: could not read " + FILE, e);
            }
        }
        return choices;
    }

    private static void set(String key, String value) {
        choices().put(key, value);
        StringBuilder text = new StringBuilder();
        choices.forEach((k, v) -> text.append(k).append('=').append(v).append('\n'));
        try {
            Files.writeString(FILE, text);
        } catch (IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Stride: could not save " + FILE, e);
        }
    }

    @Override
    protected void init() {
        int x = width / 2 - 110, y = height / 2 - 40;
        var player = Minecraft.getInstance().player;
        Tacz.Gun gun = player == null ? new Tacz.Gun() : Tacz.read(player);
        String all = choices().getOrDefault(ALL, "each");

        Button held;
        if (gun.kind == 2) {
            String name = player.getMainHandItem().getHoverName().getString();
            held = Button.builder(Component.literal(name + ": " + (oneHanded(gun.id) ? "one hand" : "two hands")), b -> {
                set(gun.id, oneHanded(gun.id) ? "two" : "one");
                rebuildWidgets();
            }).bounds(x, y, 220, 20).build();
            held.active = all.equals("each");
        } else {
            held = Button.builder(Component.literal("Hold a pistol to set its grip"), b -> {}).bounds(x, y, 220, 20).build();
            held.active = false;
        }
        addRenderableWidget(held);

        String label = all.equals("one") ? "Always one hand" : all.equals("two") ? "Always two hands" : "Set per pistol";
        addRenderableWidget(Button.builder(Component.literal("All pistols: " + label), b -> {
            set(ALL, all.equals("each") ? "one" : all.equals("one") ? "two" : "each");
            rebuildWidgets();
        }).bounds(x, y + 26, 220, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x, y + 60, 220, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partial) {
        renderBackground(graphics);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 62, 0xFFFFFF);
        super.render(graphics, mouseX, mouseY, partial);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
