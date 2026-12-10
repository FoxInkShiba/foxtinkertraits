package com.fox.effect;

import com.fox.config.FoxConfig;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;

import javax.annotation.Nonnull;
import java.util.Arrays;
import java.util.List;

/**
 * 效果表指令：/foxtinkertraits reload（别名 /ftt reload）。
 *
 * <p>权限规则：
 * <ul>
 *   <li><b>专用服务器</b>：永远要求 OP（权限等级 2）。权限判定只在服务端进行，
 *       普通玩家改自己客户端的配置文件不会影响服务器；服务端配置里的
 *       {@code effecttable.requireOp} 也会在启动时被强制改成 true。</li>
 *   <li><b>客户端/本地（含单人存档）</b>：看配置 {@code effecttable.requireOp}，
 *       默认 false，任何玩家都能重载（方便改完脚本直接生效）。</li>
 * </ul>
 */
public final class EffectCommand extends CommandBase {

    @Override
    @Nonnull
    public String getName() {
        return "foxtinkertraits";
    }

    @Override
    @Nonnull
    public List<String> getAliases() {
        return Arrays.asList("ftt", "foxeffects");
    }

    @Override
    @Nonnull
    public String getUsage(@Nonnull ICommandSender sender) {
        return "/foxtinkertraits reload | trace <trait|off|all>";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return requiresOp() ? 2 : 0;
    }

    @Override
    public boolean checkPermission(@Nonnull MinecraftServer server, @Nonnull ICommandSender sender) {
        return !requiresOp(server) || sender.canUseCommand(2, getName());
    }

    /**
     * 是否要求 OP（无服务端参数版本，只给 {@link #getRequiredPermissionLevel()} 用）。
     *
     * <p>专用服务器直接返回 true；取不到物理端时按配置走。
     */
    private static boolean requiresOp() {
        try {
            if (net.minecraftforge.fml.common.FMLCommonHandler.instance().getSide()
                    == net.minecraftforge.fml.relauncher.Side.SERVER) {
                return true;
            }
        } catch (Throwable ignored) {
            // 离线 harness / 极早期环境：按配置
        }
        return FoxConfig.effectCommandRequireOp;
    }

    /**
     * 是否要求 OP（有服务端参数版本）。
     *
     * <p>{@code server.isDedicatedServer()} 是权威判定：即使物理端探测失败，
     * 专用服务器也一定要求 OP。
     */
    private static boolean requiresOp(MinecraftServer server) {
        return (server != null && server.isDedicatedServer()) || FoxConfig.effectCommandRequireOp;
    }

    @Override
    public void execute(@Nonnull MinecraftServer server, @Nonnull ICommandSender sender, @Nonnull String[] args)
            throws CommandException {
        if (args.length == 0) {
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + getUsage(sender)));
            return;
        }
        if ("trace".equalsIgnoreCase(args[0])) {
            handleTrace(sender, args);
            return;
        }
        if (!"reload".equalsIgnoreCase(args[0])) {
            sender.sendMessage(new TextComponentString(TextFormatting.YELLOW + getUsage(sender)));
            return;
        }
        boolean ok = EffectTable.reload();
        if (ok) {
            sender.sendMessage(new TextComponentString(TextFormatting.GREEN
                    + "[效果表] 重载完成：" + EffectTable.count() + " 条效果"));
            if (!EffectTable.getTrace().isEmpty()) {
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY
                        + "[效果表] trace 仍开启：" + EffectTable.getTrace()));
            }
        } else {
            sender.sendMessage(new TextComponentString(TextFormatting.RED
                    + "[效果表] 重载失败，详见日志（保留上一次成功的表）"));
        }
    }

    /** /ftt trace <trait>：把这个词条的每次触发（含返回值与耗时）打到日志。 */
    private void handleTrace(ICommandSender sender, String[] args) {
        String current = EffectTable.getTrace();
        if (args.length < 2) {
            if (current.isEmpty()) {
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY
                        + "[效果表] trace 未开启。用法：/ftt trace <trait> | /ftt trace all | /ftt trace off"));
            } else {
                sender.sendMessage(new TextComponentString(TextFormatting.GRAY
                        + "[效果表] 当前 trace：" + current + "（/ftt trace off 关闭）"));
            }
            return;
        }
        String arg = args[1].trim();
        if (arg.equalsIgnoreCase("off") || arg.equalsIgnoreCase("none") || arg.equalsIgnoreCase("clear")) {
            EffectTable.setTrace("");
            sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "[效果表] trace 已关闭"));
            return;
        }
        String trait = ("all".equalsIgnoreCase(arg) || "*".equals(arg)) ? "*" : arg;
        EffectTable.setTrace(trait);
        sender.sendMessage(new TextComponentString(TextFormatting.GREEN + "[效果表] trace 已开启："
                + trait + "（每次触发写日志并带耗时；用完记得 /ftt trace off）"));
    }

    @Override
    @Nonnull
    public List<String> getTabCompletions(@Nonnull MinecraftServer server, @Nonnull ICommandSender sender,
                                          @Nonnull String[] args, net.minecraft.util.math.BlockPos pos) {
        if (args.length == 1) {
            return getListOfStringsMatchingLastWord(args, "reload", "trace");
        }
        if (args.length == 2 && "trace".equalsIgnoreCase(args[0])) {
            return getListOfStringsMatchingLastWord(args, "off", "all");
        }
        return java.util.Collections.emptyList();
    }
}
