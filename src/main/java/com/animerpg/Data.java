package com.animerpg;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Данные игрока. Сохраняются в мире и не пропадают после смерти. */
public class Data {
    // Ячейки: 0 — ультимейт, 1-3 — обычные, 4-5 — пассивные
    public static final int[] UNLOCK = {80, 1, 20, 60, 1, 40};
    public static final int MAX_AURA = 100;

    public static final int STAT_CAP = 25;
    public static final int MAX_LEVEL = 100;
    public static final int DASH_COST = 2, JUMP_COST = 3;

    /** Очки способностей: одно за каждый уровень (после первого). */
    public static int skillPoints(CompoundTag data) {
        int spent = (data.getBoolean("dash") ? DASH_COST : 0) + (data.getBoolean("djump") ? JUMP_COST : 0);
        return Math.max(0, data.getInt("level") - 1 - spent);
    }

    // Характеристики: 0 здоровье, 1 сила, 2 скорость, 3 аура
    public static int points(CompoundTag data) {
        int spent = 0;
        for (int i = 0; i < 4; i++) spent += data.getInt("stat" + i);
        return Math.max(0, data.getInt("level") - 1 - spent);
    }

    public static int xpNeed(int level) {
        return 20 + level * 5;
    }

    public static int maxAura(CompoundTag data) {
        return MAX_AURA + 5 * data.getInt("stat3");
    }

    public enum Type { ULT, NORMAL, PASSIVE }

    // Новые способности добавляются в конец. Числа: перезарядка (сек) и цена в Ауре
    public enum Ability {
        NONE("пусто", null, 0, 0),
        TELEPORT("Телепорт", Type.NORMAL, 5, 25),
        REGEN("Регенерация", Type.PASSIVE, 0, 0),
        SHIELD("Щит бесконечности", Type.NORMAL, 20, 35),
        SLASH("Разрезы", Type.NORMAL, 4, 20),
        PUNCH("Обычный удар", Type.NORMAL, 6, 20),
        BITE("Укус гуля", Type.NORMAL, 5, 10),
        SHARDS("Осколки укаку", Type.NORMAL, 8, 30),
        SLOW_AREA("Область замедления", Type.NORMAL, 60, 10),
        CLONES("Теневые клоны", Type.NORMAL, 20, 35),
        RASENGAN("Расенган", Type.NORMAL, 8, 30),
        COPY("Копирование", Type.NORMAL, 3, 0),
        SPEED("Скорость", Type.PASSIVE, 0, 0),
        GENIUS("Гений", Type.PASSIVE, 0, 0),
        VOID("Необъятная бездна", Type.ULT, 0, 0),
        SHRINE("Malevolent Shrine", Type.ULT, 0, 0),
        TIME_STOP("Остановка времени (Джотаро)", Type.ULT, 5, 0),
        SERIOUS_PUNCH("Серьёзный удар", Type.ULT, 0, 0),
        DEATH_NOTE("Тетрадь смерти", Type.ULT, 600, 0),
        SUSANOO("Сусаноо", Type.ULT, 0, 0),
        THE_WORLD("The World (ДИО)", Type.ULT, 0, 0),
        VAMPIRISM("Вампиризм (ДИО)", Type.PASSIVE, 0, 0);

        public final String title;
        public final Type type;
        public final int cooldown;
        public final int cost;

        Ability(String title, Type type, int cooldown, int cost) {
            this.title = title;
            this.type = type;
            this.cooldown = cooldown;
            this.cost = cost;
        }
    }

    public static Type slotType(int slot) {
        return slot == 0 ? Type.ULT : slot <= 3 ? Type.NORMAL : Type.PASSIVE;
    }

    public static CompoundTag get(Player player) {
        CompoundTag root = player.getPersistentData();
        CompoundTag saved = root.getCompound(Player.PERSISTED_NBT_TAG);
        root.put(Player.PERSISTED_NBT_TAG, saved);
        if (!saved.contains(AnimeRpg.ID)) {
            CompoundTag fresh = new CompoundTag();
            fresh.putInt("level", 1);
            fresh.putInt("aura", MAX_AURA);
            saved.put(AnimeRpg.ID, fresh);
        }
        return saved.getCompound(AnimeRpg.ID);
    }

    public static Ability inSlot(CompoundTag data, int slot) {
        int i = data.getInt("slot" + slot);
        return i >= 0 && i < Ability.values().length ? Ability.values()[i] : Ability.NONE;
    }

    public static boolean learned(CompoundTag data, Ability ability) {
        return (data.getInt("learned") & (1 << ability.ordinal())) != 0;
    }

    public static boolean unlocked(CompoundTag data, int slot) {
        return data.getInt("level") >= UNLOCK[slot];
    }

    public static boolean passive(Player player, Ability ability) {
        CompoundTag data = get(player);
        for (int i = 4; i <= 5; i++) if (unlocked(data, i) && inSlot(data, i) == ability) return true;
        return false;
    }
}
