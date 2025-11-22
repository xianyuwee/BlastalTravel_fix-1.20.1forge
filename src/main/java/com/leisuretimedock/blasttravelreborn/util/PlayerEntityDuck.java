package com.leisuretimedock.blasttravelreborn.util;

import net.minecraft.world.phys.Vec3;

public interface PlayerEntityDuck {
	void blasttravel$setCannonFlight(boolean inFlight);
	boolean blasttravel$inCannonFlight();
	Vec3 blasttravel$getVelocityLerped(float delta);

	/**
	 * 客户端调用此方法来通知服务端应该停止飞行
	 */
	void blasttravel$setShouldStopFlight(boolean shouldStop);

	/**
	 * 服务端检查是否应该停止飞行
	 */
	boolean blasttravel$shouldStopFlight();
}