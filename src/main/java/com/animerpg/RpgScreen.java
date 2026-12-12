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
    private static final int W = 320, H = 250;
    private static final String[] NAMES = {"Здоровье", "Сила", "Скорость", "Аура"};
    private static final String[] BONUS = {"+2 HP", "+3% урона", "+2% бега", "+6 Ауры"};
    private static final int[] COLORS = {0xFFE5484D, 0xFFFF9F1C, 0xFF3DDC97, 0xFF8A5CFF};

    private int tab; // 0 — персонаж, 1 — способности
    private Data.Ability held;

    public RpgScreen() {
        super(Component.literal("Персонаж"));
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2; }
    private int slotX(int i) { return left() + 14 + i * 48 + (i > 0 ? 6 : 0) + (i > 3 ? 6 : 0); }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void icon(GuiGraphics g, Data.Ability a, int x, int y, int size) {
        ResourceLocation image = new ResourceLocation(AnimeRpg.ID, "textures/gui/abilities/" + a.name().toLowerCase(Locale.ROOT) + ".png");
        g.blit(image, x, y, size, size, 0, 0, 64, 64, 64, 64);
    }

    /** Место значка способности в списке: ряд по типу, колонка по порядку. */
    private int[] gridPos(Data.Ability a) {
        int index = 0;
        for (Data.Ability other : Data.Ability.values()) {
            if (other == a) break;
            if (other.type == a.type) index++;
        }
        // Ряд вмещает 12 значков, дальше переносится на следующий ряд
        int base = a.type == Data.Type.ULT ? 33 : a.type == Data.Type.NORMAL ? 73 : 133;
        return new int[]{left() + 14 + (index % 12) * 24, top() + base + (index / 12) * 24};
    }

    private Data.Ability abilityAt(double mx, double my) {
        for (Data.Ability a : Data.Ability.values()) {
            if (a == Data.Ability.NONE) continue;
            int[] p = gridPos(a);
            if (inside(mx, my, p[0], p[1], 24, 24)) return a;
        }
        return null;
    }

    private int slotAt(double mx, double my) {
        for (int i = 0; i < 6; i++) if (inside(mx, my, slotX(i), top() + 190, 36, 36)) return i;
        return -1;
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
        String free = "Очки: " + (tab == 0 ? points : Data.skillPoints(data));
        if (tab == 0) g.drawString(font, free, x + W - 10 - font.width(free), y + 9, points > 0 ? 0x7CFF9A : 0x888888);
        for (int t = 0; t < 2; t++) {
            int tx = x + 88 + t * 72;
            frame(g, tx, y + 5, 68, 14, tab == t ? 0xFFFFD76A : 0xFF4A3A6E);
            g.drawCenteredString(font, t == 0 ? "Персонаж" : "Умения", tx + 34, y + 8, tab == t ? 0xFFD76A : 0xAAAAAA);
        }
        if (tab == 1) {
            abilities(g, data, mouseX, mouseY);
            return;
        }

        // Полоса опыта
        int need = Data.xpNeed(level);
        int fill = level >= Data.MAX_LEVEL ? W - 20 : (W - 20) * Math.min(need, data.getInt("xp")) / need;
        frame(g, x + 10, y + 21, W - 20, 9, 0xFF5A4A2A);
        g.fillGradient(x + 10, y + 21, x + 10 + fill, y + 30, 0xFFFFE08A, 0xFFC8860A);
        g.drawCenteredString(font, level >= Data.MAX_LEVEL ? "МАКСИМУМ" : data.getInt("xp") + " / " + need + " опыта", x + W / 2, y + 22, 0xFFFFFF);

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
            g.drawString(font, NAMES[i] + "  " + value + "/" + Data.STAT_CAP, rx + 8, ry + 4, 0xFFFFFF);
            g.drawString(font, BONUS[i], rx + 166 - font.width(BONUS[i]), ry + 4, 0x9990B0);
            // Полоса: плавная заливка цветом характеристики, пустая часть тёмная
            int barW = 160, filled = barW * value / Data.STAT_CAP;
            g.fill(rx + 8, ry + 16, rx + 8 + barW, ry + 20, 0xFF2A2340);
            if (filled > 0) g.fillGradient(rx + 8, ry + 16, rx + 8 + filled, ry + 20, COLORS[i], 0xFFFFFFFF);
            boolean can = points > 0 && value < Data.STAT_CAP;
            boolean hover = can && inside(mouseX, mouseY, rx + 176, ry + 3, 18, 18);
            frame(g, rx + 176, ry + 3, 18, 18, hover ? 0xFFFFFFFF : can ? COLORS[i] : 0xFF444444);
            g.drawCenteredString(font, "+", rx + 185, ry + 8, can ? 0xFFFFFF : 0x555555);
        }

        // Навыки движения за очки способностей
        g.drawString(font, "НАВЫКИ   очки способностей: " + Data.skillPoints(data), x + 14, y + 154, 0xFFD76A);
        for (int i = 0; i < 2; i++) {
            int cx = x + 12 + i * 146;
            boolean owned = data.getBoolean(i == 0 ? "dash" : "djump");
            int cost = i == 0 ? Data.DASH_COST : Data.JUMP_COST;
            boolean can = !owned && Data.skillPoints(data) >= cost;
            frame(g, cx, y + 167, 140, 36, owned ? 0xFF3DDC97 : can ? 0xFFFFD76A : 0xFF444444);
            g.drawString(font, i == 0 ? "Рывок (H)" : "Двойной прыжок", cx + 8, y + 173, 0xFFFFFF);
            g.drawString(font, owned ? "изучено" : "изучить: " + cost + " очка", cx + 8, y + 187, owned ? 0x3DDC97 : can ? 0xFFD76A : 0x777777);
        }
    }

    private void abilities(GuiGraphics g, CompoundTag data, int mouseX, int mouseY) {
        int x = left(), y = top();
        Component tip = null;
        g.drawString(font, "Ультимейты", x + 14, y + 23, 0xFFC83D);
        g.drawString(font, "Обычные", x + 14, y + 63, 0x8A5CFF);
        g.drawString(font, "Пассивные", x + 14, y + 123, 0x3DDC97);
        for (Data.Ability a : Data.Ability.values()) {
            if (a == Data.Ability.NONE) continue;
            int[] p = gridPos(a);
            boolean known = Data.learned(data, a);
            boolean hover = inside(mouseX, mouseY, p[0], p[1], 24, 24);
            frame(g, p[0], p[1], 24, 24, a == held ? 0xFFFFFFFF : hover ? 0xFFFFD76A : known ? 0xFF6A58A0 : 0xFF333333);
            icon(g, a, p[0] + 1, p[1] + 1, 22);
            if (!known) g.fill(p[0], p[1], p[0] + 24, p[1] + 24, 0xD0000000);
            if (hover) tip = Component.literal(a.title + (known ? "" : " (не изучено)") + ": " + a.description());
        }
        g.drawString(font, "Перетащи в ячейку. ПКМ по ячейке — убрать", x + 14, y + 164, 0x9990B0);
        // Ячейки способностей
        g.drawString(font, "УЛЬТА", x + 14, y + 176, 0xFFC83D);
        g.drawString(font, "ОБЫЧНЫЕ", slotX(1), y + 176, 0x8A5CFF);
        g.drawString(font, "ПАССИВНЫЕ", slotX(4), y + 176, 0x3DDC97);
        
        for (int i = 0; i < 6; i++) {
            int sx = slotX(i), sy = y + 190;
            boolean open = Data.unlocked(data, i);
            boolean hover = inside(mouseX, mouseY, sx, sy, 36, 36);
            int color = !open ? 0xFF555555 : i == 0 ? 0xFFFFC83D : i <= 3 ? 0xFF8A5CFF : 0xFF3DDC97;
            frame(g, sx, sy, 36, 36, hover && open ? 0xFFFFFFFF : color);
            Data.Ability a = Data.inSlot(data, i);
            if (open && a != Data.Ability.NONE) {
                icon(g, a, sx + 2, sy + 2, 32);
            } else {
                g.drawCenteredString(font, open ? "+" : "ур. " + Data.UNLOCK[i], sx + 18, sy + 14, 0x888888);
            }
            if (hover) tip = Component.literal(!open ? "Откроется на " + Data.UNLOCK[i] + " уровне"
                    : a == Data.Ability.NONE ? "Пустая ячейка" : a.title + ": " + a.description());
        }
        if (held != null) icon(g, held, mouseX - 10, mouseY - 10, 20);
        else if (tip != null) g.renderTooltip(font, tip, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int t = 0; t < 2; t++) {
            if (inside(mx, my, left() + 88 + t * 72, top() + 5, 68, 14)) {
                tab = t;
                held = null;
                return true;
            }
        }
        if (tab == 0 && button == 0) {
            for (int i = 0; i < 4; i++) {
                if (inside(mx, my, left() + 276, top() + 41 + i * 28, 18, 18)) return click(new Net.Upgrade(i));
            }
            for (int i = 0; i < 2; i++) {
                if (inside(mx, my, left() + 12 + i * 146, top() + 167, 140, 36)) return click(new Net.Buy(i));
            }
        }
        if (tab == 1) {
            int slot = slotAt(mx, my);
            if (button == 1 && slot >= 0) return click(new Net.Equip(slot, 0));
            Data.Ability a = abilityAt(mx, my);
            if (button == 0 && a != null && Data.learned(Net.client, a)) {
                held = a;
                return true;
            }
            if (button == 0 && slot >= 0 && held != null) return drop(slot);
            held = null;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        int slot = slotAt(mx, my);
        if (tab == 1 && button == 0 && held != null && slot >= 0) return drop(slot);
        return super.mouseReleased(mx, my, button);
    }

    private boolean drop(int slot) {
        Data.Ability a = held;
        held = null;
        return click(new Net.Equip(slot, a.ordinal()));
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
