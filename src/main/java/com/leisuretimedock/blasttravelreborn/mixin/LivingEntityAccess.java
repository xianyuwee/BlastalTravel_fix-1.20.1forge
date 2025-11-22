package com.leisuretimedock.blasttravelreborn.mixin;

import com.leisuretimedock.blasttravelreborn.intfc.NoDragEntity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public class LivingEntityAccess implements NoDragEntity {

	@Unique
	private boolean blasttravel$noDrag = false;

	@Unique
	private Vec3 blasttravel$lastMovement = Vec3.ZERO;

	@Unique
	private boolean blasttravel$movementPreserved = false;

	@Unique
	private boolean blasttravel$hitWall = false;

	@Unique
	private int blasttravel$wallHitCooldown = 0;

	@Override
	@Unique
	public void blasttravel$setNoDrag(boolean noDrag) {
		this.blasttravel$noDrag = noDrag;
		if (noDrag) {
			// 保存当前移动向量
			LivingEntity self = (LivingEntity) (Object) this;
			this.blasttravel$lastMovement = self.getDeltaMovement();
			this.blasttravel$movementPreserved = true;
			this.blasttravel$hitWall = false;
			this.blasttravel$wallHitCooldown = 0;
		} else {
			this.blasttravel$movementPreserved = false;
		}
	}

	@Override
	@Unique
	public boolean blasttravel$isNoDrag() {
		return this.blasttravel$noDrag;
	}

	@Unique
	public boolean blasttravel$hasHitWall() {
		return this.blasttravel$hitWall;
	}

	/**
	 * 在移动计算前注入，保存移动向量
	 */
	@Inject(method = "travel", at = @At("HEAD"))
	private void onTravelHead(Vec3 travelVector, CallbackInfo ci) {
		if (blasttravel$noDrag) {
			LivingEntity self = (LivingEntity) (Object) this;
			this.blasttravel$lastMovement = self.getDeltaMovement();
		}
	}

	/**
	 * 在移动计算后注入，应用物理阻力和碰撞检测
	 */
	@Inject(method = "travel", at = @At("TAIL"))
	private void onTravelTail(Vec3 travelVector, CallbackInfo ci) {
		if (blasttravel$noDrag && blasttravel$movementPreserved) {
			LivingEntity self = (LivingEntity) (Object) this;
			Vec3 currentMovement = self.getDeltaMovement();

			// 冷却时间处理
			if (blasttravel$wallHitCooldown > 0) {
				blasttravel$wallHitCooldown--;
			}

			// 如果已经撞墙，不再应用阻力
			if (blasttravel$hitWall) {
				return;
			}

			// 应用环境阻力
			//Vec3 resistedMovement = applyEnvironmentalResistance(currentMovement, self);
			//self.setDeltaMovement(resistedMovement);
			self.setDeltaMovement(currentMovement);
		}
	}

	/**
	 * 应用环境阻力（空气阻力、水阻力）
	 */
	//@Unique
	//private Vec3 applyEnvironmentalResistance(Vec3 movement, LivingEntity entity) {
		//double dragFactor = 1.0;

		// 在水中 - 高阻力
		//if (entity.isInWater()) {
			//dragFactor = 0.7; // 水阻力，保留70%速度
		//}
		// 在雨中 - 轻微阻力
		//else if (entity.level().isRainingAt(entity.blockPosition())) {
			//dragFactor = 0.95; // 雨中阻力，保留95%速度
		//}
		// 在空气中 - 标准空气阻力
		//else {
			//dragFactor = 1; // 空气阻力，保留98%速度
		//}

		// 应用阻力
		//return movement.scale(dragFactor);
	//}

	/**
	 * 在实体滴答更新时处理
	 */
	@Inject(method = "tick", at = @At("TAIL"))
	private void onTick(CallbackInfo ci) {
		if (blasttravel$noDrag) {
			LivingEntity self = (LivingEntity) (Object) this;

			// 如果撞墙后速度很小，重置撞墙状态
			if (blasttravel$hitWall && self.getDeltaMovement().length() < 0.01) {
				blasttravel$hitWall = false;
			}

			// 确保实体不会因为摩擦力而停止（除非撞墙）
			if (!blasttravel$hitWall) {
				Vec3 movement = self.getDeltaMovement();
				if (movement.length() < 0.01 && blasttravel$lastMovement.length() > 0.01) {
					// 如果移动几乎停止但之前有移动，重新应用移动
					self.setDeltaMovement(blasttravel$lastMovement.normalize().scale(0.1));
				}
			}
		}
	}

	/**
	 * 获取保存的移动向量
	 */
	@Unique
	public Vec3 blasttravel$getLastMovement() {
		return this.blasttravel$lastMovement;
	}

	/**
	 * 手动重置撞墙状态（用于重新发射）
	 */
	@Unique
	public void blasttravel$resetWallHit() {
		this.blasttravel$hitWall = false;
		this.blasttravel$wallHitCooldown = 0;
	}
}