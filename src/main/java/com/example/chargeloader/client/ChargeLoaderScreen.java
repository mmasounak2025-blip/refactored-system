package com.example.chargeloader.client;

import com.example.chargeloader.ChargeLoaderMod;
import com.example.chargeloader.menu.ChargeLoaderMenu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class ChargeLoaderScreen extends AbstractContainerScreen<ChargeLoaderMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(ChargeLoaderMod.MOD_ID, "textures/gui/charge_loader.png");

    public ChargeLoaderScreen(ChargeLoaderMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 178;
    }

    @Override
    protected void init() {
        super.init();
        addButton("-8", ChargeLoaderMenu.BTN_MINUS_8, 90);
        addButton("-1", ChargeLoaderMenu.BTN_MINUS_1, 110);
        addButton("+1", ChargeLoaderMenu.BTN_PLUS_1, 130);
        addButton("+8", ChargeLoaderMenu.BTN_PLUS_8, 150);
    }

    private void addButton(String label, int id, int x) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> {
            if (this.minecraft != null && this.minecraft.gameMode != null) {
                this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, id);
            }
        }).bounds(this.leftPos + x, this.topPos + 30, 18, 14).build());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.blit(TEXTURE, this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);
        int fill = (int) (76 * (this.menu.getPercent() / 100.0f));
        if (fill > 0) g.blit(TEXTURE, this.leftPos + 91, this.topPos + 49, 0, 190, fill, 4);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, this.title, 8, 5, 0xFFFFFF, true);
        g.drawString(this.font, Component.translatable("gui.chargeloader.propellant"), 8, 18, 0x303038, false);
        g.drawString(this.font, Component.translatable("gui.chargeloader.shells"), 8, 54, 0x303038, false);
        g.drawString(this.font, this.playerInventoryTitle, 8, 85, 0x303038, false);

        g.drawString(this.font, Component.translatable("gui.chargeloader.charges", this.menu.getTarget()),
                90, 20, 0x303038, false);
        g.drawString(this.font, Component.translatable("gui.chargeloader.rpm", this.menu.getRpm()),
                132, 20, 0x505862, false);

        Component status = Component.translatable(this.menu.getStatus().translationKey());
        g.drawWordWrap(this.font, status, 91, 61, 76, 0x2a2a30);
    }
}
