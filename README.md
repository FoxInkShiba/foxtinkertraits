# Fox's Tinker Traits（匠魂强化与词条）

一个面向 Minecraft 1.12.2 的 Forge 模组，为 **匠魂（Tinkers' Construct）** 与 **匠魂盔甲（Construct's Armory）**
补充一组可配置的自定义词条（强化）。所有词条的最大等级、每级效果、强化槽消耗与强化物均可在配置文件中调整。

## 词条一览

| 词条 | ID | 类型 | 说明 |
|------|----|------|------|
| 半神 | `demigod` | 盔甲 | 按比例削减受到的生命值损失；可选是否同样削减回血。 |
| 芝诺的乌龟 | `turtle` | 盔甲 | 需要半神前置。限制单次掉血不超过当前生命值的一定比例。 |
| 落花之情 | `blossom` | 盔甲 | 未损坏的盔甲按耐久上限提供定值减伤，多件叠加。 |
| 残命之契 | `lifecontract` | 盔甲 | 限制玩家当前生命值（满级时最大为 1），并按等级提供伤害减免。 |
| 防毒面具 | `gasmask` | 头盔 | 每级有一定概率取消负面效果的施加。 |
| 超级防毒面具 | `supergasmask` | 头盔 | 100% 取消负面效果的施加，由满级防毒面具升级而来。 |
| 反击 | `counter` | 工具 | 受到攻击时，手持的工具有几率自动反击攻击者。 |
| 自动攻击 | `autoattack` | 工具 | 按住左键时，按工具攻击速度自动攻击准星目标；主副手均可。 |
| 诸武精通 | `weaponmaster` | 远程工具 | 发射的匠魂投射物命中时，每级额外获得一定近战攻击力作为远程伤害加成。 |
| 多重打击 | `multistrike` | 投射物 | 命中后滞留并连续造成多次伤害，随后继续飞行；等级决定穿透目标数、滞留时间与额外伤害次数。 |
| 甜头 | `sweetener` / `sweetener_armor` | 工具 / 盔甲 | 强化物默认 4 个末影水晶 + 1 个信标。每级 +1 个强化槽位（默认上限 10 级），强化本身不消耗强化槽位；工具版和盔甲版共用一套配置。 |
| 苍 | `blue` | 工具 | 攻击（默认挥空也算）时按概率在视线末端生成苍球：飞向末端前 1 格后停住，把周围实体吸向球心，并让与其重合的实体周期性受伤。 |
| 不死 | `undying` | 盔甲 | 服务端读取生命值不会低于配置下限（默认 1），穿戴者渲染为半透明暗色；死亡事件、`/kill` 与被移出实体表的路径都会被拦下，被旁路移出时由兜底逻辑重新加入。 |
| 鞘翅飞行 | `elytraflight` | 胸甲 | 穿戴后按原版鞘翅方式滑翔；等级降低空气阻力、提高极速。滑翔时解除 ±90° 俯仰限制（可翻跟头/倒飞），倒飞时另有速度与加速度上限；解锁俯仰时视线方向改用 double 精度计算，修复原版 sin/cos 查表返回精确 0 导致的滑翔物理 0/0、位置 X/Z 变 NaN（会被判非法移动包踢人）。落地后不会立刻把视角夹回 ±90°：先保留落地瞬间的俯仰，自己把视角转回范围内才恢复夹取。 |
| 推进器 | `thruster` | 靴子 | 无鞘翅时起跳后在空中再双击跳跃解锁，按住跳跃消耗燃料垂直推进；有鞘翅时滑翔自动消耗燃料为鞘翅提供动力，要做垂直推进需潜行（鞘翅飞行本身仍按原版）。消耗烟花火箭换来的燃料；等级线性放大推进加速度/上升上限/滑翔目标速度；有向下速度时内置推力和起飞初速度翻倍（更快刹住下坠）。 |
| 下砸 | `slam` | 护腿 | 潜行下落时下落速度按等级倍率提高；落地时附近有生物，它们会替你承受这份摔落伤害（伤害按摔落距离 × 等级倍率放大、平分给落点下方半径内的活体、来源记为玩家）；自身摔落伤害不增加。 |

以上词条都会出现在 **匠魂宝典（工具）** 与 **匠魂盔甲宝典（盔甲）** 的「强化」章节里，包含说明、特殊效果与强化物图标；
每个强化页的效果列表末尾还会自动补一行「强化物：N×物品」（直接从强化台实际使用的配方表读取，配置改了书里也跟着变）；
不死在配置里关闭时也保留一页，标题为「不死？」，正文提示尚未开启，开启配置后恢复成正常词条页；
匠魂本体与匠魂盔甲的灵魂绑定书页都会追加一行「或许现在它能让你的宝贝不被夺走」（对应本模组加在缴械路径上的拦截）。
页面文本由 `.compile/gen_book_pages.py` 生成（`assets/foxtinkertraits/tinkers_book` / `armory_book`，中英双语）。

## 配置文件

首次启动后生成 `config/foxtinkertraits.cfg`，按词条分为独立分类，每个分类下可配置：

- `maxLevel`：最大强化等级
- `perLevel` / 相应倍率：每级效果
- `freeModifiers`：每级消耗的强化槽数量
- `items`：强化所需的物品（支持多个，逗号或分号分隔，格式 `modid:item` 或 `modid:item:meta`；条目可写 `物品id*数量` 指定个数，例如 `minecraft:end_crystal*4`）
- `itemAmount`：每次强化消耗多少个强化物（仅部分词条有此项，默认见下）

默认强化物消耗：芝诺的乌龟 5 个不死图腾、落花之情 5 组花、诸武精通 64 支箭、多重打击 5 把弓、
穿甲保护 64 个砖块、吸星大法 64 个凝固血块（`tconstruct:slime_congealed:3`）、多层护甲 8 个铁块、
苍/赫/虚式「茈」各 5 组对应染料。甜头的强化物在 `items` 里写全：默认 `minecraft:end_crystal*4, minecraft:beacon`，
即一次强化同时消耗 4 个末影水晶 + 1 个信标（同一种物品可以分散放在多个输入格子里）；
若只想消耗 1 个信标请写 `minecraft:beacon*1`（直接写 `minecraft:beacon` 会被当作旧版配置自动升级）。

部分词条有专属选项，例如落花之情与残命之契的减伤时机、乌龟的生命阈值、半神的回血削减开关等。

除内置效果外，还可以给**任意已有词条**（本模组、匠魂、匠魂盔甲或其他附属）附加效果：
受到伤害增减、攻击力增减、原始伤害乘区、面板属性修改（含拉弓速度/射程/弹射物伤害）、属性修饰符、药水施加/驱散（全部已注册药水）、独立附加伤害（可设伤害类型/标签/真伤/设血）、修改攻击伤害类型、按条件给物品（矿辞/数组随机/SNBT）。

- 全部写在一个文件里：`config/foxtinkertraits/effects.js`（单文件 JS，绑定与逻辑不分离）；
- 常见效果一行一个（`reduce("calcic_armor", "hurt", 0.2)`），复杂逻辑用 `on(...)` 写函数；
- 改完在游戏里执行 `/foxtinkertraits reload` 即可生效，不需要打包或重启。
  **专用服务器强制要求 OP（权限等级 2）**：服务端那份配置里的 `[effecttable] requireOp` 启动时会被自动纠正成 `true` 并写盘，
  普通玩家改自己客户端的配置文件完全影响不到服务器（权限判定只在服务端做）。
  **客户端/本地**默认无权限要求，可用 `[effecttable] requireOp=true` 也改成 OP-only；该开关**启动时读取**，改完要重启才生效。

完整规格见 **[词条效果配置参考](docs/词条效果配置参考.md)**，可直接复制的带注释参考脚本见
**[effects参考脚本.js](docs/effects参考脚本.js)**。

## 等级效果公式

凡是「等级影响效果」的词条，都有多个公式槽，用 **Nashorn（Java 8 自带 JS）** 求值：

- **留空 = 内置默认**，行为与旧版本完全一致；
- 一个槽只返回一个数；整数槽（补打次数 / 穿透数）按 `floor` 取整；
- **不做数值夹取**：返回负值会反向（例如半神 `r = -0.5` 表示这次掉血变成 1.5 倍），
  返回超过 1 的值按数学结果继续计算；
- 结果为 `NaN` / `±Infinity`、非数字、执行出错或编译失败时回落到内置默认，每个槽位只打一条 WARN；
- 启动时编译一次，**玩家进入世界时会重新读取配置文件并重新编译**，改完公式重进世界即可生效
  （其它配置项仍需重启）。

| 分类 | 配置键 | 变量 | 返回值含义 |
|---|---|---|---|
| `demigod` | `formula` | `level` `perLevel` `loss` `currentHealth` `isHeal` `halveHealing` | 减伤率 r，损失 `*= (1-r)` |
| `turtle` | `formula` | `level` `perLevel` `currentHealth` `loss` `ratio` | 允许的最大损失比例，单次掉血 ≤ `currentHealth × r` |
| `blossom` | `formula` | `damage` `durability` `perDamage` `level` `pieces` | **抵扣的伤害量**，最终 `damage - r` |
| `lifecontract` | `formula` | `level` `maxLevel` `maxHealth` `scale` `damage` `currentHealth` | 减伤率 r |
| `piercingprotection` | `formula` | `level` `pieces` `perLevel` `damage` | 减伤率 r（只对无视护甲的伤害） |
| `sans` | `formula` | `level` `maxHealth` `maxHealthFactor` `perLevel` `foodLevel` `saturationThreshold` | 闪避概率 |
| `gasmask` | `formula` | `level` `perLevel` `mode` | 取消药水效果的概率 |
| `supergasmask` | `formula` | `level` `mode` | 取消药水效果的概率（默认 1） |
| `essence` | `formula` | `level` `chancePerLevel` | 无视拦截的概率 |
| `weaponmaster` | `formula` | `level` `perLevel` `attack` `damage` | 额外叠加的远程伤害 |
| `counter` | `formula` | `chance` `level` `maxPerTick` `currentCount` | 触发反击的概率 |
| `multistrike` | `hitsFormula` | `level` `maxLevel` | 补打次数（整数） |
| `multistrike` | `damageFormula` | `baseDamage` `index` `multiplier` `level` | 本次补打伤害 |
| `multistrike` | `pierceFormula` | `level` `maxLevel` | 穿透目标数（整数） |
| `starabsorb` | `gainFormula` | `level` `baseRatio` `damage` | 伤害转池子的比例 |
| `starabsorb` | `healFormula` | `pool` `currentHealth` `maxHealth` `x` `y` `level` | 每 tick 治疗量 |
| `multilayerarmor` | `gainFormula` | `level` `baseRatio` `overflow` `currentHealth` `maxHealth` | 溢出治疗转护盾的比例 |
| `multilayerarmor` | `capFormula` | `level` `maxPerLevel` | 护盾上限 |
| `multilayerarmor` | `absorbFormula` | `pool` `damage` `level` | 本次抵扣量 |
| `blue` | `chanceFormula` | `level` `maxLevel` `chancePerLevel` | 触发概率 |
| `blue` | `spawnDistanceFormula` | `level` `maxLevel` `distancePerLevel` | 出现距离（格） |
| `blue` | `stopDistanceFormula` | `level` `maxLevel` `stopDistance` `spawnDistance` | 停留点离玩家的距离（格） |
| `blue` | `flySpeedFormula` | `level` `maxLevel` `speedPerLevel` | 飞行速度（格/秒） |
| `blue` | `radiusFormula` | `level` `maxLevel` `radiusPerLevel` | 吸引半径（格） |
| `blue` | `pullSpeedFormula` | `level` `maxLevel` `pullSpeedPerLevel` `radius` | 吸引速度（格/秒） |
| `blue` | `sizeFormula` | `level` `maxLevel` `sizePerLevel` | 实体边长（格） |
| `blue` | `damageRatioFormula` | `level` `maxLevel` `ratioPerLevel` `attackDamage` | 伤害系数（每跳伤害 = 攻击力 × 返回值） |
| `blue` | `hitIntervalFormula` | `level` `maxLevel` `hitIntervalTicks` | 伤害间隔（整数 tick） |
| `blue` | `durationFormula` | `level` `maxLevel` `durationTicks` | 存在时间（整数 tick） |
| `blue` | `tearDamageFormula` | `opposeForce` `netForce` `totalForce` `orbs` `level` `maxLevel` `factor` | 每 tick 撕扯伤害 |
| `thruster` | `accelFormula` | `level` `perLevel` `base` `motionY` `falling` `descendMultiplier` | 推进加速度（格/tick²） |
| `thruster` | `impulseFormula` | `level` `impulse` `base` `motionY` `falling` `descendMultiplier` | 起飞初速度（格/tick） |
| `thruster` | `maxSpeedFormula` | `level` `perLevel` `base` | 上升速度上限（格/tick） |
| `thruster` | `glideSpeedFormula` | `level` `rocketSpeed` `base` | 滑翔助推目标速度（格/tick） |
| `thruster` | `hoverFuelFormula` | `level` `perSecond` `base` | 推进每秒消耗的 current |
| `thruster` | `glideFuelFormula` | `level` `perSecond` `base` | 滑翔助推每秒消耗的 current |
| `slam` | `multiplierFormula` | `level` `perLevel` `base` | 等级倍率（同时用于下落加速和摔落伤害距离） |
| `slam` | `fallAccelFormula` | `level` `multiplier` `gravity` `base` | 每 tick 额外向下加速度（格/tick²） |
| `slam` | `damageFormula` | `level` `distance` `multiplier` `jumpBoost` `damageMultiplier` `base` | 转移的总伤害（平分前） |
| `slam` | `radiusFormula` | `level` `radius` `base` | 落地伤害转移的判定半径（格） |

各槽位的默认式（可直接抄进配置再改）：

```js
// demigod
level * perLevel
// turtle
pow(perLevel, level)
// blossom
min(damage, durability / perDamage)
// lifecontract
(level >= maxLevel) ? (1 - 1 / maxHealth) : (level / maxLevel)   // 记为 base
1 - (1 - base) / scale
// piercingprotection
level * perLevel
// sans
base   = 1 - 1 / (maxHealth * maxHealthFactor)
chance = 1 - (1 - base) / (level * perLevel)
// 饱食度 > 20 * saturationThreshold 时再 chance = 1 - (1 - chance) / 2
// gasmask
level * perLevel
// supergasmask
1
// essence
level * chancePerLevel
// weaponmaster
level * perLevel * attack
// counter
chance
// multistrike
level                                   // hits / pierce
baseDamage * pow(multiplier, index)     // damage
// starabsorb
level * baseRatio                       // gain
pool * x / (currentHealth * y)          // heal
// multilayerarmor
level * baseRatio                       // gain
level * maxPerLevel                     // cap
min(pool, damage)                       // absorb
// blue
level * chancePerLevel                  // chance
level * distancePerLevel                // spawnDistance
stopDistance                            // stopDistance（默认 1：停在玩家正前方 1 格）
level * speedPerLevel                   // flySpeed
level * radiusPerLevel                  // radius
level * pullSpeedPerLevel               // pullSpeed（写成 radius 即「1 秒吸到中心」）
level * sizePerLevel                    // size
level * ratioPerLevel                   // damageRatio
max(1, hitIntervalTicks - (level - 1))  // hitInterval
durationTicks * level                   // duration
opposeForce * factor                    // tearDamage（异向力 × tearFactor）
// thruster
base * descendMultiplier                 // accel（perLevel = accelPerLevel；下落中 ×2）
impulse * descendMultiplier              // impulse（initialImpulse；下落中 ×2）
level * perLevel                        // maxSpeed（perLevel = maxSpeedPerLevel）
level * rocketSpeed                     // glideSpeed
perSecond                               // hoverFuel
perSecond                               // glideFuel
// slam
1 + level * perLevel                    // multiplier（perLevel = multiplierPerLevel）
(multiplier - 1) * gravity              // fallAccel（gravity = 0.08）
ceil((distance * multiplier - 3 - jumpBoost) * damageMultiplier)   // damage（平分前的总伤害）
radius                                  // radius
```

除 `Math.*` 外，引擎还预置了 `min` / `max` / `pow` / `abs` / `sqrt` / `floor` / `ceil` / `round` /
`log` / `exp` / `clamp(v, lo, hi)` 这些短函数（Nashorn 默认没有全局 `pow`/`min`）。

### 通用变量（所有词条都可用）

公式求值前会自动补上这些变量；**词条自己已经填过的同名变量优先**
（例如 sans 的 `maxHealth` 是「剔除锁定修饰符后的真实上限」，不会被通用值覆盖）。

| 变量 | 含义 |
|---|---|
| `foodLevel` | 饱食度（0–20） |
| `saturation` | 饱和度 |
| `armor` | 自身护甲值（`ARMOR` 属性当前值，含匠魂盔甲与其它来源） |
| `health` | 当前生命值 |
| `maxHealth` | 生命值上限 |
| `speed` | 自身速度（格/秒，由 `motion` 换算，含走路/冲刺/飞行/击退/下落） |
| `fallDistance` | 自身当前累计摔落高度（格，原版摔落伤害用的那个值） |
| `targetHealth` / `targetMaxHealth` / `targetArmor` / `targetSpeed` / `targetFallDistance` | **对手**的三围、速度与摔落高度：被打时是攻击者，打人时是被打的目标 |
| `relativeSpeed` | 两人速度之差的模长（格/秒） |

- 「对手」只有一份：一次伤害交互里另一方就是唯一的对手，所以不拆成「打我的」和「我打的」两套；
- 没有对手（例如环境伤害、每 tick 结算）时 `target*` 与 `relativeSpeed` 均为 `0`；
- 速度取 `motion` 向量（每 tick 位移）的模长 ×20，换成格/秒；不动时为 `0`，只算大小不算方向；
- 上下文由 `LivingAttackEvent` / `LivingHurtEvent` 采集，只在同一 tick 的伤害链路内有效（1 秒超时），
  按玩家匹配，PvP 双方各有一份，不会串味。

> 公式依赖 Java 8 的 Nashorn。若用 Java 11+ 启动，引擎不可用，会打一条 WARN 并全部回落默认实现。

### 苍（`blue`）

行为（默认值）：

1. 用带苍的工具攻击时按概率触发（默认 1 级 100%）：**挥空也会放**（`requireHit=false`），
   而**真的打中一定也会放**——两条路同时开着，同一次攻击只会放出一颗；
2. 在视线方向 **8 格**处生成苍球，以 **8 格/秒**朝玩家飞回，停在**你正前方 1 格**（`stopDistance`，
   指球心；停住后世界锚定，你之后怎么移动它都不跟随）；
3. 生成即生效、直到消失：半径 **8 格**内**所有实体**（生物、玩家、掉落物、箭矢，
   插在地上的箭也会被拖出来）被拉向**球心**，速度 **8 格/秒**（默认 1 秒从半径边缘吸到中心）；
   做法：每 tick 覆盖实体的 `motion`，并**除掉它自己那一步的摩擦**（地面 `0.6×0.91`、空中 `0.98`），
   竖直再补 `0.08` 抵消重力——所以是"无视摩擦"的净位移；
   正在**往外跑**的实体会额外加上它的外向速度（参考踏虚兽黑洞的 `dotAway` 判定，上限 2 倍步长），
   正在靠近的不额外加速以免冲过头；玩家额外单独发速度包（追踪器不会给玩家自己发）；
   只跳过苍球彼此、画/物品展示框和旁观者；
4. 与球重合（AABB 相交）的活体每 **5 tick** 受一次「**发射那把工具的攻击力** × 0.5」的伤害
   （默认不含掉落物等，见下方「对掉落物之类的伤害」开关）；
   这个攻击力取的是玩家的 `ATTACK_DAMAGE` 属性值——匠魂工具的攻击力本身就是以属性修饰符挂在玩家身上的
   （`ToolCore#getAttributeModifiers`），所以材料/部件/强化、力量药水之类**属性形态的加成都已经在里面**；
   **不含**攻速冷却系数（0.2~1.0）、跳劈暴击 ×1.5、附魔加成——这三样是原版近战攻击时另外乘的，
   要和面板数字对齐就不该算进去。伤害本身仍走完整伤害管线（护甲、保护附魔、抗性、其它模组的减伤/增伤事件都会参与）；
5. **多个苍**：同一 tick 里所有苍的拉力先累加成一张表——
   同向叠加（拉得更狠），异向相消；两边力度之和减掉净合力就是「异向力」，
   按它每 tick 结算**撕扯伤害**（默认 `16 格/秒 × 0.5 = 8 点`，
   两个默认等级、方向相反的苍互拉时就是每 tick 8 点）。
   撕扯伤害**无视护甲、保留保护附魔**，且**不占无敌帧**（打完把 `hurtResistantTime`/`hurtTime` 全部还原）；
   被苍或撕扯杀死统一显示「xxx被撕成了碎片」；
   在此基础上还有**动量项**：取施力前目标的速度，垂直于对抗轴、逆着合力都增伤，
   顺着合力减伤（苍的系数 `1.0 / 0.5 / 0.5`）——所以目标横向滑动时撕得更狠，
   顺着拉力跑反而卸掉一部分（单苍逃 16 → 8，单苍垂线 8 → 8，2 苍对拉 + 垂线 8 → 16）；
6. 生成后 **100 tick**（5 秒）消失；实体边长默认 **0.8** 格。

其它开关：

- `requireHit`：`true` 时只有直接用带苍的工具近战命中才放（默认 `false`：挥空也放，打中也放）；
  两种模式都不认投射物、多重打击的滞留补伤、DoT 这类间接伤害；
- `maxActive`：同一发射者同时最多几颗苍，`0` = 不限（默认）；
- `pullCaster` / `pullOtherPlayers` / `casterPullRatio`：是否吸发射者自己、是否牵引其他玩家、
  吸发射者时的额外系数（默认 `false` / `true` / `1.0`）；
- `damageTiming`：苍的伤害用哪个时刻的攻击力——`1`（默认）用**释放瞬间那把工具**的攻击力快照，
  之后换武器/丢装备都不影响；`2` 每次命中现取发射者当前攻击力（换武器会立刻改变伤害）；
- `coreAlpha` / `outerAlpha`：客户端渲染用的粒子不透明度——核心光点 `0.45`、外围光刺圆盘 `0.22`；
  每颗球每 tick 只留一层粒子，所以这两个值**就是肉眼看到的不透明度**，嫌实就往下调；
- 苍**不会伤到发射者自己**（站在球里只会被吸），但会给其它所有重合的活体造成伤害。

等级：`level` 永远是**装备上该词条的实际等级**（`maxLevel` 只限制能强化到几级，不参与任何计算）。
所有默认式都随 `level` 线性叠加；`maxLevel` 默认 1，所以开箱即用就是「1 级数值」：

| 值 | 默认式（未填公式时） |
|---|---|
| 触发概率 | `level × chancePerLevel` |
| 出现距离 | `level × distancePerLevel` |
| 飞行速度 | `level × speedPerLevel` |
| 吸引半径 | `level × radiusPerLevel` |
| 吸引速度 | `level × pullSpeedPerLevel` |
| 实体边长 | `level × sizePerLevel` |
| 伤害系数 | `level × ratioPerLevel` |
| 伤害间隔 | `max(1, hitIntervalTicks − (level − 1))` |
| 存在时间 | `durationTicks × level` |
| 停留点距离 | `stopDistance`（**故意不乘等级**：它是"离你多远"，乘等级会越强化越飞远；需要时用公式自己乘） |
| 撕扯伤害 | `opposeForce × tearFactor`（异向力已经在叠加时算好，不需要再乘等级；要按苍数叠加就在公式里用 `orbs`） |

实现要点：

- 触发走两条路，同时注册：客户端检测挥臂上升沿 → `BlueCastMessage`（1.12.2 客户端挥空不会给服务端发包，
  所以挥空只能由客户端上报），以及服务端 `LivingHurtEvent`（真打中）。
  两者对同一次攻击往往差 1~2 tick 才到，靠「同 tick 只一次 + 不同来源 2 tick 内只一次」去重成一颗；
- 命中路只认**直接近战**（伤害源的即时来源就是挥臂的玩家本人），投射物/滞留补伤/DoT 虽然真实来源也是玩家，
  但它们没有挥臂动作，放进来会变成连发；苍球自己的伤害（`BlueDamageSource`）永远不算，否则每跳伤害都会再放一颗；
- 同一 tick 只尝试一次，横扫多目标不会一次放出多颗；
- 苍球是自定义实体（`EntityBlue`），半径/边长通过 `EntityDataManager` 同步给客户端；
  位置按 **每 tick 一次**同步（`updateFrequency=1`），客户端逐帧插值，飞行才平滑；
  生成点/停留点都按**球心**计算（`setPosition` 的 Y 是包围盒底部，内部会减掉半个边长）；
- 外观不画模型，客户端每 tick 给附近的苍球撒蓝色粒子（自带贴图
  `assets/foxtinkertraits/textures/particle/blue_flare.png`，在 **preInit** 注册的
  `TextureStitchEvent.Pre` 里注册进方块图集；图集没拼好/注册失败时直接不撒粒子）：
  主光球是贴图中心亮核、外射光刺是同一贴图铺满吸引范围。
  粒子寿命只有 1 tick（每 tick 撒一次、下一个 tick 就死），所以屏幕上一颗球每个图层只有一层，
  不透明度不会被多帧叠成不透明；暂停时不再撒粒子（暂停状态下原版不跑 `updateEffects`，撒了会越堆越多）。
  实体本身注册了一个什么都不画的渲染器，避免被其它模组给 `Entity.class` 的兜底渲染器画成白方块。

### 赫（`red`）

苍的反面。**慢速外推 + 高倍撕裂**：不靠拉扯控场，而是在半径内缓慢排斥，
并让范围内所有活体持续承受高倍撕扯伤害。

行为（默认值，1 级）：

1. 用带赫的工具攻击时按概率触发（默认 100%）：挥空也放、打中也放，同一次攻击只放一颗；
2. 在**玩家正前方 1 格**生成赫球，朝**视线末端 8 格**飞出去（和苍正好两端互换），
   飞行速度 **1 格/秒**（苍的 1/8），停住后世界锚定；
3. 半径 **8 格**内所有实体被**推离球心**，速度 **1 格/秒**；
   **对抗苍时**这一股力按 **8 格/秒**算（才顶得住苍的吸引，两者净位移 0）；
4. 与球重合的活体每 **2 tick** 受一次「发射工具攻击力 × **2.0**」的伤害（苍的 4 倍，默认不含掉落物等）；
   实体边长默认 **3.2** 格（苍的 4 倍），只影响重合伤害范围，排斥半径不跟着变大；
5. **撕扯**：只要被排斥就每 tick 结算，不需要两个球对抗。撕扯用的力度和位移分开算——
   赫的位移只有苍的 1/8，但撕扯力度与苍同量级（**8/等级**），并且多股力按夹角差分：

   | 情况 | 公式 | 1 级数值 |
   |---|---|---|
   | 只有赫 | Σ力 × 1.0 | `8 × 1 = 8`/tick |
   | 2 赫：同向到直角 | Σ力 × 1.0 | `(8+8) = 16`/tick |
   | 2 赫：完全对拉 | Σ力 × **8** | `(8+8) × 8 = 128`/tick |
   | 苍 + 赫 **同向** | Σ力 × 1.0 | `(8+8) = 16`/tick |
   | 苍 + 赫 **异向** | Σ力 × **8** | `(8+8) × 8 = 128`/tick |
   | 只有苍（老规则） | (Σ力度 − 净力度) × 0.5 | 两个 1 级苍对拉 = 8/tick |

   **动量项**（每 tick 叠加，取施力前目标的速度）：垂直于对抗轴、逆着合力都是**增伤**，
   顺着合力是**减伤**。苍的系数是 `1.0 / 0.5 / 0.5`；**赫的增伤系数是苍的 2 倍、减伤是苍的 1/2**
   （`2.0 / 1.0 / 0.25`）。
   例：2 苍对拉、目标垂线动量 8 → `8 + 1.0×8 = 16`；2 赫对拉、垂线动量 4 → `128 + 2.0×4 = 136`。
   注意速度单位是格/秒：坠落中的实体能到 80 格/秒，动量项会跟着放大（这是刻意的，不做封顶）。

   撕扯同样**无视护甲、保留保护附魔、不占无敌帧**，死亡提示「xxx被赫碾成了齑粉」；
   苍和赫都**不会伤到发射者自己**；
6. 存在 **320 tick**（16 秒——飞行速度只剩 1/8，得给它时间飞出去）。

配置（`[red]` 分类）：`chancePerLevel` / `distancePerLevel`（终点）/ `startDistance`（起点）/
`speedPerLevel` / `radiusPerLevel` / `pushSpeedPerLevel` / `sizePerLevel` / `damageRatioPerLevel` /
`damageTiming` / `hitIntervalTicks` / `durationTicks` / `tearFactor` / `tearOpposedMultiplier` /
`requireHit` / `maxActive` / `pushCaster` / `pushOtherPlayers` / `casterRatio` /
`coreAlpha` / `outerAlpha` / `tearHitsEntities` / `directHitsEntities`，以及同一套 11 个公式（`chanceFormula`、`spawnDistanceFormula`、
`startDistanceFormula`、`flySpeedFormula`、`radiusFormula`、`pushSpeedFormula`、`sizeFormula`、
`damageRatioFormula`、`hitIntervalFormula`、`durationFormula`、`tearDamageFormula`）。

实现要点：

- 赫球是 `EntityRed extends EntityBlue`：只把力的方向反过来（`forceSign()` 返回 −1），
  飞行、存档、重合伤害、多部位命中（末影龙）、伤害管线全部沿用苍的实现；
- 力的聚合表按两路通道记（苍的吸引、赫的排斥），位移用合起来的净向量；
  撕扯按通道算：有赫就走赫的规则，否则走苍的老规则；
- 贴图 `assets/foxtinkertraits/textures/particle/red_flare.png`：和苍同一套光刺，
  中心亮核缩到 1/8、颜色转红，射线长度不变。

### 虚式「茈」（`purple`）

不带任何力的纯伤害场。和赫一样在玩家前方 1 格生成、朝视线末端飞出去（1 格/秒），
但**没有吸引力、没有排斥力、没有撕扯**：

1. 玩家前方 1 格生成，飞向视线末端 8 格，速度 1 格/秒，存在 **160 tick（8 秒）**；
2. 与它碰撞箱**相交的所有实体**（生物、玩家、掉落物、箭）会被卷住：先跟着球平移，
   再以 **0.1 格/tick** 的速度慢慢吸向球心，直到圆心重合；速度每 tick 清零（否则会被自己的
   动量甩出去），所以**不会摔飞**；**发射者完全不参与**（既不搬也不受伤）；
   连**穿墙**也一起（位置直接搬，不走碰撞；玩家由服务端强制下发位置）；
3. 被卷住的活体**每 tick** 吃一次「发射工具攻击力 × **10 × 等级**」的**绝对伤害**——
   跳护甲、跳保护附魔、跳抗性、跳伤害吸收，只有无敌帧/无敌标志挡得住（掉落物等默认不吃，见下方开关）；
4. 实体边长默认 **1.0**，这个边长同时就是卷入范围。

### 无限制「茈」（`infinity`，不是词条）

苍球与赫球**完全重合或一个包住另一个**时，两颗球融合成无限制「茈」：

- 生成在**被包住**那颗球的圆心，诞生后**不再移动**；
- 等级 = 苍等级 + 赫等级；伤害基础 = 两颗球的攻击力快照之和；
- 初始边长 = `(苍边长 + 赫边长)²`（1 级 `(0.8+3.2)² = 16 格`）；**边长硬上限 64 格**
  （10 级是 1600，直接截断——那么大的球每 tick 要伤害太多实体，会掉帧）；
- 每 tick 边长 += `(苍边长 + 赫边长) / 20`；
- 存在时间 = 等级 × 10 秒（默认 1+1=2 级 → 400 tick）；
- 两个伤害区，每 tick 各结算一次、分开算：
  **球体内**锁速度 + **两次**绝对伤害；**球体外、边长 ×3 的范围内**只吃**一次**、不限制移动；
- 伤害 = 伤害基础 × 10 × 等级；**发射者**在哪个区都只吃 0.01%（单次最多 1 点），球体内速度减半；
  苍和赫是两个人时，**两人都算发射者**；
- 贴图带射线（紫色），按等级旋转：1 级每秒一圈，等级越高越快。

### 对「掉落物之类的实体」的伤害（四组独立开关，默认只有无限制茈打开）

`[blue] directHitsEntities` / `[blue] tearHitsEntities`（苍）、
`[red] directHitsEntities` / `[red] tearHitsEntities`（赫）、
`[purple] directHitsEntities` / `[purple] tearHitsEntities`（虚式茈）、
`[purple] infinityDirectHitsEntities` / `[purple] infinityTearHitsEntities`（无限制茈）：

- 默认只打生物，以及本来就有受伤判定的非生物（末影水晶、船、矿车、画/物品展示框）；
- 打开后对应伤害也会命中掉落物、经验球、箭矢等：掉落物/经验球其实有内部血量（都是 5），
  被打空就消失；箭矢之类没有受伤判定，仍然不会掉血；
- 虚式茈和无限制茈没有吸引/排斥力、本来就不结算撕扯伤害，所以它们的 `*TearHitsEntities` 目前不触发
  （保留只为和苍/赫对称）；
- 默认值：无限制茈的 `infinityDirectHitsEntities` 为 `true`（融合球本来就该清场，
  注意别在自家掉落物旁边融合），其余全为 `false`；
- 撕扯伤害的开关只影响「撕扯」这一路：不开时拉扯掉落物只会把它们拖来拖去，不会打没。

### 接触方块爆炸（四个独立开关，默认全关）

`[blue] explodeOnBlock` / `[red] explodeOnBlock` / `[purple] explodeOnBlock`（虚式茈）/
`[purple] infinityExplodeOnBlock`（无限制茈）：
开启后球体碰到实心方块时**每 2 tick**在**碰到的那个方块中心**引爆一次**完整的真爆炸**（和 TNT 同一套，
会被防爆/爆炸保护拦住）。**威力 = 该球这一次的伤害数值**，实际爆炸尺寸（坑的半径、实体伤害范围）=
`sqrt(威力) × [explosion] radiusScale`：苍 5 → 2.2、赫 20 → 4.5、虚式茈 100 → 10、无限制茈 400 → 20。
发射者自己不吃这次爆炸。**硬度 < 0 的方块（基岩、屏障等不可破坏方块）不会触发爆炸。**

另外每隔 `[explosion] bodyScanIntervalTicks`（默认 20 = 1 秒）**完全遍历**球体碰撞箱：里面每找到一个
实心方块，就在那个方块中心**再引爆一次同样完整的爆炸**（和边缘触碰的爆炸完全一样），
用来清掉被整个吞住、表面碰不到的方块。爆炸会把周围一起炸掉，所以扫描继续往下走时已经炸过的位置
是空气、不会重复引爆；不设次数上限。**流体（水/岩浆）不算方块，不会触发。**
球心一次移动超过半个边长时也会立刻补扫一次（苍 是 level×8 格/秒，只按 1 秒定时会整段跳过路径）。

同一个方块最多被**同一颗球**引爆 `[explosion] maxPerBlock`（默认 4）次：接触爆炸和完全遍历共用这张
计数表，达到上限后就不再对这个方块引爆（爆不动的黑曜石/铁块之类不会每 2 tick 一直响）。0 = 不限。

爆炸计算由 `FastExplosion` 自实现（行为对齐原版 `Explosion`，含 Forge 的
`ExplosionEvent.Start / Detonate`），但射线方向预计算、射线步进零对象分配、破坏方块用原生
long 哈希表去重、粒子按 `[explosion] particleLimit` 限流，大威力时开销远低于原版。
坑口边缘全部由爆炸射线自己挖出来，不做任何“补齐”式的直接清除。

### 湮灭模式（虚式茈 / 无限制茈 各自独立开关，默认全关）

`[purple] annihilate`（虚式茈）/ `[purple] infinityAnnihilate`（无限制茈）：
开启后这颗球**不再对它遇到的方块做任何爆炸**，改为直接删除球体碰撞箱里的方块——无掉落、
无视爆炸抗性和硬度（基岩/屏障也会被删），流体（水/岩浆）不删。
湮灭优先级高于爆炸：两个开关同时开时只湮灭、不爆炸。

节奏：小球（覆盖 ≤ 4096 格）每 tick 全扫一次；无限制茈长大到更大体积后跟“完全遍历”同一个节奏
（默认 1 秒 / 球心移动半个边长），避免每 tick 扫几十万格。

## 技术要点

- **Forge CoreMod**：通过 `IFMLLoadingPlugin` 注册 ASM `IClassTransformer`，改写匠魂投射物相关字节码，
  实现诸武精通（远程伤害加成）与多重打击（滞留、穿透、多次结算）等原生词条体系难以实现的效果。
- **原版类 ASM 注入**：不使用 Mixin，直接改写 `EntityLivingBase` / `EntityPlayer` / `Entity` /
  `EntityDataManager` / `World` / `WorldClient` 的字节码，实现半神/乌龟/残命之契的生命值修改、
  本质的无视拦截、灵魂绑定的防缴械，以及不死的 `getHealth` 下限。
- **有血死亡兜底**：有些模组把「自己算一个 `newHealth` → `setHealth(newHealth)` → 用**局部变量**
  `newHealth <= 0` 判死 → 直接 `onDeath`」当伤害手段。
  本模组的生命值写入减伤在 `EntityDataManager.set(HEALTH, …)` 这层把致命写入抬回正数后，
  对方那个局部变量仍是 0，于是照样触发死亡事件；而原版 `EntityPlayerMP#onDeath` 不检查真实血量，
  会直接发死亡界面包、死亡提示、掉背包、记死亡次数，玩家真实血量却大于 0 ——
  点「重生」时服务端发现 `getHealth() > 0` 直接 return，表现就是「死亡界面 + 点复活还在原地」，
  不死图腾也不会触发（图腾判定在 `attackEntityFrom` 里，这条路径根本不过去）。
  `com.fox.health.FakeDeathGuard` 按 `[death] guardMode` 处理，拦截分两层：
  **主路径走 ASM** —— 钩子注入在 `EntityPlayerMP#onDeath` 方法最开头、`ForgeHooks.onLivingDeath`
  之前，假死时整个死亡流程直接 `return`，连 `LivingDeathEvent` 都不会发出（所以不受别的模组监听
  优先级/注册顺序影响，也不会出现「别人先看到这次假死并产生副作用」）；另有 `LivingDeathEvent`
  监听兜底「自己发死亡事件、绕过 `onDeath`」的模组。
  `1` = **完全不干预**（有血死亡照原版/别的模组的行为走）；`2` = **完全干预**（默认，只要服务端玩家
  真实血量 > 0 就拦下）。判定条件是「服务端玩家 + 真实血量 > 0」；不想被干预就设 1。
  真死（血量 ≤ 0）永远不拦；生物不处理（生物血量不为 0 时 `onDeath` 是很多模组的正常写法，
  比如自杀和死亡演出，拦下来会让生物卡死）。
- **副手自动攻击**：仿 RLCombat 引入玩家能力（Capability）记录副手攻击冷却，
  使副手工具能正确吃到自身的攻速与玩家来源（急迫、饰品等）的攻速加成。
- **自定义实体 + 粒子**：苍球是注册进 `EntityRegistry` 的原版实体，服务端跑位移/吸引/伤害，
  客户端每 tick 扫附近的苍球撒粒子（不注册实体渲染器，绕开渲染注册时机）；
  半径与边长走 `EntityDataManager` 自动同步，不额外写包。
  挥空触发靠客户端 `isSwingInProgress` 上升沿 + 一条自定义空包。
- **不要混淆的命名**：苍的 ID 是 `blue`，配置分类 `blue`，公式槽位 `blue.*Formula`；
  赫的 ID 是 `red`，配置分类 `red`，公式槽位 `red.*Formula`。

## 开发校验

ASM 改写在本机做离线严格校验（真实类 + 子 JVM `-Xverify:all` + 语义审计）：

```powershell
powershell -ExecutionPolicy Bypass -File verify-asm.ps1
```

会从 `FoxCorePlugin` 自动发现 transformer 与 `TARGETS` 表，验证：

- 每个产物的 JVM 字节码校验、父类完整性、`maxStack/maxLocals` 是否退化；
- 每个目标类该有的 hook 调用是否都注入（注入完整性）；
- 产物引用的 `com/fox/*` 方法/字段是否存在且描述符一致；
- `FoxFields` 里写死的 SRG 字段名是否真实存在；
- 验证器自身会用一段故意构造的坏字节码做自检，拒绝不了就报错。

## 依赖

- Minecraft 1.12.2
- Minecraft Forge 14.23.5.2864+
- Tinkers' Construct
- Construct's Armory

## 许可

本项目采用 **MIT License**，详见仓库内的 `LICENSE` 文件。
