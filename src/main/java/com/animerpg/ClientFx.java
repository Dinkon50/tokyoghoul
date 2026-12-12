package com.animerpg;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Кинематографичные эффекты ультимейтов. */
@Mod.EventBusSubscriber(modid = AnimeRpg.ID, value = Dist.CLIENT)
public class ClientFx {
    private static class Live {
        final Net.Fx fx;
        int age;

        Live(Net.Fx fx) { this.fx = fx; }
    }

    private static final List<Live> LIVE = new ArrayList<>();
    private static final String[] TITLES = {"НЕОБЪЯТНАЯ БЕЗДНА", "MALEVOLENT SHRINE", "ВРЕМЯ, ОСТАНОВИСЬ", "СЕРЬЁЗНЫЙ УДАР", "СУСАНОО", "ИМЯ ЗАПИСАНО"};
    private static final int[] COLORS = {0x6FB7FF, 0xFF2A2A, 0xFFD76A, 0xFFF2C0, 0xB45CFF, 0xDDDDDD};

    private static int tintTicks;

    /** Красный экран на заданное число тиков. */
    public static void tint(int ticks) {
        tintTicks = ticks;
    }

    public static void add(Net.Fx fx) {
        LIVE.add(new Live(fx));
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) LIVE.clear();
        if (tintTicks > 0) tintTicks--;
        LIVE.removeIf(l -> ++l.age >= l.fx.ticks());
    }

    /** При остановке времени мобы замирают и на экране. */
    @SubscribeEvent
    public static void freeze(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (!e.level().isClientSide || e instanceof Player || !e.isAlive()) return;
        for (Live l : LIVE) {
            if (l.fx.type() == Net.TIME && e.position().distanceTo(l.fx.pos()) < l.fx.radius()) event.setCanceled(true);
        }
    }

    private static boolean near(Live l) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.position().distanceTo(l.fx.pos()) < Math.max(32, l.fx.radius());
    }

    @SubscribeEvent
    public static void camera(ViewportEvent.ComputeCameraAngles event) {
        float s = 0;
        for (Live l : LIVE) {
            if (!near(l)) continue;
            int type = l.fx.type();
            if (type == Net.PUNCH && l.age >= 30) s = Math.max(s, 4F * (1 - (l.age - 30) / 40F));
            else if (type == Net.SHRINE) s = Math.max(s, 0.5F);
            else if ((type == Net.VOID || type == Net.TIME || type == Net.SUSANOO) && l.age < 15) s = Math.max(s, 2F * (1 - l.age / 15F));
        }
        if (s <= 0) return;
        double t = System.currentTimeMillis() / 18.0;
        event.setRoll(event.getRoll() + (float) Math.sin(t * 1.3) * s);
        event.setPitch(event.getPitch() + (float) Math.cos(t * 1.7) * s * 0.6F);
    }

    /** Обычный угол обзора, запомненный вне области замедления. */
    private static float normalFov = -1;

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov event) {
        // В области замедления Л угол обзора не меняется: иначе замедление выглядит как приближение камеры
        if (Net.client.getBoolean("inSlow")) {
            if (normalFov > 0) event.setFOV(normalFov);
        } else {
            normalFov = (float) event.getFOV();
        }
        for (Live l : LIVE) {
            if (!near(l)) continue;
            if (l.fx.type() == Net.PUNCH && l.age < 30) event.setFOV(event.getFOV() * (1 - 0.3 * l.age / 30));
            if (l.fx.type() == Net.TIME && l.age < 20) event.setFOV(event.getFOV() * (1 + 0.35 * Math.sin(Math.PI * l.age / 20)));
        }
    }

    /** Экран: вспышка, оттенок, чёрные полосы как в кино и крупное название. */
    public static void overlay(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        if (tintTicks > 0) g.fill(0, 0, w, h, 0xD0B00010);
        for (Live l : LIVE) {
            int type = l.fx.type();
            if (type == Net.SLASH || !near(l)) continue;
            if (type == Net.TIME) g.fill(0, 0, w, h, 0x66707078);
            if (type == Net.VOID) g.fill(0, 0, w, h, 0x28101A50);
            if (type == Net.SHRINE) g.fill(0, 0, w, h, 0x30600000);
            int since = l.age - (type == Net.PUNCH ? 30 : 0);
            if (type != Net.NOTE && since >= 0 && since < 10) g.fill(0, 0, w, h, ((220 - since * 22) << 24) | 0xFFFFFF);
            if (l.age >= 50) continue;
            int bar = (int) (h * 0.11 * Math.max(0, Math.min(1, Math.min(l.age, 50 - l.age) / 8.0)));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
            if (l.age > 4) {
                float scale = 2.2F + Math.max(0, 12 - l.age) * 0.15F;
                g.pose().pushPose();
                g.pose().translate(w / 2F, h * 0.24F, 0);
                g.pose().scale(scale, scale, 1);
                g.drawCenteredString(mc.font, TITLES[type], 0, 0, COLORS[type]);
                g.pose().popPose();
            }
        }
    }

    // ---------- 3D ----------

    private static BufferBuilder buf;
    private static Matrix4f mat;

    private static void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float alpha) {
        int al = (int) (255 * Math.max(0, Math.min(1, alpha)));
        for (Vec3 v : new Vec3[]{a, b, c, d}) {
            buf.vertex(mat, (float) v.x, (float) v.y, (float) v.z).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, al).endVertex();
        }
    }

    private static Vec3 sphere(Vec3 c, double r, double lat, double lon) {
        return c.add(r * Math.cos(lat) * Math.cos(lon), r * Math.sin(lat), r * Math.cos(lat) * Math.sin(lon));
    }

    private static void ball(Vec3 c, double r, int rgb, float alpha) {
        int n = 24;
        for (int i = 0; i < n / 2; i++) {
            double a = -Math.PI / 2 + Math.PI * i / (n / 2.0), b = a + Math.PI / (n / 2.0);
            for (int j = 0; j < n; j++) {
                double p = 2 * Math.PI * j / n, q = p + 2 * Math.PI / n;
                quad(sphere(c, r, a, p), sphere(c, r, a, q), sphere(c, r, b, q), sphere(c, r, b, p), rgb, alpha);
            }
        }
    }

    /** Кольцо в плоскости, заданной осями u и v. */
    private static void ring(Vec3 c, Vec3 u, Vec3 v, double r, double width, int rgb, float alpha) {
        for (int i = 0; i < 48; i++) {
            double a = Math.PI * i / 24, b = Math.PI * (i + 1) / 24;
            Vec3 d = u.scale(Math.cos(a)).add(v.scale(Math.sin(a))), e = u.scale(Math.cos(b)).add(v.scale(Math.sin(b)));
            quad(c.add(d.scale(r)), c.add(e.scale(r)), c.add(e.scale(r + width)), c.add(d.scale(r + width)), rgb, alpha);
        }
    }

    private static void blade(Vec3 from, Vec3 to, Vec3 side, int rgb, float alpha) {
        Vec3 mid = from.add(to).scale(0.5);
        quad(from, mid.add(side), to, mid.subtract(side), rgb, alpha);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || LIVE.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        mat = pose.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        buf = Tesselator.getInstance().getBuilder();

        // Сначала тёмные купола (обычное смешивание), потом свечение
        RenderSystem.defaultBlendFunc();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Live l : LIVE) {
            if (l.fx.type() == Net.VOID) {
                ball(l.fx.pos(), l.fx.radius() * Math.min(1, (l.age + event.getPartialTick()) / 15.0), 0x03020C, 0.88F);
            }
        }
        Tesselator.getInstance().end();

        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Vec3 x = new Vec3(1, 0, 0), y = new Vec3(0, 1, 0), z = new Vec3(0, 0, 1);
        for (Live l : LIVE) {
            double t = l.age + event.getPartialTick();
            double r = l.fx.radius();
            Vec3 c = l.fx.pos();
            float fade = (float) Math.max(0, Math.min(1, (l.fx.ticks() - t) / 15.0));
            Random random = new Random(l.fx.caster() * 31L + l.age / 2);
            switch (l.fx.type()) {
                case Net.VOID -> {
                    double grow = r * Math.min(1, t / 15.0);
                    Random stars = new Random(7);
                    for (int i = 0; i < 450; i++) {
                        double lat = Math.asin(stars.nextDouble() * 2 - 1), lon = stars.nextDouble() * 6.283 + t * 0.006;
                        Vec3 s = sphere(c, grow * 0.97, lat, lon);
                        double size = 0.03 + stars.nextDouble() * 0.09;
                        blade(s.add(0, -size, 0), s.add(0, size, 0), new Vec3(size, 0, 0), i % 5 == 0 ? 0xC79BFF : 0xBFE4FF, fade);
                    }
                    Vec3 core = c.add(0, r * 0.55, 0);
                    ball(core, 0.8 + Math.sin(t * 0.2) * 0.15, 0xFFFFFF, 0.7F * fade);
                    for (int i = 0; i < 5; i++) {
                        double a = t * 0.03 * (i + 1);
                        ring(core, new Vec3(Math.cos(a), 0, Math.sin(a)), y, 1.6 + i * 0.7, 0.12, 0x5FA8FF, 0.5F * fade);
                    }
                    ring(c.add(0, 0.1, 0), x, z, Math.max(0, grow - 0.5), 0.5, 0x7FC8FF, 0.8F * fade);
                }
                case Net.SHRINE -> {
                    ring(c.add(0, 0.08, 0), x, z, r * Math.min(1, t / 12), 0.6, 0xFF1818, 0.9F * fade);
                    ring(c.add(0, 0.09, 0), x, z, (t % 20) / 20 * r, 0.25, 0xFF5030, 0.6F * fade);
                    ball(c, r * Math.min(1, t / 12), 0x400000, 0.12F * fade);
                    for (int i = 0; i < 45; i++) {
                        Vec3 m = c.add((random.nextDouble() - 0.5) * r * 1.5, random.nextDouble() * 6, (random.nextDouble() - 0.5) * r * 1.5);
                        Vec3 d = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5).normalize();
                        Vec3 half = d.scale(1 + random.nextDouble() * 3);
                        blade(m.subtract(half), m.add(half), d.cross(y).normalize().scale(0.07), i % 3 == 0 ? 0xFFFFFF : 0xFF2020, 0.9F * fade);
                    }
                }
                case Net.TIME -> {
                    if (t < 30) {
                        ball(c, r * t / 30, 0xFFE9A0, 0.25F * (float) (1 - t / 30));
                        ring(c.add(0, 1, 0), x, z, r * t / 30, 1.5, 0xFFFFFF, (float) (1 - t / 30));
                    }
                    // Огромный золотой циферблат под ногами
                    ring(c.add(0, 0.07, 0), x, z, 6, 0.2, 0xFFD76A, 0.8F * fade);
                    ring(c.add(0, 0.07, 0), x, z, 4.8, 0.08, 0xFFD76A, 0.6F * fade);
                    for (int i = 0; i < 12; i++) {
                        double a = i * Math.PI / 6;
                        Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
                        blade(c.add(d.scale(4.9)).add(0, 0.07, 0), c.add(d.scale(5.9)).add(0, 0.07, 0), d.cross(y).scale(0.12), 0xFFE9A0, fade);
                    }
                    double a = Math.min(t, 12) * 0.5;
                    blade(c.add(0, 0.1, 0), c.add(Math.cos(a) * 4.5, 0.1, Math.sin(a) * 4.5), new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.25), 0xFFFFFF, fade);
                }
                case Net.PUNCH -> {
                    Vec3 d = l.fx.dir();
                    Vec3 u = d.cross(y).lengthSqr() < 0.01 ? x : d.cross(y).normalize();
                    Vec3 v = d.cross(u).normalize();
                    if (t < 30) { // сходящиеся кольца во время замаха
                        for (int i = 0; i < 3; i++) {
                            double k = 1 - ((t / 10 + i / 3.0) % 1);
                            ring(c.add(d.scale(2)), u, v, k * 2.5, 0.08, 0xFFF2C0, (float) (1 - k));
                        }
                    } else {
                        float f = (float) Math.max(0, 1 - (t - 30) / 40);
                        double len = Math.min(r, (t - 30) * 6);
                        for (int i = 1; i <= 8; i++) {
                            double at = len * i / 8;
                            ring(c.add(d.scale(at)), u, v, 0.8 + at * 0.25 + (t - 30) * 0.15, 0.6, 0xFFFFFF, f * 0.7F);
                        }
                        for (int i = 0; i < 60; i++) {
                            Vec3 spread = u.scale(random.nextGaussian()).add(v.scale(random.nextGaussian())).scale(3);
                            blade(c.add(d.scale(2)), c.add(d.scale(len)).add(spread), u.scale(0.1), i % 2 == 0 ? 0xFFFFFF : 0xFFC860, f * 0.6F);
                        }
                    }
                }
                case Net.SUSANOO -> {
                    // Призрачный купол из энергии и вращающийся клинок
                    Entity owner = mc.level.getEntity(l.fx.caster());
                    if (owner == null) break;
                    Vec3 o = owner.getPosition(event.getPartialTick());
                    ball(o.add(0, 1.5, 0), 2.8, 0x6A1FC0, 0.16F * fade);
                    for (int i = 0; i < 4; i++) {
                        double a = t * 0.05 + i * Math.PI / 4;
                        ring(o.add(0, 1.5, 0), new Vec3(Math.cos(a), 0, Math.sin(a)), y, 2.85, 0.1, 0xC080FF, 0.7F * fade);
                    }
                    ring(o.add(0, 0.1, 0), x, z, 3, 0.4, 0x9B40FF, 0.8F * fade);
                    double swing = (t % 30) / 30;
                    double a = swing * swing * Math.PI * 4;
                    Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
                    blade(o.add(d.scale(2)).add(0, 2, 0), o.add(d.scale(r)).add(0, 1.2, 0), new Vec3(0, 0.55, 0), 0xD6A6FF, 0.9F * fade);
                    for (int i = 1; i <= 8; i++) {
                        Vec3 trail = new Vec3(Math.cos(a - i * 0.15), 0, Math.sin(a - i * 0.15));
                        blade(o.add(trail.scale(3)).add(0, 1.6, 0), o.add(trail.scale(r)).add(0, 1.2, 0), new Vec3(0, 0.4, 0), 0x8A2BE2, (0.5F - i * 0.055F) * fade);
                    }
                }
                case Net.SLASH -> {
                    Vec3 d = l.fx.dir();
                    Vec3 u = d.cross(y).normalize();
                    for (int i = 0; i < 4; i++) {
                        Vec3 m = c.add(d.scale((i - 1.5) * 2));
                        Vec3 half = u.scale(1.5).add(0, i % 2 == 0 ? 1 : -1, 0);
                        blade(m.subtract(half), m.add(half), d.scale(0.12), 0xFF4040, fade);
                    }
                }
                default -> {}
            }
        }
        Tesselator.getInstance().end();

        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        pose.popPose();
    }
}
