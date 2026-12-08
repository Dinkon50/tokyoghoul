package com.animerpg;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class Client {

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.animerpg." + name, InputConstants.Type.KEYSYM, code, "key.categories.animerpg");
    }

    private static final KeyMapping MENU = key("menu", GLFW.GLFW_KEY_B);
    // Номер в массиве = номер ячейки
    private static final KeyMapping[] USE = {
            key("ult", GLFW.GLFW_KEY_Z), key("s1", GLFW.GLFW_KEY_R), key("s2", GLFW.GLFW_KEY_G), key("s3", GLFW.GLFW_KEY_V)
    };

    @Mod.EventBusSubscriber(modid = AnimeRpg.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(MENU);
            for (KeyMapping k : USE) event.register(k);
        }

        @SubscribeEvent
        public static void hud(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("hud", (gui, g, partialTick, width, height) -> {
                ClientFx.overlay(g);
                draw(g);
            });
        }
    }

    @Mod.EventBusSubscriber(modid = AnimeRpg.ID, value = Dist.CLIENT)
    public static class Input {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null) return;
            remember(mc);
            while (MENU.consumeClick()) mc.setScreen(new RpgScreen());
            for (int i = 0; i < USE.length; i++) {
                while (USE[i].consumeClick()) {
                    if (i == 0 && Data.inSlot(Net.client, 0) == Data.Ability.DEATH_NOTE && Net.client.getFloat("ult") >= 100) {
                        mc.setScreen(new Note());
                    } else {
                        Net.send(new Net.Use(i));
                    }
                }
            }
        }
    }

    private static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        CompoundTag data = Net.client;
        if (mc.options.hideGui || !data.contains("level")) return;
        int aura = data.getInt("aura");
        g.drawString(mc.font, "Уровень " + data.getInt("level") + "  Аура " + aura, 8, 8, 0xFFFFFF);
        g.fill(8, 19, 110, 25, 0xAA000000);
        g.fill(9, 20, 9 + 100 * Math.min(aura, Data.maxAura(data)) / Data.maxAura(data), 24, 0xFF8A5CFF);
        // Ряд ячеек в правом нижнем углу: ульта крупнее остальных
        int x = g.guiWidth() - 176;
        int bottom = g.guiHeight() - 14;
        for (int i = 0; i < 6; i++) {
            int size = i == 0 ? 32 : 24;
            slot(g, data, i, x, bottom - size, size);
            if (i < 4) {
                g.drawCenteredString(mc.font, USE[i].getTranslatedKeyMessage(), x + size / 2, bottom + 3, 0xFFFFFF);
            }
            x += size + (i == 0 || i == 3 ? 8 : 4);
        }
    }

    private static void slot(GuiGraphics g, CompoundTag data, int i, int x, int y, int size) {
        boolean open = Data.unlocked(data, i);
        Data.Ability a = Data.inSlot(data, i);
        int color = i == 0 ? 0xFFFFC83D : i <= 3 ? 0xFF8A5CFF : 0xFF3DDC97;
        if (!open) color = 0xFF555555;
        // Полностью заряженная ульта пульсирует
        if (i == 0 && data.getFloat("ult") >= 100) {
            int alpha = 80 + (int) (70 * Math.sin(System.currentTimeMillis() / 150.0));
            g.fill(x - 4, y - 4, x + size + 4, y + size + 4, (alpha << 24) | 0xFFC83D);
        }
        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFF000000);
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, color);
        g.fillGradient(x, y, x + size, y + size, 0xFF241C3A, 0xFF0B0812);
        if (open && a != Data.Ability.NONE) {
            icon(g, a, x, y, size);
            if (i <= 3 && data.getInt("left" + i) > 0) {
                int shade = Math.min(size, size * data.getInt("left" + i) / Math.max(1, a.cooldown));
                g.fill(x, y + size - shade, x + size, y + size, 0xB0000000);
                g.drawCenteredString(Minecraft.getInstance().font, String.valueOf(data.getInt("left" + i)), x + size / 2, y + size / 2 - 4, 0xFFFFFF);
            }
        } else if (!open) {
            g.drawCenteredString(Minecraft.getInstance().font, String.valueOf(Data.UNLOCK[i]), x + size / 2, y + size / 2 - 4, 0x777777);
        }
        if (i == 0 && open) {
            int h = (int) (size * data.getFloat("ult") / 100);
            g.fill(x + size - 3, y + size - h, x + size, y + size, 0xFFFFC83D);
        }
    }

    /** Картинка 64x64: assets/animerpg/textures/gui/abilities/<имя>.png */
    private static void icon(GuiGraphics g, Data.Ability a, int x, int y, int size) {
        ResourceLocation image = new ResourceLocation(AnimeRpg.ID, "textures/gui/abilities/" + a.name().toLowerCase(Locale.ROOT) + ".png");
        g.blit(image, x, y, size, size, 0, 0, 64, 64, 64, 64);
    }

    // Увиденные вблизи цели: имя -> кто это (для тетради смерти)
    private static final Map<String, UUID> SEEN = new LinkedHashMap<>();

    private static void remember(Minecraft mc) {
        Vec3 from = mc.player.getEyePosition();
        Vec3 to = from.add(mc.player.getLookAngle().scale(12));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.player, from, to,
                mc.player.getBoundingBox().expandTowards(to.subtract(from)).inflate(1),
                e -> e instanceof LivingEntity && e.isAlive(), 144);
        if (hit == null || !mc.player.hasLineOfSight(hit.getEntity())) return;
        String name = hit.getEntity().getName().getString();
        SEEN.remove(name);
        SEEN.put(name, hit.getEntity().getUUID());
        if (SEEN.size() > 20) SEEN.remove(SEEN.keySet().iterator().next());
    }

    private static class Note extends Screen {
        private EditBox name;

        Note() {
            super(Component.literal("Тетрадь смерти"));
        }

        @Override
        protected void init() {
            name = addRenderableWidget(new EditBox(font, width / 2 - 100, 60, 200, 20, title));
            setInitialFocus(name);
            addRenderableWidget(Button.builder(Component.literal("Записать"), b -> write())
                    .bounds(width / 2 - 100, 86, 200, 20).build());
        }

        private void write() {
            for (Map.Entry<String, UUID> e : SEEN.entrySet()) {
                if (e.getKey().equalsIgnoreCase(name.getValue().trim())) {
                    Net.send(new Net.Write(e.getValue()));
                    onClose();
                    return;
                }
            }
        }

        @Override
        public boolean keyPressed(int key, int scan, int modifiers) {
            if (key == GLFW.GLFW_KEY_ENTER) {
                write();
                return true;
            }
            return super.keyPressed(key, scan, modifiers);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            renderBackground(g);
            g.drawCenteredString(font, title, width / 2, 30, 0xFFFFFF);
            g.drawCenteredString(font, "Напиши имя того, кого видел:", width / 2, 46, 0xAAAAAA);
            int y = 116;
            for (String seen : SEEN.keySet()) {
                if (y > height - 12) break;
                g.drawCenteredString(font, seen, width / 2, y, 0x777777);
                y += 10;
            }
            super.render(g, mouseX, mouseY, partialTick);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
