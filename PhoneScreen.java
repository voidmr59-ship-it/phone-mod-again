package com.blockphone;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class PhoneScreen extends Screen {
    private enum App { HOME, CALL, MESSAGES, CHAT, CLOCK, PHOTOS, SETTINGS }

    private static final int W = 140, H = 220;
    private static final int[] WALLPAPERS = {0xFF000000, 0xFF14284B, 0xFF3B1650, 0xFF0F3D2E};
    private static final Identifier PHOTO = Identifier.fromNamespaceAndPath("blockphone", "photo");
    private static int wallpaper = 0; // kept until the game closes

    private App app = App.HOME;
    private String contact = "";
    private String status = "";
    private EditBox input;
    private int left, top, page = 0;
    private int photoIndex = 0, photoW, photoH;

    public PhoneScreen() {
        super(Component.literal("Phone"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        input = null;
        switch (app) {
            case HOME -> {
                icon(0, "Call", Items.BELL, () -> show(App.CALL));
                icon(1, "Messages", Items.WRITABLE_BOOK, () -> show(App.MESSAGES));
                icon(2, "Clock", Items.CLOCK, () -> show(App.CLOCK));
                icon(3, "Camera", Items.SPYGLASS, () -> {
                    BlockPhone.shutter = 5;
                    onClose();
                });
                icon(4, "Photos", Items.PAINTING, () -> { photoIndex = 0; show(App.PHOTOS); });
                icon(5, "Settings", Items.COMPARATOR, () -> show(App.SETTINGS));
                icon(6, "Shorts", Items.JUKEBOX,
                        () -> ConfirmLinkScreen.confirmLinkNow(this, "https://www.youtube.com/shorts"));
            }
            case CALL, MESSAGES -> contacts();
            case CHAT -> {
                input = new EditBox(font, left + 10, top + 130, W - 20, 18, Component.literal("Message"));
                input.setMaxLength(200);
                addRenderableWidget(input);
                setInitialFocus(input);
                button("Send", 10, 154, W - 20, this::send);
            }
            case PHOTOS -> {
                loadPhoto();
                button("<", 10, 170, 55, () -> { photoIndex++; rebuildWidgets(); });
                button(">", 75, 170, 55, () -> { photoIndex--; rebuildWidgets(); });
            }
            case SETTINGS -> button("Change wallpaper", 10, 90, W - 20,
                    () -> wallpaper = (wallpaper + 1) % WALLPAPERS.length);
            default -> { }
        }
        if (app != App.HOME) button("Home", 40, H - 26, 60, () -> show(App.HOME));
    }

    private void show(App next) {
        app = next;
        status = "";
        page = 0;
        rebuildWidgets();
    }

    private void button(String label, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> action.run())
                .bounds(left + x, top + y, w, 18).build());
    }

    private void icon(int i, String name, net.minecraft.world.item.Item item, Runnable action) {
        int x = 14 + (i % 3) * 42, y = 30 + (i / 3) * 46;
        addRenderableWidget(new AppIcon(left + x, top + y, name, new ItemStack(item), action));
    }

    private static class AppIcon extends Button {
        private final ItemStack stack;

        AppIcon(int x, int y, String name, ItemStack stack, Runnable action) {
            super(x, y, 28, 28, Component.literal(name), b -> action.run(), DEFAULT_NARRATION);
            this.stack = stack;
        }

        @Override
        protected void renderContents(GuiGraphics g, int mx, int my, float delta) {
            g.fill(getX(), getY(), getX() + 28, getY() + 28, isHovered() ? 0xFF8FD3FF : 0xFFE8E8EE);
            g.renderItem(stack, getX() + 6, getY() + 6);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.pose().pushMatrix();
            g.pose().translate(getX() + 14, getY() + 31);
            g.pose().scale(0.7f, 0.7f);
            g.drawCenteredString(font, getMessage(), 0, 0, 0xFFFFFFFF);
            g.pose().popMatrix();
        }
    }

    private void contacts() {
        List<String> names = new ArrayList<>();
        for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
            String n = info.getProfile().name();
            if (!n.equals(minecraft.player.getGameProfile().name())) names.add(n);
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        if (names.isEmpty()) {
            status = "No one else online";
            return;
        }
        if (page * 5 >= names.size()) page = 0;
        for (int i = page * 5; i < Math.min(names.size(), page * 5 + 5); i++) {
            String n = names.get(i);
            button(n, 10, 40 + (i % 5) * 22, W - 20, () -> {
                if (app == App.CALL) {
                    minecraft.getConnection().sendCommand("msg " + n + " Ring ring! I'm calling you.");
                    status = "Calling " + n + "...";
                } else {
                    contact = n;
                    show(App.CHAT);
                }
            });
        }
        if (names.size() > 5) button("More", 40, 154, 60, () -> { page++; rebuildWidgets(); });
    }

    private void send() {
        if (input == null || input.getValue().isBlank()) return;
        minecraft.getConnection().sendCommand("msg " + contact + " " + input.getValue());
        input.setValue("");
        status = "Sent!";
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (app == App.CHAT && (key == 257 || key == 335)) { // Enter
            send();
            return true;
        }
        return super.keyPressed(event);
    }

    /** Loads a screenshot, newest first. */
    private void loadPhoto() {
        photoW = 0;
        File[] files = new File(minecraft.gameDirectory, "screenshots")
                .listFiles((dir, name) -> name.endsWith(".png"));
        if (files == null || files.length == 0) {
            status = "No photos yet";
            return;
        }
        Arrays.sort(files, (a, b) -> b.getName().compareTo(a.getName()));
        photoIndex = Math.floorMod(photoIndex, files.length);
        try (InputStream in = new FileInputStream(files[photoIndex])) {
            NativeImage img = NativeImage.read(in);
            photoW = img.getWidth();
            photoH = img.getHeight();
            minecraft.getTextureManager().register(PHOTO, new DynamicTexture(() -> "blockphone photo", img));
            status = (photoIndex + 1) + " / " + files.length;
        } catch (Exception e) {
            status = "Could not open photo";
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(left - 5, top - 5, left + W + 5, top + H + 5, 0xFF2B2B2F);
        g.fill(left, top, left + W, top + H, WALLPAPERS[wallpaper]);
        g.fill(left + 50, top + 4, left + 90, top + 14, 0xFF34C759); // top pill
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        String now = LocalTime.now().format(DateTimeFormatter.ofPattern("H:mm"));
        g.drawString(font, now, left + 8, top + 5, 0xFFFFFFFF);
        int mid = left + W / 2;
        if (app == App.CHAT) g.drawCenteredString(font, "To: " + contact, mid, top + 40, 0xFFFFFFFF);
        if (app == App.CLOCK) {
            long t = minecraft.level.getDayTime() % 24000;
            String game = String.format("%02d:%02d", (t / 1000 + 6) % 24, (t % 1000) * 60 / 1000);
            g.drawCenteredString(font, "Minecraft time", mid, top + 60, 0xFFAAAAAA);
            g.drawCenteredString(font, game, mid, top + 74, 0xFFFFFFFF);
            g.drawCenteredString(font, "Real time", mid, top + 100, 0xFFAAAAAA);
            g.drawCenteredString(font, now, mid, top + 114, 0xFFFFFFFF);
        }
        if (app == App.PHOTOS && photoW > 0) {
            int w = W - 12, h = Math.min(130, w * photoH / photoW);
            g.blit(RenderPipelines.GUI_TEXTURED, PHOTO, left + 6, top + 30, 0, 0, w, h, photoW, photoH, photoW, photoH);
        }
        g.drawCenteredString(font, status, mid, top + H - 40, 0xFFFFFF88);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
