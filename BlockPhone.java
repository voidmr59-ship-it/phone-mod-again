package com.blockphone;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class BlockPhone implements ClientModInitializer {
    /** Ticks until the camera takes its picture; 0 means no picture pending. */
    static int shutter = 0;

    @Override
    public void onInitializeClient() {
        KeyMapping open = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Open phone", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("blockphone", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) {
                if (mc.player != null) mc.setScreen(new PhoneScreen());
            }
            // Wait a few ticks so the phone is off screen before the photo
            if (shutter > 0 && --shutter == 0) {
                Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(),
                        msg -> mc.execute(() -> mc.gui.getChat().addMessage(msg)));
            }
        });
    }
}
