package com.aetherash.core;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

@Environment(EnvType.CLIENT)
public class AetherCodexScreen extends Screen {
    private static int lastPage = 0;
    private int page = lastPage;

    private static final String[] TITLES = {
            "一、世界铁律与猩红蚀月",
            "二、前期开荒：伴生矿、武器与护甲",
            "三、传送碑、经验塔、营火与磁吸塔",
            "四、三大副手遗物与随身工匠包",
            "五、十一种地表建筑与三大友好NPC",
            "六、险境生态与五大精英敌怪",
            "七、魔导工坊：符文祭坛全8种仪式",
            "八、齿轮动力：苍穹机械与修补台",
            "九、古墓小Boss与双终局Boss攻略",
            "十、跨维度遗迹、轻工业物流与开服配置"
    };

    private static final String[][] PAGES = {
            {
                    "欢迎来到《苍穹与灰烬》1.20.1 硬核轻科技轻魔法套件 (v6.0.0 精修版)！",
                    "• 苍穹矿石生成于主世界 Y=-58 ~ 20，需铁镐及以上开采。",
                    "• 每第 7 夜触发【猩红蚀月】：敌怪大幅强化且无法睡觉，40%掉【猩红结晶】。",
                    "• 按 L 键可随时查看内置的 27 节点【苍穹与灰烬】进度指引树！",
                    "• 零刷级数值树，全靠探索地标、机制反制、轻科技产线与多人配合通关。"
            },
            {
                    "【原版矿石伴生 + 完整前中期装备线】",
                    "• 挖原版煤/铜矿 9% 爆【秘法琥珀】，挖铁矿 11% 爆【以太碎片】。",
                    "• 基础全套：回火铜镐 / 灰铁剑、镐、斧 + 【灰铁战甲】(整套常驻抗性I)。",
                    "• 特色技能武具：回火铜巨斧(3.5格旋风斩)、灰铁长矛(突刺+抗性)、",
                    "  灰铁矿工锤(1x2开道)、拓荒提灯(夜视+敌怪透视)、荒野寻迹罗盘(找NPC/传送碑)。",
                    "• 中期进阶：琥珀魔剑(3发魔弹)、烬火短弓(速射火焰箭)、烬钢戟/3x3重锤。"
            },
            {
                    "【联机探险四大基建神器】",
                    "• 【以太传送碑】：右键绑定个人锚点；持【归途卷轴】或可充能的",
                    "  【以太回城石】(8充能，可用修补台充能) 随时跨距离瞬移回传！",
                    "• 【苍穹经验塔】：右键存入经验等级，潜行+右键取出，硬核死不掉级！",
                    "• 【荒野战地营火】：6格内玩家回血并自动清除流血/瘴气，8格内敌怪虚弱。",
                    "• 【以太磁吸收集塔】：放箱子/木桶旁，自动将10格内掉落物吸入容器！"
            },
            {
                    "【三大副手被动遗物护符 + 随身工匠包】",
                    "• 【风行琥珀坠】(羽毛+金锭+琥珀)：副手常驻【速度 I】与【跳跃提升 I】。",
                    "• 【灰烬熔心石】(岩浆膏+回火铜+琥珀)：副手常驻【防火】，下界神器。",
                    "• 【苍穹护盾徽章】(以太碎片+灰铁+虚空晶碎)：每20秒自动刷新【伤害吸收I】。",
                    "• 【随身魔导工匠包】(鞣制硬皮+工作台+回火铜)：右键在野外随时打开工作台！",
                    "• 以上护符除合成外，也可在边境斥候与秘典学者处直接用绿宝石兑换。"
            },
            {
                    "【11种精装地表建筑 & 3位武装驻营NPC】",
                    "• 友好据点：荒野酒馆、工匠蒸汽工坊、学者观测塔、游侠营地、边境补给驿站、",
                    "  【荒野悬赏广场】(3位NPC齐聚 + 传送碑 + 营火 + 磁吸收集塔！)。",
                    "• 冒险地牢：废墟哨塔、沉没圣殿、古代魔导宝库(2只傀儡守护)、",
                    "  焦炎骑士古墓(小Boss守护)、黑曜石Boss竞技场。",
                    "• 三大NPC均手持武器、自动回营缓回血，并收购原版铜/煤/腐肉/骨头换绿宝石！"
            },
            {
                    "【生态威胁与 5 种精英敌怪】",
                    "• 穿【开拓者套】常驻速度I；【香料肉干】回饱食+抗性；【琥珀药剂】回血+急迫。",
                    "• 【防毒滤面头盔/净蚀护符】免疫深渊瘴气；【霜织恒温斗篷】抵御极端温压。",
                    "• 灰烬潜行者(掉暗影魔筋)、余烬魔像(掉余烬核心)、瘴疫织者(掉毒腺)。",
                    "• 锈蚀魔导傀儡(重甲蒸汽守卫，掉回火铜/灰铁/魔尘)。",
                    "• 虚空裂隙游魂(夜间远程魔法弹，掉以太碎片/虚空晶碎)。"
            },
            {
                    "【符文祭坛：中央1祭坛 + 东南西北距2格放4魔力柱（8种仪式）】",
                    "• [前期] 琥珀魔剑 = 铁剑 + 2秘法琥珀 + 2回火铜锭",
                    "• [前期] 虚空晶碎 = 紫水晶碎片 + 2秘法琥珀 + 2以太碎片",
                    "• [前期] 唤雷风暴法杖 = 魔导权杖 + 2回火铜锭 + 2以太碎片",
                    "• 苍穹聚能晶核 = 符文触媒 + 2苍穹魔尘 + 2虚空晶碎",
                    "• 时隙闪现遗物 = 末影珍珠 + 2苍穹魔尘 + 2符文黄铜",
                    "• 引力奇点法杖 = 魔导权杖 + 2虚空晶碎 + 2余烬钢",
                    "• 结界图腾(触媒+2猩红+2余烬钢) | 余烬魔典(书+2烈焰棒+2猩红)"
            },
            {
                    "【苍穹能流(AF)轻科技 & 魔导修补台】",
                    "• 魔导修补台：手持受损装备右键消耗1魔尘/琥珀修25%耐久；",
                    "  【潜行+右键】一键批量修复全身护甲与主手武器！",
                    "• 苍穹发电机(拓扑缓存8倍优化) + 能量导管 + 魔导粉碎机(1->2) + 合金熔炉。",
                    "• 苍穹自动炮台(14格视线防穿墙索敌)；蒸汽钩索、推进背包、矿脉探测仪、脉冲弩。"
            },
            {
                    "【古墓小Boss + 双阶段多人大Boss攻略】",
                    "• [中期小Boss] 荒野焦炎骑士(180HP+50/人)：镇守焦炎骑士古墓，会火焰冲锋",
                    "  与火环爆发，必掉【焦炎大剑】(右键11格穿透燃烧剑气波) + 余烬钢！",
                    "• [中期Boss] 余烬典狱长(280HP+80/人)：持【余烬之心】右键黑曜石级征召祭坛。",
                    "• [终局Boss] 灰烬苍穹主宰(520HP+140/人)：持【苍穹王冠】右键征召祭坛，",
                    "  掉落【主宰之心】锻造终局【苍穹裂空刃】与【主宰庇佑圣盾】！"
            },
            {
                    "【性能监控、指令与优化Mod适配】",
                    "• 零侵入式渲染Mixin + 32格BER剔除 + 错峰Tick，完美兼容 Sodium/Lithium/Iris。",
                    "• /aether perf   实时查看服务器 TPS / MSPT / 已加载区块 / 内存占用",
                    "• /aether status 查看血月倒计时 | /aether codex 补领《苍穹秘典》",
                    "• /aether bloodmoon start|stop (OP) 手动开关猩红蚀月"
            }
    };

    public AetherCodexScreen() {
        super(Text.literal("苍穹秘典 (Aether Codex v6.0.0)"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int cy = this.height / 2;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("< 上一章"), b -> {
            if (page > 0) { page--; lastPage = page; }
        }).dimensions(cx - 160, cy + 84, 74, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("下一章 >"), b -> {
            if (page < TITLES.length - 1) { page++; lastPage = page; }
        }).dimensions(cx + 86, cy + 84, 74, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("关闭"), b -> this.close())
                .dimensions(cx - 35, cy + 84, 70, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        int cx = this.width / 2;
        int cy = this.height / 2;
        int left = cx - 185;
        int top = cy - 112;
        int right = cx + 185;
        int bottom = cy + 112;

        context.fill(left - 2, top - 2, right + 2, bottom + 2, 0xFFCEA24A);
        context.fill(left, top, right, bottom, 0xEE181622);

        context.drawCenteredTextWithShadow(this.textRenderer,
                "§6§l" + TITLES[page] + " §7(" + (page + 1) + "/" + TITLES.length + ")",
                cx, top + 11, 0xFFFFFF);
        context.fill(left + 12, top + 25, right - 12, top + 26, 0xFF40C6E8);

        int y = top + 34;
        for (String line : PAGES[page]) {
            context.drawTextWithShadow(this.textRenderer, line, left + 12, y, 0xE6E6F0);
            y += 13;
        }

        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
