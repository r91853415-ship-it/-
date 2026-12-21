package dev.sonicexe.entity;

import dev.sonicexe.Lines;
import dev.sonicexe.MiniGames;
import dev.sonicexe.ModEntities;
import dev.sonicexe.Loot;
import dev.sonicexe.PlayerProfile;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ai.goal.BreakDoorGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.pathing.MobNavigation;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;

import java.util.List;
import java.util.UUID;

/**
 * Sonic.exe v2 -- неубиваемый охотник, который УЧИТСЯ на твоём стиле игры.
 *  - профиль игрока -> тактика (сонар / осада / снос столбов / уклонение / перехват);
 *  - слух, зрение, память, засады вне поля зрения, реакция на шум (копание/стройка);
 *  - рывок с упреждением, уклонение от лучников, "замирает, пока на него смотрят";
 *  - сила способностей подстраивается под твою экипировку и идущую мини-игру;
 *  - вместо смерти -- "оглушение" с выпадением наград.
 */
public class SonicExeEntity extends HostileEntity {

    // ===================== НАСТРОЙКИ БАЛАНСА =====================
    public static final double MAX_HEALTH  = 150.0;     // было 200 -> 300
    public static final double BASE_SPEED  = 0.25;      // было 0.27 -> 0.31
    public static final double BASE_DAMAGE = 3.0;       // было 4 -> 6
    private static final double ARMOR      = 2.0;       // было 4 -> 8
    private static final double DASH_SPEED = 0.55;      // было 0.65 -> 0.85
    private static final double DASH_DMG_MULT = 1.1;    // было 1.2 -> 1.5
    public static final int STAGGER_TICKS  = 20 * 50;   // было 40 -> 30 секунд (дольше отдыхает)
    private static final int MELEE_CD      = 30;        // было 24 -> 18
    private static final int MELEE_CD_RAGE = 20;        // было 16 -> 10
    private static final int RAGE_TICKS    = 160;       // было 200 -> 300
    private static final int RAGE_COOLDOWN = 2400;      // было 1800 -> 1200
    private static final double RAGE_BOOST = 0.15;       // было 0.2 -> 0.35
    private static final boolean WATCH_FREEZE = true;   // замирает, пока на него смотрят
    private static final UUID RAGE_ID = UUID.fromString("5d7c1c3e-2b8a-4a55-9a64-0d2f1b7e9c11");
    // =============================================================

    private enum State { HUNT, CHARGING, DASHING, STAGGERED }

    private State state = State.HUNT;
    private Vec3d lastKnown = null;
    private Vec3d lastCheckPos = Vec3d.ZERO;
    private Vec3d dashDir = Vec3d.ZERO;
    private int lostTicks, stuck, chargeTicks, dashTicks, staggerTicks, rageTicks, wanderCd;
    private int attackCd, dashCd = 60, blackoutCd = 200, glitchCd, rageCd = 600, sayCd;
    private int sonarCd = 200, dodgeCd, aerialCd, noiseCd, watchCd, alertUntil;
    private boolean doubleJumpReady = true, dashHit = false, hadSight = false, listening = false;
    private double scale = 1.0;
    /** Адаптивный ИИ: темп атак. Чем чаще он попадал недавно -- тем реже нападает; при малом HP игрока -- ещё мягче. */
    private double pace = 1.0;
    private int hitsRecent;
    private boolean saidLow;
    /** Анимации: хохот и глитч (тики). Память: где игрок бывал; счётчики -- чем его бьют. */
    private int tauntTicks, glitchTicks, meleeHits, rangedHits, memIdx;
    private final Vec3d[] memory = new Vec3d[6];

    /** Состояние анимации для клиента: 0 охота, 1 заряд, 2 рывок, 3 ярость, 4 хохот, 5 глитч. */
    private static final TrackedData<Integer> ANIM = DataTracker.registerData(SonicExeEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private PlayerProfile.Strategy strategy = PlayerProfile.Strategy.HUNTER;

    public SonicExeEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.setPersistent();
        this.experiencePoints = 0;
        if (getNavigation() instanceof MobNavigation nav) nav.setCanPathThroughDoors(true);
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(ANIM, 0);
    }

    public int getAnim() { return this.dataTracker.get(ANIM); }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, MAX_HEALTH)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, BASE_SPEED)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, BASE_DAMAGE)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 128.0)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0)
                .add(EntityAttributes.GENERIC_ARMOR, ARMOR);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new BreakDoorGoal(this, difficulty -> true));
    }

    // ===================== ПУБЛИЧНЫЙ API (мини-игры, шум) =====================

    public static SonicExeEntity nearestTo(ServerWorld w, Vec3d pos) {
        List<SonicExeEntity> l = w.getEntitiesByType(ModEntities.SONIC_EXE, new Box(pos, pos).expand(200), e -> true);
        return l.isEmpty() ? null : l.get(0);
    }

    public void startRage(PlayerEntity prey, int ticks) {
        rageTicks = ticks;
        rageCd = RAGE_COOLDOWN;
        applyRageModifiers(true);
        playSound(SoundEvents.ENTITY_ENDER_DRAGON_GROWL, 2f, 0.7f);
        if (prey != null) say(prey, Lines.RAGE, true);
    }

    public void forceStagger(PlayerEntity attacker, boolean drops, int ticks) {
        if (state != State.STAGGERED && getWorld() instanceof ServerWorld sw) enterStagger(sw, attacker, drops, ticks);
    }

    /** Sonic "услышал" шум: включает сонар-режим и может зайти с фланга. */
    public void hearNoise(Vec3d loc, PlayerEntity p) {
        if (state == State.STAGGERED || !(getWorld() instanceof ServerWorld sw)) return;
        alertUntil = Math.max(alertUntil, age + 120);
        if (noiseCd == 0 && !hadSight && Math.sqrt(squaredDistanceTo(loc)) > 20) {
            noiseCd = 300;
            BlockPos sp = findSpotHidden(sw, BlockPos.ofFloored(loc), p, 10, 14, random);
            if (sp != null) { teleportTo(sw, sp); say(p, Lines.NOISE, false); }
        }
    }

    /** Мини-игра "Тишина": появляется рядом, пока ты замер. */
    public void visit(PlayerEntity p) {
        if (!(getWorld() instanceof ServerWorld sw)) return;
        BlockPos sp = findSpotHidden(sw, p.getBlockPos(), p, 8, 12, random);
        if (sp != null) teleportTo(sw, sp);
    }

    // ============================== ИИ ==============================

    @Override
    protected void mobTick() {
        super.mobTick();
        if (!(getWorld() instanceof ServerWorld sw)) return;
        tickCooldowns();

        int animNow = state == State.CHARGING ? 1 : state == State.DASHING ? 2 : rageTicks > 0 ? 3 : tauntTicks > 0 ? 4 : glitchTicks > 0 ? 5 : 0;
        if (this.dataTracker.get(ANIM) != animNow) this.dataTracker.set(ANIM, animNow);

        if (state == State.STAGGERED) { tickStagger(sw); return; }

        PlayerEntity prey = sw.getClosestPlayer(getX(), getY(), getZ(), 300, true);
        if (prey == null || !prey.isAlive()) { getNavigation().stop(); state = State.HUNT; return; }

        PlayerProfile prof = PlayerProfile.get(prey);
        MiniGames.Game game = MiniGames.of(prey);
        strategy = prof.strategy;
        listening = game != null && game.type == MiniGames.Type.SILENCE;
        scale = Math.max(0.4, 1.0 - prof.gear / 50.0) * ((game != null && !listening) ? 0.6 : 1.0);

        pace = MathHelper.clamp(1.15 - hitsRecent * 0.1 - (prey.getHealth() <= 8f ? 0.3 : 0.0), 0.5, 1.2);
        updateRage(prey);
        switch (state) {
            case CHARGING -> tickCharge(sw, prey, prof);
            case DASHING  -> tickDash(sw, prey);
            default       -> tickHunt(sw, prey, prof);
        }
    }

    private void tickCooldowns() {
        if (attackCd > 0) attackCd--;
        if (dashCd > 0) dashCd--;
        if (blackoutCd > 0) blackoutCd--;
        if (glitchCd > 0) glitchCd--;
        if (rageCd > 0 && rageTicks == 0) rageCd--;
        if (wanderCd > 0) wanderCd--;
        if (sayCd > 0) sayCd--;
        if (sonarCd > 0) sonarCd--;
        if (dodgeCd > 0) dodgeCd--;
        if (aerialCd > 0) aerialCd--;
        if (noiseCd > 0) noiseCd--;
        if (watchCd > 0) watchCd--;
        if (age % 400 == 0 && hitsRecent > 0) hitsRecent--;
        if (tauntTicks > 0) tauntTicks--;
        if (glitchTicks > 0) glitchTicks--;
        if (age % 1200 == 0) {                       // со временем "забывает", как его били
            if (meleeHits > 0) meleeHits--;
            if (rangedHits > 0) rangedHits--;
        }
    }

    private int cd(int base) { return (int) Math.round(base * scale / pace); }

    private double noiseRadius(PlayerEntity p, PlayerProfile prof) {
        if (age < alertUntil) return 40;                       // режим тревоги: слышит даже крадущегося
        if (p.isSneaking()) return 5;
        if (p.isSprinting()) return 34;
        if (p.handSwinging || p.isUsingItem()) return 24;
        if (prof.horizontalSpeed() < 0.01) return 8;
        return 14;
    }

    /** Насколько точно игрок смотрит на Sonic (1 = прямо на него). */
    private double viewDot(PlayerEntity p) {
        Vec3d v = p.getRotationVec(1f);
        Vec3d t = new Vec3d(getX() - p.getX(), getEyeY() - p.getEyeY(), getZ() - p.getZ()).normalize();
        return v.dotProduct(t);
    }

    private void tickHunt(ServerWorld sw, PlayerEntity prey, PlayerProfile prof) {
        double dist = distanceTo(prey);
        boolean sees = dist < 64 && getVisibilityCache().canSee(prey);
        boolean raging = rageTicks > 0;
        boolean heard = dist <= noiseRadius(prey, prof);

        if (sees && !hadSight) say(prey, Lines.SEE, false);
        if (sees && dist > 8 && random.nextInt(260) == 0) { say(prey, random.nextBoolean() ? Lines.TAUNT : Lines.LAUGH, false); tauntTicks = 36; }
        hadSight = sees;
        if (sees && age % 300 == 0) { memory[memIdx] = prey.getPos(); memIdx = (memIdx + 1) % memory.length; }
        if (sees && prey.getHealth() <= 6f && random.nextInt(100) == 0) say(prey, Lines.WEAK, false);

        if (sees) {
            lastKnown = prey.getPos();
            lostTicks = 0;
        } else if (heard) {
            lastKnown = prey.getPos().add((random.nextDouble() - 0.5) * 8, 0, (random.nextDouble() - 0.5) * 8);
            lostTicks = Math.min(lostTicks, 40);
        } else {
            lostTicks++;
        }

        // ---- СОНАР против тех, кто крадётся ----
        if (strategy == PlayerProfile.Strategy.SONAR && sonarCd == 0 && dist < 50 && !listening) {
            sonarCd = cd(400);
            alertUntil = age + 100;
            sw.playSound(null, prey.getBlockPos(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 1.5f, 0.8f);
            say(prey, Lines.SONAR, false);
        }

        // ---- «ЗАМИРАЕТ, ПОКА НА НЕГО СМОТРЯТ» ----
        double aim = sees ? viewDot(prey) : 0;
        if (WATCH_FREEZE && sees && !raging && dist > 12 && dist < 48 && aim > 0.93
                && (strategy == PlayerProfile.Strategy.HUNTER || strategy == PlayerProfile.Strategy.SONAR)) {
            addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 6, 6, false, false));
            if (watchCd == 0 && random.nextInt(20) == 0) { watchCd = 400; say(prey, Lines.WATCH, true); }
        }

        boolean wantsToMove;
        if (sees) {
            wantsToMove = true;
            getLookControl().lookAt(prey, 40f, 40f);
            if (age % 4 == 0) getNavigation().startMovingTo(prey, 1.0);

            if (!listening) {
                useAbilities(sw, prey, dist, aim, raging);
                if (state != State.HUNT) return;
                handleJumps(prey);
            }
            if (attackCd == 0 && squaredDistanceTo(prey) <= 5.0) {
                if (tryAttack(prey)) {
                    hitsRecent = Math.min(8, hitsRecent + 1);
                    if (random.nextInt(4) == 0) say(prey, Lines.HIT, false);
                }
                attackCd = (int) Math.round((raging ? MELEE_CD_RAGE : MELEE_CD) / pace);
            }
        } else if (lastKnown != null && lostTicks < 300) {
            // ПОИСК: идёт на последнюю известную точку, затем прочёсывает окрестность
            if (random.nextInt(300) == 0) say(prey, Lines.SEARCH, false);
            if (squaredDistanceTo(lastKnown) > 9) {
                wantsToMove = true;
                if (age % 10 == 0) getNavigation().startMovingTo(lastKnown.x, lastKnown.y, lastKnown.z, 1.0);
            } else {
                wantsToMove = false;
                if (wanderCd == 0) {
                    wanderCd = 40;
                    getNavigation().startMovingTo(lastKnown.x + (random.nextDouble() - 0.5) * 20, lastKnown.y,
                            lastKnown.z + (random.nextDouble() - 0.5) * 20, 1.0);
                }
            }
        } else {
            // ИНСТИНКТ / ЗАСАДА: появляется вне поля зрения игрока
            // ПАМЯТЬ: иногда выходит там, где ты часто бывал, а не просто рядом с тобой
            Vec3d mem = recallPlace(prey);
            BlockPos spot = null;
            boolean remembered = false;
            if (mem != null && random.nextInt(3) == 0) {
                spot = findSpotHidden(sw, BlockPos.ofFloored(mem), prey, 4, 12, random);
                remembered = spot != null;
            }
            if (spot == null) spot = findSpotHidden(sw, prey.getBlockPos(), prey, 24, 34, random);
            if (spot != null) {
                teleportTo(sw, spot);
                say(prey, remembered ? Lines.MEMORY : Lines.LOST, false);
                lastKnown = prey.getPos();
                lostTicks = 0;
            }
            return;
        }

        // ---- АНТИ-ЗАСТРЕВАНИЕ / ОСАДА ----
        if (age % 20 == 0) {
            double moved = getPos().distanceTo(lastCheckPos);
            lastCheckPos = getPos();
            if (wantsToMove && dist > 3 && moved < 0.6) stuck++; else stuck = 0;
            int siegeAt = strategy == PlayerProfile.Strategy.SIEGE ? 1 : 2;
            if (stuck == siegeAt) {
                breakThrough(sw, prey);
                if (strategy == PlayerProfile.Strategy.SIEGE) say(prey, Lines.SIEGE, false);
            }
            if (stuck >= 4) {
                stuck = 0;
                if (!teleportBehind(sw, prey)) {
                    BlockPos spot = findSpot(sw, prey.getBlockPos(), 3, 6, random);
                    if (spot != null) teleportTo(sw, spot);
                }
            }
        }
    }

    // ========================= СПОСОБНОСТИ =========================

    private void useAbilities(ServerWorld sw, PlayerEntity prey, double dist, double aim, boolean raging) {
        // УКЛОНЕНИЕ от лучников
        if (dodgeCd == 0 && dist > 5 && aim > 0.985 && PlayerProfile.isRanged(prey.getMainHandStack().getItem())) {
            Vec3d dir = new Vec3d(getX() - prey.getX(), 0, getZ() - prey.getZ()).normalize();
            double sign = random.nextBoolean() ? 1 : -1;
            setVelocity(getVelocity().add(-dir.z * 0.7 * sign, 0.25, dir.x * 0.7 * sign));
            dodgeCd = rangedHits >= 3 ? 22 : 30;      // привыкает к лучнику
            playSound(SoundEvents.ENTITY_BAT_TAKEOFF, 1f, 1.4f);
            say(prey, Lines.DODGE, false);
            if (strategy == PlayerProfile.Strategy.MARKSMAN && glitchCd == 0 && random.nextInt(5) < 2) {
                if (teleportBehind(sw, prey)) glitchCd = 300;
            }
        }

        // СНОС СТОЛБОВ: ломает блок под игроком, залезшим наверх
        if (strategy == PlayerProfile.Strategy.AERIAL && aerialCd == 0 && prey.getY() - getY() > 3.5 && dist < 35
                && sw.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) {
            aerialCd = 100;
            BlockPos under = prey.getBlockPos().down();
            if (canBreak(sw, under)) {
                sw.breakBlock(under, false, this);
                say(prey, Lines.AERIAL, false);
            }
        }

        // BLACKOUT
        if (blackoutCd == 0 && dist < 12 && prey.getHealth() > 6f) {
            prey.addStatusEffect(new StatusEffectInstance(StatusEffects.DARKNESS, 40, 0));
            sw.playSound(null, prey.getBlockPos(), SoundEvents.ENTITY_WARDEN_HEARTBEAT, SoundCategory.HOSTILE, 1.5f, 0.6f);
            blackoutCd = cd(raging ? 600 : (strategy == PlayerProfile.Strategy.SIEGE ? 500 : 900));
            say(prey, Lines.DARK, false);
            return;
        }
        // SPIN DASH
        if (dashCd == 0 && dist > 6 && dist < 24 && isOnGround()) {
            state = State.CHARGING;
            chargeTicks = raging ? 16 : 24;
            sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_PHANTOM_SWOOP, SoundCategory.HOSTILE, 1.2f, 0.5f);
            say(prey, Lines.DASH, false);
            return;
        }
        // GLITCH: в ярости появляется за спиной
        if (raging && glitchCd == 0 && dist > 7 && dist < 22) {
            if (teleportBehind(sw, prey)) { glitchCd = cd(700); say(prey, Lines.GLITCH, true); }
        }
    }

    private void tickCharge(ServerWorld sw, PlayerEntity prey, PlayerProfile prof) {
        getNavigation().stop();
        getLookControl().lookAt(prey, 60f, 60f);
        setVelocity(0, getVelocity().y, 0);
        sw.spawnParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.6, getZ(), 6, 0.4, 0.5, 0.4, 0.15);
        if (--chargeTicks <= 0) {
            // УПРЕЖДЕНИЕ: целится туда, где ты будешь
            double lead = Math.min(14, distanceTo(prey) / 0.6);
            Vec3d v = prof.vel;
            Vec3d target = new Vec3d(prey.getX() + v.x * lead, prey.getY() + 0.5, prey.getZ() + v.z * lead);
            dashDir = target.subtract(getPos()).normalize();
            dashTicks = 14;
            dashHit = false;
            state = State.DASHING;
            sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ENDER_DRAGON_FLAP, SoundCategory.HOSTILE, 1.5f, 1.6f);
        }
    }

    private void tickDash(ServerWorld sw, PlayerEntity prey) {
        Vec3d v = getVelocity();
        double vy = (isOnGround() && dashDir.y > 0.25) ? 0.55 : v.y;
        setVelocity(dashDir.x * DASH_SPEED, vy, dashDir.z * DASH_SPEED);
        velocityModified = true;
        sw.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 0.3, getZ(), 3, 0.2, 0.2, 0.2, 0.02);

        if (!dashHit && getBoundingBox().expand(0.6).intersects(prey.getBoundingBox())) {
            dashHit = true;
            hitsRecent = Math.min(8, hitsRecent + 2);
            prey.damage(getDamageSources().mobAttack(this), (float) (getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * DASH_DMG_MULT));
            prey.takeKnockback(0.9, -dashDir.x, -dashDir.z);
            sw.playSound(null, prey.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.HOSTILE, 1f, 0.6f);
        }
        if (dashHit || --dashTicks <= 0 || horizontalCollision) {
            state = State.HUNT;
            int base = rageTicks > 0 ? 220 : (strategy == PlayerProfile.Strategy.INTERCEPTOR ? 280 : 400);
            dashCd = cd(base);
            setVelocity(getVelocity().multiply(0.2, 1, 0.2));
        }
    }

    private void handleJumps(PlayerEntity prey) {
        if (isOnGround()) doubleJumpReady = true;
        double dy = prey.getY() - getY();
        double hd = Math.hypot(prey.getX() - getX(), prey.getZ() - getZ());
        if (isOnGround() && dy > 1.1 && hd < 4) {
            jump();
        } else if (!isOnGround() && doubleJumpReady && dy > 1.5 && hd < 6 && getVelocity().y < 0.0) {
            Vec3d v = getVelocity();
            setVelocity(v.x, 0.62, v.z);
            velocityModified = true;
            doubleJumpReady = false;
            playSound(SoundEvents.ENTITY_BAT_TAKEOFF, 1f, 1.5f);
        }
    }

    // ----- ЯРОСТЬ -----
    private void updateRage(PlayerEntity prey) {
        if (rageTicks > 0) {
            if (--rageTicks == 0) endRage();
            return;
        }
        if (rageCd == 0 && getHealth() < getMaxHealth() * 0.5f) startRage(prey, RAGE_TICKS);
    }

    private void endRage() { applyRageModifiers(false); }

    private void applyRageModifiers(boolean on) {
        EntityAttributeInstance spd = getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        EntityAttributeInstance dmg = getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        if (spd == null || dmg == null) return;
        spd.removeModifier(RAGE_ID);
        dmg.removeModifier(RAGE_ID);
        if (on) {
            spd.addTemporaryModifier(new EntityAttributeModifier(RAGE_ID, "sonic_rage_speed", RAGE_BOOST, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
            dmg.addTemporaryModifier(new EntityAttributeModifier(RAGE_ID, "sonic_rage_dmg", RAGE_BOOST, EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    // ----- ОГЛУШЕНИЕ = ВРЕМЕННАЯ ПОБЕДА (с наградами) -----
    @Override
    public boolean damage(DamageSource source, float amount) {
        if (getWorld().isClient) return super.damage(source, amount);
        if (state == State.STAGGERED) return false;

        if (!source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY) && amount >= getHealth()) {
            amount = Math.max(getHealth() - 1f, 0.01f);
        }
        boolean hit = super.damage(source, amount);
        if (hit && source.getAttacker() instanceof PlayerEntity hurtBy) {
            if (source.isIn(DamageTypeTags.IS_PROJECTILE)) rangedHits = Math.min(8, rangedHits + 1);
            else meleeHits = Math.min(8, meleeHits + 1);
            // УЧИТСЯ: если его слишком долго бьют вблизи -- появляется за спиной (не чаще раза в ~20 с)
            if (meleeHits >= 4 && glitchCd == 0 && state == State.HUNT && getWorld() instanceof ServerWorld sw2) {
                if (teleportBehind(sw2, hurtBy)) { glitchCd = 400; meleeHits = 2; say(hurtBy, Lines.GLITCH, true); }
            }
            if (!saidLow && getHealth() <= getMaxHealth() * 0.35f) { saidLow = true; say(hurtBy, Lines.LOWHP, true); }
            else if (random.nextInt(5) == 0) say(hurtBy, Lines.HURT, false);
        }
        if (hit && getHealth() <= getMaxHealth() * 0.25f && getWorld() instanceof ServerWorld sw) {
            PlayerEntity atk = source.getAttacker() instanceof PlayerEntity pe ? pe : null;
            enterStagger(sw, atk, true, STAGGER_TICKS);
        }
        return hit;
    }

    private void enterStagger(ServerWorld sw, PlayerEntity attacker, boolean drops, int ticks) {
        state = State.STAGGERED;
        saidLow = false;
        staggerTicks = ticks;
        getNavigation().stop();
        endRage();
        rageTicks = 0;
        PlayerEntity p = attacker != null ? attacker : sw.getClosestPlayer(getX(), getY(), getZ(), 300, true);
        Vec3d where = getPos();
        if (p != null) {
            if (drops) {
                PlayerProfile f = PlayerProfile.get(p);
                f.defeats++;
                Loot.give(p, Math.min(3, f.defeats), where);   // награды падают там, где его оглушили
            }
            BlockPos spot = findSpot(sw, p.getBlockPos(), 38, 44, random);
            if (spot != null) teleportTo(sw, spot);
            say(p, Lines.STAGGER, true);
        }
        setInvisible(true);
    }

    private void tickStagger(ServerWorld sw) {
        getNavigation().stop();
        if (--staggerTicks <= 0) {
            setInvisible(false);
            setHealth((float) (getMaxHealth() * 0.5));
            state = State.HUNT;
            lostTicks = 999;
            dashCd = 100;
            PlayerEntity back = sw.getClosestPlayer(getX(), getY(), getZ(), 300, true);
            if (back != null) say(back, Lines.BACK, true);
        }
    }

    // ========================= ВСПОМОГАТЕЛЬНОЕ =========================

    private void say(PlayerEntity to, String[] lines, boolean force) {
        if (!force && sayCd > 0) return;
        sayCd = 20 * 6;
        Lines.speak(to, Lines.pick(lines));
    }

    /** Случайное из запомненных мест, где игрок бывал (не слишком близко и не слишком далеко). */
    private Vec3d recallPlace(PlayerEntity prey) {
        Vec3d m = memory[random.nextInt(memory.length)];
        if (m == null) return null;
        double d = m.distanceTo(prey.getPos());
        return (d > 12 && d < 120) ? m : null;
    }

    private boolean teleportBehind(ServerWorld sw, PlayerEntity prey) {
        Vec3d back = prey.getRotationVector().multiply(1, 0, 1).normalize().multiply(-4);
        BlockPos p = findStandable(sw, BlockPos.ofFloored(prey.getPos().add(back)));
        if (p == null) return false;
        teleportTo(sw, p);
        return true;
    }

    private void teleportTo(ServerWorld sw, BlockPos p) {
        glitchTicks = 12;
        sw.spawnParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.1);
        refreshPositionAfterTeleport(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
        getNavigation().stop();
        setVelocity(Vec3d.ZERO);
        sw.spawnParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1, getZ(), 30, 0.3, 0.8, 0.3, 0.1);
        sw.playSound(null, p, SoundEvents.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 1f, 0.5f);
    }

    private void breakThrough(ServerWorld sw, PlayerEntity prey) {
        if (!sw.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING)) return;
        Vec3d d = prey.getPos().subtract(getPos());
        Vec3d h = new Vec3d(d.x, 0, d.z).normalize();
        boolean broke = false;
        for (int step = 1; step <= 2; step++) {
            for (int dy = 0; dy <= 2; dy++) {
                BlockPos p = BlockPos.ofFloored(getX() + h.x * step, getY() + dy, getZ() + h.z * step);
                if (canBreak(sw, p)) { sw.breakBlock(p, false, this); broke = true; }
            }
        }
        if (d.y > 2.0) {
            BlockPos up = getBlockPos().up(2);
            if (canBreak(sw, up)) { sw.breakBlock(up, false, this); broke = true; }
        }
        if (broke) sw.playSound(null, getBlockPos(), SoundEvents.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.HOSTILE, 1f, 0.7f);
    }

    private static boolean canBreak(World w, BlockPos p) {
        BlockState s = w.getBlockState(p);
        if (s.isAir() || s.hasBlockEntity() || !s.getFluidState().isEmpty()) return false;
        float h = s.getHardness(w, p);
        return h >= 0 && h <= 2.0f;       // только "мягкое": не руды, не обсидиан, не бедрок
    }

    // ----- поиск мест -----
    /** Тёмное место на кольце вокруг центра. */
    public static BlockPos findSpot(World w, BlockPos center, double minR, double maxR, Random rnd) {
        BlockPos best = null;
        int bestLight = 99;
        for (int i = 0; i < 30; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            double r = minR + rnd.nextDouble() * (maxR - minR);
            BlockPos base = center.add((int) (Math.cos(ang) * r), 0, (int) (Math.sin(ang) * r));
            if (!w.isChunkLoaded(base)) continue;
            BlockPos p = findStandable(w, base);
            if (p == null) continue;
            int light = w.getLightLevel(p);
            if (light < bestLight) { bestLight = light; best = p; }
            if (bestLight <= 3) break;
        }
        return best;
    }

    /** Место ВНЕ поля зрения игрока: засада. */
    public static BlockPos findSpotHidden(World w, BlockPos center, PlayerEntity p, double minR, double maxR, Random rnd) {
        BlockPos any = null;
        Vec3d v = p.getRotationVec(1f);
        double vl = Math.hypot(v.x, v.z);
        for (int i = 0; i < 30; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            double r = minR + rnd.nextDouble() * (maxR - minR);
            BlockPos base = center.add((int) (Math.cos(ang) * r), 0, (int) (Math.sin(ang) * r));
            if (!w.isChunkLoaded(base)) continue;
            BlockPos sp = findStandable(w, base);
            if (sp == null) continue;
            if (any == null) any = sp;
            double tx = sp.getX() + 0.5 - p.getX(), tz = sp.getZ() + 0.5 - p.getZ();
            double tl = Math.hypot(tx, tz);
            double dot = (vl < 1e-4 || tl < 1e-4) ? -1 : (v.x * tx + v.z * tz) / (vl * tl);
            if (dot < 0.1) return sp;
        }
        return any;
    }

    public static BlockPos findStandable(World w, BlockPos around) {
        for (int dy = 0; dy <= 8; dy++) {
            for (int s : new int[]{1, -1}) {
                BlockPos p = around.up(dy * s);
                if (isStandable(w, p)) return p;
            }
        }
        return null;
    }

    private static boolean isStandable(World w, BlockPos p) {
        return w.getBlockState(p).getCollisionShape(w, p).isEmpty()
                && w.getBlockState(p.up()).getCollisionShape(w, p.up()).isEmpty()
                && w.getFluidState(p).isEmpty()
                && w.getBlockState(p.down()).isSolidBlock(w, p.down());
    }

    // ========================= ПРОЧЕЕ =========================

    @Override public boolean handleFallDamage(float fallDistance, float multiplier, DamageSource source) { return false; }
    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
    @Override protected SoundEvent getAmbientSound() { return null; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENTITY_PLAYER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENTITY_ENDERMAN_DEATH; }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        setInvisible(false);
        state = State.HUNT;
    }
}
