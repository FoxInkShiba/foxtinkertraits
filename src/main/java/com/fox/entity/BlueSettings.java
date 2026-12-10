package com.fox.entity;

/**
 * 苍（Blue）在「一次释放」时解析出来的全部数值。
 *
 * <p>由 {@link com.fox.handler.BlueHandler} 在释放瞬间按公式算好，之后整颗苍球都用这份快照，
 * 不在每个 tick 反复求值——配置里的公式是「等级相关」的，等级在释放时就已经确定。
 */
public final class BlueSettings {

    /** 词条等级。 */
    public final int level;
    /** 触发概率（不做 0~1 夹取：&lt;=0 不触发，&gt;=1 必定触发）。 */
    public final double chance;
    /** 出现距离：视线末端离眼睛多少格。 */
    public final double spawnDistance;
    /** 停留点离玩家的距离（沿视线方向）：默认 1，即停在玩家正前方 1 格。 */
    public final double stopDistance;
    /** 飞行速度（格/秒）。 */
    public final double flySpeed;
    /** 吸引半径（格）。 */
    public final double radius;
    /** 吸引速度（格/秒）：把实体拉向中心的速度。 */
    public final double pullSpeed;
    /** 实体边长（格）。 */
    public final double size;
    /** 伤害系数：每次伤害 = 发射者当前近战攻击力 × 该系数。 */
    public final double damageRatio;
    /**
     * 伤害取哪个时刻的攻击力：
     * <ul>
     *   <li>{@code 1}（默认）：释放瞬间的<b>发射工具</b>攻击力快照——之后换武器/掉装备都不影响；</li>
     *   <li>{@code 2}：每次命中时现取发射者的攻击力（会跟着换手上的武器变）。</li>
     * </ul>
     */
    public final int damageTiming;
    /** 重合伤害间隔（tick）。 */
    public final int hitInterval;
    /** 存在时间（tick，从生成算起）。 */
    public final int durationTicks;
    /** 是否牵引发射者自己。 */
    public final boolean pullCaster;
    /** 是否牵引其他玩家。 */
    public final boolean pullOtherPlayers;
    /** 牵引发射者时额外乘的系数。 */
    public final double casterRatio;

    public BlueSettings(int level, double chance, double spawnDistance, double stopDistance,
                        double flySpeed, double radius, double pullSpeed, double size, double damageRatio,
                        int damageTiming,
                        int hitInterval, int durationTicks,
                        boolean pullCaster, boolean pullOtherPlayers, double casterRatio) {
        this.level = level;
        this.chance = chance;
        this.spawnDistance = spawnDistance;
        this.stopDistance = stopDistance;
        this.flySpeed = flySpeed;
        this.radius = radius;
        this.pullSpeed = pullSpeed;
        this.size = size;
        this.damageRatio = damageRatio;
        this.damageTiming = damageTiming;
        this.hitInterval = hitInterval;
        this.durationTicks = durationTicks;
        this.pullCaster = pullCaster;
        this.pullOtherPlayers = pullOtherPlayers;
        this.casterRatio = casterRatio;
    }
}
