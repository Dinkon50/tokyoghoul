package com.animerpg;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;

import java.util.List;

import static com.animerpg.Data.Ability.*;

/** Учителя: кто чему учит и какие поручения нужно выполнить. */
public class Teachers {
    /** Урок: способность, нужный уровень и сколько врагов надо победить. */
    public record Lesson(Data.Ability ability, int level, int kills) {}

    public record Info(String id, String name, boolean slim, String greeting, List<Lesson> lessons) {}

    public static final List<Info> ALL = List.of(
            new Info("gojo", "Годжо Сатору", false, "Я сильнейший. Но ради тебя могу показать пару приёмов.",
                    List.of(new Lesson(TELEPORT, 1, 5), new Lesson(SHIELD, 10, 20), new Lesson(REGEN, 15, 15), new Lesson(VOID, 60, 100))),
            new Info("sukuna", "Рёмен Сукуна", false, "Докажи, что ты не мусор. Тогда я тебя чему-нибудь научу.",
                    List.of(new Lesson(SLASH, 10, 20), new Lesson(SHRINE, 60, 100))),
            new Info("saitama", "Сайтама", false, "Тренировка простая: каждый день десять отжиманий, приседаний и пробежка.",
                    List.of(new Lesson(PUNCH, 1, 5), new Lesson(SERIOUS_PUNCH, 60, 100))),
            new Info("jotaro", "Джотаро Кудзё", false, "Хмф. Времени у меня немного.",
                    List.of(new Lesson(TIME_STOP, 60, 100))),
            new Info("dio", "ДИО", false, "Ты хочешь силы? Тогда служи мне.",
                    List.of(new Lesson(VAMPIRISM, 20, 30), new Lesson(THE_WORLD, 70, 120))),
            new Info("kakashi", "Какаши Хатаке", false, "Тот, кто нарушает правила, — мусор. Но тот, кто бросает друга, ещё хуже.",
                    List.of(new Lesson(COPY, 20, 30))),
            new Info("itachi", "Итачи Учиха", false, "Сила ничего не стоит без цели.",
                    List.of(new Lesson(SUSANOO, 60, 100))),
            new Info("kira", "Лайт Ягами", false, "Я создам новый мир. Помоги мне.",
                    List.of(new Lesson(DEATH_NOTE, 80, 150))),
            new Info("l", "L", false, "Интересно. Ты не такой, как другие.",
                    List.of(new Lesson(GENIUS, 20, 30), new Lesson(SLOW_AREA, 30, 40))),
            new Info("naruto", "Наруто Узумаки", false, "Я не сдамся, и ты тоже не сдавайся!",
                    List.of(new Lesson(CLONES, 10, 20), new Lesson(RASENGAN, 20, 30))),
            new Info("kaneki", "Кен Канеки", false, "Если хочешь выжить, придётся стать сильнее.",
                    List.of(new Lesson(BITE, 1, 5), new Lesson(SPEED, 10, 20))),
            new Info("touka", "Тоука Киришима", false, "Не расслабляйся. Я научу тебя, но потом не жалуйся.",
                    List.of(new Lesson(SHARDS, 10, 20))));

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
                say(p, info, "Победи ещё врагов: " + data.getInt("qN") + " из " + data.getInt("qNeed") + ".");
                return;
            }
            data.putInt("learned", data.getInt("learned") | (1 << ability.ordinal()));
            data.putString("qT", "");
            data.putInt("qNeed", 0);
            data.putInt("qN", 0);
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
            data.putString("qT", info.id());
            data.putInt("qA", lesson.ability().ordinal());
            data.putInt("qN", 0);
            data.putInt("qNeed", lesson.kills());
            say(p, info, info.greeting());
            say(p, info, "Задание: победи " + lesson.kills() + " врагов, и я научу тебя «" + lesson.ability().title + "».");
            Net.sync(p);
            return;
        }
        say(p, info, "Мне больше нечему тебя учить.");
    }

    /** Победа над враждебным существом засчитывается в текущее поручение. */
    public static void onKill(ServerPlayer p, LivingEntity victim) {
        CompoundTag data = Data.get(p);
        if (!(victim instanceof Enemy) || data.getString("qT").isEmpty()) return;
        int n = data.getInt("qN");
        if (n >= data.getInt("qNeed")) return;
        data.putInt("qN", n + 1);
        if (n + 1 == data.getInt("qNeed")) {
            p.displayClientMessage(Component.literal("Поручение выполнено! Вернись к " + byId(data.getString("qT")).name()), false);
        }
        Net.sync(p);
    }
}
