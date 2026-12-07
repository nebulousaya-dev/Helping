package com.claudex;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class HelperClient implements ClientModInitializer {
    private static boolean openRequested = false;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(ClaudexMain.HELPER, HelperRenderer::new);

        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Claudex: меню помощника", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "Claudex"));

        // /hmenu — удобно в Pojav, где нет клавиши J
        ClientCommandRegistrationCallback.EVENT.register((d, r) ->
                d.register(ClientCommandManager.literal("hmenu").executes(c -> { openRequested = true; return 1; })));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.wasPressed()) mc.setScreen(new HelperScreen());
            if (openRequested) { openRequested = false; mc.setScreen(new HelperScreen()); }
        });
    }
}
