package com.animerpg;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Collection;
import java.util.Locale;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = AnimeRpg.ID)
public class ServerEvents {
    public static void use(ServerPlayer p, int slot) {
        if (p == null || slot < 0 || slot > 3 || !p.isAlive() || p.isSpectator() || Abilities.FROZEN.contains(p.getUUID())) return;
        CompoundTag data = Data.get(p);
        Data.Ability a = Data.inSlot(data, slot);
        if (!Data.unlocked(data, slot) || a == Data.Ability.NONE || a.type != Data.slotType(slot)) return;
        long now = p.level().getGameTime();

        if (a == Data.Ability.SLOW_AREA) {
            if (!closeArea(p) && now >= data.getLong("cd" + a.ordinal()) && spend(data, a.cost)) {
                Abilities.TASKS.add(new Abilities.SlowArea(p));
                Abilities.sound(p, SoundEvents.BEACON_ACTIVATE, 2, 0.5F);
            }
            Net.sync(p);
            return;
        }
        if (now < data.getLong("cd" + a.ordinal())) return;

        if (slot == 0) {
            // Тетрадь открывает своё окно на клиенте и приходит отдельным пакетом
            if (a == Data.Ability.DEATH_NOTE || data.getFloat("ult") < 100) return;
            if (now < data.getLong("cd" + a.ordinal())) return;
            data.putFloat("ult", 0);
            data.putLong("ultUntil", now + 320);
            if (a.cooldown > 0) data.putLong("cd" + a.ordinal(), now + 20L * a.cooldown);
            Abilities.ult(p, a);
        } else {
            Data.Ability cast = a;
            if (a == Data.Ability.COPY) {
                int i = data.getInt("copied");
                if (i <= 0) {
                    p.displayClientMessage(Component.literal("Пока нечего копировать"), true);
                    return;
                }
                cast = Data.Ability.values()[i];
            }
            if (data.getInt("aura") < cast.cost || !Abilities.normal(p, cast)) return;
            spend(data, cast.cost);
            data.putLong("cd" + a.ordinal(), now + 20L * Math.max(a.cooldown, cast.cooldown));
            // Соседи запоминают увиденную технику (для копирования)
            if (a != Data.Ability.COPY) {
                for (ServerPlayer other : p.serverLevel().players()) {
                    if (other != p && other.distanceTo(p) < 24) Data.get(other).putInt("copied", a.ordinal());
                }
            }
        }
        Net.sync(p);
    }

    private static boolean closeArea(ServerPlayer p) {
        Abilities.SlowArea open = Abilities.find(p, Abilities.SlowArea.class);
        if (open == null) return false;
        Abilities.TASKS.remove(open);
        open.end();
        return true;
    }

    private static boolean isSunny(ServerPlayer p) {
        return p.level().isDay() && p.level().canSeeSky(p.blockPosition()) && !p.level().isRaining();
    }

    private static boolean spend(CompoundTag data, int cost) {
        if (data.getInt("aura") < cost) return false;
        data.putInt("aura", data.getInt("aura") - cost);
        return true;
    }

    public static void write(ServerPlayer p, UUID target) {
        if (p == null || !p.isAlive() || Abilities.FROZEN.contains(p.getUUID())) return;
        CompoundTag data = Data.get(p);
        long now = p.level().getGameTime();
        String cd = "cd" + Data.Ability.DEATH_NOTE.ordinal();
        if (!Data.unlocked(data, 0) || Data.inSlot(data, 0) != Data.Ability.DEATH_NOTE
                || data.getFloat("ult") < 100 || now < data.getLong(cd)) return;
        if (!Abilities.write(p, target)) {
            p.displayClientMessage(Component.literal("Нужно сначала увидеть цель вблизи"), true);
            return;
        }
        data.putFloat("ult", 0);
        // Откат тетради начнётся не сейчас, а когда запись закончится (см. Abilities.Death.end)
        Net.sync(p);
    }

    /** ability = 0 убирает способность из ячейки. */
    public static void equip(ServerPlayer p, int slot, int ability) {
        if (p == null || slot < 0 || slot > 5 || ability < 0 || ability >= Data.Ability.values().length) return;
        CompoundTag data = Data.get(p);
        if (!Data.unlocked(data, slot)) return;
        // Менять способности можно только вне боя (10 секунд без урона)
        if (p.level().getGameTime() < data.getLong("combatUntil")) {
            p.displayClientMessage(Component.literal("Нельзя менять способности в бою"), true);
            return;
        }
        Data.Ability a = Data.Ability.values()[ability];
        if (a != Data.Ability.NONE) {
            if (a.type != Data.slotType(slot) || !Data.learned(data, a)) return;
            // Одна способность не может стоять в двух ячейках
            for (int i = 0; i < 6; i++) if (Data.inSlot(data, i) == a) data.putInt("slot" + i, 0);
        }
        closeArea(p);
        data.putInt("slot" + slot, ability);
        Net.sync(p);
    }

    @SubscribeEvent
    public static void clue(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getLevel().getBlockState(event.getPos()).is(Blocks.BOOKSHELF)) {
            Teachers.onClue(p, event.getPos());
        }
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) Abilities.serverTick();
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        Abilities.stopAll();
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p) || !p.isAlive()) return;
        if (p.tickCount % 10 != 0) return;
        CompoundTag data = Data.get(p);
        Progress.apply(p);
        Teachers.onTick(p);
        boolean genius = Data.passive(p, Data.Ability.GENIUS);
        data.putInt("aura", Math.min(Data.maxAura(data), data.getInt("aura") + (genius ? 2 : 1)));
        if (Data.passive(p, Data.Ability.REGEN) && p.tickCount % 40 == 0 && p.getHealth() < p.getMaxHealth() && spend(data, 2)) {
            p.heal(1.5F);
        }
        // Вампиризм: на солнце горишь; во время The World солнце не страшно
        if (Data.passive(p, Data.Ability.VAMPIRISM) && isSunny(p) && !Abilities.isWorldActive(p)) {
            p.setRemainingFireTicks(60);
        }
        // Для шейдера серого мира на клиенте
        data.putBoolean("inSlow", Abilities.isInSlow(p));
        if (Data.passive(p, Data.Ability.SPEED)) Abilities.effect(p, MobEffects.MOVEMENT_SPEED, 30, 2);

        LivingEntity seen = Abilities.look(p, 12);
        if (seen != null) {
            CompoundTag list = data.getCompound("seen");
            if (list.size() > 100) list = new CompoundTag();
            if (!list.getBoolean(seen.getUUID().toString())) Teachers.onSee(p, seen);
            list.putBoolean(seen.getUUID().toString(), true);
            data.put("seen", list);
            if (genius) {
                String weak = seen.getMobType() == MobType.UNDEAD ? "Небесная кара"
                        : seen.getMobType() == MobType.ARTHROPOD ? "Бич членистоногих"
                        : seen.getArmorValue() > 0 ? "магия (есть броня)" : "ближний бой";
                p.displayClientMessage(Component.literal("HP " + (int) seen.getHealth() + "/" + (int) seen.getMaxHealth()
                        + "  броня " + seen.getArmorValue() + "  слабость: " + weak), true);
                Abilities.effect(seen, MobEffects.GLOWING, 20, 0);
            }
        }
        Net.sync(p);
    }

    /** Остановка и замедление времени для мобов. */
    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || e instanceof Player || !e.isAlive()) return;
        if (Abilities.FROZEN.contains(e.getUUID())) {
            e.invulnerableTime = 0;
            event.setCanceled(true);
        } else if (Abilities.SLOWED.contains(e.getUUID()) && e.level().getGameTime() % 12 != 0) {
            // Враги в области действуют раз в 12 тиков: в 3 раза медленнее, чем раньше
            if (e.invulnerableTime > 0) e.invulnerableTime--;
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void frozenAttack(AttackEntityEvent event) {
        if (Abilities.FROZEN.contains(event.getEntity().getUUID())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void attack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && Abilities.find(p, Abilities.Shield.class) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && Data.passive(p, Data.Ability.VAMPIRISM)) {
            // Вампиризм: часть удара возвращается здоровьем сразу, во время The World вдвое сильнее
            float heal = event.getAmount() * (Abilities.isWorldActive(p) ? 1.5F : 0.75F);
            p.heal(heal);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer p && Data.passive(p, Data.Ability.GENIUS)) {
            event.setAmount(event.getAmount() * 1.15F);
        }
    }

    @SubscribeEvent
    public static void damage(LivingDamageEvent event) {
        long now = event.getEntity().level().getGameTime();
        if (event.getEntity() instanceof ServerPlayer hurt) {
            Data.get(hurt).putLong("combatUntil", now + 200);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer p && p != event.getEntity()) {
            // Удар по владельцу тетради отменяет запись
            for (Abilities.Task t : Abilities.TASKS) {
                if (t instanceof Abilities.Death d && d.target == p && d.owner == event.getEntity()) d.cancel();
            }
            CompoundTag data = Data.get(p);
            data.putLong("combatUntil", now + 200);
            if (Data.unlocked(data, 0) && now >= data.getLong("ultUntil")) {
                float gain = Math.min(event.getAmount(), event.getEntity().getHealth()) * 0.5F;
                // Тетрадь копится в 2,5 раза дольше остальных ульт
                if (Data.inSlot(data, 0) == Data.Ability.DEATH_NOTE) gain *= 0.4F;
                if (Data.passive(p, Data.Ability.GENIUS) && Abilities.find(p, Abilities.SlowArea.class) == null) gain *= 1.5F;
                data.putFloat("ult", Math.min(100F, data.getFloat("ult") + gain));
            }
        }
    }

    // Пока нет учителей, всё выдаётся командами
    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> learn = Commands.literal("learn")
                .then(Commands.literal("all").executes(c -> learn(c.getSource().getPlayerOrException(), -1)));
        for (Data.Ability a : Data.Ability.values()) {
            if (a == Data.Ability.NONE) continue;
            learn.then(Commands.literal(a.name().toLowerCase(Locale.ROOT))
                    .executes(c -> learn(c.getSource().getPlayerOrException(), 1 << a.ordinal())));
        }
        // /animerpg give <игрок> <способность|all>
        var targets = Commands.argument("targets", EntityArgument.players())
                .then(Commands.literal("all").executes(c -> give(EntityArgument.getPlayers(c, "targets"), -1)));
        for (Data.Ability a : Data.Ability.values()) {
            if (a == Data.Ability.NONE) continue;
            targets.then(Commands.literal(a.name().toLowerCase(Locale.ROOT))
                    .executes(c -> give(EntityArgument.getPlayers(c, "targets"), 1 << a.ordinal())));
        }
        event.getDispatcher().register(Commands.literal("animerpg")
                .requires(source -> source.hasPermission(2))
                .then(learn)
                .then(teacherCommand())
                .then(Commands.literal("give").then(targets))
                .then(Commands.literal("charge").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Data.get(p).putFloat("ult", 100);
                    Data.get(p).putInt("aura", Data.maxAura(Data.get(p)));
                    Net.sync(p);
                    return 1;
                }))
                .then(Commands.literal("level")
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, Data.MAX_LEVEL)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Data.get(p).putInt("level", IntegerArgumentType.getInteger(c, "n"));
                            Data.get(p).putInt("xp", 0);
                            // Если уровень понизили, очки раздаются заново
                            for (int i = 0; i < 4; i++) Data.get(p).putInt("stat" + i, 0);
                            Data.get(p).putBoolean("dash", false);
                            Data.get(p).putBoolean("djump", false);
                            Net.sync(p);
                            return 1;
                        }))));
    }

    /** /animerpg teacher <имя> — поставить учителя на своё место. */
    private static LiteralArgumentBuilder<CommandSourceStack> teacherCommand() {
        LiteralArgumentBuilder<CommandSourceStack> command = Commands.literal("teacher");
        for (Teachers.Info info : Teachers.ALL) {
            command.then(Commands.literal(info.id()).executes(c -> {
                ServerPlayer p = c.getSource().getPlayerOrException();
                Teacher npc = ModEntities.TEACHER.get().create(p.serverLevel());
                npc.setTeacher(info.id());
                npc.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot() + 180, 0);
                p.serverLevel().addFreshEntity(npc);
                return 1;
            }));
        }
        return command;
    }

    private static int give(Collection<ServerPlayer> players, int mask) {
        players.forEach(p -> learn(p, mask));
        return players.size();
    }

    private static int learn(ServerPlayer p, int mask) {
        CompoundTag data = Data.get(p);
        data.putInt("learned", data.getInt("learned") | mask);
        p.displayClientMessage(Component.literal("Способность выучена"), false);
        Net.sync(p);
        return 1;
    }
}
