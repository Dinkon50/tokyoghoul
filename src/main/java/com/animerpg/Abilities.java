package com.animerpg;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundSource;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public class Abilities {
    /** Действие, которое длится несколько тиков. */
    abstract static class Task {
        final ServerPlayer owner;
        final ServerLevel level;
        final int life;
        int age;

        Task(ServerPlayer owner, int life) {
            this.owner = owner;
            this.level = owner.serverLevel();
            this.life = life;
        }

        abstract void tick();

        void end() {}

        /** Закончилось ли действие. Для обычных — по тикам, для тетради — по замедленному времени. */
        boolean done() {
            return age >= life;
        }

        void advance() {
            age++;
        }
    }

    static final List<Task> TASKS = new ArrayList<>();
    static final Set<UUID> FROZEN = new HashSet<>();
    static final Set<UUID> SLOWED = new HashSet<>();

    static void serverTick() {
        FROZEN.clear();
        SLOWED.clear();
        for (Task t : new ArrayList<>(TASKS)) {
            boolean gone = t.owner.isRemoved() || !t.owner.isAlive() || t.owner.serverLevel() != t.level;
            if (gone || t.done()) {
                TASKS.remove(t);
                t.end();
            } else {
                t.tick();
                t.advance();
            }
        }
    }

    /** Активна ли у игрока остановка времени ДИО (для пассивки Вампиризм). */
    static boolean isWorldActive(ServerPlayer p) {
        for (Task t : TASKS) if (t.owner == p && t instanceof TimeStop ts && ts.world) return true;
        return false;
    }

    /** Находится ли существо внутри области замедления Л (любой, своей или чужой). */
    static boolean isInSlow(LivingEntity e) {
        for (Task t : TASKS) {
            if (t instanceof SlowArea s && s.level == e.level() && e.position().distanceTo(s.owner.position()) <= s.radius) return true;
        }
        return false;
    }

    static void stopAll() {
        TASKS.forEach(Task::end);
        TASKS.clear();
        FROZEN.clear();
        SLOWED.clear();
    }

    static <T extends Task> T find(ServerPlayer p, Class<T> type) {
        for (Task t : TASKS) if (t.owner == p && type.isInstance(t)) return type.cast(t);
        return null;
    }

    // ---------- помощники ----------

    static boolean canHit(ServerPlayer p, Entity e) {
        if (e == p || !(e instanceof LivingEntity living) || !living.isAlive() || e instanceof ArmorStand) return false;
        return !(e instanceof Player other) || (!other.isCreative() && !other.isSpectator() && p.canHarmPlayer(other));
    }

    static List<LivingEntity> around(ServerPlayer p, Vec3 c, double r) {
        return p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(c, c).inflate(r + 1),
                e -> canHit(p, e) && e.getBoundingBox().getCenter().distanceTo(c) <= r);
    }

    /** Первое живое существо на линии взгляда (стены мешают). */
    static LivingEntity look(ServerPlayer p, double range) {
        Vec3 from = p.getEyePosition();
        Vec3 to = p.level().clip(new ClipContext(from, from.add(p.getLookAngle().scale(range)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, from, to,
                p.getBoundingBox().expandTowards(to.subtract(from)).inflate(1), e -> canHit(p, e), from.distanceToSqr(to));
        return hit == null ? null : (LivingEntity) hit.getEntity();
    }

    /** Общий множитель урона для атакующих способностей. */
    static final float DAMAGE_BOOST = 1.3F;

    static void hit(ServerPlayer p, LivingEntity target, float damage) {
        hitRaw(p, target, damage * DAMAGE_BOOST);
    }

    /** Удар без множителя: для контроля (купол Необъятной бездны). */
    static void hitRaw(ServerPlayer p, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        target.hurt(p.damageSources().playerAttack(p), damage);
    }

    static void push(LivingEntity target, Vec3 dir, double power) {
        target.setDeltaMovement(target.getDeltaMovement().add(dir.x * power, 0.35 + dir.y * power, dir.z * power));
        target.hurtMarked = true;
    }

    static void particles(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void effect(LivingEntity e, MobEffect effect, int ticks, int power) {
        e.addEffect(new MobEffectInstance(effect, ticks, power, false, false, true));
    }

    static void fx(ServerPlayer p, int type, Vec3 at, float radius, int ticks) {
        Net.fx(p, new Net.Fx(type, at, p.getLookAngle(), radius, ticks, p.getId()));
    }

    // ---------- обычные способности ----------

    /** true — способность сработала, можно списывать Ауру. */
    static boolean normal(ServerPlayer p, Data.Ability a) {
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        switch (a) {
            case TELEPORT -> {
                return teleport(p);
            }
            case SHIELD -> {
                TASKS.add(new Shield(p));
                sound(p, SoundEvents.BEACON_ACTIVATE, 1, 1.6F);
            }
            case SLASH -> {
                Set<LivingEntity> targets = new HashSet<>();
                for (double d = 1; d <= 12; d++) targets.addAll(around(p, eye.add(look.scale(d)), 1.8));
                targets.stream().filter(p::hasLineOfSight).forEach(t -> hit(p, t, 10));
                fx(p, Net.SLASH, eye.add(look.scale(5)), 5, 8);
                sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1, 0.6F);
            }
            case PUNCH -> {
                LivingEntity t = look(p, 4.5);
                if (t == null) return false;
                hit(p, t, 15);
                push(t, look, 2.2);
                particles(p.serverLevel(), ParticleTypes.EXPLOSION, t.getEyePosition(), 3, 0.4, 0);
                sound(p, SoundEvents.GENERIC_EXPLODE, 0.7F, 1.6F);
            }
            case BITE -> {
                LivingEntity t = look(p, 3.5);
                if (t == null) return false;
                // Пассивка гуля (Скорость) усиливает укус: больше урона и лечения
                boolean ghoul = Data.passive(p, Data.Ability.SPEED);
                hit(p, t, ghoul ? 14 : 9);
                p.heal(ghoul ? 7 : 5);
                particles(p.serverLevel(), ParticleTypes.DAMAGE_INDICATOR, t.getEyePosition(), 12, 0.3, 0.2);
                sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.7F);
            }
            case SHARDS -> TASKS.add(new Shards(p));
            case CLONES -> TASKS.add(new Clones(p));
            case GETSUGA -> {
                // Волна силы: всё на линии взгляда до 20 блоков
                int mult = find(p, Bankai.class) != null ? 3 : 1;
                Set<LivingEntity> hitSet = new HashSet<>();
                for (double d = 2; d <= 20; d += 1.5) hitSet.addAll(around(p, eye.add(look.scale(d)), 2.2));
                hitSet.stream().filter(p::hasLineOfSight).forEach(t -> hit(p, t, 14 * mult));
                fx(p, Net.SLASH, eye.add(look.scale(10)), 10, 10);
                sound(p, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2F, 0.5F);
            }
            case PLASTIC_BODY -> {
                TASKS.add(new PlasticDash(p, look));
                sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.6F, 1.6F);
            }
            case RUBBER_FIST -> {
                LivingEntity t = look(p, 8);
                if (t == null) return false;
                hit(p, t, 12);
                push(t, look, 2.5);
                particles(p.serverLevel(), ParticleTypes.EXPLOSION, t.getEyePosition(), 2, 0.3, 0);
                sound(p, SoundEvents.GENERIC_EXPLODE, 0.5F, 1.9F);
            }
            case ONE_FOR_ALL -> {
                LivingEntity t = look(p, 5);
                if (t == null) return false;
                hit(p, t, 18);
                push(t, look, 2.0);
                // Отдача: сам отлетаешь назад
                p.setDeltaMovement(-look.x * 0.8, 0.3, -look.z * 0.8);
                p.hurtMarked = true;
                particles(p.serverLevel(), ParticleTypes.EXPLOSION_EMITTER, t.getEyePosition(), 1, 0, 0);
                sound(p, SoundEvents.GENERIC_EXPLODE, 1.0F, 0.7F);
            }
            case BLOOD -> {
                // Тратит 1 сердце (2 HP) и выпускает кровь
                if (p.getHealth() <= 2) return false;
                p.setHealth(p.getHealth() - 2);
                TASKS.add(new BloodShot(p, Data.passive(p, Data.Ability.BLOOD_BOOST)));
                sound(p, SoundEvents.SLIME_ATTACK, 1, 0.6F);
            }
            case RASENGAN -> {
                p.setDeltaMovement(look.x * 1.4, 0.2, look.z * 1.4);
                p.hurtMarked = true;
                TASKS.add(new Rasengan(p));
                sound(p, SoundEvents.BEACON_POWER_SELECT, 1, 1.8F);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Переносит вперёд по взгляду, но не сквозь стены. */
    private static boolean teleport(ServerPlayer p) {
        Vec3 look = p.getLookAngle();
        double max = p.pick(16, 1.0F, false).getLocation().distanceTo(p.getEyePosition());
        for (double d = max; d >= 1; d -= 0.5) {
            Vec3 step = look.scale(d);
            if (p.level().noCollision(p, p.getBoundingBox().move(step))) {
                Vec3 to = p.position().add(step);
                particles(p.serverLevel(), ParticleTypes.REVERSE_PORTAL, p.position().add(0, 1, 0), 60, 0.4, 0.1);
                p.stopRiding();
                p.teleportTo(to.x, to.y, to.z);
                p.fallDistance = 0;
                particles(p.serverLevel(), ParticleTypes.END_ROD, to.add(0, 1, 0), 30, 0.3, 0.1);
                sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 1.4F);
                return true;
            }
        }
        return false;
    }

    /** Рывок как в прошлом моде: 3 тика с фиксированной скоростью. */
    static class Dash extends Task {
        private final Vec3 direction;

        Dash(ServerPlayer p, Vec3 direction) {
            super(p, 3);
            this.direction = direction;
        }

        @Override
        void tick() {
            owner.setDeltaMovement(direction.x * 0.85, owner.getDeltaMovement().y, direction.z * 0.85);
            owner.hurtMarked = true;
        }
    }

    /** История положений и здоровья существ, для вырезания времени. Хранится около 10 секунд. */
    static class Snap {
        final long time;
        final double x, y, z;
        final float yaw, hp;

        Snap(long time, LivingEntity e) {
            this.time = time;
            this.x = e.getX();
            this.y = e.getY();
            this.z = e.getZ();
            this.yaw = e.getYRot();
            this.hp = e.getHealth();
        }
    }

    static final Map<UUID, Deque<Snap>> HISTORY = new HashMap<>();

    /** Каждые 5 тиков записываем всех живых существ рядом с игроками. */
    static void recordAll(MinecraftServer server) {
        Set<UUID> done = new HashSet<>();
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer pl : level.players()) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pl.position(), pl.position()).inflate(40))) {
                    if (!done.add(e.getUUID())) continue;
                    Deque<Snap> q = HISTORY.computeIfAbsent(e.getUUID(), k -> new ArrayDeque<>());
                    q.addLast(new Snap(level.getGameTime(), e));
                    while (q.size() > 45) q.removeFirst();
                }
            }
        }
    }

    static Snap nearest(UUID id, long target) {
        Deque<Snap> q = HISTORY.get(id);
        if (q == null) return null;
        Snap best = null;
        for (Snap s : q) {
            if (best == null || Math.abs(s.time - target) < Math.abs(best.time - target)) best = s;
        }
        return best;
    }

    /** Вырезание времени: возвращает всех рядом на 10 секунд назад. Владелец меняет только здоровье. */
    static void rewind(ServerPlayer owner, ServerLevel level) {
        long target = level.getGameTime() - 200;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(owner.position(), owner.position()).inflate(32))) {
            Snap s = nearest(e.getUUID(), target);
            if (s == null || !e.isAlive()) continue;
            if (e == owner) {
                e.setHealth(Math.min(e.getMaxHealth(), s.hp));
                continue;
            }
            if (e instanceof ServerPlayer sp) {
                sp.connection.teleport(s.x, s.y, s.z, s.yaw, sp.getXRot());
            } else {
                e.setPos(s.x, s.y, s.z);
                e.setYRot(s.yaw);
            }
            e.setHealth(Math.min(e.getMaxHealth(), s.hp));
            e.setDeltaMovement(Vec3.ZERO);
        }
        // Звук только владельцу, остальные ничего не слышат
        owner.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.5F, 0.4F);
    }

    /** Кровь Дьяволо: летит прямо, попадает в первое существо на пути. */
    static class BloodShot extends Task {
        final Vec3 origin, dir;
        final boolean boost;
        boolean hit;

        BloodShot(ServerPlayer p, boolean boost) {
            super(p, 25);
            this.origin = p.getEyePosition();
            this.dir = p.getLookAngle().normalize();
            this.boost = boost;
        }

        @Override
        boolean done() {
            return hit || age >= life;
        }

        @Override
        void tick() {
            Vec3 at = origin.add(dir.scale(age * 0.8));
            particles(level, ParticleTypes.DAMAGE_INDICATOR, at, 2, 0.1, 0);
            for (LivingEntity t : around(owner, at, 0.9)) {
                hit(owner, t, boost ? 6 : 4);
                effect(t, MobEffects.MOVEMENT_SLOWDOWN, 76, boost ? 2 : 1);
                effect(t, MobEffects.BLINDNESS, boost ? 100 : 76, 0);
                if (t instanceof ServerPlayer sp) Net.sendTint(sp, 76);
                hit = true;
                return;
            }
        }
    }

    /**
     * Вырезание времени, как в аниме: на 10 секунд время для всех, кроме владельца, стёрто.
     * Остальные стоят на месте, а их действия за этот период не происходят.
     * Владелец действует свободно и сохраняет свой прогресс. После возврата остальные
     * продолжают с момента активации, с тем здоровьем, которое у них было тогда.
     */
    static class CutTime extends Task {
        private final Map<LivingEntity, Snap> others = new HashMap<>();
        private boolean released;

        CutTime(ServerPlayer p) {
            super(p, 1200); // максимум 60 секунд, но обычно кнопку отпускают раньше
            long now = p.serverLevel().getGameTime();
            for (LivingEntity e : p.serverLevel().getEntitiesOfClass(LivingEntity.class, new AABB(p.position(), p.position()).inflate(32))) {
                if (e != p && e.isAlive()) others.put(e, new Snap(now, e));
            }
        }

        /** Отпустили кнопку. */
        void release() {
            released = true;
        }

        @Override
        boolean done() {
            return released || age >= life;
        }

        @Override
        void tick() {
            // Владелец невидим, но видит всё
            effect(owner, MobEffects.INVISIBILITY, 40, 0);
            // Фиолетовые отметки 2x2 блока на местах, где были существа в момент активации (видны только владельцу)
            if (age % 10 == 0) {
                for (Snap s : others.values()) drawMark(s.x, s.y, s.z);
            }
        }

        /** Фиолетовый контур человека: 1 блок в ширину и 2 в высоту (видно только владельцу). */
        private void drawMark(double cx, double y, double cz) {
            double h = 0.5; // половина ширины
            double[][] corners = {{cx - h, cz - h}, {cx + h, cz - h}, {cx + h, cz + h}, {cx - h, cz + h}};
            // Вертикальные рёбра
            for (double[] c : corners) {
                for (double dy = 0.1; dy <= 2.0; dy += 0.25) {
                    level.sendParticles(owner, ParticleTypes.WITCH, true, c[0], y + dy, c[1], 1, 0, 0, 0, 0);
                }
            }
            // Верхний и нижний контуры
            for (double dy : new double[]{0.1, 2.0}) {
                for (int i = 0; i < 4; i++) {
                    double[] from = corners[i], to = corners[(i + 1) % 4];
                    for (double t = 0; t <= 1; t += 0.25) {
                        level.sendParticles(owner, ParticleTypes.WITCH, true,
                                from[0] + (to[0] - from[0]) * t, y + dy, from[1] + (to[1] - from[1]) * t, 1, 0, 0, 0, 0);
                    }
                }
            }
        }

        @Override
        void end() {
            owner.removeEffect(MobEffects.INVISIBILITY);
            for (Map.Entry<LivingEntity, Snap> en : others.entrySet()) {
                if (en.getKey().isAlive()) restore(en.getKey(), en.getValue());
            }
            // Звук только владельцу
            owner.playNotifySound(SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.5F, 0.4F);
        }

        /** Возвращает существо к состоянию из момента активации: место и здоровье. */
        private static void restore(LivingEntity e, Snap s) {
            if (e instanceof ServerPlayer sp) {
                if (sp.getX() != s.x || sp.getY() != s.y || sp.getZ() != s.z) {
                    sp.connection.teleport(s.x, s.y, s.z, s.yaw, sp.getXRot());
                }
            } else {
                e.setPos(s.x, s.y, s.z);
                e.setYRot(s.yaw);
            }
            e.setDeltaMovement(Vec3.ZERO);
        }
    }

    static final UUID GEAR_SPEED = UUID.fromString("6c1f0a52-8f0e-4d55-9f55-1a2b3c4d5e20");

    /** Банкай: скорость на 15 секунд. Пока действует, Гэцуга втрое сильнее. */
    static class Bankai extends Task {
        Bankai(ServerPlayer p) { super(p, 300); }

        @Override
        void tick() {
            effect(owner, MobEffects.MOVEMENT_SPEED, 30, 2);
            particles(level, ParticleTypes.END_ROD, owner.position().add(0, 1, 0), 4, 0.8, 0.05);
        }
    }

    /** Пластичное тело: рывок на несколько тиков, отбрасывает всех на пути. */
    static class PlasticDash extends Task {
        private final Vec3 dir;
        private final Set<LivingEntity> hitOnce = new HashSet<>();

        PlasticDash(ServerPlayer p, Vec3 look) {
            super(p, 8);
            Vec3 flat = new Vec3(look.x, 0, look.z);
            this.dir = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
        }

        @Override
        void tick() {
            owner.setDeltaMovement(dir.x * 1.1, owner.getDeltaMovement().y, dir.z * 1.1);
            owner.hurtMarked = true;
            for (LivingEntity t : around(owner, owner.position().add(dir.scale(1.5)), 1.8)) {
                if (hitOnce.add(t)) {
                    hit(owner, t, 8);
                    push(t, dir, 1.6);
                }
            }
        }
    }

    /** Безликий город: враги рядом теряют цель. Игрок в зоне наносит им на 30% больше урона. */
    static class FacelessCity extends Task {
        FacelessCity(ServerPlayer p) { super(p, 200); }

        @Override
        void tick() {
            for (LivingEntity e : around(owner, owner.position(), 16)) {
                if (e instanceof Mob m) m.setTarget(null);
            }
            if (age % 10 == 0) particles(level, ParticleTypes.WITCH, owner.position().add(0, 1, 0), 10, 6, 0.01);
        }
    }

    /** Гир 5: 12 секунд скорость и быстрые атаки; в начале 3 секунды невидимости. */
    static class Gear5 extends Task {
        Gear5(ServerPlayer p) { super(p, 240); }

        @Override
        void tick() {
            if (age == 0) {
                effect(owner, MobEffects.INVISIBILITY, 60, 0);
                AttributeInstance attack = owner.getAttribute(Attributes.ATTACK_SPEED);
                if (attack != null && attack.getModifier(GEAR_SPEED) == null) {
                    attack.addPermanentModifier(new AttributeModifier(GEAR_SPEED, "animerpg_gear5", 1.0, AttributeModifier.Operation.ADDITION));
                }
            }
            effect(owner, MobEffects.MOVEMENT_SPEED, 30, 1);
            if (age % 10 == 0) particles(level, ParticleTypes.ELECTRIC_SPARK, owner.position().add(0, 1, 0), 6, 0.8, 0.1);
        }

        @Override
        void end() {
            AttributeInstance attack = owner.getAttribute(Attributes.ATTACK_SPEED);
            if (attack != null) attack.removeModifier(GEAR_SPEED);
        }
    }

    static class Shield extends Task {
        Shield(ServerPlayer p) { super(p, 100); }

        @Override
        void tick() {
            for (Projectile pr : level.getEntitiesOfClass(Projectile.class, owner.getBoundingBox().inflate(3))) {
                if (pr.getOwner() != owner) pr.setDeltaMovement(Vec3.ZERO);
            }
            // Отталкивает врагов, которые подошли вплотную
            for (LivingEntity e : around(owner, owner.position(), 2.5)) {
                Vec3 away = e.position().subtract(owner.position());
                if (away.lengthSqr() > 0.01) push(e, away.normalize(), 0.6);
            }
            for (int i = 0; i < 6; i++) {
                double a = age * 0.3 + i * Math.PI / 3;
                particles(level, ParticleTypes.END_ROD, owner.position().add(Math.cos(a) * 1.2, 1 + Math.sin(a * 2) * 0.6, Math.sin(a) * 1.2), 1, 0, 0);
            }
        }
    }

    static class Shards extends Task {
        Shards(ServerPlayer p) { super(p, 60); }

        @Override
        void tick() {
            if (age % 3 != 0) return;
            Vec3 look = owner.getLookAngle();
            for (double d = 1.5; d < 14; d += 1.2) {
                particles(level, ParticleTypes.CRIT, owner.getEyePosition().add(look.scale(d)), 1, 0.15, 0);
            }
            LivingEntity t = look(owner, 20);
            if (t != null) hit(owner, t, 3);
            sound(owner, SoundEvents.ARROW_SHOOT, 0.5F, 1.8F);
        }
    }

    static class Clones extends Task {
        Clones(ServerPlayer p) { super(p, 160); }

        @Override
        void tick() {
            if (age % 20 != 0) return;
            around(owner, owner.position(), 8).stream().limit(3).forEach(t -> {
                particles(level, ParticleTypes.POOF, t.position().add(0.8, 1, 0), 20, 0.3, 0.03);
                particles(level, ParticleTypes.SWEEP_ATTACK, t.getEyePosition(), 1, 0, 0);
                hit(owner, t, 4);
            });
        }
    }

    static class Rasengan extends Task {
        private boolean done;

        Rasengan(ServerPlayer p) { super(p, 15); }

        @Override
        void tick() {
            if (done) return;
            Vec3 at = owner.getEyePosition().add(owner.getLookAngle().scale(1.3));
            particles(level, ParticleTypes.SOUL_FIRE_FLAME, at, 15, 0.2, 0.02);
            List<LivingEntity> targets = around(owner, at, 2);
            if (targets.isEmpty()) return;
            targets.forEach(t -> {
                hit(owner, t, 13);
                push(t, owner.getLookAngle(), 1.5);
            });
            particles(level, ParticleTypes.FLASH, at, 1, 0, 0);
            sound(owner, SoundEvents.GENERIC_EXPLODE, 0.8F, 1.4F);
            done = true;
        }
    }

    /** Область замедления: повторное нажатие выключает, откат равен времени работы. */
    static class SlowArea extends Task {
        static final UUID ATTACK_SLOW = UUID.fromString("6c1f0a52-8f0e-4d55-9f55-1a2b3c4d5e10");
        final double radius;
        // Скорость снаряда в момент входа в область
        private final Map<Projectile, Vec3> base = new HashMap<>();

        SlowArea(ServerPlayer p) {
            super(p, 1200);
            // В одиночной игре замедляется всё вокруг, на сервере только область
            radius = p.server.isSingleplayer() && p.server.getPlayerCount() == 1 ? 96 : 12;
        }

        private boolean inside(Vec3 pos) {
            return pos.distanceTo(owner.position()) <= radius;
        }

        @Override
        void tick() {
            // Игроки: замедление движения и скорость атаки/стрельбы (шаги, замах, перезарядка)
            for (ServerPlayer sp : level.players()) {
                AttributeInstance speed = sp.getAttribute(Attributes.ATTACK_SPEED);
                if (speed == null) continue;
                boolean in = inside(sp.position());
                if (in && speed.getModifier(ATTACK_SLOW) == null) {
                    speed.addPermanentModifier(new AttributeModifier(ATTACK_SLOW, "animerpg_slow", -0.9, AttributeModifier.Operation.MULTIPLY_TOTAL));
                } else if (!in && speed.getModifier(ATTACK_SLOW) != null) {
                    speed.removeModifier(ATTACK_SLOW);
                }
                if (in) effect(sp, MobEffects.MOVEMENT_SLOWDOWN, 5, 5);
            }
            // Мобы: действуют раз в 12 тиков
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, owner.getBoundingBox().inflate(radius))) {
                if (!(e instanceof Player)) SLOWED.add(e.getUUID());
            }
            // Снаряды: каждый тик держим скорость на уровне 8% от исходной, поэтому летят очень долго
            for (Projectile pr : level.getEntitiesOfClass(Projectile.class, owner.getBoundingBox().inflate(radius))) {
                if (!inside(pr.position())) continue;
                Vec3 v = base.computeIfAbsent(pr, k -> pr.getDeltaMovement());
                pr.setNoGravity(true);
                pr.setDeltaMovement(v.scale(0.08));
                pr.hurtMarked = true;
            }
            // Снаряды, которые вылетели из области или исчезли, возвращаем в обычную скорость
            base.entrySet().removeIf(entry -> {
                Projectile pr = entry.getKey();
                if (pr.isRemoved() || !inside(pr.position())) {
                    if (!pr.isRemoved()) {
                        pr.setNoGravity(false);
                        pr.setDeltaMovement(entry.getValue());
                        pr.hurtMarked = true;
                    }
                    return true;
                }
                return false;
            });
            if (age % 5 == 0 && radius < 20) {
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI / 20;
                    particles(level, ParticleTypes.ENCHANT, owner.position().add(Math.cos(a) * radius, 1, Math.sin(a) * radius), 2, 0.1, 0);
                }
            }
        }

        @Override
        void end() {
            base.forEach((pr, v) -> {
                if (pr.isRemoved()) return;
                pr.setNoGravity(false);
                pr.setDeltaMovement(v);
                pr.hurtMarked = true;
            });
            base.clear();
            for (ServerPlayer sp : level.players()) {
                AttributeInstance speed = sp.getAttribute(Attributes.ATTACK_SPEED);
                if (speed != null) speed.removeModifier(ATTACK_SLOW);
            }
            Data.get(owner).putLong("cd" + Data.Ability.SLOW_AREA.ordinal(), level.getGameTime() + age);
        }
    }

    // ---------- ультимейты ----------

    static void ult(ServerPlayer p, Data.Ability a) {
        boolean up = Data.ultLevel(Data.get(p), a) >= 1;
        switch (a) {
            case VOID -> {
                TASKS.add(new Domain(p, true, up));
                fx(p, Net.VOID, p.position(), up ? 15 : 12, up ? 240 : 160);
                sound(p, SoundEvents.END_PORTAL_SPAWN, 1.5F, 0.7F);
            }
            case SHRINE -> {
                TASKS.add(new Domain(p, false, up));
                fx(p, Net.SHRINE, p.position(), 16, up ? 240 : 160);
                sound(p, SoundEvents.WITHER_SPAWN, 1.2F, 0.6F);
            }
            case TIME_STOP -> {
                TASKS.add(new TimeStop(p, up ? 100 : 40, false)); // 2 секунды, улучшено — 5
                fx(p, Net.TIME, p.position(), 48, up ? 100 : 40);
                sound(p, SoundEvents.BELL_RESONATE, 2, 0.5F);
            }
            case THE_WORLD -> {
                TASKS.add(new TimeStop(p, up ? 180 : 100, true)); // 5 секунд, улучшено — 9
                fx(p, Net.TIME, p.position(), 48, up ? 180 : 100);
                sound(p, SoundEvents.BELL_RESONATE, 2, 0.3F);
            }
            case SERIOUS_PUNCH -> {
                TASKS.add(new SeriousPunch(p));
                fx(p, Net.PUNCH, p.getEyePosition(), 30, 70);
                sound(p, SoundEvents.BEACON_ACTIVATE, 2, 0.5F);
            }
            case BANKAI -> {
                TASKS.add(new Bankai(p));
                fx(p, Net.SUSANOO, p.position(), 4, 300);
                sound(p, SoundEvents.BEACON_POWER_SELECT, 2, 0.5F);
            }
            case FACELESS_CITY -> {
                TASKS.add(new FacelessCity(p));
                fx(p, Net.VOID, p.position(), 16, 200);
                sound(p, SoundEvents.ENDERMAN_STARE, 2, 0.5F);
            }
            case GEAR5 -> {
                TASKS.add(new Gear5(p));
                fx(p, Net.PUNCH, p.getEyePosition(), 12, 60);
                sound(p, SoundEvents.BEACON_ACTIVATE, 2, 1.4F);
            }
            case CUT_TIME -> {
                TASKS.add(new CutTime(p));
                // Без звука и эффектов: остальные ничего не замечают, владелец видит мир как обычно
            }
            case FULL_POWER -> {
                LivingEntity t = look(p, 12);
                if (t != null) {
                    hit(p, t, 40);
                    push(t, p.getLookAngle(), 2.5);
                }
                for (LivingEntity e : around(p, p.position(), 6)) {
                    if (e != t) {
                        hit(p, e, 15);
                        push(e, e.position().subtract(p.position()).normalize(), 2.0);
                    }
                }
                fx(p, Net.PUNCH, p.getEyePosition(), 20, 60);
                sound(p, SoundEvents.GENERIC_EXPLODE, 3, 0.4F);
            }
            case SUSANOO -> {
                TASKS.add(new Susanoo(p, up));
                fx(p, Net.SUSANOO, p.position(), 7, up ? 400 : 300);
                sound(p, SoundEvents.TRIDENT_THUNDER, 2, 0.6F);
            }
            default -> {}
        }
    }

    static class Domain extends Task {
        private final boolean voidDomain;
        private final boolean up;
        private final Vec3 center;
        private final double radius;

        Domain(ServerPlayer p, boolean voidDomain, boolean up) {
            super(p, up ? 240 : 160);
            this.voidDomain = voidDomain;
            this.up = up;
            this.center = p.position();
            this.radius = voidDomain ? (up ? 15 : 12) : 16;
        }

        @Override
        void tick() {
            if (voidDomain) {
                for (LivingEntity t : around(owner, center, radius)) {
                    FROZEN.add(t.getUUID());
                    if (age % 20 == 0) hitRaw(owner, t, up ? 4 : 2);
                }
                particles(level, ParticleTypes.END_ROD, center.add(0, 5, 0), 12, 5, 0.01);
            } else {
                if (age % 10 == 0) {
                    for (LivingEntity t : around(owner, center, radius)) {
                        hit(owner, t, up ? 6 : 4);
                        particles(level, ParticleTypes.SWEEP_ATTACK, t.getEyePosition(), 3, 0.5, 0);
                    }
                    sound(owner, SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.5F);
                }
                particles(level, ParticleTypes.FLAME, center.add(0, 0.2, 0), 25, 7, 0.01);
            }
        }
    }

    static class TimeStop extends Task {
        private final Map<Entity, Vec3[]> held = new HashMap<>(); // место и скорость

        final boolean world;

        TimeStop(ServerPlayer p, int life, boolean world) {
            super(p, life);
            this.world = world;
        }

        @Override
        void tick() {
            for (Entity e : level.getEntities(owner, owner.getBoundingBox().inflate(48))) {
                if (e instanceof Projectile || canHit(owner, e)) {
                    held.putIfAbsent(e, new Vec3[]{e.position(), e.getDeltaMovement()});
                }
            }
            held.forEach((e, v) -> {
                if (e.isRemoved()) return;
                if (e instanceof LivingEntity) {
                    FROZEN.add(e.getUUID());
                    if (e instanceof ServerPlayer other) {
                        other.connection.teleport(v[0].x, v[0].y, v[0].z, other.getYRot(), other.getXRot());
                    }
                } else {
                    e.setPos(v[0]);
                    e.setDeltaMovement(Vec3.ZERO);
                    e.setNoGravity(true);
                }
            });
        }

        @Override
        void end() {
            held.forEach((e, v) -> {
                if (e instanceof Projectile) {
                    e.setNoGravity(false);
                    e.setDeltaMovement(v[1]);
                    e.hurtMarked = true;
                }
            });
            sound(owner, SoundEvents.BEACON_DEACTIVATE, 2, 0.6F);
        }
    }

    /** Серьёзный удар: 1 секунда предупреждения, потом удар по ближайшей цели в полосе перед игроком. */
    static class SeriousPunch extends Task {
        final Vec3 origin, fwd, right;
        final boolean up;

        SeriousPunch(ServerPlayer p) {
            super(p, 38);
            up = Data.ultLevel(Data.get(p), Data.Ability.SERIOUS_PUNCH) >= 1; // 1,85 секунды предупреждения (37 тиков) и сам удар
            Vec3 look = p.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            fwd = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
            right = new Vec3(-fwd.z, 0, fwd.x);
            origin = p.position();
        }

        @Override
        void tick() {
            // 1,85 секунды (37 тиков) зона видна, потом удар
            if (age < 37) {
                telegraph();
                return;
            }
            Vec3 eye = origin.add(0, 1, 0);
            for (double d = 2; d <= 20; d += 2) {
                particles(level, ParticleTypes.EXPLOSION_EMITTER, eye.add(fwd.scale(d)), 1, 0, 0);
                particles(level, ParticleTypes.CLOUD, eye.add(fwd.scale(d)), 20, 1, 0.3);
            }
            sound(owner, SoundEvents.GENERIC_EXPLODE, 3, 0.5F);
            LivingEntity t = nearest();
            if (t != null) punch(owner, t, fwd, up);
        }

        /** Зона удара: 20 блоков вперёд, 10 блоков в ширину (по 5 в каждую сторону), 5 блоков вверх. */
        private void telegraph() {
            // Нижний и верхний контуры, а также вертикальные рёбра по углам и по длине
            for (double f = 0; f <= 20; f += 1) {
                for (double side : new double[]{-5, 5}) {
                    particles(level, ParticleTypes.END_ROD, origin.add(fwd.scale(f)).add(right.scale(side)).add(0, 0.2, 0), 1, 0, 0);
                    particles(level, ParticleTypes.END_ROD, origin.add(fwd.scale(f)).add(right.scale(side)).add(0, 5, 0), 1, 0, 0);
                }
            }
            for (double side = -5; side <= 5; side += 1) {
                particles(level, ParticleTypes.END_ROD, origin.add(fwd.scale(20)).add(right.scale(side)).add(0, 0.2, 0), 1, 0, 0);
                particles(level, ParticleTypes.END_ROD, origin.add(fwd.scale(20)).add(right.scale(side)).add(0, 5, 0), 1, 0, 0);
            }
            for (double y = 0.2; y <= 5; y += 1) {
                for (double side : new double[]{-5, 5}) {
                    particles(level, ParticleTypes.END_ROD, origin.add(fwd.scale(20)).add(right.scale(side)).add(0, y, 0), 1, 0, 0);
                }
            }
        }

        /** Ближайшее существо внутри полосы. */
        private LivingEntity nearest() {
            LivingEntity best = null;
            double bestF = Double.MAX_VALUE;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(origin, origin).inflate(22), e -> canHit(owner, e))) {
                Vec3 rel = e.position().subtract(origin);
                double f = rel.dot(fwd), l = rel.dot(right);
                double h = e.getY() - origin.y;
                // Внутри зоны: 0–20 вперёд, ±5 в ширину, до 5 блоков вверх
                if (f > 0 && f <= 20 && Math.abs(l) <= 5 && h >= -0.5 && h <= 5 && f < bestF) {
                    bestF = f;
                    best = e;
                }
            }
            return best;
        }
    }

    /** Удар серьёзного удара по цели: щит Годжо полностью убирает урон, обычный щит ломается. */
    static void punch(ServerPlayer owner, LivingEntity t, Vec3 fwd, boolean up) {
        if (t instanceof ServerPlayer sp && find(sp, Shield.class) != null) return;
        if (t.isBlocking()) {
            if (t instanceof Player pl) breakShield(pl);
            hitRaw(owner, t, t.getMaxHealth() * 0.05F);
            return;
        }
        // Без щита: сильные теряют 75% здоровья, слабые умирают сразу
        // Улучшено: игроки все умирают, мобы до 600 HP умирают. Обычно: игроки от 80, мобы от 301 HP теряют 75%
        boolean strong = t instanceof ServerPlayer v
                ? (!up && Data.get(v).getInt("level") >= Data.UNLOCK[0])
                : (up ? t.getMaxHealth() > 600 : t.getMaxHealth() >= 301);
        push(t, fwd, 1.0);
        float left = strong ? t.getHealth() - t.getMaxHealth() * 0.75F : 0;
        if (left > 0) {
            t.setHealth(left);
        } else {
            t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
        }
    }

    /** Щит Майнкрафта ломается сразу. */
    static void breakShield(Player pl) {
        ItemStack used = pl.getUseItem();
        if (used.is(Items.SHIELD)) {
            pl.stopUsingItem();
            used.shrink(1);
            pl.level().playSound(null, pl.getX(), pl.getY(), pl.getZ(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 1, 1);
        }
    }

    static class Susanoo extends Task {
        private final boolean up;

        Susanoo(ServerPlayer p, boolean up) {
            super(p, up ? 400 : 300);
            this.up = up;
        }

        @Override
        void tick() {
            effect(owner, MobEffects.DAMAGE_RESISTANCE, 5, 2);
            particles(level, ParticleTypes.WITCH, owner.position().add(0, 2, 0), 8, 1.2, 0);
            if (age % 30 != 15) return;
            for (LivingEntity t : around(owner, owner.position(), 7)) {
                hit(owner, t, up ? 22 : 16);
                push(t, t.position().subtract(owner.position()).normalize(), 1.2);
            }
            sound(owner, SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.4F);
        }
    }

    // ---------- тетрадь смерти ----------

    static class Death extends Task {
        final LivingEntity target;
        final Data.Ability kind;
        final int cdSeconds;
        final boolean up; // тетрадь улучшена
        boolean cancelled;
        // Цель умерла раньше, чем подействовала тетрадь: отката не будет
        boolean targetGone;
        // Откат начинается через 40 секунд реального времени после записи, даже если цель ещё умирает
        int realTicks;
        boolean cooldownSet;
        // Прогресс отсчёта: в области замедления идёт в 12 раз медленнее
        double progress;

        Death(ServerPlayer p, LivingEntity target) {
            this(p, target, Data.Ability.DEATH_NOTE, 600, false);
        }

        Death(ServerPlayer p, LivingEntity target, Data.Ability kind, int cdSeconds, boolean up) {
            super(p, 800); // 40 секунд обычного времени
            this.target = target;
            this.kind = kind;
            this.cdSeconds = cdSeconds;
            this.up = up;
        }

        @Override
        boolean done() {
            return progress >= life;
        }

        /** Запись сорвана: эффекта нет, и если откат уже начался, он снимается. */
        void cancel() {
            cancelled = true;
            if (cooldownSet) clearCooldown();
        }

        private void clearCooldown() {
            Data.get(owner).putLong("cd" + kind.ordinal(), 0);
            Net.sync(owner);
        }

        @Override
        void advance() {
            progress += isInSlow(target) ? 1.0 / 12 : 1;
        }

        /** Откат в секундах: после улучшения 1500 сек для сильных целей (моб от 600 HP или игрок выше 80 уровня). */
        int cooldownNow() {
            if (!up) return cdSeconds;
            boolean big = target instanceof ServerPlayer v
                    ? Data.get(v).getInt("level") > Data.UNLOCK[0]
                    : target.getMaxHealth() >= 600;
            return big ? 1500 : 600;
        }

        @Override
        void tick() {
            // Владелец умер: запись сорвана, эффекта не будет
            if (!owner.isAlive() && !cancelled) cancel();
            realTicks++;
            if (!onServer(target) && !targetGone) {
                targetGone = true;
                progress = life; // запись закончилась без действия тетради
                if (cooldownSet) clearCooldown();
            }
            if (!cooldownSet && !cancelled && !targetGone && realTicks >= 800) {
                cooldownSet = true;
                String cd = "cd" + kind.ordinal();
                Data.get(owner).putLong(cd, level.getGameTime() + 20L * cooldownNow());
                Net.sync(owner);
            }
            if (age % 20 == 0 && target instanceof ServerPlayer victim) {
                victim.displayClientMessage(Component.literal((kind == Data.Ability.DEATH_NOTE ? "Твоё имя записано: " : "Удар Сайтамы настигнет тебя через ") + (int) ((life - progress) / 20)
                        + " сек. Ударь " + owner.getName().getString() + ", чтобы отменить"), true);
            }
        }

        /** Убивает ли тетрадь цель сразу, или она теряет 75% здоровья. */
        boolean killsTarget() {
            if (target instanceof ServerPlayer v) {
                return up || Data.get(v).getInt("level") < Data.UNLOCK[0];
            }
            return up ? target.getMaxHealth() <= 1000 : target.getMaxHealth() < 301;
        }

        @Override
        void end() {
            // Владелец мёртв: тетрадь не действует
            if (!owner.isAlive() || owner.isRemoved()) return;
            // Отката нет, если запись отменили, цель умерла не от тетради или запись не дописана
            if (cancelled || targetGone || !done() || !onServer(target)) return;

            // Тетрадь нельзя заблокировать: щит Майнкрафта опускается, щит Годжо не работает
            target.stopUsingItem();
            if (killsTarget()) {
                unblockableKill(target);
            } else {
                float left = target.getHealth() - target.getMaxHealth() * 0.75F;
                if (left > 0) {
                    target.setHealth(left);
                } else {
                    unblockableKill(target);
                }
            }
        }
    }

    /** Цель жива и находится на сервере (загружена в мире и не вышла из игры). */
    static boolean onServer(LivingEntity t) {
        return t.isAlive() && !t.isRemoved()
                && t.level() instanceof ServerLevel sl && sl.getEntity(t.getUUID()) == t;
    }

    /** Пока true, щит Годжо не отменяет удар (нужно для тетради смерти). */
    static boolean UNBLOCKABLE;

    static void unblockableKill(LivingEntity t) {
        UNBLOCKABLE = true;
        try {
            t.hurt(t.damageSources().genericKill(), Float.MAX_VALUE);
        } finally {
            UNBLOCKABLE = false;
        }
    }

    static boolean write(ServerPlayer p, UUID id) {
        if (!Data.get(p).getCompound("seen").contains(id.toString())) return false;
        for (ServerLevel level : p.server.getAllLevels()) {
            if (level.getEntity(id) instanceof LivingEntity t && canHit(p, t)) {
                TASKS.add(new Death(p, t, Data.Ability.DEATH_NOTE, 600, Data.ultLevel(Data.get(p), Data.Ability.DEATH_NOTE) >= 1));
                fx(p, Net.NOTE, p.position(), 1, 60);
                sound(p, SoundEvents.BOOK_PAGE_TURN, 1, 0.5F);
                return true;
            }
        }
        return false;
    }
}
