package com.aetherash.tech;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

@Environment(EnvType.CLIENT)
public class TechMachineScreen extends HandledScreen<TechMachineScreenHandler> {
    private static final Identifier TEXTURE = new Identifier(AetherTechMod.MOD_ID, "textures/gui/machine_gui.png");

    public TechMachineScreen(TechMachineScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int x = (width - backgroundWidth) / 2;
        int y = (height - backgroundHeight) / 2;
        context.drawTexture(TEXTURE, x, y, 0, 0, backgroundWidth, backgroundHeight);

        // Energy bar fill (x+14..x+28, y+18..y+70)
        int energyH = (int) (52.0 * handler.getEnergy() / handler.getMaxEnergy());
        if (energyH > 0) {
            context.fill(x + 14, y + 70 - energyH, x + 28, y + 70, 0xFF40C6E8);
        }
        // Progress bar fill (x+77..x+99, y+39..y+47)
        int progW = (int) (22.0 * handler.getProgress() / handler.getMaxProgress());
        if (progW > 0) {
            context.fill(x + 77, y + 39, x + 77 + progW, y + 47, 0xFFFFA43A);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        super.render(context, mouseX, mouseY, delta);
        drawMouseoverTooltip(context, mouseX, mouseY);
        int x = (width - backgroundWidth) / 2;
        int y = (height - backgroundHeight) / 2;
        context.drawTextWithShadow(textRenderer, handler.getEnergy() + " AF", x + 34, y + 6, 0xFF7BE8FF);
    }
}
