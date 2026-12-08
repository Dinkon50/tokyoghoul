package com.animerpg;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

import java.util.Locale;

/** Меню персонажа: уровень, характеристики и ячейки способностей. */
public class RpgScreen extends Screen {
    private static final int W = 310, H = 214;
    private static final String[] NAMES = {"Здоровье", "Сила", "Скорость", "Аура"};
    private static final String[] BONUS = {"+1 HP", "+2% урона", "+1% бега", "+5 Ауры"};
    private static final int[] COLORS = {0xFFE5484D, 0xFFFF9F1C, 0xFF3DDC97, 0xFF8A5CFF};

    public RpgScreen() {
        super(Component.literal("Персонаж"));
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }
    private int slotX(int i) { return left() + 14 + i * 48 + (i > 0 ? 6 : 0) + (i > 3 ? 6 : 0); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int border) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, border);
        g.fillGradient(x, y, x + w, y + h, 0xF01B1530, 0xF00A0813);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        CompoundTag data = Net.client;
        int x = left(), y = top();
        int level = data.getInt("level");
        int points = Data.points(data);

        // Окно с золотой рамкой и уголками
        g.fill(x - 4, y - 4, x + W + 4, y + H + 4, 0xFF000000);
        frame(g, x - 2, y - 2, W + 4, H + 4, 0xFFB8903C);
        for (int cx : new int[]{x - 5, x + W - 2}) {
            for (int cy : new int[]{y - 5, y + H - 2}) g.fill(cx, cy, cx + 7, cy + 7, 0xFFFFD76A);
        }

        g.drawString(font, "УРОВЕНЬ " + level, x + 10, y + 9, 0xFFD76A);
        String free = "Очки: " + points;
        g.drawString(font, free, x + W - 10 - font.width(free), y + 9, points > 0 ? 0x7CFF9A : 0x888888);

        // Полоса опыта
        int need = Data.xpNeed(level);
        int fill = level >= 50 ? W - 20 : (W - 20) * Math.min(need, data.getInt("xp")) / need;
        frame(g, x + 10, y + 21, W - 20, 9, 0xFF5A4A2A);
        g.fillGradient(x + 10, y + 21, x + 10 + fill, y + 30, 0xFFFFE08A, 0xFFC8860A);
        g.drawCenteredString(font, level >= 50 ? "МАКСИМУМ" : data.getInt("xp") + " / " + need + " опыта", x + W / 2, y + 22, 0xFFFFFF);

        // Персонаж
        frame(g, x + 10, y + 38, 82, 108, 0xFF4A3A6E);
        if (minecraft.player != null) {
            InventoryScreen.renderEntityInInventoryFollowsMouse(g, x + 51, y + 136, 46,
                    x + 51 - mouseX, y + 60 - mouseY, minecraft.player);
        }

        // Характеристики
        for (int i = 0; i < 4; i++) {
            int rx = x + 100, ry = y + 38 + i * 28;
            int value = data.getInt("stat" + i);
            frame(g, rx, ry, 200, 24, 0xFF332850);
            g.fill(rx, ry, rx + 3, ry + 24, COLORS[i]);
            g.drawString(font, NAMES[i] + " " + value, rx + 8, ry + 4, 0xFFFFFF);
            g.drawString(font, BONUS[i], rx + 168 - font.width(BONUS[i]), ry + 4, 0x9990B0);
            for (int p = 0; p < Data.STAT_CAP; p++) {
                g.fill(rx + 8 + p * 8, ry + 16, rx + 14 + p * 8, ry + 20, p < value ? COLORS[i] : 0xFF2A2340);
            }
            boolean can = points > 0 && value < Data.STAT_CAP;
            boolean hover = can && inside(mouseX, mouseY, rx + 176, ry + 3, 18, 18);
            frame(g, rx + 176, ry + 3, 18, 18, hover ? 0xFFFFFFFF : can ? COLORS[i] : 0xFF444444);
            g.drawCenteredString(font, "+", rx + 185, ry + 8, can ? 0xFFFFFF : 0x555555);
        }

        // Ячейки способностей
        g.drawString(font, "УЛЬТА", x + 14, y + 154, 0xFFC83D);
        g.drawString(font, "ОБЫЧНЫЕ", slotX(1), y + 154, 0x8A5CFF);
        g.drawString(font, "ПАССИВНЫЕ", slotX(4), y + 154, 0x3DDC97);
        Component tip = null;
        for (int i = 0; i < 6; i++) {
            int sx = slotX(i), sy = y + 167;
            boolean open = Data.unlocked(data, i);
            boolean hover = inside(mouseX, mouseY, sx, sy, 36, 36);
            int color = !open ? 0xFF555555 : i == 0 ? 0xFFFFC83D : i <= 3 ? 0xFF8A5CFF : 0xFF3DDC97;
            frame(g, sx, sy, 36, 36, hover && open ? 0xFFFFFFFF : color);
            Data.Ability a = Data.inSlot(data, i);
            if (open && a != Data.Ability.NONE) {
                ResourceLocation icon = new ResourceLocation(AnimeRpg.ID, "textures/gui/abilities/" + a.name().toLowerCase(Locale.ROOT) + ".png");
                g.blit(icon, sx + 2, sy + 2, 32, 32, 0, 0, 64, 64, 64, 64);
            } else {
                g.drawCenteredString(font, open ? "+" : "ур. " + Data.UNLOCK[i], sx + 18, sy + 14, 0x888888);
            }
            if (hover) tip = Component.literal(!open ? "Откроется на " + Data.UNLOCK[i] + " уровне"
                    : a == Data.Ability.NONE ? "Нажми, чтобы выбрать способность" : a.title);
        }
        if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        for (int i = 0; i < 4; i++) {
            if (inside(mx, my, left() + 276, top() + 41 + i * 28, 18, 18)) return click(new Net.Upgrade(i));
        }
        for (int i = 0; i < 6; i++) {
            if (inside(mx, my, slotX(i), top() + 167, 36, 36)) return click(new Net.Cycle(i));
        }
        return super.mouseClicked(mx, my, button);
    }

    private boolean click(Object message) {
        Net.send(message);
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
