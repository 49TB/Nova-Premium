package dev.novapremium.gui;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.config.ConfigManager;
import dev.novapremium.hud.HudLayout;
import dev.novapremium.hud.HudModule;
import dev.novapremium.module.Module;
import dev.novapremium.util.BackdropBlurRenderer;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Lunar-style HUD editor.
 * <p>
 * Every HUD element (including switched-off ones, drawn as grey ghosts) is placed at its
 * real position and can be dragged with the mouse. While dragging, the element snaps to
 * the screen edges, the screen centre and the edges of other elements within a few
 * pixels, and the snapped guide line is drawn so the alignment is obvious. A bottom bar
 * toggles the selected element's label and background, and opens its full colour settings.
 */
public final class HudEditorScreen extends Screen {
    private static final float SNAP_DISTANCE = 4.0F;
    private static final int MARGIN = 4;

    private final List<HudModule> elements = new ArrayList<>();

    private HudModule selected;
    private HudModule dragging;
    private float dragOffsetX;
    private float dragOffsetY;
    private Float guideX;
    private Float guideY;

    private float doneX;
    private float doneY = 10.0F;
    private float resetX;
    private float resetY = 10.0F;

    public HudEditorScreen() {
        super(Text.literal("Nova Premium HUD Editor"));
    }

    @Override
    protected void init() {
        this.elements.clear();
        if (NovaPremiumClient.getModuleManager() != null) {
            for (Module module : NovaPremiumClient.getModuleManager().getModules()) {
                if (module instanceof HudModule hud) {
                    this.elements.add(hud);
                }
            }
        }
        this.doneX = this.width - 52.0F;
        this.resetX = this.width - 106.0F;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // Capture and blur Minecraft's main colour buffer once for this frame so SDF HUD
        // plates refract the real background while the editor is open.
        BackdropBlurRenderer.captureBackdrop();
        super.render(context, mouseX, mouseY, deltaTicks);
        TextRenderer textRenderer = this.client.textRenderer;

        // Theme-tinted dark glass dim so the editor belongs to the active theme.
        context.fill(0, 0, this.width, this.height, ColorUtils.scaleAlpha(Theme.windowTint(), 0.86F));

        // Alignment grid, faintly tinted with the theme accent.
        int gridLine = Theme.withAlpha(Theme.primary(), 9);
        for (int x = 0; x < this.width; x += 20) {
            context.fill(x, 0, x + 1, this.height, gridLine);
        }
        for (int y = 0; y < this.height; y += 20) {
            context.fill(0, y, this.width, y + 1, gridLine);
        }

        for (HudModule element : this.elements) {
            float[] position = HudLayout.get(element.getName());
            int x = Math.round(position[0]);
            int y = Math.round(position[1]);

            int selectionColor = element.isEnabled()
                    ? Theme.withAlpha(Theme.primary(), element == this.dragging ? 220 : 45)
                    : ColorUtils.rgba(0x8B95A6, element == this.dragging ? 220 : 45);
            RenderUtils.roundedBorder(context, x - 1.0F, y - 1.0F, element.getWidth() + 2.0F, element.getHeight() + 2.0F,
                    4.0F, 1.0F, selectionColor);
            if (element.isEnabled()) {
                element.renderAt(context, x, y);
            } else {
                RenderUtils.roundedRect(context, x, y, element.getWidth(), element.getHeight(), 3.0F,
                        ColorUtils.rgba(0xFFFFFF, 8));
                RenderUtils.text(context, textRenderer, element.getName() + " (off)",
                        x + 4.0F, y + 4.0F, ColorUtils.rgba(0x8B95A6, 200), false);
            }
        }

        // Chrome is drawn after the elements so HUD content never covers the editor text.
        // A smoked-glass plate keeps the instructions readable over bright game scenes; its
        // width stops before the Reset / Done buttons so the two never overlap.
        String hint1 = "Drag elements - they snap to edges and each other";
        String hint2 = "Label, background and colours: use the selected element's bar";
        String hint3 = "Grey elements are switched off - right click any element to toggle it";
        float hintWidth = Math.max(RenderUtils.textWidth(textRenderer, hint1),
                Math.max(RenderUtils.textWidth(textRenderer, hint2),
                        RenderUtils.textWidth(textRenderer, hint3)));
        float plateRoom = Math.max(120.0F, this.width - 122.0F);
        float plateWidth = Math.min(plateRoom, Math.max(180.0F, hintWidth + 20.0F));
        SdfRenderer.container(context, 4.0F, 3.0F, plateWidth, 57.0F, 8.0F, Theme.material(),
                ColorUtils.rgba(0x0B0C10, 224), ColorUtils.rgba(0x11131A, 224), 1.0F);
        RenderUtils.text(context, textRenderer, "HUD Editor", 12.0F, 9.0F, 0xFFF8FAFC, true);
        RenderUtils.roundedHorizontalGradient(context, 12.0F, 19.0F,
                Math.min(64.0F, plateWidth - 16.0F), 2.0F, 1.0F, Theme.left(190), Theme.right(190));
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, hint1, plateWidth - 16.0F),
                12.0F, 25.0F, ColorUtils.rgba(0xB0BAC9, 235), true);
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, hint2, plateWidth - 16.0F),
                12.0F, 36.0F, ColorUtils.rgba(0x9AA6B6, 225), true);
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, hint3, plateWidth - 16.0F),
                12.0F, 47.0F, ColorUtils.rgba(0x8B95A6, 220), true);

        if (this.guideX != null) {
            context.fill(Math.round(this.guideX), 0, Math.round(this.guideX) + 1, this.height, Theme.primary(130));
        }
        if (this.guideY != null) {
            context.fill(0, Math.round(this.guideY), this.width, Math.round(this.guideY) + 1, Theme.primary(130));
        }

        drawButton(context, textRenderer, this.resetX, this.resetY, 48.0F, "Reset", mouseX, mouseY);
        drawButton(context, textRenderer, this.doneX, this.doneY, 44.0F, "Done", mouseX, mouseY);

        if (this.selected != null) {
            drawStyleBar(context, textRenderer, mouseX, mouseY);
        }
    }

    /** In-editor style controls for the selected element: label, background and full colours. */
    private void drawStyleBar(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        float y = this.height - 24.0F;
        float width = Math.min(this.width - 12.0F, 380.0F);
        SdfRenderer.container(context, 6.0F, y - 6.0F, width, 22.0F,
                Math.min(Theme.cornerRadius() * 0.5F, 10.0F), Theme.material(),
                ColorUtils.scaleAlpha(Theme.sidebarBg(), 0.95F),
                ColorUtils.scaleAlpha(Theme.cardBg(), 0.95F), Theme.borderThickness());

        RenderUtils.text(context, textRenderer, RenderUtils.fit(textRenderer, this.selected.getName(), 92.0F),
                10.0F, y, 0xFFF2FBFF, false);

        String label = "Label " + (this.selected.isLabelShown() ? "on" : "off");
        drawStyleButton(context, textRenderer, 100.0F, y - 3.0F, 60.0F, label, mouseX, mouseY);
        String background = "BG " + (this.selected.isBackgroundShown() ? "on" : "off");
        drawStyleButton(context, textRenderer, 166.0F, y - 3.0F, 52.0F, background, mouseX, mouseY);
        drawStyleButton(context, textRenderer, 224.0F, y - 3.0F, 74.0F, "Settings...", mouseX, mouseY);
    }

    private boolean isInsideStyleBar(double mouseX, double mouseY) {
        float width = Math.min(this.width - 12.0F, 380.0F);
        return mouseX >= 6.0F && mouseX < 6.0F + width
                && mouseY >= this.height - 30.0F && mouseY < this.height - 8.0F;
    }

    private void drawStyleButton(DrawContext context, TextRenderer textRenderer, float x, float y, float width,
                                 String label, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + 13;
        RenderUtils.roundedRect(context, x, y, width, 13.0F, 4.0F,
                hover ? Theme.withAlpha(Theme.primary(), 215) : Theme.cardBg());
        RenderUtils.roundedBorder(context, x, y, width, 13.0F, 4.0F, 1.0F,
                hover ? Theme.accentBorder(230) : Theme.border());
        RenderUtils.text(context, textRenderer, label, x + 4.0F, y + 3.0F,
                hover ? Theme.accentTextColor() : 0xFFE8E8F0, false);
    }

    private void drawButton(DrawContext context, TextRenderer textRenderer, float x, float y, float width,
                            String label, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + 15;
        RenderUtils.roundedRect(context, x, y, width, 15.0F, 6.0F,
                hover ? Theme.withAlpha(Theme.primary(), 215) : Theme.cardBg());
        RenderUtils.roundedBorder(context, x, y, width, 15.0F, 6.0F, 1.0F,
                hover ? Theme.accentBorder(230) : Theme.border());
        RenderUtils.text(context, textRenderer, label,
                x + (width - RenderUtils.textWidth(textRenderer, label)) / 2.0F, y + 4.0F,
                hover ? Theme.accentTextColor() : 0xFFE8E8F0, false);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();

        if (mouseX >= this.doneX && mouseX < this.doneX + 44 && mouseY >= this.doneY && mouseY < this.doneY + 15) {
            this.client.setScreen(null);
            return true;
        }
        if (mouseX >= this.resetX && mouseX < this.resetX + 48 && mouseY >= this.resetY && mouseY < this.resetY + 15) {
            HudLayout.resetToCleanGrid(this.width, this.height);
            ConfigManager.save();
            return true;
        }

        int button = click.button();
        if (this.selected != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInsideStyleBar(mouseX, mouseY)) {
            float y = this.height - 24.0F;
            if (mouseX >= 100.0F && mouseX < 160.0F) {
                this.selected.toggleLabel();
                return true;
            }
            if (mouseX >= 166.0F && mouseX < 218.0F) {
                this.selected.toggleBackground();
                return true;
            }
            if (mouseX >= 224.0F && mouseX < 298.0F) {
                this.client.setScreen(new ClickGuiScreen(this.selected));
                return true;
            }
            if (mouseY >= y - 3.0F && mouseY < y + 10.0F) {
                return true;
            }
        }

        for (int i = this.elements.size() - 1; i >= 0; i--) {
            HudModule element = this.elements.get(i);
            float[] position = HudLayout.get(element.getName());
            if (mouseX >= position[0] && mouseX < position[0] + element.getWidth()
                    && mouseY >= position[1] && mouseY < position[1] + element.getHeight()) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    element.toggle();
                    ConfigManager.save();
                    return true;
                }
                this.selected = element;
                this.dragging = element;
                this.dragOffsetX = (float) mouseX - position[0];
                this.dragOffsetY = (float) mouseY - position[1];
                return true;
            }
        }

        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (this.dragging == null) {
            return super.mouseDragged(click, offsetX, offsetY);
        }

        float width = this.dragging.getWidth();
        float height = this.dragging.getHeight();
        float x = (float) click.x() - this.dragOffsetX;
        float y = (float) click.y() - this.dragOffsetY;

        this.guideX = null;
        this.guideY = null;

        x = snapX(x, width);
        y = snapY(y, height);

        HudLayout.set(this.dragging.getName(),
                Math.round(Math.max(MARGIN, Math.min(this.width - width - MARGIN, x))),
                Math.round(Math.max(MARGIN, Math.min(this.height - height - MARGIN, y))));
        return true;
    }

    private float snapX(float x, float width) {
        float center = (this.width - width) / 2.0F;
        float right = this.width - width - MARGIN;
        if (Math.abs(x - MARGIN) <= SNAP_DISTANCE) {
            this.guideX = 0.0F;
            return MARGIN;
        }
        if (Math.abs(x - center) <= SNAP_DISTANCE) {
            this.guideX = this.width / 2.0F;
            return center;
        }
        if (Math.abs(x - right) <= SNAP_DISTANCE) {
            this.guideX = (float) this.width;
            return right;
        }
        for (HudModule other : this.elements) {
            if (other == this.dragging) {
                continue;
            }
            float[] position = HudLayout.get(other.getName());
            float[] edges = {position[0], position[0] + other.getWidth()};
            for (float edge : edges) {
                if (Math.abs(x - edge) <= SNAP_DISTANCE) {
                    this.guideX = edge;
                    return edge;
                }
                if (Math.abs(x + width - edge) <= SNAP_DISTANCE) {
                    this.guideX = edge;
                    return edge - width;
                }
            }
        }
        return x;
    }

    private float snapY(float y, float height) {
        float center = (this.height - height) / 2.0F;
        float bottom = this.height - height - MARGIN;
        if (Math.abs(y - MARGIN) <= SNAP_DISTANCE) {
            this.guideY = 0.0F;
            return MARGIN;
        }
        if (Math.abs(y - center) <= SNAP_DISTANCE) {
            this.guideY = this.height / 2.0F;
            return center;
        }
        if (Math.abs(y - bottom) <= SNAP_DISTANCE) {
            this.guideY = (float) this.height;
            return bottom;
        }
        for (HudModule other : this.elements) {
            if (other == this.dragging) {
                continue;
            }
            float[] position = HudLayout.get(other.getName());
            float[] edges = {position[1], position[1] + other.getHeight()};
            for (float edge : edges) {
                if (Math.abs(y - edge) <= SNAP_DISTANCE) {
                    this.guideY = edge;
                    return edge;
                }
                if (Math.abs(y + height - edge) <= SNAP_DISTANCE) {
                    this.guideY = edge;
                    return edge - height;
                }
            }
        }
        return y;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (this.dragging != null) {
            this.dragging = null;
            this.guideX = null;
            this.guideY = null;
            ConfigManager.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.getKeycode() == GLFW.GLFW_KEY_ESCAPE) {
            this.client.setScreen(null);
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public void removed() {
        ConfigManager.save();
        super.removed();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
