package com.fox.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

/**
 * 苍球造成的伤害来源。
 *
 * <p>刻意做成「玩家伤害」而不是弹射物伤害：伤害要吃护甲、要算成玩家击杀
 * （{@code getTrueSource()} 仍是发射者），但又必须能被识别出来——否则苍球每次结算
 * 都会触发一次 {@code LivingHurtEvent}，在「命中才放」模式下会自己触发自己。
 *
 * <p>死亡提示统一改成「被撕成了碎片」，普通重合伤害和异向撕扯伤害共用。
 */
public class BlueDamageSource extends EntityDamageSource {

    private final EntityBlue orb;
    /** true = 异向撕扯伤害（无视护甲，但保护附魔照常生效）。 */
    private final boolean tear;

    public BlueDamageSource(EntityBlue orb, EntityPlayer owner, boolean tear) {
        super("player", owner);
        this.orb = orb;
        this.tear = tear;
    }

    @Override
    public Entity getImmediateSource() {
        return this.orb;
    }

    public boolean isTear() {
        return this.tear;
    }

    @Override
    public ITextComponent getDeathMessage(EntityLivingBase victim) {
        // 苍：「xxx被撕成了碎片」；赫、茈各用一条文案。
        String key;
        if (this.orb instanceof EntityInfinity) {
            key = "death.fox.infinity_void";
        } else if (this.orb instanceof EntityPurple) {
            key = "death.fox.purple_void";
        } else if (this.orb != null && this.orb.isRepel()) {
            key = "death.fox.red_tear";
        } else {
            key = "death.fox.blue_tear";
        }
        return new TextComponentTranslation(key, victim.getDisplayName());
    }
}
