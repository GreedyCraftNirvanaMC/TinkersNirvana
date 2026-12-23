/*
 * 根据 TinkersAntique 的工具、部件与材料行为适配 NeoForge。
 * SPDX-License-Identifier: LGPL-3.0-only
 * 来源与许可见 third_party/NOTICE.md。
 */
package com.gctn.tconstruct.tools;

import com.gctn.tconstruct.TinkersNirvana;
import com.gctn.tconstruct.init.TinkerDataComponents;
import com.gctn.tconstruct.tools.tools.AntiqueTool;
import com.gctn.tconstruct.tools.traits.AntiqueTraits;
import com.gctn.tconstruct.tools.traits.TinkerEffects;
import com.gctn.tconstruct.tools.traits.ToolTraits;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Rotations;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.function.Consumer;

/** 原版箭实体负责碰撞、保护事件、同步和掉落；附带工具数据用于材料词条。 */
public class AntiqueProjectile extends AbstractArrow implements net.minecraft.world.entity.projectile.ItemSupplier {
    public static final ResourceKey<DamageType> ENDERFERENCE_DAMAGE =
            ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(TinkersNirvana.MODID, "enderference_projectile"));
    private static final double VANILLA_MOTION_LIMIT = 3.9;
    private int groundedLife;
    private int flightTicks;
    private double launchSpeed;
    private float visualSpin;
    private float visualSpinSpeed;
    private boolean suppressNativeTrail;
    private static final EntityDataAccessor<ItemStack> TOOL =
            SynchedEntityData.defineId(AntiqueProjectile.class, EntityDataSerializers.ITEM_STACK);
    private static final Rotations NOT_EMBEDDED = new Rotations(0, 0, 0);
    private static final EntityDataAccessor<Rotations> IMPACT_ROTATION =
            SynchedEntityData.defineId(AntiqueProjectile.class, EntityDataSerializers.ROTATIONS);

    public AntiqueProjectile(EntityType<? extends AntiqueProjectile> type, Level level) { super(type, level); }

    public AntiqueProjectile(Level level, LivingEntity owner, ItemStack pickup, ItemStack tool) {
        this(level, owner, pickup, tool, ItemStack.EMPTY);
    }

    public AntiqueProjectile(Level level, LivingEntity owner, ItemStack pickup, ItemStack tool, ItemStack launcher) {
        // 合并词条的弹药只用于匠魂效果；原版武器来源必须是发射时的真实弓弩。
        super(ToolRanged.PROJECTILE.get(), owner, level, pickup, launcher.isEmpty() ? null : launcher);
        entityData.set(TOOL, tool.copy());
        ToolRanged.saveLauncher(this, launcher);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TOOL, ItemStack.EMPTY);
        builder.define(IMPACT_ROTATION, NOT_EMBEDDED);
    }

    public ItemStack traitTool() { return entityData.get(TOOL); }

    public boolean isCrossbowFallbackArrow() {
        return projectileAction() == ToolDefinition.Action.CROSSBOW;
    }
    @Override
    public ItemStack getItem() { return isCrossbowFallbackArrow() ? getPickupItemStackOrigin() : traitTool(); }
    @Override
    protected ItemStack getDefaultPickupItem() { return new ItemStack(Items.ARROW); }

    @Override
    protected ItemStack getPickupItem() {
        // 原版箭速度过低时会直接掉落此物品。匠魂弹药只能由 tryPickup 给已有弹药补充耐久，
        // 否则一次反弹就会额外掉落一件带有全部材料和强化的可修复工具。
        return getPickupItemStackOrigin().getItem() instanceof AntiqueTool ? ItemStack.EMPTY : super.getPickupItem();
    }

    @Override
    public boolean deflect(ProjectileDeflection deflection, Entity deflector, Entity owner, boolean deflectedByPlayer) {
        // 原版反弹会重设所有者，玩家所有的箭会被重新标为可拾取。分裂和免消耗弹药不能因此回收。
        boolean disallowed = pickup == Pickup.DISALLOWED;
        boolean deflected = super.deflect(deflection, deflector, owner, deflectedByPlayer);
        if (disallowed) { pickup = Pickup.DISALLOWED; }
        return deflected;
    }

    public Rotations impactRotation() { return entityData.get(IMPACT_ROTATION); }

    public boolean isEmbedded() { return inGround || impactRotation().getZ() != 0; }

    public float visualSpin(float partialTick) {
        return visualSpin + (isEmbedded() ? 0 : visualSpinSpeed * partialTick);
    }

    void recordLaunchSpeed() { launchSpeed = getDeltaMovement().length(); }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        // 生成包设置朝向后初始化上一帧，首帧直接沿发射方向渲染。
        setOldPosAndRot();
    }

    @Override
    public void sendPairingData(ServerPlayer player, Consumer<CustomPacketPayload> packets) {
        super.sendPairingData(player, packets);
        Vec3 motion = getDeltaMovement();
        if (needsFullMotion(motion.x, motion.y, motion.z)) {
            packets.accept(new ProjectileMotion(getId(), motion));
        }
    }

    @Override
    public void lerpMotion(double x, double y, double z) {
        // 原版每轴速度封顶为 3.9。忽略被截断的包，避免覆盖同一弹体的完整速度。
        if (!needsFullMotion(x, y, z)) {
            super.lerpMotion(x, y, z);
        }
    }

    void applyFullMotion(Vec3 motion) {
        super.lerpMotion(motion.x, motion.y, motion.z);
    }

    private static boolean needsFullMotion(double x, double y, double z) {
        return Math.abs(x) >= VANILLA_MOTION_LIMIT || Math.abs(y) >= VANILLA_MOTION_LIMIT || Math.abs(z) >= VANILLA_MOTION_LIMIT;
    }

    private void resolveEntityHit(EntityHitResult hit) {
        if (!(level() instanceof ServerLevel serverLevel) || !(hit.getEntity() instanceof EnderMan enderman)) {
            super.onHitEntity(hit);
            return;
        }
        boolean affected = enderman.hasEffect(TinkerEffects.ENDERFERENCE);
        if (!affected && !AntiqueTraits.has(traitTool(), "enderference")) {
            super.onHitEntity(hit);
            return;
        }
        if (getPierceLevel() > 0 && piercingIgnoreEntityIds != null && piercingIgnoreEntityIds.size() > getPierceLevel()) {
            super.onHitEntity(hit);
            return;
        }
        if (!affected) {
            enderman.addEffect(new MobEffectInstance(TinkerEffects.ENDERFERENCE, 100, 1));
            if (!enderman.hasEffect(TinkerEffects.ENDERFERENCE)) {
                super.onHitEntity(hit);
                return;
            }
        }

        Entity owner = getOwner();
        Entity attacker = owner == null ? this : owner;
        DamageSource arrow = damageSources().arrow(this, attacker);
        ItemStack weapon = getWeaponItem();
        double damage = getBaseDamage();
        if (weapon != null) {
            damage = EnchantmentHelper.modifyDamage(serverLevel, weapon, enderman, arrow, (float) damage);
        }
        int amount = Mth.ceil(Mth.clamp((float) getDeltaMovement().length() * damage, 0D, Integer.MAX_VALUE));
        if (getPierceLevel() > 0) {
            // 复用原版的穿透记录，使反弹后不会再次命中同一个实体。
            if (piercingIgnoreEntityIds == null) { piercingIgnoreEntityIds = new IntOpenHashSet(5); }
            if (piercedAndKilledEntities == null) { piercedAndKilledEntities = new ArrayList<>(5); }
            piercingIgnoreEntityIds.add(enderman.getId());
        }
        if (isCritArrow()) {
            amount = (int) Math.min((long) amount + random.nextInt(amount / 2 + 2), Integer.MAX_VALUE);
        }
        if (owner instanceof LivingEntity living) {
            living.setLastHurtMob(enderman);
        }

        // 只替换受干扰末影人的伤害来源，其余命中继续交给原版箭。
        DamageSource direct = damageSources().source(ENDERFERENCE_DAMAGE, this, attacker);
        int priorFire = enderman.getRemainingFireTicks();
        if (isOnFire() && enderman.getType() != EntityType.ENDERMAN) {
            enderman.igniteForSeconds(5F);
        }
        if (enderman.hurt(direct, amount)) {
            if (projectileAction() != ToolDefinition.Action.SHURIKEN) {
                enderman.setArrowCount(enderman.getArrowCount() + 1);
            }
            doPostHurtEffects(enderman);
            playSound(SoundEvents.ARROW_HIT, 1F, 1F);
            discard();
            return;
        }
        if (!affected) {
            enderman.removeEffect(TinkerEffects.ENDERFERENCE);
        }
        enderman.setRemainingFireTicks(priorFire);
        deflect(ProjectileDeflection.REVERSE, enderman, getOwner(), false);
        setDeltaMovement(getDeltaMovement().scale(.2));
        if (getDeltaMovement().lengthSqr() < 1.0E-7) {
            if (pickup == Pickup.ALLOWED) {
                spawnAtLocation(getPickupItem(), .1F);
            }
            discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (isCrossbowFallbackArrow()) {
            super.onHitEntity(hit);
            return;
        }
        if (!level().isClientSide && getOwner() instanceof LivingEntity attacker && hit.getEntity() instanceof LivingEntity target) {
            AntiqueTraits.shockingHit(traitTool(), attacker, target);
        }
        double speed = getDeltaMovement().length();
        if (launchSpeed <= 0 || speed <= 0 || level().isClientSide) {
            resolveEntityHit(hit);
            return;
        }
        // 怀古按发射时的蓄力计算伤害。原版碰撞仍会乘以当前速度，所以先抵消这个倍率。
        // 满弓的暴击标记用于粒子，伤害只在射手满足怀古的坠落判定时增加。
        double normalDamage = getBaseDamage();
        boolean fullDraw = isCritArrow();
        double critical = 1;
        if (getOwner() instanceof LivingEntity owner && owner.fallDistance > 0 && !owner.onGround()
                && !owner.onClimbable() && !owner.isInWater()
                && !owner.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) && !owner.isPassenger()) {
            critical = 1.5;
        }
        setBaseDamage(normalDamage * launchSpeed / speed * critical);
        setCritArrow(false);
        try {
            resolveEntityHit(hit);
        } finally {
            setBaseDamage(normalDamage);
            setCritArrow(fullDraw);
        }
    }

    @Override
    protected void doPostHurtEffects(LivingEntity target) {
        super.doPostHurtEffects(target);
        if (!isCrossbowFallbackArrow() && !level().isClientSide && getOwner() instanceof LivingEntity owner) {
            ToolModifiers.applyExtraKnockback(traitTool(), target, owner);
            ToolTraits.forEach(traitTool(), (trait, level) -> trait.afterHit(traitTool(), level, target, owner));
            ToolModifiers.afterHit(traitTool(), target, owner);
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("TinkerGroundedLife", groundedLife);
        if (launchSpeed > 0) { tag.putDouble("TinkerLaunchSpeed", launchSpeed); }
        if (!traitTool().isEmpty()) { tag.put("TinkerTool", traitTool().save(registryAccess())); }
        if (inGround) { tag.put("TinkerImpactRotation", impactRotation().save()); }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        groundedLife = Math.max(0, tag.contains("TinkerGroundedLife") ? tag.getInt("TinkerGroundedLife") : tag.getShort("life"));
        launchSpeed = tag.getDouble("TinkerLaunchSpeed");
        entityData.set(TOOL, ItemStack.parseOptional(registryAccess(), tag.getCompound("TinkerTool")));
        var savedImpact = tag.getList("TinkerImpactRotation", Tag.TAG_FLOAT);
        entityData.set(IMPACT_ROTATION, !inGround ? NOT_EMBEDDED : savedImpact.size() == 3
                ? new Rotations(savedImpact) : new Rotations(getXRot(), getYRot(), 1));
    }

    @Override
    public boolean isCritArrow() {
        return !suppressNativeTrail && super.isCritArrow();
    }

    @Override
    public void tick() {
        boolean flight = !inGround && !isNoPhysics();
        boolean wet = isInWater();
        double gravity = isNoGravity() ? 0 : getGravity();
        Vec3 incoming = getDeltaMovement();
        Vec3 flightStart = position();
        boolean fallback = isCrossbowFallbackArrow();
        boolean criticalTrail = level().isClientSide && flight && isCritArrow();
        suppressNativeTrail = criticalTrail;
        try {
            super.tick();
        } finally {
            suppressNativeTrail = false;
        }
        if (!level().isClientSide && !inGround && impactRotation().getZ() != 0) {
            entityData.set(IMPACT_ROTATION, NOT_EMBEDDED);
        }
        if (level().isClientSide && flight && !isEmbedded()) {
            if (visualSpinSpeed == 0 && incoming.lengthSqr() > .001 && traitTool().getItem() instanceof AntiqueTool ammo) {
                visualSpinSpeed = switch (ammo.definition().action()) {
                    case ARROW -> Math.max(1, (int) (incoming.length() * 80 / 3));
                    case SHURIKEN -> 20;
                    default -> 0;
                };
            }
            visualSpin = (visualSpin + visualSpinSpeed) % 360;
        }
        if (inGround || isRemoved()) {
            flightTicks = 0;
            return;
        }
        groundedLife = 0;
        if (flight && incoming.dot(getDeltaMovement()) > 0) {
            flightTicks++;
            if (!fallback) {
                updateFlight(wet, gravity);
            }
            if (criticalTrail) {
                addCriticalTrail(flightStart);
            }
        } else {
            flightTicks = 0;
        }
        if (!fallback && !inGround && !isRemoved()) {
            ToolTraits.forEach(traitTool(), (trait, level) -> trait.onProjectileTick(traitTool(), level, this));
        }

        if (!level().isClientSide && !inGround && !isRemoved()
                && (hasImpulse || hurtMarked || tickCount % ToolRanged.PROJECTILE_UPDATE_INTERVAL == 0)) {
            // 定期修正高速预测，速度降回原版可表示的范围后由原版重新接管。
            Vec3 motion = getDeltaMovement();
            if (needsFullMotion(motion.x, motion.y, motion.z)) {
                PacketDistributor.sendToPlayersTrackingEntity(this, new ProjectileMotion(getId(), motion));
            }
        }
    }

    private void addCriticalTrail(Vec3 start) {
        Vec3 traveled = position().subtract(start);
        Vec3 drift = traveled.normalize().scale(-.18);
        Entity owner = getOwner();
        Vec3 eyes = owner == null ? null : owner.getEyePosition();
        for (int index = 0; index < 4; index++) {
            Vec3 particle = start.add(traveled.scale(index / 4.0));
            // 原版尾迹的反向漂移随弹速增加，可能飞回镜头。只在射手几格外生成低速尾迹。
            if (eyes == null || particle.distanceToSqr(eyes) >= 9) {
                level().addParticle(ParticleTypes.CRIT, particle.x, particle.y, particle.z, drift.x, drift.y + .08, drift.z);
            }
        }
    }

    private void updateFlight(boolean wet, double gravity) {
        boolean hovering = AntiqueTraits.has(traitTool(), "hovering", "onProjectileTick");
        boolean endspeed = AntiqueTraits.has(traitTool(), "endspeed", "onProjectileTick");
        double nativeDrag = wet ? getWaterInertia() : .99F;
        if (endspeed) {
            setDeltaMovement(getDeltaMovement().scale(1 / nativeDrag).add(0, -getDefaultGravity() / 250, 0));
            if (flightTicks > 1) {
                advanceEndspeed();
            }
        } else if (hovering || !wet && slowdown() != .01) {
            double drag = hovering ? .99 : 1 - slowdown();
            double fall = hovering ? gravity * .05 : gravity;
            setDeltaMovement(getDeltaMovement().add(0, gravity, 0).scale(drag / nativeDrag).add(0, -fall, 0));
        }
    }

    private void advanceEndspeed() {
        double traveledSquared = 0;
        double particleTravel = 0;
        while (!inGround && !isRemoved() && traveledSquared < 40) {
            Vec3 start = position();
            Vec3 step = getDeltaMovement();
            Vec3 end = start.add(step);
            double distanceSquared = step.lengthSqr();
            // 沿实际弹道逐段碰撞，保留各段的原版投射物事件，且不为加速飞行加载区块。
            if (distanceSquared < .001 || !level().hasChunkAt(BlockPos.containing(end))) {
                break;
            }
            HitResult hit = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            EntityHitResult entityHit = findHitEntity(start, hit.getType() == HitResult.Type.MISS ? end : hit.getLocation());
            if (entityHit != null) {
                if (entityHit.getEntity() instanceof Player victim && getOwner() instanceof Player owner && !owner.canHarmPlayer(victim)) {
                    break;
                }
                hit = entityHit;
            }
            if (hit.getType() != HitResult.Type.MISS) {
                if (EventHooks.onProjectileImpact(this, hit)) {
                    setPos(end);
                    break;
                }
                ProjectileDeflection deflection = hitTargetOrDeflectSelf(hit);
                hasImpulse = true;
                if (inGround) {
                    setPos(position().add(getDeltaMovement()));
                }
                if (deflection != ProjectileDeflection.NONE || inGround || isRemoved() || step.dot(getDeltaMovement()) <= 0) {
                    break;
                }
            }
            setPos(end);
            checkInsideBlocks();
            setDeltaMovement(getDeltaMovement().add(0, -getDefaultGravity() / 250, 0));
            traveledSquared += distanceSquared;
            particleTravel += distanceSquared;
            if (level().isClientSide && particleTravel > .3) {
                level().addParticle(ParticleTypes.PORTAL, getX(), getY(), getZ(), 0, 0, 0);
                particleTravel = 0;
            }
        }
        updateRotation();
    }

    private ToolDefinition.Action projectileAction() {
        return traitTool().getItem() instanceof AntiqueTool tool ? tool.definition().action() : ToolDefinition.Action.ARROW;
    }

    private double slowdown() {
        return switch (projectileAction()) {
            case BOLT -> .015;
            case SHURIKEN -> .05;
            default -> .01;
        };
    }

    @Override
    protected double getDefaultGravity() {
        return switch (projectileAction()) {
            case BOLT -> .065;
            case SHURIKEN -> (tickCount / 10) * .04;
            default -> super.getDefaultGravity();
        };
    }

    @Override protected void tickDespawn() {
        if (isCrossbowFallbackArrow()) {
            super.tickDespawn();
            return;
        }
        int limit = com.gctn.tconstruct.Config.PROJECTILE_DESPAWN.get();
        if (ToolModifiers.level(traitTool(), "reinforced") >= 5) { limit = Math.max(1, limit / 10); }
        if (++groundedLife >= limit) { discard(); }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        Vec3 incoming = getDeltaMovement();
        super.onHitBlock(result);
        if (isCrossbowFallbackArrow()) {
            return;
        }
        if (!level().isClientSide && inGround) {
            // 极近的碰撞可能早于客户端第一刻飞行。同步实际入墙方向，第三轴标记方向有效。
            float pitch = (float) (Mth.atan2(incoming.y, incoming.horizontalDistance()) * Mth.RAD_TO_DEG);
            float yaw = (float) (Mth.atan2(incoming.x, incoming.z) * Mth.RAD_TO_DEG);
            entityData.set(IMPACT_ROTATION, new Rotations(pitch, yaw, 1));
        }
        ToolTraits.forEach(traitTool(), (trait, level) -> trait.onProjectileHitBlock(traitTool(), level, this, result));
    }

    @Override
    protected float getWaterInertia() {
        if (isCrossbowFallbackArrow()) {
            return super.getWaterInertia();
        }
        return (float) (ToolModifiers.level(traitTool(), "fins") > 0 ? 1 - slowdown() * .8 : (1 - slowdown()) * .6);
    }

    @Override
    protected boolean tryPickup(Player player) {
        ItemStack recovered = getPickupItemStackOrigin();
        if (pickup != Pickup.ALLOWED || !(recovered.getItem() instanceof AntiqueTool ammo)) {
            return super.tryPickup(player);
        }
        var expected = TinkerDataComponents.getMaterialTag(recovered);
        if (restoreAmmo(player.getMainHandItem(), ammo, expected) || restoreAmmo(player.getOffhandItem(), ammo, expected)) {
            return true;
        }
        for (ItemStack candidate : player.getInventory().items) {
            if (restoreAmmo(candidate, ammo, expected)) {
                return true;
            }
        }
        return false;
    }

    private static boolean restoreAmmo(ItemStack candidate, AntiqueTool ammo, CompoundTag expected) {
        if (!candidate.is(ammo) || !candidate.isDamaged()) {
            return false;
        }
        var actual = TinkerDataComponents.getMaterialTag(candidate);
        if (!expected.getCompound("Modifiers").equals(actual.getCompound("Modifiers"))) {
            return false;
        }
        for (ToolDefinition.Part part : ammo.definition().parts()) {
            if (!expected.getString(part.key()).equals(actual.getString(part.key()))) {
                return false;
            }
        }
        // 修复次数和材料定义缓存会变化，但不会改变弹药属于哪一组部件和强化。
        candidate.setDamageValue(Math.max(0, candidate.getDamageValue() - ToolRanged.AMMO_DURABILITY));
        return true;
    }
}
