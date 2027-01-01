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
            "《苍穹秘典》图文目录 (v6.1.0)",
            "一、中世纪熔炉与淬火锻造",
            "二、全材料获取途径图鉴 (JEI补全)",
            "三、稀有遗物与彩蛋获取途径",
            "四、联机基建：灵魂碑、传送碑与信号弹",
            "五、轻工业自动化与物流产线",
            "六、符文祭坛全 8 种仪式配方",
            "七、三维度地标、地下洞穴与分级NPC",
            "八、三大Boss攻略与防逃课机制",
            "九、开服热重载配置与实用指令"
    };

    private static final String[] ICON_IDS = {
            "aether_core:aether_codex",
            "aether_core:quenching_trough",
            "aether_core:aether_shard",
            "aether_core:neon_cat_bell",
            "aether_core:soul_grave",
            "aether_tech:aether_item_conduit",
            "arcane_forge:runic_altar",
            "relic_ruin:ancient_ruin_brick",
            "relic_ruin:ashen_greatsword",
            "aether_core:frontier_compass"
    };

    private static final String[][] PAGES = {
            {}, // Page 0 is interactive visual Table of Contents!
            {
                    "【真正的两步淬火锻造流程】",
                    "1. 将原版【铜锭】或【铁锭】放进熔炉 / 高炉烧制：",
                    "   • 铜锭 -> 【炽热铜坯】   • 铁锭 -> 【炽热灰铁坯】",
                    "2. 合成【淬火水槽】(石砖+铁锭+铁桶) 并用水桶注满 (4/4)，",
                    "   或直接找一口装水的原版【炼药锅】。",
                    "3. 手持炽热坯料右键水槽（潜行可批量淬火），伴随蒸汽",
                    "   锻出【淬火铜锭】或【灰铁锭】！"
            },
            {
                    "【JEI看不了来源的特殊材料全图鉴】",
                    "• [苍穹碎晶]：挖原版铁矿 11% 伴生掉落 / 遗迹与晶洞宝箱。",
                    "• [秘法琥珀]：挖原版煤矿/铜矿 9% 伴生掉落 / 流浪工匠兑换。",
                    "• [苍穹矿石]：主世界 Y=-58~20 生成，铁镐及以上开采。",
                    "• [猩红结晶]：每第7夜【猩红蚀月】击杀敌怪40%掉 / 守夜结算。",
                    "• [虚空晶碎]：末地虚空方尖碑宝箱 / 秘典学者高阶兑换。",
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
                    "【多人开荒四大护航基建】",
                    "• [以太灵魂石碑]：未开死亡不掉落时自动封存全部装备并报坐标，",
                    "  抗爆1200，本人或队友右键一键取回，绝不掉岩浆！",
                    "• [团队集结信号弹]：右键拉出34格高空光柱广播坐标+团队抗性加速。",
                    "• [以太传送碑 + 回城石]：绑定锚点随时回城，修补台可充能。",
                    "• [苍穹经验塔 & 战地营火]：存经验防掉级；营火6格回血清Debuff。"
            },
            {
                    "【轻工业半自动产线（低开销不卡服）】",
                    "• [苍穹发电机 + 能量导管]：40 tick 拓扑缓存供电网络。",
                    "• [魔导粉碎机]：通电双倍粉碎铁/金/铜/苍穹粗矿。",
                    "• [魔导合金熔炉]：高速冶炼余烬钢、符文黄铜、苍穹合金。",
                    "• [魔导物品导管]：定向抽取后方容器送入前方（每秒4个）。",
                    "• [自动农田收割塔]：通电自动收割7x7成熟作物并补种进箱。",
                    "• [以太磁吸收集塔 & 自动炮台]：吸10格掉落物；防穿墙守家。"
            },
            {
                    "【符文祭坛：周围2~3格摆4根魔力柱，空手右键启动】",
                    "1. 琥珀魔剑：灰铁剑 + 2秘法琥珀 + 2苍穹碎晶",
                    "2. 魔导权杖：烈焰棒 + 2苍穹魔尘 + 2秘法琥珀",
                    "3. 引力奇点法杖：魔导权杖 + 2虚空晶碎 + 2苍穹聚能晶核",
                    "4. 时隙闪现遗物：末影珍珠 + 2虚空晶碎 + 2苍穹碎晶",
                    "5. 苍穹结界图腾：不死图腾 + 2苍穹合金锭 + 2符文触媒",
                    "6. 唤雷风暴法杖：魔导权杖 + 2淬火铜锭 + 2苍穹碎晶"
            },
            {
                    "【三维度15种地标 & 分级解锁NPC】",
                    "• 主世界野外：精简频率，避开村庄生成，以荒野前哨、酒馆、",
                    "  悬赏广场、古墓与废弃聚落为主；地下含【苍穹晶洞】与【灰烬矿窟】。",
                    "• 下界/末地：下界【余烬哨塔】、末地外岛【虚空星辉方尖碑】。",
                    "• 3位武装NPC（工匠/斥候/学者）改为【Lv1新手->Lv4大师】分级解锁：",
                    "  多交易积累经验即可升级解锁高阶装备、遗物与彩蛋！"
            },
            {
                    "【三大Boss：暮色式守卫 + 防搭高反制】",
                    "• [荒野焦炎骑士]：守卫古墓祭坛，靠近12格苏醒；全副重甲。",
                    "• [余烬典狱长]：持【余烬之心】右键苍穹征召祭坛召唤。",
                    "• [灰烬苍穹主宰]：持【苍穹王冠】右键征召祭坛召唤终局Boss。",
                    "• 注意：三大Boss均具备【防搭高跃击与高空火球/冲击波反制】，",
                    "  强行搭3格方块逃课会被震落或直接遭Boss跃上高台斩击！"
            },
            {
                    "【开服配置与实用指令（数据结构已冻结）】",
                    "• config/aether-ash.json：支持调灵魂碑开关、血月间隔与守夜人数、",
                    "  Boss血量倍率(0.25~10.0x)、信号弹鼓舞半径与时长。",
                    "• /aether reload：管理员热重载配置，无需重启服务器！",
                    "• /aether perf：实时查看服务端 TPS / MSPT / 区块数 / JVM内存。",
                    "• /aether status：查看当前天数与下次猩红蚀月夜。"
            }
    };

    // Illustrated icon rows for pages 1..3 (rowIndex -> itemId)
    private static final String[][] PAGE_SIDE_ICONS = {
            {},
            {"aether_core:hot_copper_ingot", "aether_core:hot_ash_iron_ingot", "aether_core:quenching_trough", "aether_core:tempered_copper_ingot", "aether_core:ash_iron_ingot"},
            {"aether_core:aether_shard", "aether_core:arcane_amber", "aether_core:aetherium_ore", "aether_core:crimson_shard", "aether_core:voidglass_shard"},
            {"aether_core:wind_amber_charm", "aether_core:nether_stride_charm", "aether_core:void_anchor_charm", "aether_core:neon_cat_bell"},
            {"aether_core:soul_grave", "aether_core:rally_flare", "aether_core:aether_waystone", "aether_tech:aether_xp_obelisk"},
            {"aether_tech:aether_dynamo", "aether_tech:arcane_crusher", "aether_tech:aether_item_conduit", "aether_tech:aether_harvester", "aether_tech:aether_magnet_pedestal"},
            {"arcane_forge:runic_altar", "aether_core:amber_spellblade", "arcane_forge:arcane_wand", "arcane_forge:storm_caller_staff"},
            {"aether_core:frontier_compass", "aether_core:aether_lantern", "aether_core:ash_iron_spear"},
            {"relic_ruin:ashen_greatsword", "relic_ruin:cinder_heart", "relic_ruin:aether_crown", "relic_ruin:aetherblade"},
            {"aether_core:aether_codex", "aether_core:portable_workbench"}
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
            // Interactive clickable grid of 9 chapters!
            int startX = cx - 178;
            int startY = cy - 78;
            for (int i = 1; i < TITLES.length; i++) {
                int idx = i - 1;
                int col = idx % 2;
                int row = idx / 2;
                int bx = startX + col * 180;
                int by = startY + row * 28;
                final int targetPage = i;
                String shortLabel = TITLES[i].length() > 14 ? TITLES[i].substring(0, 14) : TITLES[i];
                this.addDrawableChild(ButtonWidget.builder(Text.literal("   " + shortLabel), b -> goToPage(targetPage))
                        .dimensions(bx, by, 174, 22).build());
            }
            this.addDrawableChild(ButtonWidget.builder(Text.literal("关闭"), b -> this.close())
                    .dimensions(cx - 35, cy + 86, 70, 20).build());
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

        // Header icon + title
        context.drawItem(stackOf(ICON_IDS[page]), left + 10, top + 6);
        context.drawCenteredTextWithShadow(this.textRenderer,
                "§6§l" + TITLES[page] + (page > 0 ? " §7(" + page + "/" + (TITLES.length - 1) + ")" : ""),
                cx + 6, top + 11, 0xFFFFFF);
        context.fill(left + 12, top + 26, right - 12, top + 27, 0xFF40C6E8);

        super.render(context, mouseX, mouseY, delta);

        if (page == 0) {
            // Draw item icons on top of each chapter button
            int startX = cx - 178;
            int startY = cy - 78;
            for (int i = 1; i < TITLES.length; i++) {
                int idx = i - 1;
                int col = idx % 2;
                int row = idx / 2;
                int ix = startX + col * 180 + 3;
                int iy = startY + row * 28 + 3;
                context.drawItem(stackOf(ICON_IDS[i]), ix, iy);
            }
            context.drawCenteredTextWithShadow(this.textRenderer, "§7点击任意章节按钮直接跳转 · 关闭后自动记忆当前页码", cx, cy + 68, 0xAAAACC);
        } else {
            int y = top + 34;
            for (String line : PAGES[page]) {
                context.drawTextWithShadow(this.textRenderer, line, left + 12, y, 0xE6E6F0);
                y += 14;
            }
            // Draw visual item strip at bottom of content box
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
