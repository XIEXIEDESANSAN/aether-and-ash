package com.aetherash.arcane;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public class RuneDecipherScreen extends Screen {
    private static final int GRID = 5;
    private static final int CELL = 32;
    private static final int[] PAIR_COLORS = { 0xFF38BDF8, 0xFFF97316, 0xFFFACC15 };
    private static final String[] PAIR_GLYPHS = { "✦", "◈", "☀" };

    // Verified 100% solvable 5x5 non-crossing 3-pair layouts: {pairIdx -> {r1, c1, r2, c2}}
    private static final int[][][] BASE_LAYOUTS = {
            { {0,0, 4,1}, {0,2, 4,3}, {1,4, 3,4} },
            { {0,0, 2,2}, {0,4, 4,4}, {4,0, 3,3} },
            { {0,1, 4,0}, {1,2, 3,4}, {0,4, 4,3} },
            { {0,0, 3,1}, {0,3, 2,4}, {4,0, 4,4} },
            { {1,0, 4,2}, {0,1, 2,3}, {0,4, 4,4} },
            { {0,0, 4,0}, {1,1, 3,3}, {0,4, 4,3} }
    };

    private final String spellId;
    private final int currentMastery;
    private final long puzzleSeed;
    private final int[][] endpoints = new int[3][4];
    @SuppressWarnings("unchecked")
    private final List<int[]>[] paths = new List[3];
    private int activePair = -1;
    private boolean solvedSent = false;

    public RuneDecipherScreen(String spellId, int currentMastery, long puzzleSeed) {
        super(Text.literal("符文回路解密"));
        this.spellId = spellId;
        this.currentMastery = currentMastery;
        this.puzzleSeed = puzzleSeed;
        for (int i = 0; i < 3; i++) paths[i] = new ArrayList<>();
        initLayout();
    }

    private void initLayout() {
        int idx = Math.floorMod((int) puzzleSeed, BASE_LAYOUTS.length);
        int rot = Math.floorMod((int) (puzzleSeed >> 4), 4);
        boolean flip = ((puzzleSeed >> 6) & 1L) != 0;
        for (int p = 0; p < 3; p++) {
            int[] src = BASE_LAYOUTS[idx][p];
            int[] a = transform(src[0], src[1], rot, flip);
            int[] b = transform(src[2], src[3], rot, flip);
            endpoints[p][0] = a[0];
            endpoints[p][1] = a[1];
            endpoints[p][2] = b[0];
            endpoints[p][3] = b[1];
        }
    }

    private int[] transform(int r, int c, int rot, boolean flip) {
        if (flip) c = GRID - 1 - c;
        for (int i = 0; i < rot; i++) {
            int nr = c;
            int nc = GRID - 1 - r;
            r = nr;
            c = nc;
        }
        return new int[]{r, c};
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int bottomY = this.height / 2 + (GRID * CELL) / 2 + 18;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("重置回路"), b -> {
            for (int i = 0; i < 3; i++) paths[i].clear();
            activePair = -1;
        }).dimensions(cx - 95, bottomY, 85, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("关闭"), b -> this.close())
                .dimensions(cx + 10, bottomY, 85, 20).build());
    }

    private int gridLeft() { return this.width / 2 - (GRID * CELL) / 2; }
    private int gridTop() { return this.height / 2 - (GRID * CELL) / 2 + 8; }

    private int findEndpointPair(int r, int c) {
        for (int p = 0; p < 3; p++) {
            if ((endpoints[p][0] == r && endpoints[p][1] == c) || (endpoints[p][2] == r && endpoints[p][3] == c)) {
                return p;
            }
        }
        return -1;
    }

    private boolean isCellOccupiedByOther(int pair, int r, int c) {
        for (int p = 0; p < 3; p++) {
            if (p == pair) continue;
            if ((endpoints[p][0] == r && endpoints[p][1] == c) || (endpoints[p][2] == r && endpoints[p][3] == c)) return true;
            for (int[] cell : paths[p]) {
                if (cell[0] == r && cell[1] == c) return true;
            }
        }
        return false;
    }

    private boolean isPairConnected(int p) {
        if (paths[p].size() < 2) return false;
        int[] first = paths[p].get(0);
        int[] last = paths[p].get(paths[p].size() - 1);
        boolean startA = (first[0] == endpoints[p][0] && first[1] == endpoints[p][1]);
        boolean endB = (last[0] == endpoints[p][2] && last[1] == endpoints[p][3]);
        boolean startB = (first[0] == endpoints[p][2] && first[1] == endpoints[p][3]);
        boolean endA = (last[0] == endpoints[p][0] && last[1] == endpoints[p][1]);
        return (startA && endB) || (startB && endA);
    }

    private void tryExtendTo(int r, int c) {
        if (activePair < 0 || r < 0 || r >= GRID || c < 0 || c >= GRID) return;
        List<int[]> path = paths[activePair];
        if (path.isEmpty()) return;
        if (isCellOccupiedByOther(activePair, r, c)) return;

        // If already in own path, backtrack to it
        for (int i = 0; i < path.size(); i++) {
            if (path.get(i)[0] == r && path.get(i)[1] == c) {
                while (path.size() > i + 1) path.remove(path.size() - 1);
                return;
            }
        }
        int[] tail = path.get(path.size() - 1);
        if (Math.abs(tail[0] - r) + Math.abs(tail[1] - c) == 1) {
            if (isPairConnected(activePair)) return;
            path.add(new int[]{r, c});
            checkAllSolved();
        }
    }

    private void checkAllSolved() {
        if (solvedSent) return;
        if (isPairConnected(0) && isPairConnected(1) && isPairConnected(2)) {
            solvedSent = true;
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeString(spellId);
            buf.writeLong(puzzleSeed);
            ClientPlayNetworking.send(ArcaneNetworking.C2S_COMPLETE_DECIPHER, buf);
            this.close();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int c = (int) Math.floor((mouseX - gridLeft()) / CELL);
        int r = (int) Math.floor((mouseY - gridTop()) / CELL);
        if (r >= 0 && r < GRID && c >= 0 && c < GRID) {
            int ep = findEndpointPair(r, c);
            if (ep >= 0) {
                activePair = ep;
                paths[ep].clear();
                paths[ep].add(new int[]{r, c});
                return true;
            }
            if (activePair >= 0) {
                tryExtendTo(r, c);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        int c = (int) Math.floor((mouseX - gridLeft()) / CELL);
        int r = (int) Math.floor((mouseY - gridTop()) / CELL);
        if (activePair >= 0 && r >= 0 && r < GRID && c >= 0 && c < GRID) {
            tryExtendTo(r, c);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.renderBackground(ctx);
        int gx = gridLeft();
        int gy = gridTop();
        int gw = GRID * CELL;
        int panelLeft = gx - 34;
        int panelTop = gy - 54;
        int panelRight = gx + gw + 34;
        int panelBottom = gy + gw + 46;

        ctx.fill(panelLeft, panelTop, panelRight, panelBottom, 0xEE131824);
        ctx.drawBorder(panelLeft, panelTop, panelRight - panelLeft, panelBottom - panelTop, 0xFF38BDF8);

        SpellRegistry.SpellEntry spell = SpellRegistry.getSpell(spellId);
        String titleStr = "符文解密：" + (spell != null ? spell.displayName : spellId);
        int nextGain = Math.min(35, Math.max(0, 100 - currentMastery));
        int nextTotal = Math.min(100, currentMastery + nextGain);
        String nextHint = nextTotal >= 100
                ? "本次完成 +" + nextGain + "% → 100% 彻底领悟！"
                : "本次完成 +" + nextGain + "% → " + nextTotal + "%";
        ctx.drawCenteredTextWithShadow(this.textRenderer, titleStr, this.width / 2, panelTop + 8, 0xFFE2E8F0);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "领悟进度: " + currentMastery + "% / 100% · " + nextHint,
                this.width / 2, panelTop + 21, 0xFF7DD3FC);

        // Progress bar (current solid + next-solve preview tint)
        int barW = gw;
        ctx.fill(gx, panelTop + 34, gx + barW, panelTop + 41, 0xFF1E293B);
        ctx.fill(gx, panelTop + 34, gx + (barW * nextTotal) / 100, panelTop + 41, 0xFF1D4ED8);
        ctx.fill(gx, panelTop + 34, gx + (barW * currentMastery) / 100, panelTop + 41, 0xFF38BDF8);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "连通3对同色符文且路径不交叉",
                this.width / 2, panelTop + 44, 0xFF94A3B8);

        // Draw grid
        for (int r = 0; r < GRID; r++) {
            for (int c = 0; c < GRID; c++) {
                int x = gx + c * CELL;
                int y = gy + r * CELL;
                ctx.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFF1E2538);
            }
        }

        // Draw paths
        for (int p = 0; p < 3; p++) {
            int col = PAIR_COLORS[p];
            List<int[]> path = paths[p];
            for (int i = 0; i < path.size(); i++) {
                int[] cell = path.get(i);
                int x = gx + cell[1] * CELL;
                int y = gy + cell[0] * CELL;
                ctx.fill(x + 8, y + 8, x + CELL - 8, y + CELL - 8, col);
                if (i > 0) {
                    int[] prev = path.get(i - 1);
                    int px = gx + prev[1] * CELL;
                    int py = gy + prev[0] * CELL;
                    int minX = Math.min(x, px) + 10;
                    int minY = Math.min(y, py) + 10;
                    int maxX = Math.max(x, px) + CELL - 10;
                    int maxY = Math.max(y, py) + CELL - 10;
                    ctx.fill(minX, minY, maxX, maxY, col);
                }
            }
        }

        // Draw endpoints
        for (int p = 0; p < 3; p++) {
            int col = PAIR_COLORS[p];
            int[][] pts = { {endpoints[p][0], endpoints[p][1]}, {endpoints[p][2], endpoints[p][3]} };
            for (int[] pt : pts) {
                int x = gx + pt[1] * CELL;
                int y = gy + pt[0] * CELL;
                ctx.fill(x + 4, y + 4, x + CELL - 4, y + CELL - 4, col);
                ctx.fill(x + 7, y + 7, x + CELL - 7, y + CELL - 7, 0xFF0F172A);
                ctx.drawCenteredTextWithShadow(this.textRenderer, PAIR_GLYPHS[p], x + CELL / 2, y + CELL / 2 - 4, col);
            }
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
