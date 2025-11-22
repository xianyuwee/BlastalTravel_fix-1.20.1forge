package com.leisuretimedock.blasttravelreborn.mixin;

import com.leisuretimedock.blasttravelreborn.content.entity.CannonEntity;
import com.leisuretimedock.blasttravelreborn.util.PlayerEntityDuck;
import com.leisuretimedock.blasttravelreborn.network.BTRNetwork;
import com.leisuretimedock.blasttravelreborn.network.toServer.StopCannonFlightServerPayload;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@OnlyIn(Dist.CLIENT)
@Mixin(LocalPlayer.class)
public abstract class ClientPlayerEntityMixin extends AbstractClientPlayer implements PlayerEntityDuck {
	@Shadow public Input input;

	public ClientPlayerEntityMixin(ClientLevel world, GameProfile profile) {
		super(world, profile);
	}

	@Inject(method = "rideTick", at = @At("TAIL"))
	private void blasttravel$handleCannonInput(CallbackInfo ci) {
		if (this.getVehicle() instanceof CannonEntity cannon) {
			cannon.handleInput(this.input.jumping);
		}
	}

	@Inject(method = "serverAiStep", at = @At("TAIL"))
	private void blasttravel$preserveHSpeedInFlight(CallbackInfo ci) {
		if (this.blasttravel$inCannonFlight()) {
			var self = (LocalPlayer) (Object) this;
			self.xxa = 0;
			self.zza = 0;

			// ========== 新增：检测飞行/鞘翅输入 ==========
			// 如果玩家尝试激活飞行或鞘翅，立即退出炮飞行
			if (self.input != null && self.input.jumping &&
					(self.getAbilities().flying || self.isFallFlying())) {
				this.blasttravel$setCannonFlight(false);
				// 发送网络包通知服务端
				BTRNetwork.CHANNEL.sendToServer(new StopCannonFlightServerPayload(false));
			}
			// ========== 输入检测结束 ==========
		}
	}

	@Inject(method = "tick", at = @At("TAIL"))
	private void blasttravel$detectFlightInput(CallbackInfo ci) {
		var self = (LocalPlayer) (Object) this;

		if (this.blasttravel$inCannonFlight()) {
			// 检测飞行或鞘翅激活输入
			boolean shouldStop = self.input != null && self.input.jumping &&
					(self.getAbilities().flying || self.isFallFlying());

			if (shouldStop) {
				this.blasttravel$setShouldStopFlight(true);
			}
		}
	}
}