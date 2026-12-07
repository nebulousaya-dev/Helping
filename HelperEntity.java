package com.claudex;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.*;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.*;

/** NPC-помощник: ходит за хозяином, дерётся с монстрами и добывает выбранные ресурсы. */
public class HelperEntity extends PathAwareEntity {
    public enum Mode { FOLLOW, STAY, GATHER }

    public UUID ownerUuid;
    public Mode mode = Mode.FOLLOW;
    public final EnumSet<Target> targets = EnumSet.noneOf(Target.class);

    // Анимации (синхронизируются на клиент)
    public static final int ANIM_NONE = 0, ANIM_WAVE = 1, ANIM_CHEER = 2, ANIM_LEAP = 3, ANIM_MINE = 4;
    private static final TrackedData<Integer> ANIM = DataTracker.registerData(HelperEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private int animTicks;
    private boolean wasFar;

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(ANIM, 0);
    }

    public int getAnim() { return dataTracker.get(ANIM); }

    public void playAnim(int anim, int ticks) {
        dataTracker.set(ANIM, anim);
        animTicks = ticks;
    }

    private BlockPos breakPos;
    private int breakProgress, stuck;
    private final Set<BlockPos> failed = new HashSet<>();

    public HelperEntity(EntityType<? extends HelperEntity> type, World world) {
        super(type, world);
        setPersistent();
    }

    public static DefaultAttributeContainer.Builder createHelperAttributes() {
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 30.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.30)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 5.0)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void initGoals() {
        goalSelector.add(0, new SwimGoal(this));
        goalSelector.add(1, new CombatGoal(this));
        goalSelector.add(2, new FollowOwnerGoal(this));
        goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 8.0f));
        goalSelector.add(4, new LookAroundGoal(this));
        targetSelector.add(1, new ActiveTargetGoal<>(this, HostileEntity.class, true));
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return !(target instanceof CreeperEntity) && super.canTarget(target);
    }

    public ServerPlayerEntity owner() {
        if (ownerUuid == null || !(getWorld() instanceof ServerWorld sw)) return null;
        ServerPlayerEntity p = sw.getServer().getPlayerManager().getPlayer(ownerUuid);
        return (p != null && p.getWorld() == getWorld()) ? p : null;
    }

    public void setBehavior(Mode m, Collection<Target> t) {
        mode = m;
        targets.clear();
        if (t != null) targets.addAll(t);
        resetBreak();
        getNavigation().stop();
        setTarget(null);
    }

    private void resetBreak() { breakPos = null; breakProgress = 0; stuck = 0; }

    @Override
    public void tick() {
        super.tick();
        if (getWorld().isClient) return;
        if (animTicks > 0 && --animTicks == 0) dataTracker.set(ANIM, ANIM_NONE);
        if (age == 5) playAnim(ANIM_WAVE, 50); // приветствие при появлении
        ServerPlayerEntity o = owner();
        if (o != null) {
            double d2 = squaredDistanceTo(o);
            if (d2 > 256) wasFar = true;
            else if (wasFar && d2 < 36) { wasFar = false; playAnim(ANIM_WAVE, 40); }
        }
        if (mode == Mode.GATHER) gatherTick();
    }

    private boolean matchesAny(BlockState s) {
        for (Target t : targets) if (t.matchesBlock(s)) return true;
        return false;
    }

    private void hold(ItemStack s) {
        if (!getMainHandStack().isOf(s.getItem())) {
            equipStack(EquipmentSlot.MAINHAND, s);
            setEquipmentDropChance(EquipmentSlot.MAINHAND, 0.0f);
        }
    }

    private void gatherTick() {
        ServerPlayerEntity owner = owner();
        if (owner == null) return;

        LivingEntity tgt = getTarget();
        if (tgt != null && tgt.isAlive()) { hold(new ItemStack(Items.IRON_SWORD)); return; }

        collectDrops(owner);
        if (age % 1200 == 0) failed.clear();

        if (breakPos != null) {
            BlockState st = getWorld().getBlockState(breakPos);
            if (!matchesAny(st)) { resetBreak(); return; }
            Vec3d c = Vec3d.ofCenter(breakPos);
            hold(new ItemStack(st.isIn(BlockTags.LOGS) ? Items.IRON_AXE : Items.IRON_PICKAXE));
            if (getEyePos().squaredDistanceTo(c) <= 16.0) {
                getNavigation().stop();
                getLookControl().lookAt(c.x, c.y, c.z);
                playAnim(ANIM_MINE, 4);
                if (breakProgress % 6 == 0) swingHand(Hand.MAIN_HAND);
                if (++breakProgress >= (st.isIn(BlockTags.LOGS) ? 25 : 40)) {
                    mine(owner, breakPos, st);
                    resetBreak();
                }
            } else {
                if (++stuck > 240) { failed.add(breakPos.toImmutable()); resetBreak(); return; }
                if (stuck % 10 == 1) getNavigation().startMovingTo(c.x, c.y, c.z, 1.1);
            }
            return;
        }

        hold(new ItemStack(Items.IRON_SWORD));
        if (age % 20 == 0) {
            breakPos = findBlock();
            if (breakPos == null && targets.contains(Target.FOOD)) {
                LivingEntity a = findAnimal();
                if (a != null) setTarget(a);
            }
        }
    }

    private BlockPos findBlock() {
        BlockPos c = getBlockPos();
        BlockPos.Mutable m = new BlockPos.Mutable();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        int R = 20;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) for (int y = -8; y <= 8; y++) {
            m.set(c.getX() + x, c.getY() + y, c.getZ() + z);
            BlockState s = getWorld().getBlockState(m);
            if (s.isAir() || !matchesAny(s)) continue;
            if (failed.contains(m)) continue;
            double d = c.getSquaredDistance(m);
            if (d < bestD) { bestD = d; best = m.toImmutable(); }
        }
        return best;
    }

    private LivingEntity findAnimal() {
        Box box = getBoundingBox().expand(16);
        List<AnimalEntity> l = getWorld().getEntitiesByClass(AnimalEntity.class, box,
                a -> a.isAlive() && Target.FOOD.matchesEntity(a));
        AnimalEntity best = null;
        for (AnimalEntity a : l) if (best == null || squaredDistanceTo(a) < squaredDistanceTo(best)) best = a;
        return best;
    }

    private void mine(ServerPlayerEntity owner, BlockPos pos, BlockState st) {
        ServerWorld sw = (ServerWorld) getWorld();
        ItemStack tool = new ItemStack(st.isIn(BlockTags.LOGS) ? Items.DIAMOND_AXE : Items.DIAMOND_PICKAXE);
        List<ItemStack> drops = Block.getDroppedStacks(st, sw, pos, sw.getBlockEntity(pos), this, tool);
        sw.breakBlock(pos, false, this);
        for (ItemStack s : drops) owner.getInventory().offerOrDrop(s);
        owner.sendMessage(Text.literal("Помощник добыл: " + st.getBlock().getName().getString()), true);
    }

    private void collectDrops(ServerPlayerEntity owner) {
        if (!targets.contains(Target.FOOD)) return;
        for (ItemEntity ie : getWorld().getEntitiesByClass(ItemEntity.class, getBoundingBox().expand(2.5), e -> e.isAlive())) {
            owner.getInventory().offerOrDrop(ie.getStack().copy());
            ie.discard();
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        ServerPlayerEntity o = owner();
        if (o != null) o.sendMessage(Text.literal("Помощник погиб. Призовите нового: /helper spawn"), false);
        super.onDeath(source);
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound n) {
        super.writeCustomDataToNbt(n);
        if (ownerUuid != null) n.putUuid("Owner", ownerUuid);
        n.putString("Mode", mode.name());
        int m = 0;
        for (Target t : targets) m |= 1 << t.ordinal();
        n.putInt("Targets", m);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound n) {
        super.readCustomDataFromNbt(n);
        if (n.containsUuid("Owner")) ownerUuid = n.getUuid("Owner");
        try { mode = Mode.valueOf(n.getString("Mode")); } catch (Exception e) { mode = Mode.FOLLOW; }
        int m = n.getInt("Targets");
        targets.clear();
        for (Target t : Target.values()) if ((m >> t.ordinal() & 1) != 0) targets.add(t);
    }

    static class FollowOwnerGoal extends Goal {
        private final HelperEntity h;
        private int recalc;

        FollowOwnerGoal(HelperEntity h) {
            this.h = h;
            setControls(EnumSet.of(Goal.Control.MOVE));
        }

        private boolean active() {
            return h.mode == Mode.FOLLOW
                    || (h.mode == Mode.GATHER && h.breakPos == null && h.getTarget() == null);
        }

        @Override public boolean canStart() {
            ServerPlayerEntity o = h.owner();
            return active() && o != null && h.squaredDistanceTo(o) > 25.0;
        }

        @Override public boolean shouldContinue() {
            ServerPlayerEntity o = h.owner();
            return active() && o != null && h.squaredDistanceTo(o) > 6.0;
        }

        @Override public void tick() {
            ServerPlayerEntity o = h.owner();
            if (o == null) return;
            if (h.squaredDistanceTo(o) > 400.0) {
                h.refreshPositionAndAngles(o.getX(), o.getY(), o.getZ(), o.getYaw(), 0);
                h.getNavigation().stop();
            } else if (--recalc <= 0) {
                recalc = 10;
                h.getNavigation().startMovingTo(o, 1.2);
            }
        }

        @Override public void stop() { h.getNavigation().stop(); }
    }

    /** Боевой стиль: прыжок на врага с 3-4 блоков, комбо из ударов, прыжок-крит и отскок. */
    static class CombatGoal extends Goal {
        private final HelperEntity h;
        private LivingEntity target;
        private int attackCd, leapCd, retreatTicks, combo, comboTimer, leapTicks, recalc;
        private boolean leapHit;

        CombatGoal(HelperEntity h) {
            this.h = h;
            setControls(EnumSet.of(Goal.Control.MOVE, Goal.Control.LOOK));
        }

        @Override public boolean canStart() {
            LivingEntity t = h.getTarget();
            return t != null && t.isAlive();
        }

        @Override public boolean shouldContinue() { return canStart(); }

        @Override public void start() { target = h.getTarget(); }

        @Override public void stop() {
            if (target != null && !target.isAlive()) h.playAnim(ANIM_CHEER, 30); // победный танец
            target = null;
            combo = 0; retreatTicks = 0; leapTicks = 0;
            h.getNavigation().stop();
        }

        @Override public void tick() {
            LivingEntity t = h.getTarget();
            if (t == null) return;
            target = t;
            if (attackCd > 0) attackCd--;
            if (leapCd > 0) leapCd--;
            if (comboTimer > 0 && --comboTimer == 0) combo = 0;
            double d = Math.sqrt(h.squaredDistanceTo(t));
            h.getLookControl().lookAt(t, 30f, 30f);

            // отскок на 3-4 блока после финального удара
            if (retreatTicks > 0) {
                retreatTicks--;
                if (retreatTicks % 8 == 0) {
                    Vec3d away = new Vec3d(h.getX() - t.getX(), 0, h.getZ() - t.getZ()).normalize().multiply(5);
                    h.getNavigation().startMovingTo(h.getX() + away.x, h.getY(), h.getZ() + away.z, 1.4);
                }
                return;
            }

            // прыжок-бросок: удар в полёте
            if (leapTicks > 0) {
                leapTicks--;
                h.playAnim(ANIM_LEAP, 3);
                if (!leapHit && d <= 2.6) { leapHit = true; strike(t, true, false); }
                if (h.isOnGround() && leapTicks < 12) leapTicks = 0;
                return;
            }

            if (d > 4.6) {
                if (--recalc <= 0) { recalc = 8; h.getNavigation().startMovingTo(t, 1.3); }
                return;
            }
            if (d >= 3.0 && leapCd <= 0 && h.isOnGround() && h.canSee(t)) { leap(t); return; }
            if (d > 2.4) {
                if (--recalc <= 0) { recalc = 6; h.getNavigation().startMovingTo(t, 1.3); }
                return;
            }

            // ближний бой: два обычных удара, третий - прыжок с критом и отскок
            h.getNavigation().stop();
            if (attackCd <= 0) {
                combo++;
                comboTimer = 40;
                if (combo >= 3) {
                    if (h.isOnGround()) {
                        Vec3d v = h.getVelocity();
                        h.setVelocity(v.x, 0.42, v.z);
                        h.velocityModified = true;
                    }
                    strike(t, true, true);
                    combo = 0;
                    retreatTicks = 24;
                    attackCd = 30;
                } else {
                    strike(t, false, false);
                    attackCd = 12;
                }
            }
        }

        private void leap(LivingEntity t) {
            Vec3d dir = new Vec3d(t.getX() - h.getX(), 0, t.getZ() - h.getZ()).normalize().multiply(0.6);
            h.setVelocity(dir.x, 0.45, dir.z);
            h.velocityModified = true;
            leapCd = 70;
            leapTicks = 18;
            leapHit = false;
            h.playAnim(ANIM_LEAP, 18);
        }

        private void strike(LivingEntity t, boolean crit, boolean finisher) {
            h.swingHand(Hand.MAIN_HAND);
            if (!crit) { h.tryAttack(t); return; }
            float base = (float) h.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
            t.damage(h.getDamageSources().mobAttack(h), base * (finisher ? 1.8f : 1.5f));
            if (finisher) t.takeKnockback(0.8, h.getX() - t.getX(), h.getZ() - t.getZ());
            h.getWorld().playSound(null, h.getBlockPos(), SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.NEUTRAL, 1.0f, 1.0f);
            if (h.getWorld() instanceof ServerWorld sw)
                sw.spawnParticles(ParticleTypes.CRIT, t.getX(), t.getBodyY(0.5), t.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
        }
    }
}
