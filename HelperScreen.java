package com.claudex;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.StringJoiner;

public class HelperScreen extends Screen {
    private final boolean resourcesPage;

    public HelperScreen() { this(false); }

    public HelperScreen(boolean resourcesPage) {
        super(Text.literal(resourcesPage ? "Что собирать" : "Помощник"));
        this.resourcesPage = resourcesPage;
    }

    private void cmd(String c) {
        var mc = MinecraftClient.getInstance();
        if (mc.player != null) mc.player.networkHandler.sendChatCommand(c);
    }

    private void add(String label, int col, int row, Runnable r) {
        int x = col == 0 ? width / 2 - 155 : width / 2 + 5;
        addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> r.run())
                .dimensions(x, 40 + row * 24, 150, 20).build());
    }

    private static Text label(Target t) {
        return Text.literal((Config.enabled.contains(t) ? "[x] " : "[  ] ") + t.title);
    }

    @Override
    protected void init() {
        if (resourcesPage) {
            Target[] all = Target.values();
            for (int i = 0; i < all.length; i++) {
                Target t = all[i];
                int x = (i % 2 == 0) ? width / 2 - 155 : width / 2 + 5;
                int y = 40 + (i / 2) * 24;
                addDrawableChild(ButtonWidget.builder(label(t), b -> {
                    if (!Config.enabled.remove(t)) Config.enabled.add(t);
                    b.setMessage(label(t));
                }).dimensions(x, y, 150, 20).build());
            }
            add("Назад", 0, 5, () -> MinecraftClient.getInstance().setScreen(new HelperScreen(false)));
            add("Закрыть", 1, 5, this::close);
            return;
        }
        add("Призвать", 0, 0, () -> { cmd("helper spawn"); close(); });
        add("Идти за мной", 1, 0, () -> { cmd("helper follow"); close(); });
        add("Стоять", 0, 1, () -> { cmd("helper stay"); close(); });
        add("Собирать выбранное", 1, 1, () -> {
            StringJoiner j = new StringJoiner(",");
            for (Target t : Config.enabled) j.add(t.name().toLowerCase());
            if (j.length() == 0) return; // сначала выберите ресурсы
            cmd("helper gather " + j);
            close();
        });
        add("Телепорт ко мне", 0, 2, () -> { cmd("helper tp"); close(); });
        add("Распустить", 1, 2, () -> { cmd("helper dismiss"); close(); });
        add("Выбор ресурсов", 0, 3, () -> MinecraftClient.getInstance().setScreen(new HelperScreen(true)));
        add("Закрыть", 1, 3, this::close);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, 15, 0xFFFFFF);
    }
}
