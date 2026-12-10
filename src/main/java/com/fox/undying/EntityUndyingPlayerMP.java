package com.fox.undying;

import com.fox.config.FoxConfig;
import com.mojang.authlib.GameProfile;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;

/**
 * 不死玩家专用实体。
 *
 * <p>{@code PlayerList} 在登录/重生时创建玩家实体，字节码改写器把这两处
 * {@code new EntityPlayerMP(...)} 换成这个子类。玩家仍然住在原版所有实体表里
 * （{@code playerEntities}、{@code loadedEntityList}、区块表、tracker），所以
 * 跟踪、tick、区块加载、拾取都不受影响；这里只把“死亡/删除”相关的方法变成 no-op。
 *
 * <p>注意：{@code World.removeEntity} / {@code removeEntityDangerously} 不是实体方法，
 * 子类拦不住，必须由 {@code VanillaHooks#blockEntityRemoval} 在 World 层拦截；
 * 本类只负责“实体方法级”的免疫。
 *
 * <p>血量下限同时做了两层：
 * <ol>
 *   <li>{@link #setHealth(float)} 把写入值钳到下限，保证 {@code dataManager} 里的真实血量
 *       不会是 0；HUD、计分板、其他模组读到的值一致；</li>
 *   <li>基类 {@code getHealth} 的 RETURN 钩子仍然保留，兜底直接写 dataManager 的路径。</li>
 * </ol>
 */
public class EntityUndyingPlayerMP extends EntityPlayerMP {

    public EntityUndyingPlayerMP(MinecraftServer server, WorldServer world,
                                 GameProfile profile, PlayerInteractionManager interactionManager) {
        super(server, world, profile, interactionManager);
    }

    private boolean undying() {
        return UndyingHandler.hasUndying(this);
    }

    private float minHealth() {
        return Math.max(0.0F, Math.min(FoxConfig.undyingMinHealth, this.getMaxHealth()));
    }

    @Override
    public void setHealth(float health) {
        // 只处理服务端：客户端以服务端同步值为准，否则会和 SPacketUpdateHealth 打架。
        if (this.world != null && !this.world.isRemote && undying()) {
            health = Math.max(health, minHealth());
        }
        super.setHealth(health);
    }

    @Override
    public void onDeath(DamageSource cause) {
        if (undying()) {
            revive();
            return;
        }
        super.onDeath(cause);
    }

    @Override
    public void onKillCommand() {
        if (undying()) {
            revive();
            return;
        }
        super.onKillCommand();
    }

    @Override
    public void setDead() {
        if (undying()) {
            this.isDead = false;
            this.deathTime = 0;
            return;
        }
        super.setDead();
    }

    /**
     * 血量字段被别的模组直接写成 0 时，基类会在这里启动死亡动画/掉落。
     * 不死玩家直接把它按回去。
     */
    @Override
    protected void onDeathUpdate() {
        if (undying()) {
            this.deathTime = 0;
            return;
        }
        super.onDeathUpdate();
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (!undying()) {
            return;
        }
        if (this.isDead) {
            this.isDead = false;
        }
        if (this.deathTime > 0) {
            this.deathTime = 0;
        }
    }

    @Override
    public void readEntityFromNBT(NBTTagCompound compound) {
        super.readEntityFromNBT(compound);
        this.deathTime = 0;
        if (undying()) {
            this.isDead = false;
            if (this.getHealth() < minHealth()) {
                this.setHealth(minHealth());
            }
        }
    }

    @Override
    public void writeEntityToNBT(NBTTagCompound compound) {
        super.writeEntityToNBT(compound);
        if (undying()) {
            compound.setShort("DeathTime", (short) 0);
        }
    }

    @Override
    public void copyFrom(EntityPlayerMP that, boolean keepEverything) {
        super.copyFrom(that, keepEverything);
        this.isDead = false;
        this.deathTime = 0;
        if (undying() && this.getHealth() < minHealth()) {
            this.setHealth(minHealth());
        }
    }

    private void revive() {
        this.isDead = false;
        this.deathTime = 0;
        this.hurtTime = 0;
        this.maxHurtTime = 0;
        if (this.getHealth() < minHealth()) {
            this.setHealth(minHealth());
        }
    }
}
