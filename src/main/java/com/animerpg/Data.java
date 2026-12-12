package com.animerpg;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** Данные игрока. Сохраняются в мире и не пропадают после смерти. */
public class Data {
    // Ячейки: 0 — ультимейт, 1-3 — обычные, 4-5 — пассивные
    public static final int[] UNLOCK = {80, 1, 20, 60, 1, 40};
    public static final int MAX_AURA = 100;
    /** Стоимость улучшения ультимейта на один уровень в очках боссов. */
    public static final int UPGRADE_COST = 3;

    /** Уровень улучшения ультимейта: 0 — обычный, 1 — улучшенный. */
    public static int ultLevel(CompoundTag data, Ability a) {
        return data.getInt("uLv" + a.ordinal());
    }

    public static final int STAT_CAP = 50;
    /** Очки прокачки: 100 за уровни, до 50 за задания, боссов и награды. Всего не больше 150. */
    public static final int BONUS_CAP = 50;
    public static final int MAX_LEVEL = 100;
    public static final int DASH_COST = 2, JUMP_COST = 3;

    /**
     * Сколько процентов тратимого голода экономит пассивка.
     * Обычная (гуль) — 10%, необычные (Годжо, ДИО) — 15%, редкая (L) — 25%.
     */
    public static int passiveSave(Ability a) {
        return switch (a) {
            case GENIUS -> 25;
            case REGEN, VAMPIRISM, SPIRIT_PRESSURE, BLOOD_BOOST -> 15;
            case GOMU_BODY -> 25;
            default -> 10;
        };
    }

    /** Очки за уровни: по одному на каждый уровень, всего 100 на 100 уровне. */
    public static int levelPoints(CompoundTag data) {
        return Math.min(data.getInt("level"), MAX_LEVEL);
    }

    /** Бонусные очки за задания, боссов и награды, не больше BONUS_CAP. */
    public static int bonusPoints(CompoundTag data) {
        return Math.min(BONUS_CAP, data.getInt("bonus"));
    }

    /** Общий пул очков прокачки: уровни + бонусы минус всё, что уже потрачено на характеристики и навыки движения. */
    public static int points(CompoundTag data) {
        int spent = (data.getBoolean("dash") ? DASH_COST : 0) + (data.getBoolean("djump") ? JUMP_COST : 0);
        for (int i = 0; i < 4; i++) spent += data.getInt("stat" + i);
        return Math.max(0, levelPoints(data) + bonusPoints(data) - spent);
    }

    /** Очки, которыми можно тратить на навыки движения: тот же общий пул. */
    public static int skillPoints(CompoundTag data) {
        return points(data);
    }

    // Характеристики: 0 здоровье, 1 сила, 2 скорость, 3 аура

    public static int xpNeed(int level) {
        return 20 + level * 5;
    }

    public static int maxAura(CompoundTag data) {
        return MAX_AURA + 6 * data.getInt("stat3");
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
        TIME_STOP("Остановка времени (Джотаро)", Type.ULT, 2, 0),
        SERIOUS_PUNCH("Серьёзный удар", Type.ULT, 760, 0),
        DEATH_NOTE("Тетрадь смерти", Type.ULT, 600, 0),
        SUSANOO("Сусаноо", Type.ULT, 0, 0),
        THE_WORLD("The World (ДИО)", Type.ULT, 0, 0),
        VAMPIRISM("Вампиризм (ДИО)", Type.PASSIVE, 0, 0),
        GETSUGA("Гэцуга Тэнсё", Type.NORMAL, 6, 25),
        SPIRIT_PRESSURE("Духовное давление", Type.PASSIVE, 0, 0),
        BANKAI("Банкай", Type.ULT, 0, 0),
        PLASTIC_BODY("Пластичное тело", Type.NORMAL, 5, 20),
        MUTABILITY("Изменчивость", Type.PASSIVE, 0, 0),
        FACELESS_CITY("Безликий город", Type.ULT, 0, 0),
        RUBBER_FIST("Резиновый кулак", Type.NORMAL, 5, 20),
        GOMU_BODY("Резиновое тело", Type.PASSIVE, 0, 0),
        GEAR5("Гир 5", Type.ULT, 0, 0),
        ONE_FOR_ALL("Один за всех", Type.NORMAL, 6, 25),
        QUIRK("Квирк", Type.PASSIVE, 0, 0),
        FULL_POWER("Полная мощность", Type.ULT, 0, 0),
        BLOOD("Кровь Дьяволо", Type.NORMAL, 20, 0),
        BLOOD_BOOST("Жажда крови", Type.PASSIVE, 0, 0),
        CUT_TIME("Вырезание времени", Type.ULT, 0, 0);

        public final String title;
        public final Type type;
        public final int cooldown;
        public final int cost;

        /** Что делает способность — показывается в меню и подсказке. */
        public String description() {
            return switch (this) {
                case TELEPORT -> "Мгновенно переносит тебя на несколько блоков вперёд по взгляду, сквозь нет стен.";
                case REGEN -> "Пассивно лечит тебя по полсердца каждые 2 секунды, тратя Ауру.";
                case SHIELD -> "Останавливает снаряды рядом и отталкивает врагов, которые подходят вплотную. 5 секунд.";
                case SLASH -> "Серия разрезов перед тобой: бьёт всех врагов на линии. Сильный урон по группе.";
                case PUNCH -> "Один мощный удар по цели в прицеле, с отбрасыванием.";
                case BITE -> "Укус цели в прицеле: сильный урон и лечение тебя на 5 сердец.";
                case SHARDS -> "Очередь осколков укаку по цели в прицеле, 3 секунды.";
                case SLOW_AREA -> "Открывает область, где всё замедлено. Враги и снаряды в ней почти стоят. Повторное нажатие закрывает.";
                case CLONES -> "Теневые клоны бьют ближайших врагов раз в секунду, 8 секунд.";
                case RASENGAN -> "Бросок вперёд с шаром чакры: взрыв наносит урон и отбрасывает врагов.";
                case COPY -> "Повторяет последнюю способность, которую применил рядом стоящий игрок.";
                case SPEED -> "Постоянная скорость передвижения, как у гуля.";
                case GENIUS -> "Ускоряет накопление Ауры и ульты, показывает слабости врага, +20% урона.";
                case VOID -> "Ульта: купол, который замораживает врагов и наносит им урон. 8 секунд.";
                case SHRINE -> "Ульта: огненная территория, которая жжёт всех врагов рядом. 8 секунд.";
                case TIME_STOP -> "Ульта: останавливает всех в радиусе и снаряды на 5 секунд. Откат 5 секунд.";
                case SERIOUS_PUNCH -> "Ульта: удар по всей линии перед тобой с огромным уроном.";
                case DEATH_NOTE -> "Ульта: записать имя увиденного вблизи врага. Через 40 секунд — смерть или потеря половины здоровья.";
                case SUSANOO -> "Ульта: гигантский дух, который бьёт всех рядом и защищает тебя. 15 секунд.";
                case THE_WORLD -> "Ульта: останавливает время на 9 секунд, пока все заморожены.";
                case VAMPIRISM -> "Пассивка: часть урона возвращается тебе лечением, но на солнце ты горишь. Во время The World лечит вдвое сильнее.";
                case GETSUGA -> "Волна силы перед тобой на 20 блоков: бьёт всех на пути. Под Банкаем урон втрое.";
                case SPIRIT_PRESSURE -> "Пассивка: +10% урона, пока твоё здоровье выше половины.";
                case BANKAI -> "Ульта: на 15 секунд даёт скорость и усиливает Гэцугу втрое.";
                case PLASTIC_BODY -> "Рывок вперёд: отбрасывает всех на пути.";
                case MUTABILITY -> "Пассивка: после каждого твоего удара восстанавливает 2 Ауры.";
                case FACELESS_CITY -> "Ульта: на 10 секунд враги рядом теряют тебя из виду и получают на 30% больше урона.";
                case RUBBER_FIST -> "Удар на длину руки (до 8 блоков) с сильным отбрасыванием.";
                case GOMU_BODY -> "Пассивка: на 15% меньше урона от ударов (не от снарядов).";
                case GEAR5 -> "Ульта: 12 секунд скорость и быстрые атаки, в начале ты на 3 секунды невидим.";
                case ONE_FOR_ALL -> "Мощный удар по цели в прицеле (до 5 блоков), но отдача отбрасывает и тебя.";
                case QUIRK -> "Пассивка: после обычной способности на 3 секунды получаешь скорость.";
                case FULL_POWER -> "Ульта: огромный удар по цели в прицеле и отбрасывание всех рядом.";
                case BLOOD -> "Тратит 1 сердце и выпускает кровь по прямой. Попадание: 4 урона, замедление и на 3,8 сек красный экран и плохое зрение у цели. Откат 20 сек.";
                case BLOOD_BOOST -> "Пассивка: кровь сильнее. 6 урона, больше замедления и дольше плохое зрение у цели.";
                case CUT_TIME -> "Ульта: держи Z. Ты невидим и неуязвим, но сам не можешь бить, ломать блоки и применять способности. Отмечены места всех рядом. Отпустишь Z — все резко вернутся на свои места.";
                case NONE -> "Пустая ячейка.";
            };
        }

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
