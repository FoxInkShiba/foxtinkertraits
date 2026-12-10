package com.fox;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * CoreMod 入口：只负责注册 ASM transformer。
 *
 * <p>项目已完全移除 Mixin，因此这里不再解析配置、也不再注册 Mixin 配置。
 * 不死词条的开关由 {@code VanillaHooks} 在运行期按 {@code FoxConfig.undyingEnabled}
 * 自行短路，不依赖类加载期读取配置文件。
 */
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.Name("FoxTinkerTraits")
@IFMLLoadingPlugin.SortingIndex(1001)
public class FoxCorePlugin implements IFMLLoadingPlugin {

    @Override
    public String[] getASMTransformerClass() {
        return new String[] {
                "com.fox.asm.WeaponMasterTransformer",
                "com.fox.asm.SoulboundTransformer",
                "com.fox.asm.PlayerListTransformer",
                "com.fox.asm.VanillaTransformer",
                "com.fox.asm.EffectTransformer"
        };
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Nullable
    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
