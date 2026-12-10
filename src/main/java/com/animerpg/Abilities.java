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
        for (Task t : TASKS) if (t.owner == p && t instanceof TimeStop ts && ts.life == 180) return true;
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
                hit(p, t, 9);
                p.heal(5);
                particles(p.serverLevel(), ParticleTypes.DAMAGE_INDICATOR, t.getEyePosition(), 12, 0.3, 0.2);
                sound(p, SoundEvents.PLAYER_ATTACK_CRIT, 1, 0.7F);
            }
            case SHARDS -> TASKS.add(new Shards(p));
            case CLONES -> TASKS.add(new Clones(p));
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
        switch (a) {
            case VOID -> {
                TASKS.add(new Domain(p, true));
                fx(p, Net.VOID, p.position(), 12, 160);
                sound(p, SoundEvents.END_PORTAL_SPAWN, 1.5F, 0.7F);
            }
            case SHRINE -> {
                TASKS.add(new Domain(p, false));
                fx(p, Net.SHRINE, p.position(), 16, 160);
                sound(p, SoundEvents.WITHER_SPAWN, 1.2F, 0.6F);
            }
            case TIME_STOP -> {
                TASKS.add(new TimeStop(p, 100)); // 5 секунд
                fx(p, Net.TIME, p.position(), 48, 100);
                sound(p, SoundEvents.BELL_RESONATE, 2, 0.5F);
            }
            case THE_WORLD -> {
                TASKS.add(new TimeStop(p, 180)); // 9 секунд
                fx(p, Net.TIME, p.position(), 48, 180);
                sound(p, SoundEvents.BELL_RESONATE, 2, 0.3F);
            }
            case SERIOUS_PUNCH -> {
                TASKS.add(new SeriousPunch(p));
                fx(p, Net.PUNCH, p.getEyePosition(), 30, 70);
                sound(p, SoundEvents.BEACON_ACTIVATE, 2, 0.5F);
            }
            case SUSANOO -> {
                TASKS.add(new Susanoo(p));
                fx(p, Net.SUSANOO, p.position(), 7, 300);
                sound(p, SoundEvents.TRIDENT_THUNDER, 2, 0.6F);
            }
            default -> {}
        }
    }

    static class Domain extends Task {
        private final boolean voidDomain;
        private final Vec3 center;

        Domain(ServerPlayer p, boolean voidDomain) {
            super(p, 160);
            this.voidDomain = voidDomain;
            this.center = p.position();
        }

        @Override
        void tick() {
            if (voidDomain) {
                for (LivingEntity t : around(owner, center, 12)) {
                    FROZEN.add(t.getUUID());
                    if (age % 20 == 0) hitRaw(owner, t, 2);
                }
                particles(level, ParticleTypes.END_ROD, center.add(0, 5, 0), 12, 5, 0.01);
            } else {
                if (age % 10 == 0) {
                    for (LivingEntity t : around(owner, center, 16)) {
                        hit(owner, t, 4);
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

        TimeStop(ServerPlayer p, int life) { super(p, life); }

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

        SeriousPunch(ServerPlayer p) {
            super(p, 21);
            Vec3 look = p.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0, look.z);
            fwd = flat.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : flat.normalize();
            right = new Vec3(-fwd.z, 0, fwd.x);
            origin = p.position();
        }

        @Override
        void tick() {
            if (age < 20) {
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
            if (t != null) punch(owner, t, fwd);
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
    static void punch(ServerPlayer owner, LivingEntity t, Vec3 fwd) {
        if (t instanceof ServerPlayer sp && find(sp, Shield.class) != null) return;
        if (t.isBlocking()) {
            if (t instanceof Player pl) breakShield(pl);
            hitRaw(owner, t, t.getMaxHealth() * 0.05F);
            return;
        }
        // Без щита: сильные теряют 75% здоровья, слабые умирают сразу
        boolean strong = t instanceof ServerPlayer v
                ? Data.get(v).getInt("level") >= Data.UNLOCK[0]
                : t.getMaxHealth() >= 301;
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
        Susanoo(ServerPlayer p) { super(p, 300); }

        @Override
        void tick() {
            effect(owner, MobEffects.DAMAGE_RESISTANCE, 5, 2);
            particles(level, ParticleTypes.WITCH, owner.position().add(0, 2, 0), 8, 1.2, 0);
            if (age % 30 != 15) return;
            for (LivingEntity t : around(owner, owner.position(), 7)) {
                hit(owner, t, 16);
                push(t, t.position().subtract(owner.position()).normalize(), 1.2);
            }
            sound(owner, SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.4F);
        }
    }

    // ---------- тетрадь смерти ----------

    static class Death extends Task {
        final LivingEntity target;
        // Какая способность поставила отметку: тетрадь смерти или серьёзный удар Сайтамы
        final Data.Ability kind;
        final int cdSeconds;
        boolean cancelled;
        // Цель умерла раньше, чем подействовала тетрадь: отката не будет
        boolean targetGone;
        // Откат начинается через 40 секунд реального времени после записи, даже если цель ещё умирает
        int realTicks;
        boolean cooldownSet;
        // Прогресс отсчёта: в области замедления идёт в 12 раз медленнее
        double progress;

        Death(ServerPlayer p, LivingEntity target) {
            this(p, target, Data.Ability.DEATH_NOTE, 600);
        }

        Death(ServerPlayer p, LivingEntity target, Data.Ability kind, int cdSeconds) {
            super(p, 800); // 40 секунд обычного времени
            this.target = target;
            this.kind = kind;
            this.cdSeconds = cdSeconds;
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

        @Override
        void tick() {
            realTicks++;
            if (!target.isAlive() && !targetGone) {
                targetGone = true;
                progress = life; // запись закончилась без действия тетради
                if (cooldownSet) clearCooldown();
            }
            if (!cooldownSet && !cancelled && !targetGone && realTicks >= 800) {
                cooldownSet = true;
                String cd = "cd" + kind.ordinal();
                Data.get(owner).putLong(cd, level.getGameTime() + 20L * cdSeconds);
                Net.sync(owner);
            }
            if (age % 20 == 0 && target instanceof ServerPlayer victim) {
                victim.displayClientMessage(Component.literal((kind == Data.Ability.DEATH_NOTE ? "Твоё имя записано: " : "Удар Сайтамы настигнет тебя через ") + (int) ((life - progress) / 20)
                        + " сек. Ударь " + owner.getName().getString() + ", чтобы отменить"), true);
            }
        }

        @Override
        void end() {
            // Отката нет, если запись отменили, цель умерла не от тетради или запись не дописана
            if (cancelled || targetGone || !done() || !target.isAlive()) return;

            // Сильная цель: мобы с 301+ HP и игроки с 80+ уровнем. Слабые умирают сразу.
            boolean strong = target instanceof ServerPlayer victim
                    ? Data.get(victim).getInt("level") >= Data.UNLOCK[0]
                    : target.getMaxHealth() >= 301;
            // Сильная цель теряет 75% максимального здоровья
            float left = strong ? target.getHealth() - target.getMaxHealth() * 0.75F : 0;
            if (left > 0) {
                target.setHealth(left);
            } else {
                target.hurt(target.damageSources().genericKill(), Float.MAX_VALUE);
            }

        }
    }

    static boolean write(ServerPlayer p, UUID id) {
        if (!Data.get(p).getCompound("seen").getBoolean(id.toString())) return false;
        for (ServerLevel level : p.server.getAllLevels()) {
            if (level.getEntity(id) instanceof LivingEntity t && canHit(p, t)) {
                TASKS.add(new Death(p, t));
                fx(p, Net.NOTE, p.position(), 1, 60);
                sound(p, SoundEvents.BOOK_PAGE_TURN, 1, 0.5F);
                return true;
            }
        }
        return false;
    }
}
