package com.animerpg;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraftforge.client.event.ScreenEvent;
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

    /** Серый мир внутри области замедления Л. Шейдер: assets/animerpg/shaders/post/gray.json */
    private static final ResourceLocation GRAY = new ResourceLocation(AnimeRpg.ID, "shaders/post/gray.json");
    private static boolean grayOn;

    private static final KeyMapping MENU = key("menu", GLFW.GLFW_KEY_B);
    private static final KeyMapping DASH = key("dash", GLFW.GLFW_KEY_H);
    // Номер в массиве = номер ячейки
    private static final KeyMapping[] USE = {
            key("ult", GLFW.GLFW_KEY_Z), key("s1", GLFW.GLFW_KEY_R), key("s2", GLFW.GLFW_KEY_G), key("s3", GLFW.GLFW_KEY_V)
    };

    @Mod.EventBusSubscriber(modid = AnimeRpg.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Setup {
        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(MENU);
            event.register(DASH);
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
        /** Кнопка умений прямо в инвентаре. */
        @SubscribeEvent
        public static void inventory(ScreenEvent.Init.Post event) {
            if (event.getScreen() instanceof InventoryScreen screen) {
                event.addListener(Button.builder(Component.literal("Умения"), b -> Minecraft.getInstance().setScreen(new RpgScreen()))
                        .bounds(screen.getGuiLeft(), screen.getGuiTop() - 22, 70, 20).build());
            }
        }

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null) return;
            remember(mc);
            boolean slow = Net.client.getBoolean("inSlow");
            if (slow != grayOn) {
                try {
                    if (slow) mc.gameRenderer.loadEffect(GRAY);
                    else mc.gameRenderer.shutdownEffect();
                } catch (RuntimeException e) {
                    // Если шейдер не загрузился, мир остаётся обычным, а не чёрным
                    mc.gameRenderer.shutdownEffect();
                    slow = false;
                }
                grayOn = slow;
            }
            while (DASH.consumeClick()) Net.send(new Net.Dash());
            doubleJump(mc);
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

    // Двойной прыжок, как в прошлом моде: второе нажатие в воздухе
    private static boolean jumpWasDown, releasedInAir, jumpUsed, jumpPending;
    private static int airTicks;

    private static void doubleJump(Minecraft mc) {
        var player = mc.player;
        boolean down = mc.options.keyJump.isDown();
        boolean pressed = down && !jumpWasDown;
        jumpWasDown = down;
        if (!Net.client.getBoolean("djump") || player.onGround() || player.isInWater() || player.isInLava()
                || player.onClimbable() || player.isPassenger() || player.isFallFlying() || player.getAbilities().flying) {
            releasedInAir = jumpUsed = jumpPending = false;
            airTicks = 0;
            return;
        }
        airTicks++;
        if (!down) releasedInAir = true;
        if (pressed && releasedInAir && !jumpUsed && airTicks >= 2) jumpPending = true;
        // Прыгаем, когда подъём от первого прыжка почти закончился
        if (jumpPending && player.getDeltaMovement().y <= 0.12) {
            jumpPending = false;
            jumpUsed = true;
            Vec3 motion = player.getDeltaMovement();
            double forward = player.input.forwardImpulse, strafe = player.input.leftImpulse;
            double length = Math.sqrt(forward * forward + strafe * strafe);
            double bx = 0, bz = 0;
            if (length > 0.01) {
                double yaw = Math.toRadians(player.getYRot());
                bx = (-Math.sin(yaw) * forward + Math.cos(yaw) * strafe) / length * 0.3;
                bz = (Math.cos(yaw) * forward + Math.sin(yaw) * strafe) / length * 0.3;
            }
            player.setDeltaMovement(motion.x * 0.6 + bx, 0.5, motion.z * 0.6 + bz);
            player.fallDistance = 0;
            Net.send(new Net.Jump());
        }
    }

    /** Компактная панель в левом верхнем углу: уровень, Аура и ячейки. */
    private static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        CompoundTag data = Net.client;
        if (mc.options.hideGui || mc.options.renderDebug || !data.contains("level")) return;
        int max = Data.maxAura(data);
        int aura = Math.min(data.getInt("aura"), max);

        panel(g, 4, 4, 140, 40);
        // Тонкая полоса Ауры с бликом
        int fill = 100 * aura / max;
        g.fill(37, 8, 139, 14, 0xFF000000);
        g.fillGradient(38, 9, 38 + fill, 13, 0xFFC9A8FF, 0xFF6A35E0);
        g.fill(38, 9, 38 + fill, 10, 0x80FFFFFF);
        g.drawCenteredString(mc.font, String.valueOf(data.getInt("level")), 21, 7, 0xFFD76A);

        if (data.getInt("qNeed") > 0) {
            String quest = Teachers.byId(data.getString("qT")).name() + ": " + data.getInt("qN") + "/" + data.getInt("qNeed");
            g.drawString(mc.font, quest, 8, 52, 0xFFD76A);
        }
        int x = 8;
        for (int i = 0; i < 6; i++) {
            int size = i == 0 ? 22 : 18;
            int y = i == 0 ? 18 : 20;
            slot(g, data, i, x, y, size);
            if (i < 4) small(g, USE[i].getTranslatedKeyMessage().getString(), x + size / 2, 39, 0xCCCCCC);
            x += size + (i == 0 || i == 3 ? 7 : 3);
        }
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y, x + w - 1, y + h + 4, 0x90100C1C);
        g.fill(x, y + 1, x + 1, y + h + 3, 0x90100C1C);
        g.fill(x + w - 1, y + 1, x + w, y + h + 3, 0x90100C1C);
        g.fill(x + 4, y, x + w - 4, y + 1, 0xC0D4AF5A);
        g.fill(x + 4, y + h + 3, x + w - 4, y + h + 4, 0x60D4AF5A);
    }

    private static void small(GuiGraphics g, String text, int cx, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 200);
        g.pose().scale(0.75F, 0.75F, 1);
        g.drawCenteredString(Minecraft.getInstance().font, text, 0, 0, color);
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, CompoundTag data, int i, int x, int y, int size) {
        boolean open = Data.unlocked(data, i);
        Data.Ability a = Data.inSlot(data, i);
        int color = !open ? 0xFF3A3548 : i == 0 ? 0xFFFFC83D : i <= 3 ? 0xFF8A5CFF : 0xFF3DDC97;
        // Заряженная ульта мягко светится
        if (i == 0 && open && data.getFloat("ult") >= 100) {
            int alpha = 90 + (int) (60 * Math.sin(System.currentTimeMillis() / 200.0));
            g.fill(x - 3, y - 3, x + size + 3, y + size + 3, (alpha << 24) | 0xFFD76A);
        }
        // Рамка со срезанными углами
        g.fill(x, y - 1, x + size, y + size + 1, color);
        g.fill(x - 1, y, x + size + 1, y + size, color);
        g.fillGradient(x, y, x + size, y + size, 0xFF221A38, 0xFF0B0812);
        if (open && a != Data.Ability.NONE) {
            icon(g, a, x, y, size);
            int left = i <= 3 ? data.getInt("left" + i) : 0;
            if (left > 0) {
                int shade = Math.min(size, size * left / Math.max(1, a.cooldown));
                g.fill(x, y + size - shade, x + size, y + size, 0xC0000000);
                small(g, String.valueOf(left), x + size / 2, y + size / 2 - 3, 0xFFFFFF);
            }
        } else if (!open) {
            small(g, String.valueOf(Data.UNLOCK[i]), x + size / 2, y + size / 2 - 3, 0x6E6880);
        }
        if (i == 0 && open) {
            int w = (int) (size * data.getFloat("ult") / 100);
            g.fill(x, y + size - 2, x + w, y + size, 0xFFFFD76A);
        }
    }

    /** Картинка способности: assets/animerpg/textures/gui/abilities/<имя>.png */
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
