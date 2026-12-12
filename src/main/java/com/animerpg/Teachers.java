package com.animerpg;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static com.animerpg.Data.Ability.*;

/** Учителя: кто чему учит и какие поручения нужно выполнить. */
public class Teachers {
    /** Тип задания. */
    public enum Kind {
        KILL,       // победить N врагов
        KILL_TYPE,  // победить N существ определённого типа
        SEE,        // рассмотреть вблизи N разных существ (видит, но не бьёт)
        CLUES,      // найти N улик: кликнуть N разных книжных полок
        DISTANCE    // пройти N блоков пешком
    }

    /** Урок: способность, нужный уровень, тип задания, цель, тип моба (если нужен) и текст задания. */
    public record Lesson(Data.Ability ability, int level, Kind kind, int target, String mob, String task) {}

    public record Info(String id, String name, boolean slim, String greeting, List<Lesson> lessons) {}

    private static Lesson kill(Data.Ability a, int level, int n, String task) { return new Lesson(a, level, Kind.KILL, n, "", task); }
    private static Lesson type(Data.Ability a, int level, int n, String mob, String task) { return new Lesson(a, level, Kind.KILL_TYPE, n, mob, task); }
    private static Lesson see(Data.Ability a, int level, int n, String task) { return new Lesson(a, level, Kind.SEE, n, "", task); }
    private static Lesson clues(Data.Ability a, int level, int n, String task) { return new Lesson(a, level, Kind.CLUES, n, "", task); }
    private static Lesson walk(Data.Ability a, int level, int n, String task) { return new Lesson(a, level, Kind.DISTANCE, n, "", task); }

    public static final List<Info> ALL = build(List.of(
            new Info("gojo", "Годжо Сатору", false, "Я сильнейший. Но ради тебя могу показать пару приёмов.", List.of(
                    type(TELEPORT, 1, 5, "skeleton", "Победи 5 скелетов. Они должны понять, что ты их обходишь, а не бегаешь от них."),
                    walk(SHIELD, 10, 300, "Пройди 300 блоков без остановки. Бесконечность держит дистанцию, и ты тоже должен."),
                    kill(REGEN, 15, 15, "Победи 15 врагов. Твоя регенерация должна вытягивать тебя из любого боя."),
                    kill(VOID, 60, 100, "Победи 100 врагов. Необъятная бездна не для новичков."))),
            new Info("sukuna", "Рёмен Сукуна", false, "Докажи, что ты не мусор. Тогда я тебя чему-нибудь научу.", List.of(
                    see(SLASH, 10, 10, "Рассмотри вблизи 10 разных врагов. Тот, кто режет, должен видеть, что режет."),
                    kill(SHRINE, 60, 100, "Победи 100 врагов. Моё святилище открывается только перед тем, кто выдержит кровь."))),
            new Info("saitama", "Сайтама", false, "Тренировка простая: каждый день десять отжиманий, приседаний и пробежка.", List.of(
                    kill(PUNCH, 1, 5, "Пять врагов. Одним ударом каждый, если получится."),
                    walk(SERIOUS_PUNCH, 60, 2000, "Пробеги 2000 блоков. Без пробежки мощного удара не будет."))),
            new Info("jotaro", "Джотаро Кудзё", false, "Хмф. Времени у меня немного.", List.of(
                    type(TIME_STOP, 60, 20, "creeper", "Победи 20 криперов. Остановка времени — это точность, а не скорость."))),
            new Info("dio", "ДИО", false, "Ты хочешь силы? Тогда служи мне.", List.of(
                    type(VAMPIRISM, 20, 20, "zombie", "Напейся: победи 20 зомби. Кровь — единственное, что меня поддерживает."),
                    kill(THE_WORLD, 70, 120, "Победи 120 врагов. Пора привыкнуть, что ты не человек."))),
            new Info("kakashi", "Какаши Хатаке", false, "Тот, кто нарушает правила, — мусор. Но тот, кто бросает друга, ещё хуже.", List.of(
                    see(COPY, 20, 30, "Изучай чужие техники: рассмотри вблизи 30 врагов. Копируют тот, кто смотрит внимательно."))),
            new Info("itachi", "Итачи Учиха", false, "Сила ничего не стоит без цели.", List.of(
                    type(SUSANOO, 60, 30, "wither_skeleton", "Победи 30 иссушителей. Сусаноо нужен тому, кто видит больше, чем другие."))),
            new Info("kira", "Лайт Ягами", false, "Я создам новый мир. Помоги мне.", List.of(
                    see(DEATH_NOTE, 80, 50, "Рассмотри вблизи 50 разных существ. Тетрадь работает только с тем, чьё лицо ты знаешь."))),
            new Info("l", "L", false, "Интересно. Ты не такой, как другие.", List.of(
                    clues(GENIUS, 40, 6, "Найди шесть улик: кликни по шести разным книжным полкам. Редкая пассивка, и каждая улика что-то скрывает."),
                    kill(SLOW_AREA, 30, 40, "Победи 40 врагов. Сначала докажи, что твоя логика работает в бою."))),
            new Info("naruto", "Наруто Узумаки", false, "Я не сдамся, и ты тоже не сдавайся!", List.of(
                    kill(CLONES, 10, 20, "Победи 20 врагов. Один клон — это хорошо, двадцать побед — лучше."),
                    walk(RASENGAN, 20, 500, "Пройди 500 блоков. Настоящий расенган появляется после долгих тренировок."))),
            new Info("kaneki", "Кен Канеки", false, "Если хочешь выжить, придётся стать сильнее.", List.of(
                    type(BITE, 1, 5, "zombie", "Охотись: победи 5 зомби. Голод — лучший учитель."),
                    walk(SPEED, 5, 300, "Беги 300 блоков. Скорость гуля нужна, чтобы успевать между людьми и охотой."))),
            new Info("touka", "Тоука Киришима", false, "Не расслабляйся. Я научу тебя, но потом не жалуйся.", List.of(
                    kill(SHARDS, 10, 20, "Победи 20 врагов. Осколки укаку летят туда, где тебе страшно.")))));

    /** Добавляет учителей четырёх новых персонажей к базовому списку. */
    private static List<Info> build(List<Info> base) {
        List<Info> all = new java.util.ArrayList<>(base);
        all.add(new Info("ichigo", "Ичиго Куросаки", false, "Я не отступлю. Покажу, как бить воздухом.", List.of(
                kill(GETSUGA, 5, 15, "Победи 15 врагов. Гэцуга рождается из злости, а не из силы."),
                kill(SPIRIT_PRESSURE, 20, 30, "Победи 30 врагов. Духовное давление приходит, когда ты не сдаёшься."),
                kill(BANKAI, 70, 120, "Победи 120 врагов. Банкай требует полной отдачи."))));
        all.add(new Info("mahito", "Махито", false, "Тело не главное. Присмотрись к себе.", List.of(
                walk(PLASTIC_BODY, 1, 150, "Пройди 150 блоков. Тело должно привыкнуть к движению."),
                kill(MUTABILITY, 10, 10, "Победи 10 врагов. Изменчивость питается ударами."),
                kill(FACELESS_CITY, 60, 100, "Победи 100 врагов. Город без лиц появляется у тех, кто видел многих."))));
        all.add(new Info("luffy", "Луффи", false, "Я стану королём пиратов! А ты тренируйся!", List.of(
                kill(RUBBER_FIST, 1, 5, "Победи 5 врагов. Кулак растягивается, когда ты не боишься."),
                walk(GOMU_BODY, 40, 1500, "Пройди 1500 блоков. Резиновое тело не получается с первого раза."),
                kill(GEAR5, 70, 120, "Победи 120 врагов. Пятый гир — предел, до которого надо дожить."))));
        all.add(new Info("midoriya", "Мидория Измуку", false, "Я смогу! Главное не сдаваться!", List.of(
                walk(QUIRK, 5, 200, "Пройди 200 блоков. Квирк растёт вместе с тобой."),
                kill(ONE_FOR_ALL, 10, 15, "Победи 15 врагов. Один за всех требует тренировки тела."),
                kill(FULL_POWER, 70, 120, "Победи 120 врагов. Полная мощность — не для каждого."))));
        all.add(new Info("diavolo", "Дьяволо", false, "Время — лишь иллюзия. Я покажу тебе, как её вырезать.", List.of(
                kill(BLOOD, 15, 20, "Победи 20 врагов. Кровь — для тех, кто не боится потерять сердце."),
                kill(BLOOD_BOOST, 40, 40, "Победи 40 врагов. Жажда крови растёт вместе с опытом."),
                kill(CUT_TIME, 80, 150, "Победи 150 врагов. Вырезание времени требует хладнокровия."))));
        return List.copyOf(all);
    }

    public static Info byId(String id) {
        for (Info i : ALL) if (i.id().equals(id)) return i;
        return ALL.get(0);
    }

    private static void say(ServerPlayer p, Info teacher, String text) {
        p.sendSystemMessage(Component.literal("§6" + teacher.name() + "§r: " + text));
    }

    /** Игрок нажал на учителя. */
    public static void talk(ServerPlayer p, Teacher npc) {
        Info info = byId(npc.teacherId());
        CompoundTag data = Data.get(p);
        String active = data.getString("qT");

        if (!active.isEmpty()) {
            if (!active.equals(info.id())) {
                say(p, info, "Сначала закончи поручение у " + byId(active).name() + ".");
                return;
            }
            Data.Ability ability = Data.Ability.values()[data.getInt("qA")];
            if (data.getInt("qN") < data.getInt("qNeed")) {
                say(p, info, "Ещё не готово: " + data.getInt("qN") + " из " + data.getInt("qNeed") + ".");
                return;
            }
            data.putInt("learned", data.getInt("learned") | (1 << ability.ordinal()));
            clearQuest(data);
            say(p, info, "Хорошо. Теперь ты знаешь: " + ability.title + ".");
            p.playNotifySound(SoundEvents.PLAYER_LEVELUP, p.getSoundSource(), 1, 1.2F);
            Net.sync(p);
            return;
        }

        for (Lesson lesson : info.lessons()) {
            if (Data.learned(data, lesson.ability())) continue;
            if (data.getInt("level") < lesson.level()) {
                say(p, info, "Ты ещё слаб. Приходи на " + lesson.level() + " уровне.");
                return;
            }
            clearQuest(data);
            data.putString("qT", info.id());
            data.putInt("qA", lesson.ability().ordinal());
            data.putInt("qNeed", lesson.target());
            data.putInt("qKind", lesson.kind().ordinal());
            data.putString("qMob", lesson.mob());
            say(p, info, info.greeting());
            say(p, info, "Задание: " + lesson.task() + " (" + lesson.target() + ")");
            Net.sync(p);
            return;
        }
        say(p, info, "Мне больше нечему тебя учить.");
    }

    private static void clearQuest(CompoundTag data) {
        data.putString("qT", "");
        data.putInt("qNeed", 0);
        data.putInt("qN", 0);
        data.putInt("qKind", 0);
        data.putString("qMob", "");
        data.putDouble("qDist", 0);
        data.putBoolean("qStart", false);
        data.put("qClues", new CompoundTag());
    }

    private static Lesson current(CompoundTag data) {
        if (data.getString("qT").isEmpty()) return null;
        Info info = byId(data.getString("qT"));
        for (Lesson l : info.lessons()) if (l.ability().ordinal() == data.getInt("qA")) return l;
        return null;
    }

    private static boolean wants(ServerPlayer p, Kind kind) {
        CompoundTag data = Data.get(p);
        return !data.getString("qT").isEmpty() && data.getInt("qKind") == kind.ordinal();
    }

    /** Засчитать шаг задания. */
    private static void advance(ServerPlayer p, int amount) {
        CompoundTag data = Data.get(p);
        int n = Math.min(data.getInt("qNeed"), data.getInt("qN") + amount);
        if (n == data.getInt("qN")) return;
        data.putInt("qN", n);
        if (n >= data.getInt("qNeed")) {
            p.displayClientMessage(Component.literal("Задание выполнено! Вернись к " + byId(data.getString("qT")).name()), false);
        }
        Net.sync(p);
    }

    /** Убийство: для заданий KILL и KILL_TYPE. */
    public static void onKill(ServerPlayer p, LivingEntity victim) {
        if (wants(p, Kind.KILL) && victim instanceof Enemy) {
            advance(p, 1);
        } else if (wants(p, Kind.KILL_TYPE)) {
            String type = ForgeRegistries.ENTITY_TYPES.getKey(victim.getType()).getPath();
            if (type.equals(Data.get(p).getString("qMob"))) advance(p, 1);
        }
    }

    /** Новое существо, рассмотренное вблизи: для задания SEE. */
    public static void onSee(ServerPlayer p, Entity seen) {
        if (wants(p, Kind.SEE)) advance(p, 1);
    }

    /** Клик по книжной полке: для задания CLUES. */
    public static void onClue(ServerPlayer p, BlockPos pos) {
        if (!wants(p, Kind.CLUES)) return;
        CompoundTag clues = Data.get(p).getCompound("qClues");
        String key = String.valueOf(pos.asLong());
        if (clues.getBoolean(key)) return;
        clues.putBoolean(key, true);
        Data.get(p).put("qClues", clues);
        advance(p, 1);
    }

    /** Каждые 10 тиков: для задания DISTANCE. Пройденный путь считается по горизонтали. */
    public static void onTick(ServerPlayer p) {
        if (!wants(p, Kind.DISTANCE)) return;
        CompoundTag data = Data.get(p);
        if (!data.getBoolean("qStart")) {
            data.putBoolean("qStart", true);
            data.putDouble("qLx", p.getX());
            data.putDouble("qLz", p.getZ());
            return;
        }
        double dx = p.getX() - data.getDouble("qLx"), dz = p.getZ() - data.getDouble("qLz");
        double step = Math.sqrt(dx * dx + dz * dz);
        data.putDouble("qLx", p.getX());
        data.putDouble("qLz", p.getZ());
        if (step > 20) return; // телепорт не считается
        data.putDouble("qDist", data.getDouble("qDist") + step);
        advance(p, (int) data.getDouble("qDist") - data.getInt("qN"));
    }
}
