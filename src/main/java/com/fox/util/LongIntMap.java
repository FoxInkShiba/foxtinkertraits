package com.fox.util;

/**
 * 方块坐标 → 计数的开放寻址表（零装箱）。
 *
 * <p>坐标按 25 bit X / 12 bit Y / 25 bit Z 压进一个 long（加 1 避开 0，0 留给空槽），
 * 和 {@code com.fox.explosion.FastExplosion} 的破坏去重表同一套编码。
 * 用在球体的“同一个方块最多爆几次”计数上：遍历/接触爆炸每次都要查，用装箱的
 * {@code HashMap<Long,Integer>} 在大球身上会产生大量分配。
 */
public final class LongIntMap {

    private long[] keys;
    private int[] values;
    private int size;

    public LongIntMap(int initialCapacity) {
        int cap = 16;
        while (cap < initialCapacity) {
            cap <<= 1;
        }
        this.keys = new long[cap];
        this.values = new int[cap];
    }

    /** 25 bit X、12 bit Y、25 bit Z 压进一个 long，+1 避开 0（0 留给空槽）。 */
    public static long encode(int x, int y, int z) {
        return (((long) (x & 0x1FFFFFF) << 37)
                | ((long) (z & 0x1FFFFFF) << 12)
                | (long) (y & 0xFFF)) + 1L;
    }

    /** 读计数，不存在返回 0。 */
    public int get(long key) {
        int mask = this.keys.length - 1;
        int index = mix(key) & mask;
        while (true) {
            long current = this.keys[index];
            if (current == 0L) {
                return 0;
            }
            if (current == key) {
                return this.values[index];
            }
            index = (index + 1) & mask;
        }
    }

    /** 读计数并 +1；返回加之前的值。 */
    public int incrementAndGet(long key) {
        int mask = this.keys.length - 1;
        int index = mix(key) & mask;
        while (true) {
            long current = this.keys[index];
            if (current == 0L) {
                this.keys[index] = key;
                this.values[index] = 1;
                if (++this.size * 4 >= this.keys.length * 3) {
                    rehash();
                }
                return 0;
            }
            if (current == key) {
                int previous = this.values[index];
                this.values[index] = previous + 1;
                return previous;
            }
            index = (index + 1) & mask;
        }
    }

    private void rehash() {
        long[] oldKeys = this.keys;
        int[] oldValues = this.values;
        long[] nextKeys = new long[oldKeys.length << 1];
        int[] nextValues = new int[oldKeys.length << 1];
        int mask = nextKeys.length - 1;
        for (int i = 0; i < oldKeys.length; i++) {
            long key = oldKeys[i];
            if (key == 0L) {
                continue;
            }
            int index = mix(key) & mask;
            while (nextKeys[index] != 0L) {
                index = (index + 1) & mask;
            }
            nextKeys[index] = key;
            nextValues[index] = oldValues[i];
        }
        this.keys = nextKeys;
        this.values = nextValues;
    }

    private static int mix(long key) {
        long h = key;
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        h ^= h >>> 33;
        return (int) h;
    }
}
