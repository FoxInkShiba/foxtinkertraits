package com.fox.effect;

import com.fox.config.FoxConfig;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.FMLCommonHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 效果表的持久化存储（存档级 {@link WorldSavedData}）。
 *
 * <p>和 {@link EffectTable} 里那套「跨 tick 计数器」的区别：
 * <ul>
 *   <li>普通计数器（{@code e.counter}）只在服务端内存里，退出登录/重启服务器就没了，适合战斗内的连击层数；</li>
 *   <li>这里的持久计数器 / 文本存储在存档里（主世界 {@code data/foxtinkertraits_effects.dat}），
 *       跨登录、跨重启、跨维度都保留，适合冷却时间戳、永久层数、进度、货币这类需要长期记的东西。</li>
 * </ul>
 *
 * <p>结构（NBT）：
 * <pre>
 * foxtinkertraits_effects
 * ├─ Players
 * │   └─ &lt;uuid&gt;
 * │       ├─ Counters
 * │       │   └─ &lt;词条 id&gt; → { &lt;key&gt;: long }
 * │       └─ Strings
 * │           └─ &lt;词条 id&gt; → { &lt;key&gt;: String }
 * └─ World
 *     └─ { &lt;key&gt;: String }
 * </pre>
 * 键和普通计数器一样按「玩家 + 词条」隔离：不同词条的同名 key 互不影响，多个词条共用则需要写同一个词条 id。
 *
 * <p>写入只改内存并 {@code markDirty()}，由原版世界保存流程落盘（自动保存 / 退出时）。
 * 配置 {@code effecttable.persist=false} 时整个存储关闭（读恒 0 / 空串，写入丢弃）。
 */
public final class EffectStore extends WorldSavedData {

    private static final Logger LOG = LogManager.getLogger("FoxTinkerTraits/Effects");

    public static final String DATA_NAME = "foxtinkertraits_effects";

    private static final String K_PLAYERS = "Players";
    private static final String K_COUNTERS = "Counters";
    private static final String K_STRINGS = "Strings";
    private static final String K_WORLD = "World";

    /** 当前存档的实例；世界加载时由 {@link #attach(World)} 设好。 */
    private static volatile EffectStore instance;

    /** uuid → (词条 id → (key → 值))。 */
    private final Map<UUID, Map<String, Map<String, Long>>> counters = new HashMap<>();
    /** uuid → (词条 id → (key → 文本))。 */
    private final Map<UUID, Map<String, Map<String, String>>> strings = new HashMap<>();
    /** 世界级文本存储。 */
    private final Map<String, String> world = new HashMap<>();

    public EffectStore(String name) {
        super(name);
    }

    // ------------------------------------------------------------------
    // 生命周期
    // ------------------------------------------------------------------

    /** 主世界加载时调用：从存档读入（或新建）存储。 */
    public static void attach(World world) {
        if (world == null || world.isRemote) {
            return;
        }
        try {
            MapStorage storage = world.getMapStorage();
            if (storage == null) {
                return;
            }
            WorldSavedData data = storage.getOrLoadData(EffectStore.class, DATA_NAME);
            if (data instanceof EffectStore) {
                instance = (EffectStore) data;
            } else {
                EffectStore created = new EffectStore(DATA_NAME);
                storage.setData(DATA_NAME, created);
                instance = created;
            }
        } catch (Throwable t) {
            LOG.warn("[效果表] 读取持久化存储失败（本次运行不持久化）：{}", t.toString());
            instance = null;
        }
    }

    /** 世界保存时调用（其实写操作已经 markDirty，这里只是确保实例仍被引用并落盘）。 */
    public static void flush() {
        EffectStore store = instance;
        if (store != null) {
            store.markDirty();
        }
    }

    private static EffectStore store() {
        if (!FoxConfig.effectStorePersist) {
            return null;
        }
        EffectStore store = instance;
        if (store != null) {
            return store;
        }
        try {
            MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
            if (server != null) {
                World overworld = server.getWorld(0);
                if (overworld != null) {
                    attach(overworld);
                    store = instance;
                }
            }
        } catch (Throwable ignored) {
            // 单人客户端线程/服务端未启动时静默退化为 0
        }
        return store;
    }

    // ------------------------------------------------------------------
    // 玩家级持久计数器
    // ------------------------------------------------------------------

    static long counterGet(EntityPlayer player, String trait, String key) {
        return counterGet(player == null ? null : player.getUniqueID(), trait, key);
    }

    static long counterGet(UUID id, String trait, String key) {
        EffectStore store = store();
        if (store == null || id == null || key == null || key.isEmpty()) {
            return 0L;
        }
        return store.getCounter(id, trait, key);
    }

    static long counterAdd(EntityPlayer player, String trait, String key, long delta) {
        return counterAdd(player == null ? null : player.getUniqueID(), trait, key, delta);
    }

    static long counterAdd(UUID id, String trait, String key, long delta) {
        EffectStore store = store();
        if (store == null || id == null || key == null || key.isEmpty()) {
            return 0L;
        }
        return store.addCounter(id, trait, key, delta);
    }

    static long counterSet(EntityPlayer player, String trait, String key, long value) {
        return counterSet(player == null ? null : player.getUniqueID(), trait, key, value);
    }

    static long counterSet(UUID id, String trait, String key, long value) {
        EffectStore store = store();
        if (store == null || id == null || key == null || key.isEmpty()) {
            return 0L;
        }
        return store.setCounter(id, trait, key, value);
    }

    static void counterReset(EntityPlayer player, String trait, String key) {
        counterReset(player == null ? null : player.getUniqueID(), trait, key);
    }

    static void counterReset(UUID id, String trait, String key) {
        EffectStore store = store();
        if (store == null || id == null || key == null) {
            return;
        }
        store.removeCounter(id, trait, key);
    }

    // ------------------------------------------------------------------
    // 玩家级持久文本
    // ------------------------------------------------------------------

    static String stringGet(EntityPlayer player, String trait, String key) {
        return stringGet(player == null ? null : player.getUniqueID(), trait, key);
    }

    static String stringGet(UUID id, String trait, String key) {
        EffectStore store = store();
        if (store == null || id == null || key == null || key.isEmpty()) {
            return "";
        }
        return store.getString(id, trait, key);
    }

    static void stringSet(EntityPlayer player, String trait, String key, String value) {
        stringSet(player == null ? null : player.getUniqueID(), trait, key, value);
    }

    static void stringSet(UUID id, String trait, String key, String value) {
        EffectStore store = store();
        if (store == null || id == null || key == null || key.isEmpty()) {
            return;
        }
        store.setString(id, trait, key, value);
    }

    static void stringReset(EntityPlayer player, String trait, String key) {
        stringReset(player == null ? null : player.getUniqueID(), trait, key);
    }

    static void stringReset(UUID id, String trait, String key) {
        EffectStore store = store();
        if (store == null || id == null || key == null) {
            return;
        }
        store.removeString(id, trait, key);
    }

    // ------------------------------------------------------------------
    // 世界级文本
    // ------------------------------------------------------------------

    static String worldGet(String key) {
        EffectStore store = store();
        if (store == null || key == null || key.isEmpty()) {
            return "";
        }
        synchronized (store) {
            String v = store.world.get(key);
            return v == null ? "" : v;
        }
    }

    static void worldSet(String key, String value) {
        EffectStore store = store();
        if (store == null || key == null || key.isEmpty()) {
            return;
        }
        synchronized (store) {
            if (value == null || value.isEmpty()) {
                store.world.remove(key);
            } else {
                store.world.put(key, value);
            }
        }
        store.markDirty();
    }

    static void worldReset(String key) {
        EffectStore store = store();
        if (store == null || key == null) {
            return;
        }
        synchronized (store) {
            store.world.remove(key);
        }
        store.markDirty();
    }

    // ------------------------------------------------------------------
    // 内部读写（服务端线程）
    // ------------------------------------------------------------------

    private long getCounter(UUID id, String trait, String key) {
        synchronized (this) {
            Map<String, Long> byKey = traitCounters(id, trait, false);
            if (byKey == null) {
                return 0L;
            }
            Long v = byKey.get(key);
            return v == null ? 0L : v;
        }
    }

    private long addCounter(UUID id, String trait, String key, long delta) {
        synchronized (this) {
            Map<String, Long> byKey = traitCounters(id, trait, true);
            long next = 0L;
            if (byKey != null) {
                Long old = byKey.get(key);
                next = (old == null ? 0L : old) + delta;
                byKey.put(key, next);
            }
            markDirty();
            return next;
        }
    }

    private long setCounter(UUID id, String trait, String key, long value) {
        synchronized (this) {
            Map<String, Long> byKey = traitCounters(id, trait, true);
            if (byKey != null) {
                byKey.put(key, value);
            }
            markDirty();
            return value;
        }
    }

    private void removeCounter(UUID id, String trait, String key) {
        synchronized (this) {
            Map<String, Map<String, Long>> byTrait = counters.get(id);
            if (byTrait != null) {
                Map<String, Long> byKey = byTrait.get(trait);
                if (byKey != null) {
                    byKey.remove(key);
                    if (byKey.isEmpty()) {
                        byTrait.remove(trait);
                    }
                }
                if (byTrait.isEmpty()) {
                    counters.remove(id);
                }
            }
            markDirty();
        }
    }

    private Map<String, Long> traitCounters(UUID id, String trait, boolean create) {
        Map<String, Map<String, Long>> byTrait = counters.get(id);
        if (byTrait == null) {
            if (!create) {
                return null;
            }
            byTrait = new HashMap<>();
            counters.put(id, byTrait);
        }
        String scope = trait == null ? "" : trait;
        Map<String, Long> byKey = byTrait.get(scope);
        if (byKey == null && create) {
            byKey = new HashMap<>();
            byTrait.put(scope, byKey);
        }
        return byKey;
    }

    private String getString(UUID id, String trait, String key) {
        synchronized (this) {
            Map<String, String> byKey = traitStrings(id, trait, false);
            if (byKey == null) {
                return "";
            }
            String v = byKey.get(key);
            return v == null ? "" : v;
        }
    }

    private void setString(UUID id, String trait, String key, String value) {
        synchronized (this) {
            Map<String, String> byKey = traitStrings(id, trait, true);
            if (byKey != null) {
                if (value == null) {
                    byKey.remove(key);
                } else {
                    byKey.put(key, value);
                }
            }
            markDirty();
        }
    }

    private void removeString(UUID id, String trait, String key) {
        synchronized (this) {
            Map<String, Map<String, String>> byTrait = strings.get(id);
            if (byTrait != null) {
                Map<String, String> byKey = byTrait.get(trait == null ? "" : trait);
                if (byKey != null) {
                    byKey.remove(key);
                    if (byKey.isEmpty()) {
                        byTrait.remove(trait == null ? "" : trait);
                    }
                }
                if (byTrait.isEmpty()) {
                    strings.remove(id);
                }
            }
            markDirty();
        }
    }

    private Map<String, String> traitStrings(UUID id, String trait, boolean create) {
        Map<String, Map<String, String>> byTrait = strings.get(id);
        if (byTrait == null) {
            if (!create) {
                return null;
            }
            byTrait = new HashMap<>();
            strings.put(id, byTrait);
        }
        String scope = trait == null ? "" : trait;
        Map<String, String> byKey = byTrait.get(scope);
        if (byKey == null && create) {
            byKey = new HashMap<>();
            byTrait.put(scope, byKey);
        }
        return byKey;
    }

    // ------------------------------------------------------------------
    // NBT
    // ------------------------------------------------------------------

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        synchronized (this) {
            counters.clear();
            strings.clear();
            world.clear();
            NBTTagCompound players = nbt.getCompoundTag(K_PLAYERS);
            for (String idText : players.getKeySet()) {
                UUID id;
                try {
                    id = UUID.fromString(idText);
                } catch (Throwable ignored) {
                    continue;
                }
                NBTTagCompound playerTag = players.getCompoundTag(idText);
                NBTTagCompound counterTag = playerTag.getCompoundTag(K_COUNTERS);
                for (String trait : counterTag.getKeySet()) {
                    NBTTagCompound byKey = counterTag.getCompoundTag(trait);
                    Map<String, Long> target = traitCounters(id, trait, true);
                    for (String key : byKey.getKeySet()) {
                        target.put(key, byKey.getLong(key));
                    }
                }
                NBTTagCompound stringTag = playerTag.getCompoundTag(K_STRINGS);
                for (String trait : stringTag.getKeySet()) {
                    NBTTagCompound byKey = stringTag.getCompoundTag(trait);
                    Map<String, String> target = traitStrings(id, trait, true);
                    for (String key : byKey.getKeySet()) {
                        target.put(key, byKey.getString(key));
                    }
                }
            }
            NBTTagCompound worldTag = nbt.getCompoundTag(K_WORLD);
            for (String key : worldTag.getKeySet()) {
                world.put(key, worldTag.getString(key));
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        synchronized (this) {
            NBTTagCompound players = new NBTTagCompound();
            for (Map.Entry<UUID, Map<String, Map<String, Long>>> playerEntry : counters.entrySet()) {
                if (playerEntry.getValue().isEmpty()) {
                    continue;
                }
                NBTTagCompound playerTag = new NBTTagCompound();
                NBTTagCompound counterTag = new NBTTagCompound();
                for (Map.Entry<String, Map<String, Long>> traitEntry : playerEntry.getValue().entrySet()) {
                    if (traitEntry.getValue().isEmpty()) {
                        continue;
                    }
                    NBTTagCompound byKey = new NBTTagCompound();
                    for (Map.Entry<String, Long> e : traitEntry.getValue().entrySet()) {
                        byKey.setLong(e.getKey(), e.getValue());
                    }
                    counterTag.setTag(traitEntry.getKey(), byKey);
                }
                playerTag.setTag(K_COUNTERS, counterTag);
                players.setTag(playerEntry.getKey().toString(), playerTag);
            }
            for (Map.Entry<UUID, Map<String, Map<String, String>>> playerEntry : strings.entrySet()) {
                if (playerEntry.getValue().isEmpty()) {
                    continue;
                }
                String idText = playerEntry.getKey().toString();
                NBTTagCompound playerTag = players.getCompoundTag(idText);
                NBTTagCompound stringTag = new NBTTagCompound();
                for (Map.Entry<String, Map<String, String>> traitEntry : playerEntry.getValue().entrySet()) {
                    if (traitEntry.getValue().isEmpty()) {
                        continue;
                    }
                    NBTTagCompound byKey = new NBTTagCompound();
                    for (Map.Entry<String, String> e : traitEntry.getValue().entrySet()) {
                        byKey.setString(e.getKey(), e.getValue());
                    }
                    stringTag.setTag(traitEntry.getKey(), byKey);
                }
                playerTag.setTag(K_STRINGS, stringTag);
                players.setTag(idText, playerTag);
            }
            compound.setTag(K_PLAYERS, players);
            NBTTagCompound worldTag = new NBTTagCompound();
            for (Map.Entry<String, String> e : world.entrySet()) {
                worldTag.setString(e.getKey(), e.getValue());
            }
            compound.setTag(K_WORLD, worldTag);
            return compound;
        }
    }
}
