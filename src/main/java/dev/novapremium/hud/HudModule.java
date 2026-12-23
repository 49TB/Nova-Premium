package dev.novapremium.hud;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;
import dev.novapremium.module.setting.BooleanSetting;
import dev.novapremium.module.setting.ColorSetting;
import dev.novapremium.module.setting.TextSetting;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/**
 * Base class for every draggable HUD element.
 * <p>
 * A HUD module owns its own position (through {@link HudLayout}) and four style options
 * shared by all of them: a translucent background, its colour, a text colour and an
 * optional label.
 * Subclasses only describe their content size and draw it, so the HUD editor can move and
 * outline every element uniformly.
 */
public abstract class HudModule extends Module {
    public static final int PADDING = 4;
    public static final int LINE = 9;

    private final BooleanSetting showBackground;
    private final ColorSetting backgroundColor;
    private final ColorSetting textColor;
    private final BooleanSetting showLabel;
    private final TextSetting labelText;

    protected HudModule(String name, Category category, String description) {
        this(name, category, description, false, true);
    }

    protected HudModule(String name, Category category, String description, boolean enabledByDefault) {
        this(name, category, description, enabledByDefault, true);
    }

    /**
     * @param backgroundEnabledByDefault elements that are meant to blend into the game, such
     *                                   as the logo watermark, can start without a plate
     */
    protected HudModule(String name, Category category, String description,
                        boolean enabledByDefault, boolean backgroundEnabledByDefault) {
        super(name, category, description, enabledByDefault);
        // Registered in this order so the settings list keeps its established layout.
        this.showBackground = addSetting(new BooleanSetting("Background", backgroundEnabledByDefault));
        this.backgroundColor = addSetting(new ColorSetting("BG Color", 0xC00B0C10));
        this.textColor = addSetting(new ColorSetting("Text Color", 0xFFF2FBFF));
        this.showLabel = addSetting(new BooleanSetting("Label", false));
        this.labelText = addSetting(new TextSetting("Label Text", ""));
    }

    protected abstract int getContentWidth();

    protected abstract int getContentHeight();

    protected abstract void renderContent(DrawContext context, TextRenderer textRenderer, int x, int y);

    /**
     * Whether this element paints its own frosted-glass frame instead of the generic plate
     * from {@link #renderAt}. When true, {@link #renderAt} hands the whole element bounds to
     * {@link #renderCustom} and skips the shared background, label and content pass, so the
     * element can draw rounded glass plates, gradient borders and animated previews itself.
     */
    protected boolean hasCustomFrame() {
        return false;
    }

    /**
     * Draws the complete element at {@code x, y} when {@link #hasCustomFrame()} is true.
     * The caller owns every pixel of the {@code getWidth() x getHeight()} box, including
     * the optional label (see {@link #isLabelShown()}) and the background switch
     * (see {@link #isBackgroundShown()}).
     */
    protected void renderCustom(DrawContext context, TextRenderer textRenderer, int x, int y) {
    }

    public final int getWidth() {
        int content = getContentWidth();
        if (this.showLabel.getValue() && mc.textRenderer != null) {
            String label = this.labelText.getValue().isEmpty() ? getName() : this.labelText.getValue();
            content = Math.max(content, (int) Math.ceil(RenderUtils.textWidth(mc.textRenderer, label)));
        }
        return content + PADDING * 2;
    }

    public final int getHeight() {
        return getContentHeight() + PADDING * 2 + (this.showLabel.getValue() ? LINE + 2 : 0);
    }

    /** Whether the module name is drawn above the content. */
    public final boolean isLabelShown() {
        return this.showLabel.getValue();
    }

    public final void toggleLabel() {
        this.showLabel.toggle();
    }

    /** The label shown above the content: the custom label text, or the module name when empty. */
    protected final String label() {
        return this.labelText.getValue().isEmpty() ? getName() : this.labelText.getValue();
    }

    /** Whether the translucent plate behind the content is drawn. */
    public final boolean isBackgroundShown() {
        return this.showBackground.getValue();
    }

    public final void toggleBackground() {
        this.showBackground.toggle();
    }

    protected final int getTextColor() {
        return this.textColor.getColor();
    }

    protected final int getPanelColor() {
        return this.backgroundColor.getColor();
    }

    /** Draws the element at an explicit screen position, used by both the HUD and its editor. */
    public final void renderAt(DrawContext context, int x, int y) {
        TextRenderer textRenderer = mc.textRenderer;
        if (hasCustomFrame()) {
            renderCustom(context, textRenderer, x, y);
            return;
        }
        if (this.showBackground.getValue()) {
            // Material SDF plate: the active Liquid Glass / Gold / Silver / Diamond shader
            // with backdrop refraction, a per-theme corner radius and material border stroke.
            int fill = getPanelColor();
            int highlight = ColorUtils.lerp(fill, Theme.primary(), 0.10F);
            float radius = Math.min(Math.max(4.0F, Theme.cornerRadius() * 0.45F),
                    Math.min(getWidth(), getHeight()) / 2.0F);
            SdfRenderer.panel(context, x, y, getWidth(), getHeight(), radius, Theme.material(),
                    fill, highlight, 1.0F, true);
        }

        int contentY = y + PADDING;
        if (this.showLabel.getValue()) {
            String label = this.labelText.getValue().isEmpty() ? getName() : this.labelText.getValue();
            RenderUtils.text(context, textRenderer, label, x + PADDING, contentY, getTextColor(), false);
            contentY += LINE + 2;
        }
        renderContent(context, textRenderer, x + PADDING, contentY);
    }

    @Override
    public void onRenderHud(DrawContext context) {
        if (mc.player == null || mc.options.hudHidden) {
            return;
        }
        float[] position = HudLayout.get(getName());
        renderAt(context, Math.round(position[0]), Math.round(position[1]));
    }

    /** Baseline width helper so content sizes stay stable even without a player. */
    protected static int widthOf(String text) {
        return (int) Math.ceil(RenderUtils.textWidth(mc.textRenderer, text));
    }
}
