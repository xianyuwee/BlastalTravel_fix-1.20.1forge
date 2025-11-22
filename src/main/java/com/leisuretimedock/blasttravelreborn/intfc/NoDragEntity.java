package com.leisuretimedock.blasttravelreborn.intfc;

/**
 * 用于外部代码访问无拖拽功能的接口
 */
public interface NoDragEntity {
    void blasttravel$setNoDrag(boolean noDrag);
    boolean blasttravel$isNoDrag();
    boolean blasttravel$hasHitWall();
    void blasttravel$resetWallHit();
}