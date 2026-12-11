package com.animerpg;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/** Опыт, уровни и характеристики персонажа. */
@Mod.EventBusSubscriber(modid = AnimeRpg.ID)
public class Progress {
    private static final UUID HEALTH = UUID.fromString("6c1f0a52-8f0e-4d55-9f55-1a2b3c4d5e01");
    private static final UUID SPEED = UUID.fromString("6c1f0a52-8f0e-4d55-9f55-1a2b3c4d5e02");

    public static void upgrade(ServerPlayer p, int stat) {
        if (p == null || stat < 0 || stat > 3) return;
        CompoundTag data = Data.get(p);
        if (Data.points(data) <= 0 || data.getInt("stat" + stat) >= Data.STAT_CAP) return;
        data.putInt("stat" + stat, data.getInt("stat" + stat) + 1);
        apply(p);
        Net.sync(p);
    }

    public static void buy(ServerPlayer p, int skill) {
        if (p == null || skill < 0 || skill > 1) return;
        CompoundTag data = Data.get(p);
        String key = skill == 0 ? "dash" : "djump";
        if (data.getBoolean(key) || Data.skillPoints(data) < (skill == 0 ? Data.DASH_COST : Data.JUMP_COST)) return;
        data.putBoolean(key, true);
        Net.sync(p);
    }

    /** Два рывка подряд, потом откат 2 секунды. */
    public static void dash(ServerPlayer p) {
        if (p == null || !p.isAlive() || p.isSpectator() || p.isPassenger() || Abilities.FROZEN.contains(p.getUUID())) return;
        CompoundTag data = Data.get(p);
        long now = p.level().getGameTime();
        if (!data.getBoolean("dash") || now < data.getLong("dashReady") || Abilities.find(p, Abilities.Dash.class) != null) return;
        Vec3 direction = new Vec3(p.getLookAngle().x, 0, p.getLookAngle().z);
        if (direction.lengthSqr() < 1.0E-4) return;
        int used = now - data.getLong("dashLast") > 30 ? 1 : data.getInt("dashUsed") + 1;
        if (used >= 2) {
            used = 0;
            data.putLong("dashReady", now + 40);
        }
        data.putInt("dashUsed", used);
        data.putLong("dashLast", now);
        Abilities.TASKS.add(new Abilities.Dash(p, direction.normalize()));
        Abilities.sound(p, SoundEvents.ENDER_DRAGON_FLAP, 0.35F, 1.9F);
    }

    public static void doubleJump(ServerPlayer p) {
        if (p == null || !Data.get(p).getBoolean("djump")) return;
        p.fallDistance = 0;
        Abilities.particles(p.serverLevel(), ParticleTypes.CLOUD, p.position(), 8, 0.3, 0.02);
    }

    static void apply(ServerPlayer p) {
        CompoundTag data = Data.get(p);
        set(p, Attributes.MAX_HEALTH, HEALTH, 2.0 * data.getInt("stat0"), AttributeModifier.Operation.ADDITION);
        set(p, Attributes.MOVEMENT_SPEED, SPEED, 0.02 * data.getInt("stat2"), AttributeModifier.Operation.MULTIPLY_BASE);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    private static void set(ServerPlayer p, Attribute attribute, UUID id, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = p.getAttribute(attribute);
        if (instance == null) return;
        AttributeModifier old = instance.getModifier(id);
        if (old != null && old.getAmount() == amount) return;
        instance.removeModifier(id);
        if (amount != 0) instance.addPermanentModifier(new AttributeModifier(id, "animerpg", amount, op));
    }

    @SubscribeEvent
    public static void strength(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p) {
            event.setAmount(event.getAmount() * (1 + 0.03F * Data.get(p).getInt("stat1")));
        }
    }

    @SubscribeEvent
    public static void kill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || event.getEntity() instanceof Player) return;
        Teachers.onKill(p, event.getEntity());
        CompoundTag data = Data.get(p);
        int level = data.getInt("level");
        if (level >= Data.MAX_LEVEL) return;
        // Чем крепче моб, тем больше опыта
        int xp = data.getInt("xp") + Math.max(1, (int) (event.getEntity().getMaxHealth() / 2));
        while (level < Data.MAX_LEVEL && xp >= Data.xpNeed(level)) {
            xp -= Data.xpNeed(level);
            level++;
            p.displayClientMessage(Component.literal("Новый уровень: " + level + "! Открой меню (B)"), false);
            p.playNotifySound(SoundEvents.PLAYER_LEVELUP, p.getSoundSource(), 1, 1);
        }
        data.putInt("level", level);
        data.putInt("xp", xp);
        Net.sync(p);
    }
}
