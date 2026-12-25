package dev.novapremium.gui;

import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

/**
 * The "Account Manager" chip in the top-right corner of the multiplayer screen.
 * <p>
 * A {@link ClickableWidget} rather than a painted overlay: it keeps vanilla's click, focus,
 * hover, narration and keyboard navigation behaviour, while {@link #renderWidget} draws the
 * same SDF rounded glass plate and accent gradient used by the ClickGUI. The widget pins
 * itself to the current scaled window width every frame, so it stays in the corner across
 * resizes without a second position hook.
 */
public final class AccountManagerButton extends ClickableWidget {
    private static final int WIDTH = 106;
    private static final int HEIGHT = 18;
    private static final int MARGIN = 6;

    private final Screen parent;

    public AccountManagerButton(Screen parent) {
        super(0, 0, WIDTH, HEIGHT, Text.literal("Account Manager"));
        this.parent = parent;
    }

    private void reposition() {
        MinecraftClient client = MinecraftClient.getInstance();
        int screenWidth = client == null ? 0 : client.getWindow().getScaledWidth();
        setX(Math.max(MARGIN, screenWidth - WIDTH - MARGIN));
        setY(MARGIN);
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        reposition();
        return super.isMouseOver(mouseX, mouseY);
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        reposition();
        int x = getX();
        int y = getY();
        boolean hover = isMouseOver(mouseX, mouseY);
        var textRenderer = MinecraftClient.getInstance().textRenderer;

        RenderUtils.roundedRect(context, x, y, WIDTH, HEIGHT, 5.0F,
                ColorUtils.rgba(0x0B0E15, hover ? 238 : 206));
        RenderUtils.roundedBorderGradient(context, x, y, WIDTH, HEIGHT, 5.0F, 1.0F,
                Theme.left(hover ? 190 : 88), Theme.right(hover ? 190 : 88));
        if (hover) {
            RenderUtils.glow(context, x, y, WIDTH, HEIGHT, 5.0F, Theme.primary(38), 3, 5.0F);
        }
        RenderUtils.circle(context, x + 9.0F, y + HEIGHT / 2.0F, 2.0F, Theme.primary(240));
        RenderUtils.text(context, textRenderer, "Account Manager", x + 15.0F, y + 5.0F,
                hover ? 0xFFFFFFFF : 0xFFDCE8F5, false);
    }

    @Override
    public void onClick(Click click, boolean doubled) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null) {
            client.setScreen(new AccountManagerScreen(this.parent));
        }
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
    }
}
