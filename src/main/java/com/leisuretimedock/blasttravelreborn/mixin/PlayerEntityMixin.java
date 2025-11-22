package com.leisuretimedock.blasttravelreborn.mixin;

import com.leisuretimedock.blasttravelreborn.BlastTravelReborn;
import com.leisuretimedock.blasttravelreborn.intfc.NoDragEntity;
import com.leisuretimedock.blasttravelreborn.network.BTRNetwork;
import com.leisuretimedock.blasttravelreborn.network.toServer.StopCannonFlightServerPayload;
import com.leisuretimedock.blasttravelreborn.util.PlayerEntityDuck;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerEntityMixin extends LivingEntity implements PlayerEntityDuck {

    @Shadow
    public abstract boolean isLocalPlayer();
    @Shadow
    public abstract Abilities getAbilities();
    @Shadow public abstract boolean isSpectator();

    @Unique
    private static final EntityDimensions CANNON_FLIGHT_DIMENSIONS = EntityDimensions.scalable(0.6f, 0.6f);
    @Unique
    private Vec3 blasttravel$vel = Vec3.ZERO;
    @Unique
    private Vec3 blasttravel$trackingVel = Vec3.ZERO;
    @Unique
    private Vec3 blasttravel$prevVel = Vec3.ZERO;
    @Unique
    private boolean blasttravel$inCannonFlight = false;
    @Unique
    private boolean blasttravel$cancelFallDamage = false;
    @Unique
    private int blasttravel$ticksFlying = 0;

    @Unique
    private Vec3 blasttravel$flightStartPos = Vec3.ZERO;
    @Unique
    private boolean blasttravel$wasInWater = false;

    @Unique
    private boolean blasttravel$shouldStopFlight = false;

    protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, Level world) {
        super(entityType, world);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void blasttravel$beginTick(CallbackInfo ci) {
        this.blasttravel$prevVel = this.isLocalPlayer() ? blasttravel$vel : blasttravel$trackingVel;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void blasttravel$endTick(CallbackInfo ci) {
        var self = (Player) (Object) this;
        this.blasttravel$vel = self.position().subtract(self.xo, self.yo, self.zo);

        if (this.blasttravel$inCannonFlight()) {
            this.noPhysics = true;

            // 记录飞行开始位置（只在开始时记录一次）
            if (this.blasttravel$ticksFlying == 0) {
                this.blasttravel$flightStartPos = self.position();
                this.blasttravel$wasInWater = self.isInWater();
            }

            // 检查撞墙情况
            boolean hitWall = ((NoDragEntity) this).blasttravel$hasHitWall();

            if (!self.level().isClientSide()) {
                var vel = self.getDeltaMovement();
                var frontBox = self.getBoundingBox().expandTowards(0.2, 0.2, 0.2);
                for (var entity : self.level().getEntities(EntityTypeTest.forClass(LivingEntity.class), frontBox, entity -> entity != self)) {
                    if (!entity.isInvulnerable()) {
                        DamageSource source = self.damageSources().source(
                                ResourceKey.create(Registries.DAMAGE_TYPE, BlastTravelReborn.id("cannon")), self);
                        entity.hurt(source, (float)(vel.length() * 4));
                    }
                }
            }

            // ========== 关键修改：增强停止条件检测（服务端安全版本） ==========
            boolean shouldStop = false;
            if (this.blasttravel$ticksFlying > 8) {
                // 方法1：使用能力系统检测飞行状态（服务端安全）
                if (self.getAbilities().flying) {
                    shouldStop = true;
                }

                // 方法2：检测鞘翅状态（服务端安全）
                if (self.isFallFlying() && !self.onGround()) {
                    shouldStop = true;
                }

                // 方法3：通过接口检测停止标志
                if (this.blasttravel$shouldStopFlight) {
                    shouldStop = true;
                    this.blasttravel$shouldStopFlight = false;
                }

                // 额外检查：如果玩家几乎没有移动，也停止飞行（防止卡在原地）
                double distanceMoved = self.position().distanceTo(this.blasttravel$flightStartPos);
                if (this.blasttravel$ticksFlying > 40 && distanceMoved < 3.0) {
                    shouldStop = true;
                }

                // 在水中停留时间过长也停止（模拟浮力或阻力）
                if (self.isInWater() && this.blasttravel$ticksFlying > 60) {
                    shouldStop = true;
                }
            }

            if (shouldStop) {
                this.blasttravel$setCannonFlight(false);
                if (self.isLocalPlayer()) {
                    BTRNetwork.CHANNEL.sendToServer(new StopCannonFlightServerPayload(self.onGround() || hitWall));
                }
            }
            // ========== 停止条件结束 ==========

            // 客户端粒子效果
            if (self.level().isClientSide() && this.blasttravel$ticksFlying % 2 == 0) {
                // 在玩家身后生成烟雾粒子，模拟飞行轨迹
                Vec3 lookAngle = self.getLookAngle();
                Vec3 particlePos = self.position()
                        .subtract(lookAngle.multiply(0.5, 0.5, 0.5)) // 在身后生成
                        .add(0, self.getEyeHeight() * 0.5, 0); // 稍微偏上

                // 添加随机偏移使粒子更自然
                double randomOffsetX = (self.getRandom().nextDouble() - 0.5) * 0.3;
                double randomOffsetY = (self.getRandom().nextDouble() - 0.5) * 0.3;
                double randomOffsetZ = (self.getRandom().nextDouble() - 0.5) * 0.3;

                particlePos = particlePos.add(randomOffsetX, randomOffsetY, randomOffsetZ);

                // 生成粒子
                self.level().addParticle(
                        ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        particlePos.x, particlePos.y, particlePos.z,
                        0, 0.02, 0
                );

                // 在高速飞行时添加更多粒子
                if (self.getDeltaMovement().length() > 1.5) {
                    self.level().addParticle(
                            ParticleTypes.SMOKE,
                            particlePos.x, particlePos.y - 0.2, particlePos.z,
                            randomOffsetX * 0.1, 0.01, randomOffsetZ * 0.1
                    );
                }
            }

            this.blasttravel$ticksFlying++;
        } else {
            this.blasttravel$ticksFlying = 0;
            if(!self.isSpectator()) this.noPhysics = false;
        }

        if (!self.isLocalPlayer()) {
            this.blasttravel$trackingVel = this.blasttravel$trackingVel.add(
                    this.blasttravel$vel.subtract(this.blasttravel$trackingVel)
                            .scale(1f / self.getType().updateInterval()));
        }
    }

    @Inject(method = "causeFallDamage", at = @At("HEAD"), cancellable = true)
    private void blasttravel$cancelFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource, CallbackInfoReturnable<Boolean> cir) {
        if (this.blasttravel$cancelFallDamage) {
            this.blasttravel$cancelFallDamage = false;
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "getDimensions", at = @At("HEAD"), cancellable = true)
    private void blasttravel$setFlyingPose(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (this.blasttravel$inCannonFlight()) {
            cir.setReturnValue(CANNON_FLIGHT_DIMENSIONS);
        }
    }

    @Inject(method = "getStandingEyeHeight", at = @At("HEAD"), cancellable = true)
    private void blasttravel$setFlyingEyeHeight(Pose pose, EntityDimensions dimensions, CallbackInfoReturnable<Float> cir) {
        if (this.blasttravel$inCannonFlight()) {
            cir.setReturnValue(dimensions.height * 0.5f);
        }
    }

    @Override
    public void blasttravel$setCannonFlight(boolean inFlight) {
        var self = (Player) (Object) this;

        if (inFlight && !this.blasttravel$inCannonFlight) {
            this.blasttravel$vel =
                    this.blasttravel$trackingVel =
                            this.blasttravel$prevVel = self.getDeltaMovement();
            this.blasttravel$cancelFallDamage = true;
            this.blasttravel$flightStartPos = self.position();
            this.blasttravel$shouldStopFlight = false;

            self.setJumping(false);

            // 重置撞墙状态
            ((NoDragEntity) this).blasttravel$resetWallHit();

            // 确保有足够的初始速度
            if (self.getDeltaMovement().length() < 0.5) {
                Vec3 direction = self.getLookAngle().normalize();
                self.setDeltaMovement(direction.scale(1.0));
            }
        } else if (!inFlight && this.blasttravel$inCannonFlight) {
            // 飞行结束时重置状态
            this.blasttravel$flightStartPos = Vec3.ZERO;
            this.blasttravel$wasInWater = false;
            this.blasttravel$shouldStopFlight = false;
        }

        this.blasttravel$inCannonFlight = inFlight;

        // 使用接口进行类型转换
        ((NoDragEntity) this).blasttravel$setNoDrag(inFlight);

        self.refreshDimensions();
    }

    @Override
    public boolean blasttravel$inCannonFlight() {
        return this.blasttravel$inCannonFlight;
    }

    @Override
    public Vec3 blasttravel$getVelocityLerped(float delta) {
        var vel = this.isLocalPlayer() ? blasttravel$vel : blasttravel$trackingVel;
        return new Vec3(
                Mth.lerp(delta, blasttravel$prevVel.x, vel.x),
                Mth.lerp(delta, blasttravel$prevVel.y, vel.y),
                Mth.lerp(delta, blasttravel$prevVel.z, vel.z));
    }

    @Override
    public void blasttravel$setShouldStopFlight(boolean shouldStop) {
        this.blasttravel$shouldStopFlight = shouldStop;
    }

    @Override
    public boolean blasttravel$shouldStopFlight() {
        return this.blasttravel$shouldStopFlight;
    }

    /**
     * 获取飞行开始位置（用于调试）
     */
    @Unique
    public Vec3 blasttravel$getFlightStartPos() {
        return this.blasttravel$flightStartPos;
    }
}