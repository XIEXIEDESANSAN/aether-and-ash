package com.aetherash.core;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class AetherCodexScreen extends Screen {
    private static int lastPage = 0;
    private int page = lastPage;

    private static final String[] TITLES = {
            "《苍穹秘典》图文目录 (v7.2.0)",
            "一、中世纪熔炉与淬火锻造",
            "二、全材料获取途径图鉴 (JEI补全)",
            "三、稀有遗物与彩蛋获取途径",
            "四、联机基建：灵魂碑、传送碑与邮箱",
            "五、轻工坊水车/风车与Create软适配",
            "六、魔导法杖编排、符文解密与祭坛",
            "七、三维度地标、地下洞穴与分级NPC",
            "八、三大Boss攻略与防逃课机制",
            "九、开服热重载配置与实用指令",
            "十、灰烬边疆：四大种族与动态外交",
            "十一、世界观残页：苍穹裂隙大灾变",
            "十二、主世界开荒前三步路线"
    };

    private static final String[] ICON_IDS = {
            "aether_core:aether_codex",
            "aether_core:quenching_trough",
            "aether_core:aether_shard",
            "aether_core:neon_cat_bell",
            "aether_core:soul_grave",
            "aether_tech:kinetic_waterwheel",
            "arcane_forge:runic_altar",
            "relic_ruin:ruin_stone_bricks",
            "relic_ruin:ashen_greatsword",
            "aether_core:frontier_compass",
            "relic_ruin:frontier_war_map",
            "relic_ruin:frontier_rift_key",
            "arcane_forge:ironwood_wand"
    };

    private static final String[][] PAGES = {
            {}, // Page 0 is interactive visual Table of Contents!
            {
                    "【真正的两步淬火锻造流程】",
                    "1. 将原版【铜锭】或【铁锭】放进熔炉 / 高炉烧制：",
                    "   • 铜锭 -> 【炽热铜坯】   • 铁锭 -> 【炽热灰铁坯】",
                    "2. 合成【淬火水槽】(石砖+铁锭+铁桶) 并用水桶注满 (4/4)，",
                    "   也可把炽热坯料直接丢进水槽触发自动淬火（适配漏斗产线）。",
                    "3. 手持炽热坯料右键水槽（潜行可批量淬火），伴随蒸汽",
                    "   锻出【淬火铜锭】或【灰铁锭】！"
            },
            {
                    "【JEI看不了来源的特殊材料全图鉴】",
                    "• [苍穹碎晶]：挖原版铁矿 11% 伴生掉落 / 遗迹与晶洞宝箱。",
                    "• [秘法琥珀]：挖原版煤矿/铜矿 9% 伴生掉落 / 流浪工匠兑换。",
                    "• [苍穹矿石]：主世界 Y=-58~20 生成，铁镐及以上开采。",
                    "• [猩红结晶]：每第7夜【猩红蚀月】击杀敌怪40%掉 / 守夜结算。",
                    "• [虚空晶碎]：黑曜石×4+末影珍珠合成×2 / 遗迹宝箱 / 学者兑换。",
                    "• [暗影魔筋/余烬核心/瘴疫毒腺]：击杀对应荒野精英怪掉落。"
            },
            {
                    "【稀有副手遗物 & 隐藏彩蛋获取方式】",
                    "• [风行琥珀坠/灰烬熔心石/苍穹护盾徽章]：工作台合成或NPC高阶换。",
                    "• [余烬踏火护符]：下界余烬哨塔宝箱 / 边境斥候大师交易。",
                    "• [虚空锚定护符]：末地外岛虚空方尖碑宝箱 / 秘典学者大师交易。",
                    "• [小氖猫的发光铃铛]：极稀有彩蛋！遗迹/晶洞宝箱低概率摸出，",
                    "  或将流浪工匠交易升至【Lv4 大师】后解锁限量兑换！"
            },
            {
                    "【多人开荒护航基建与生活设施】",
                    "• [以太灵魂石碑]：自动封存死亡装备并报坐标，抗爆1200，",
                    "  本人或队友右键一键取回，绝不掉岩浆！",
                    "• [边境木质邮箱 & 路标]：多人服跨城投递物品；路标指向据点。",
                    "• [团队集结信号弹]：右键拉出34格光柱广播坐标+团队抗性加速。",
                    "• [以太传送碑 + 回城石]：绑定锚点随时回城，修补台可充能。"
            },
            {
                    "【中世纪轻工坊 & Create 机械动力软适配】",
                    "• [中世纪水车]：贴近流动水自动给附近淬火槽补水并加速熔炉。",
                    "• [高空风车帆]：置于 Y>=72 露天高处提供稳定动能加速周围工坊。",
                    "• [魔导粉碎机/合金熔炉/物品导管]：低开销半自动矿石与农田产线。",
                    "• [Create 软联动]：装有机械动力时自动启用鼓风机洗涤/注液器",
                    "  批量淬火与辊压锻造配方；未安装 Create 时零依赖无报错。"
            },
            {
                    "【双轨魔导法术 & 符文祭坛仪式】",
                    "• 6大法术与3类Noita修饰符(双重/加速/余烬触发，限1层嵌套)。",
                    "• 右键未学会卷轴打开【5x5符文连线解密】(+35%领悟度)，",
                    "  也可直接插入铁木/灰铁/苍穹法杖实战借杖顿悟(+5%/次)！",
                    "• 符文祭坛(围4魔力柱空手右键)：琥珀魔剑、魔导权杖、",
                    "  引力奇点法杖、时隙闪现遗物、苍穹结界图腾、唤雷风暴法杖。"
            },
            {
                    "【三维度地标 & 分级解锁武装NPC】",
                    "• 主世界：荒野前哨、酒馆、悬赏广场、古墓与地下苍穹晶洞/灰烬矿窟。",
                    "• 下界/末地：下界【余烬哨塔】、末地外岛【虚空星辉方尖碑】。",
                    "• 3位武装NPC（工匠/斥候/学者）采用【Lv1新手->Lv4大师】解锁：",
                    "  多交易积累经验可逐步解锁高阶魔导卷轴、跨维遗物与限定彩蛋！"
            },
            {
                    "【三大Boss：旧纪元遗骸与防逃课机制】",
                    "• [荒野焦炎骑士]：旧纪元火葬骑士团遗骸，靠近古墓祭坛12格苏醒。",
                    "• [余烬典狱长]：熔炉裂谷看守者，持【余烬之心】右键征召祭坛召唤。",
                    "• [灰烬苍穹主宰]：崩塌苍穹网络的残响，持【苍穹王冠】召唤终局Boss。",
                    "• 警告：三大Boss均具备防搭高跃击与Boss领域边界锁死机制，",
                    "  强行搭方块或闪现逃课会被震落或直接遭跃击斩杀！"
            },
            {
                    "【开服细粒度配置与实用指令】",
                    "• config/aether-ash.json：支持热调灵魂碑、血月、Boss血量倍率、",
                    "  主世界战力系数、AI演化速度、沙盘日结周期与外交频率。",
                    "• /aether reload | /aether perf | /aether status",
                    "• /frontier status | /frontier supply <human|dwarf|elf|ash>",
                    "• /frontier skirmish [1-4] [all] | /frontier exportmap"
            },
            {
                    "【灰烬边疆 (±640) 四大种族与五档外交】",
                    "• 持【边疆裂隙之钥】往返固定沙盘维度；持【边疆战局沙盘图】查态势。",
                    "• 四族：人类边境领(均衡阵线)、深炉矮人(重甲破城工兵)、",
                    "  星林精灵(魔导游击结界)、灰烬氏族(高压掠夺突袭)。",
                    "• 五档外交：全面开战↔边境摩擦↔中立↔通商↔同盟(含抗霸同盟)。",
                    "• T1~T4小队支持残血后撤、搭45秒自动风化脚手架登城与玩家反制！"
            },
            {
                    "【世界观残页：苍穹裂隙大灾变】",
                    "• 纪元初，先民铸就横跨天际的【苍穹魔导网络】，引星辉入炉、",
                    "  以秘法琥珀驱动工坊，却在过度抽取世界有限矿脉时引发裂隙崩塌。",
                    "• 灾变撕裂了核心大陆——主世界退化为荒野孤村与失落古墓；",
                    "  而残存的核心战区被灰烬迷雾封锁，化作资源有限的【灰烬边疆】。",
                    "• 四大种族至今在迷雾中猜疑、结盟或先发打击——",
                    "  你的每一箱补给与每一场介入，都将改写边疆的最终纪元。"
            },
            {
                    "【主世界开荒前三步：淬火 → 装杖 → 裂隙之钥】",
                    "① 首次淬火：6石砖+铁桶+铁锭合【淬火水槽】并注水，烧铜/铁锭",
                    "   得炽热坯料，右键水槽产出【淬火铜锭】与【灰铁锭】。",
                    "② 首次装杖：挖煤/铜矿(9%伴生)获【秘法琥珀】，合【铁木法杖】",
                    "   (琥珀+淬火铜锭+木棍)与【流光照明卷轴】(纸+琥珀+2火把或萤石粉)；",
                    "   副手持卷轴、主手潜行右键装杖，右键解密(+35%)或实战(+5%)。",
                    "③ 边疆裂隙之钥：3苍穹碎晶(铁矿11%)+1余烬钢锭(铁+煤+烈焰粉)",
                    "   +1虚空晶碎(4黑曜石+末影珍珠)，集齐即可开启灰烬边疆！"
            }
    };

    private static final String[][] PAGE_SIDE_ICONS = {
            {},
            {"aether_core:hot_copper_ingot", "aether_core:hot_ash_iron_ingot", "aether_core:quenching_trough", "aether_core:tempered_copper_ingot", "aether_core:ash_iron_ingot"},
            {"aether_core:aether_shard", "aether_core:arcane_amber", "aether_core:aetherium_ore", "aether_core:crimson_shard", "aether_core:voidglass_shard"},
            {"aether_core:wind_amber_charm", "aether_core:nether_stride_charm", "aether_core:void_anchor_charm", "aether_core:neon_cat_bell"},
            {"aether_core:soul_grave", "aether_tech:frontier_mailbox", "aether_core:rally_flare", "aether_core:aether_waystone"},
            {"aether_tech:kinetic_waterwheel", "aether_tech:windmill_sail", "aether_tech:arcane_crusher", "aether_tech:aether_item_conduit"},
            {"arcane_forge:ironwood_wand", "arcane_forge:aether_archwand", "arcane_forge:runic_altar", "arcane_forge:storm_caller_staff"},
            {"aether_core:frontier_compass", "aether_core:aether_lantern", "aether_core:ash_iron_spear"},
            {"relic_ruin:ashen_greatsword", "relic_ruin:cinder_heart", "relic_ruin:aether_crown", "relic_ruin:aetherblade"},
            {"aether_core:aether_codex", "aether_core:portable_workbench"},
            {"relic_ruin:frontier_rift_key", "relic_ruin:frontier_war_map", "relic_ruin:temp_scaffold"},
            {"relic_ruin:ashen_knight_trophy", "relic_ruin:cinder_warden_trophy", "relic_ruin:sovereign_trophy"},
            {"aether_core:quenching_trough", "arcane_forge:ironwood_wand", "arcane_forge:scroll_lumos_orb", "relic_ruin:frontier_rift_key"}
    };

    public AetherCodexScreen() {
        super(Text.literal("苍穹秘典"));
        if (lastPage < 0 || lastPage >= TITLES.length) lastPage = 0;
        this.page = lastPage;
    }

    private static ItemStack stackOf(String id) {
        Item item = Registries.ITEM.get(new Identifier(id));
        return item == Items.AIR ? new ItemStack(Items.BOOK) : new ItemStack(item);
    }

    private void goToPage(int target) {
        this.page = Math.max(0, Math.min(TITLES.length - 1, target));
        lastPage = this.page;
        this.clearChildren();
        this.init();
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;

        if (page == 0) {
            // Interactive clickable grid of 11 chapters (2 cols x 6 rows)
            int startX = cx - 178;
            int startY = cy - 82;
            for (int i = 1; i < TITLES.length; i++) {
                int idx = i - 1;
                int col = idx % 2;
                int row = idx / 2;
                int bx = startX + col * 180;
                int by = startY + row * 24;
                final int targetPage = i;
                String shortLabel = TITLES[i].length() > 14 ? TITLES[i].substring(0, 14) : TITLES[i];
                this.addDrawableChild(ButtonWidget.builder(Text.literal("   " + shortLabel), b -> goToPage(targetPage))
                        .dimensions(bx, by, 174, 20).build());
            }
            this.addDrawableChild(ButtonWidget.builder(Text.literal("关闭"), b -> this.close())
                    .dimensions(cx - 35, cy + 88, 70, 20).build());
        } else {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("< 上一章"), b -> {
                if (page > 0) goToPage(page - 1);
            }).dimensions(cx - 175, cy + 86, 68, 20).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("返回目录"), b -> goToPage(0))
                    .dimensions(cx - 88, cy + 86, 74, 20).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("关闭"), b -> this.close())
                    .dimensions(cx + 14, cy + 86, 62, 20).build());

            this.addDrawableChild(ButtonWidget.builder(Text.literal("下一章 >"), b -> {
                if (page < TITLES.length - 1) goToPage(page + 1);
            }).dimensions(cx + 107, cy + 86, 68, 20).build());
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        int cx = this.width / 2;
        int cy = this.height / 2;
        int left = cx - 192;
        int top = cy - 116;
        int right = cx + 192;
        int bottom = cy + 114;

        context.fill(left - 2, top - 2, right + 2, bottom + 2, 0xFFCEA24A);
        context.fill(left, top, right, bottom, 0xF0181622);

        context.drawItem(stackOf(ICON_IDS[page]), left + 10, top + 6);
        context.drawCenteredTextWithShadow(this.textRenderer,
                "§6§l" + TITLES[page] + (page > 0 ? " §7(" + page + "/" + (TITLES.length - 1) + ")" : ""),
                cx + 6, top + 11, 0xFFFFFF);
        context.fill(left + 12, top + 26, right - 12, top + 27, 0xFF40C6E8);

        super.render(context, mouseX, mouseY, delta);

        if (page == 0) {
            int startX = cx - 178;
            int startY = cy - 82;
            for (int i = 1; i < TITLES.length; i++) {
                int idx = i - 1;
                int col = idx % 2;
                int row = idx / 2;
                int ix = startX + col * 180 + 3;
                int iy = startY + row * 24 + 2;
                context.drawItem(stackOf(ICON_IDS[i]), ix, iy);
            }
            context.drawCenteredTextWithShadow(this.textRenderer, "§7点击任意章节直接跳转 · 已收录魔法/轻工坊/四族外交与世界观残页", cx, cy + 72, 0xAAAACC);
        } else {
            int y = top + 34;
            for (String line : PAGES[page]) {
                context.drawTextWithShadow(this.textRenderer, line, left + 12, y, 0xE6E6F0);
                y += 14;
            }
            String[] icons = PAGE_SIDE_ICONS[page];
            if (icons.length > 0) {
                int stripY = cy + 56;
                int startX = cx - (icons.length * 24) / 2;
                context.fill(left + 14, stripY - 3, right - 14, stripY + 19, 0x66282438);
                for (int k = 0; k < icons.length; k++) {
                    context.drawItem(stackOf(icons[k]), startX + k * 24 + 4, stripY);
                }
            }
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
