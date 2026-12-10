package com.fox.slam;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.EntityDamageSource;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

/**
 * 下砸转移给地下生物的摔落伤害来源。
 *
 * <p>行为上仍是摔落伤害（伤害类型 {@code fall}、穿甲），{@code getTrueSource()} 是玩家，
 * 所以击杀、经验和掉落都算玩家的；死亡提示单独换成「xxx 被 xxx 砸扁了」。
 */
public class SlamDamageSource extends EntityDamageSource {

    public SlamDamageSource(Entity source) {
        super("fall", source);
        setDamageBypassesArmor();
    }

    @Override
    public ITextComponent getDeathMessage(EntityLivingBase victim) {
        Entity killer = getTrueSource();
        if (killer != null) {
            return new TextComponentTranslation(
                    "death.fox.slam", victim.getDisplayName(), killer.getDisplayName());
        }
        return new TextComponentTranslation("death.attack.fall", victim.getDisplayName());
    }
}
