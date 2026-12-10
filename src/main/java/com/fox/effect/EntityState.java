package com.fox.effect;

/**
 * 实体状态快照（effects.js 里通过 {@code e.playerState} / {@code e.attackerState} /
 * {@code e.victimState} / {@code e.entityState} 读取）。
 *
 * <p>字段都是 public，Nashorn 直接访问；全部是普通数字/布尔/字符串，
 * 不会把 Minecraft 实体对象暴露给脚本，所以不受 SRG 混淆名影响。
 */
public final class EntityState {

    public String id = "";
    public String type = "none";
    public String uid = "";
    public String customName = "";
    public String team = "";
    /** 驯服生物的主人 UUID；没有则为空。 */
    public String ownerId = "";
    /** 骑乘的实体 UUID / 被拴住的实体 UUID；没有则为空。 */
    public String ridingId = "";
    public String leashedToId = "";
    public String attackTargetId = "";
    public String revengeTargetId = "";
    public String mainhandId = "";
    public String offhandId = "";
    /** 正在使用的手：mainhand / offhand / 空。 */
    public String activeHand = "";

    public boolean living;
    public boolean player;
    public boolean burning;
    public boolean sneaking;
    public boolean sprinting;
    public boolean onGround;
    public boolean inWater;
    public boolean inLava;
    public boolean onLadder;
    public boolean riding;
    public boolean invisible;
    public boolean silent;
    public boolean elytraFlying;
    public boolean blocking;
    public boolean handActive;
    public boolean sleeping;
    public boolean flying;
    public boolean creativeMode;
    public boolean spectator;
    public boolean child;
    public boolean leashed;
    public boolean dead;
    public boolean allowFlying;

    public double health;
    public double maxHealth;
    public double absorption;
    public double totalArmor;
    public double fallDistance;
    public double air;

    public int hurtResistantTime;
    public int deathTime;
    public int dimension;
    public int experienceLevel;
    public int sleepTimer;
    public double yaw;
    public double pitch;

    void reset() {
        id = "";
        type = "none";
        uid = "";
        customName = "";
        team = "";
        ownerId = "";
        ridingId = "";
        leashedToId = "";
        attackTargetId = "";
        revengeTargetId = "";
        mainhandId = "";
        offhandId = "";
        activeHand = "";
        living = false;
        player = false;
        burning = false;
        sneaking = false;
        sprinting = false;
        onGround = false;
        inWater = false;
        inLava = false;
        onLadder = false;
        riding = false;
        invisible = false;
        silent = false;
        elytraFlying = false;
        blocking = false;
        handActive = false;
        sleeping = false;
        flying = false;
        creativeMode = false;
        spectator = false;
        child = false;
        leashed = false;
        dead = false;
        allowFlying = false;
        health = 0.0;
        maxHealth = 0.0;
        absorption = 0.0;
        totalArmor = 0.0;
        fallDistance = 0.0;
        air = 0.0;
        hurtResistantTime = 0;
        deathTime = 0;
        dimension = 0;
        experienceLevel = 0;
        sleepTimer = 0;
        yaw = 0.0;
        pitch = 0.0;
    }
}
