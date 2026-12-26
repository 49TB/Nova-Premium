package dev.novapremium.gui;

import com.mojang.authlib.GameProfile;
import dev.novapremium.account.AccountManager;
import dev.novapremium.account.AccountType;
import dev.novapremium.account.MicrosoftAuth;
import dev.novapremium.account.MicrosoftAuthManager;
import dev.novapremium.account.SavedAccount;
import dev.novapremium.util.BackdropBlurRenderer;
import dev.novapremium.util.Brand;
import dev.novapremium.util.ColorUtils;
import dev.novapremium.util.RenderUtils;
import dev.novapremium.util.SdfRenderer;
import dev.novapremium.util.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.session.Session;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.text.Text;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

/**
 * Lunar-style multi-account modal.
 * <p>
 * The window follows the ClickGUI's chrome (SDF rounded glass, hairline highlights, accent
 * gradient borders, muted captions) and is split into three bands: a header with the Back
 * button, a left column with the live session and the saved accounts, and a right column with
 * the three login methods.
 * <p>
 * The saved list is scrollable and every row switches on click; the small x on the right
 * removes the entry (the live session keeps running). Offline and session-token logins apply
 * immediately. Microsoft login runs the device-code flow in {@link MicrosoftAuthManager}, a
 * detached background manager: the code is shown in place, "Copy Code &amp; Open Browser"
 * copies it and opens the verification page, and the login keeps polling after the screen is
 * closed until the code expires or the player cancels it from the Microsoft tab.
 */
public final class AccountManagerScreen extends Screen {
    private static final float PANEL_MAX_WIDTH = 560.0F;
    private static final float PANEL_MAX_HEIGHT = 336.0F;
    private static final float HEADER_HEIGHT = 34.0F;
    private static final float FOOTER_HEIGHT = 18.0F;
    private static final float PADDING = 12.0F;
    private static final float ACTIVE_CARD_HEIGHT = 60.0F;
    private static final float ROW_HEIGHT = 28.0F;
    private static final float ROW_GAP = 3.0F;
    private static final float TAB_HEIGHT = 18.0F;
    /** Height of the rounded plate around a text field, in GUI pixels. */
    private static final float FIELD_HEIGHT = 22.0F;
    /** Gap between the plate and the widget, so text always sits inside the rounded box. */
    private static final float FIELD_INSET = 2.0F;
    private static final float ACTION_HEIGHT = 20.0F;
    private static final float SCROLL_STEP = 26.0F;
    private static final float SCROLLBAR_WIDTH = 2.5F;
    private static final float BACK_WIDTH = 42.0F;
    private static final float BACK_HEIGHT = 16.0F;

    private static final int COLOR_SUCCESS = 0xFF7BE0A3;
    private static final int COLOR_ERROR = 0xFFFF7A90;
    private static final int COLOR_MUTED = 0xFF8B95A6;

    private enum Mode {
        OFFLINE("Offline"),
        SESSION("Session"),
        MICROSOFT("Microsoft");

        private final String label;

        Mode(String label) {
            this.label = label;
        }
    }

    private final Screen parent;
    private final TextFieldWidget offlineName;
    private final TextFieldWidget sessionToken;

    private Mode mode = Mode.OFFLINE;
    private String status = "Choose a login method to switch accounts.";
    private int statusColor = ColorUtils.rgba(0x8B95A6, 230);
    private boolean sessionBusy;

    private float scroll;
    private float maxScroll;
    /** One supplier per account, so the skin provider cache is not rebuilt every frame. */
    private final Map<UUID, Supplier<SkinTextures>> skinSuppliers = new HashMap<>();

    private float panelX;
    private float panelY;
    private float panelWidth;
    private float panelHeight;
    private float leftX;
    private float leftWidth;
    private float rightX;
    private float rightWidth;
    private float contentTop;
    private float contentBottom;
    private float activeCardY;
    private float listX;
    private float listY;
    private float listWidth;
    private float listHeight;
    private float tabsY;
    private float formTop;
    private float actionY;

    public AccountManagerScreen(Screen parent) {
        super(Text.literal("Account Manager"));
        this.parent = parent;
        this.offlineName = field(16, "Username");
        this.sessionToken = field(4096, "Paste your Minecraft access token");
    }

    private TextFieldWidget field(int maxLength, String placeholder) {
        TextFieldWidget widget = new TextFieldWidget(this.textRenderer, 0, 0, 100,
                Math.round(FIELD_HEIGHT), Text.literal(placeholder));
        widget.setMaxLength(maxLength);
        widget.setDrawsBackground(false);
        widget.setTextShadow(false);
        widget.setEditableColor(0xFFF2FBFF);
        widget.setUneditableColor(0xFF6C7787);
        widget.setPlaceholder(Text.literal(placeholder));
        return widget;
    }

    private List<TextFieldWidget> fields() {
        return List.of(this.offlineName, this.sessionToken);
    }

    @Override
    protected void init() {
        // Triggers the one-time read of config/nova-premium/accounts.json.
        AccountManager.get().accounts();
        for (TextFieldWidget widget : fields()) {
            widget.setFocused(false);
            this.addDrawableChild(widget);
        }
        this.setFocused(null);
        layout();
    }

    @Override
    public void close() {
        if (this.parent != null) {
            this.client.setScreen(this.parent);
        } else {
            super.close();
        }
    }

    /* ---------------------------------------------------------------- layout */

    private void layout() {
        // Always stay inside a 10px edge inset, even on very small or heavily scaled windows.
        float availableWidth = Math.max(1.0F, this.width - 20.0F);
        float availableHeight = Math.max(1.0F, this.height - 20.0F);
        this.panelWidth = Math.max(1.0F, Math.min(PANEL_MAX_WIDTH, availableWidth));
        this.panelHeight = Math.max(1.0F, Math.min(PANEL_MAX_HEIGHT, availableHeight));
        this.panelX = (this.width - this.panelWidth) / 2.0F;
        this.panelY = (this.height - this.panelHeight) / 2.0F;
        this.contentTop = this.panelY + HEADER_HEIGHT;
        this.contentBottom = this.panelY + this.panelHeight - FOOTER_HEIGHT;

        // Two columns share the panel width so neither can ever cross the modal edge: the
        // preferred split is 38% (96..204px), capped at half of the usable interior.
        float columnRoom = Math.max(1.0F, this.panelWidth - PADDING * 3.0F);
        this.leftX = this.panelX + PADDING;
        this.leftWidth = Math.min(MathHelper.clamp(this.panelWidth * 0.38F, 96.0F, 204.0F),
                Math.max(1.0F, columnRoom * 0.5F));
        this.rightX = this.leftX + this.leftWidth + PADDING;
        this.rightWidth = Math.max(1.0F, this.panelX + this.panelWidth - PADDING - this.rightX);

        this.activeCardY = this.contentTop + 20.0F;
        this.listX = this.leftX;
        this.listY = this.activeCardY + ACTIVE_CARD_HEIGHT + 20.0F;
        this.listWidth = this.leftWidth;
        this.listHeight = Math.max(24.0F, this.contentBottom - this.listY);

        this.tabsY = this.contentTop + 8.0F;
        this.formTop = this.tabsY + TAB_HEIGHT + 14.0F;
        this.actionY = this.contentBottom - ACTION_HEIGHT - 2.0F;

        int count = AccountManager.get().accounts().size();
        float listContent = count == 0 ? 0.0F : count * ROW_HEIGHT + (count - 1) * ROW_GAP;
        this.maxScroll = Math.max(0.0F, listContent - (this.listHeight - 6.0F));
        this.scroll = MathHelper.clamp(this.scroll, 0.0F, this.maxScroll);

        int fieldWidth = Math.max(80, Math.round(this.rightWidth));
        position(this.offlineName, this.formTop + 11.0F, fieldWidth, this.mode == Mode.OFFLINE);
        position(this.sessionToken, this.formTop + 11.0F, fieldWidth, this.mode == Mode.SESSION);
    }

    /** Places the widget inside a {@link #FIELD_HEIGHT} plate whose top edge is {@code boxY}. */
    private void position(TextFieldWidget widget, float boxY, int width, boolean visible) {
        widget.setX(Math.round(this.rightX + FIELD_INSET));
        widget.setY(Math.round(boxY + FIELD_INSET));
        widget.setWidth(Math.max(20, width - Math.round(FIELD_INSET * 2.0F)));
        widget.setHeight(Math.round(FIELD_HEIGHT - FIELD_INSET * 2.0F));
        widget.setVisible(visible);
        if (!visible) {
            widget.setFocused(false);
        }
    }

    /* ---------------------------------------------------------------- render */

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        if (this.client.world == null) {
            Brand.backdrop(context, 1.0F);
        } else {
            super.renderBackground(context, mouseX, mouseY, deltaTicks);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // Capture and blur Minecraft's main colour buffer once for this frame so the modal
        // glass refracts the real background, like the ClickGUI.
        BackdropBlurRenderer.captureBackdrop();
        layout();
        // Every widget is painted by renderChrome: the text fields must be drawn inside their
        // plates and clipped to them, which a plain super.render cannot do.
        renderChrome(context, mouseX, mouseY, deltaTicks);
    }

    private void renderChrome(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        TextRenderer textRenderer = this.client.textRenderer;
        context.fill(0, 0, this.width, this.height, ColorUtils.rgba(0x04040A, 130));

        RenderUtils.glow(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight, 14.0F,
                Theme.primary(24), 4, 9.0F);
        // Smoked-obsidian container shell with live backdrop refraction behind the modal.
        SdfRenderer.container(context, this.panelX, this.panelY, this.panelWidth, this.panelHeight,
                Math.min(Theme.cornerRadius(), 18.0F), Theme.material(),
                ColorUtils.rgba(0x0B0B13, 246), Theme.sidebarBg(), Theme.borderThickness());
        RenderUtils.hairline(context, this.panelX + 28.0F, this.panelY + 1.2F, this.panelWidth - 56.0F,
                ColorUtils.rgba(0xFFFFFF, 30));

        RenderUtils.text(context, textRenderer, "Account Manager", this.panelX + PADDING + 2.0F,
                this.panelY + 10.0F, 0xFFF7FDFF, false);
        RenderUtils.roundedHorizontalGradient(context, this.panelX + PADDING + 2.0F, this.panelY + 23.0F,
                14.0F, 1.5F, 0.75F, Theme.left(220), Theme.right(220));

        float backX = backX();
        float backY = backY();
        boolean backHover = isInside(mouseX, mouseY, backX, backY, BACK_WIDTH, BACK_HEIGHT);
        SdfRenderer.container(context, backX, backY, BACK_WIDTH, BACK_HEIGHT, 7.0F, Theme.material(),
                ColorUtils.rgba(0xFFFFFF, backHover ? 26 : 12),
                ColorUtils.rgba(0xFFFFFF, backHover ? 14 : 6), 1.0F);
        RenderUtils.textCentered(context, textRenderer, "Back", backX + BACK_WIDTH / 2.0F,
                backY + 4.0F, backHover ? 0xFFFFFFFF : 0xFFF8FAFC, true);

        RenderUtils.hairline(context, this.panelX + 8.0F, this.panelY + HEADER_HEIGHT - 1.0F,
                this.panelWidth - 16.0F, ColorUtils.rgba(0xFFFFFF, 16));

        renderActiveAccount(context, textRenderer);
        renderSavedList(context, textRenderer, mouseX, mouseY);
        renderTabs(context, textRenderer, mouseX, mouseY);
        switch (this.mode) {
            case OFFLINE -> renderOffline(context, textRenderer, mouseX, mouseY, deltaTicks);
            case SESSION -> renderSession(context, textRenderer, mouseX, mouseY, deltaTicks);
            case MICROSOFT -> renderMicrosoft(context, textRenderer, mouseX, mouseY);
        }
        renderStatusAndAction(context, textRenderer, mouseX, mouseY);

        RenderUtils.text(context, textRenderer, "Tokens stay local in config/nova-premium/accounts.json",
                this.panelX + PADDING, this.panelY + this.panelHeight - 13.0F,
                ColorUtils.rgba(0x5E6A7A, 220), false);
        String footer = Brand.FOOTER;
        RenderUtils.text(context, textRenderer, footer,
                this.panelX + this.panelWidth - PADDING - RenderUtils.textWidth(textRenderer, footer),
                this.panelY + this.panelHeight - 13.0F, ColorUtils.rgba(0x5E6A7A, 210), false);
    }

    private float backX() {
        return this.panelX + this.panelWidth - PADDING - BACK_WIDTH;
    }

    private float backY() {
        return this.panelY + 10.0F;
    }

    private void renderActiveAccount(DrawContext context, TextRenderer textRenderer) {
        SavedAccount active = liveAccount();
        RenderUtils.spacedText(context, textRenderer, "ACTIVE ACCOUNT", this.leftX, this.contentTop + 6.0F,
                1, ColorUtils.rgba(0x6C7787, 230), false);

        SdfRenderer.container(context, this.leftX, this.activeCardY, this.leftWidth, ACTIVE_CARD_HEIGHT,
                10.0F, Theme.material(), Theme.primary(26), Theme.primary(12), 1.0F);

        PlayerSkinDrawer.draw(context, skinFor(active), Math.round(this.leftX + 10.0F),
                Math.round(this.activeCardY + 14.0F), 32);

        float textX = this.leftX + 50.0F;
        float nameWidth = Math.max(20.0F, this.leftWidth - 58.0F);
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, active.getUsername(), nameWidth),
                textX, this.activeCardY + 10.0F, 0xFFF7FDFF, false);

        String badge = active.accountType().displayName();
        float badgeWidth = RenderUtils.textWidth(textRenderer, badge) + 10.0F;
        RenderUtils.roundedRect(context, textX, this.activeCardY + 23.0F, badgeWidth, 11.0F, 3.0F,
                Theme.primary(28));
        RenderUtils.roundedBorder(context, textX, this.activeCardY + 23.0F, badgeWidth, 11.0F, 3.0F,
                1.0F, Theme.primary(75));
        RenderUtils.text(context, textRenderer, badge, textX + 5.0F, this.activeCardY + 25.0F,
                Theme.primary(240), false);

        RenderUtils.text(context, textRenderer, "UUID " + active.shortUuid(), textX,
                this.activeCardY + 40.0F, ColorUtils.rgba(0x6C7787, 220), false);
    }

    private void renderSavedList(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        List<SavedAccount> accounts = AccountManager.get().accounts();
        float headerY = this.listY - 11.0F;
        RenderUtils.spacedText(context, textRenderer, "SAVED ACCOUNTS", this.leftX, headerY, 1,
                ColorUtils.rgba(0x6C7787, 230), false);
        if (!accounts.isEmpty()) {
            String count = String.valueOf(accounts.size());
            RenderUtils.text(context, textRenderer, count,
                    this.leftX + this.leftWidth - RenderUtils.textWidth(textRenderer, count), headerY,
                    ColorUtils.rgba(0x5E6A7A, 220), false);
        }

        RenderUtils.roundedRect(context, this.listX - 2.0F, this.listY - 2.0F,
                this.listWidth + 4.0F, this.listHeight + 4.0F, 7.0F, ColorUtils.rgba(0xFFFFFF, 5));

        context.enableScissor((int) Math.floor(this.listX), (int) Math.floor(this.listY),
                (int) Math.ceil(this.listX + this.listWidth), (int) Math.ceil(this.listY + this.listHeight));

        if (accounts.isEmpty()) {
            RenderUtils.textCentered(context, textRenderer, "No saved accounts yet",
                    this.listX + this.listWidth / 2.0F, this.listY + 12.0F,
                    ColorUtils.rgba(0x6C7787, 220), false);
        } else {
            UUID liveUuid = this.client.getSession().getUuidOrNull();
            boolean inList = isInside(mouseX, mouseY, this.listX, this.listY, this.listWidth, this.listHeight);
            for (int index = 0; index < accounts.size(); index++) {
                SavedAccount account = accounts.get(index);
                float rowY = this.listY + index * (ROW_HEIGHT + ROW_GAP) - this.scroll;
                if (rowY + ROW_HEIGHT < this.listY - 1.0F || rowY > this.listY + this.listHeight + 1.0F) {
                    continue;
                }
                boolean active = account.matches(liveUuid);
                boolean hover = inList && isInside(mouseX, mouseY, this.listX, rowY, this.listWidth, ROW_HEIGHT);
                if (active) {
                    SdfRenderer.container(context, this.listX, rowY, this.listWidth, ROW_HEIGHT, 8.0F,
                            Theme.material(), Theme.primary(hover ? 38 : 26), Theme.primary(14),
                            1.0F);
                    RenderUtils.roundedRect(context, this.listX + 2.0F, rowY + 9.0F, 2.0F,
                            ROW_HEIGHT - 18.0F, 1.0F, Theme.primary(230));
                } else {
                    SdfRenderer.container(context, this.listX, rowY, this.listWidth, ROW_HEIGHT, 8.0F,
                            Theme.material(), ColorUtils.rgba(0xFFFFFF, hover ? 14 : 7),
                            ColorUtils.rgba(0xFFFFFF, hover ? 7 : 3), 0.5F);
                }

                PlayerSkinDrawer.draw(context, skinFor(account), Math.round(this.listX + 7.0F),
                        Math.round(rowY + 5.0F), 18);

                float nameX = this.listX + 30.0F;
                float deleteX = this.listX + this.listWidth - 18.0F;
                RenderUtils.text(context, textRenderer,
                        RenderUtils.fit(textRenderer, account.getUsername(), deleteX - nameX - 2.0F),
                        nameX, rowY + 4.0F, active ? 0xFFF7FDFF : 0xFFD7E3F0, false);
                RenderUtils.text(context, textRenderer, account.accountType().displayName(),
                        nameX, rowY + 15.0F, ColorUtils.rgba(0x6C7787, 220), false);

                boolean deleteHover = inList && isInside(mouseX, mouseY, deleteX, rowY + 8.0F, 12.0F, 12.0F);
                RenderUtils.roundedRect(context, deleteX, rowY + 8.0F, 12.0F, 12.0F, 3.0F,
                        deleteHover ? ColorUtils.rgba(0xFF4D6A, 40) : ColorUtils.rgba(0xFFFFFF, 6));
                RenderUtils.textCentered(context, textRenderer, "x", deleteX + 6.0F, rowY + 10.0F,
                        deleteHover ? 0xFFFF8A9C : ColorUtils.rgba(0x7C8797, 220), false);
            }
        }

        context.disableScissor();

        if (this.maxScroll > 0.5F) {
            float trackX = this.listX + this.listWidth - SCROLLBAR_WIDTH;
            float thumbHeight = Math.max(14.0F,
                    this.listHeight * this.listHeight / (this.listHeight + this.maxScroll));
            float thumbY = this.listY + (this.listHeight - thumbHeight) * (this.scroll / this.maxScroll);
            RenderUtils.roundedRect(context, trackX, this.listY, SCROLLBAR_WIDTH, this.listHeight,
                    SCROLLBAR_WIDTH / 2.0F, ColorUtils.rgba(0xFFFFFF, 10));
            RenderUtils.roundedRect(context, trackX, thumbY, SCROLLBAR_WIDTH, thumbHeight,
                    SCROLLBAR_WIDTH / 2.0F, Theme.primary(110));
        }
    }

    private void renderTabs(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        float gap = 4.0F;
        float tabWidth = (this.rightWidth - gap * 2.0F) / 3.0F;
        Mode[] modes = Mode.values();
        for (int index = 0; index < modes.length; index++) {
            float x = this.rightX + index * (tabWidth + gap);
            boolean active = this.mode == modes[index];
            boolean hover = isInside(mouseX, mouseY, x, this.tabsY, tabWidth, TAB_HEIGHT);
            if (active) {
                SdfRenderer.container(context, x, this.tabsY, tabWidth, TAB_HEIGHT, 7.0F,
                        Theme.material(), Theme.primary(42), Theme.primary(22), 1.0F);
            } else {
                SdfRenderer.container(context, x, this.tabsY, tabWidth, TAB_HEIGHT, 7.0F,
                        Theme.material(), ColorUtils.rgba(0xFFFFFF, hover ? 16 : 8),
                        ColorUtils.rgba(0xFFFFFF, hover ? 8 : 4), 0.6F);
            }
            RenderUtils.textCentered(context, textRenderer, modes[index].label, x + tabWidth / 2.0F,
                    this.tabsY + 5.0F, active ? Theme.primary(245)
                            : ColorUtils.rgba(hover ? 0xDCE8F5 : 0x8B95A6, 230), false);
        }
    }

    private void renderOffline(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY,
                               float deltaTicks) {
        drawField(context, textRenderer, this.offlineName, "Username", this.formTop, mouseX, mouseY, deltaTicks);
        RenderUtils.text(context, textRenderer,
                "A local name for offline-mode servers. No account is verified.",
                this.rightX, this.formTop + 39.0F, ColorUtils.rgba(0x6C7787, 210), false);
    }

    private void renderSession(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY,
                               float deltaTicks) {
        drawField(context, textRenderer, this.sessionToken, "Access Token", this.formTop, mouseX, mouseY,
                deltaTicks);
        RenderUtils.text(context, textRenderer,
                "Paste any Minecraft access token. Your username and UUID",
                this.rightX, this.formTop + 39.0F, ColorUtils.rgba(0x6C7787, 210), false);
        RenderUtils.text(context, textRenderer,
                "are fetched from Mojang when you log in.",
                this.rightX, this.formTop + 50.0F, ColorUtils.rgba(0x6C7787, 210), false);
    }

    /**
     * Draws a label, the rounded plate and the text widget itself.
     * <p>
     * The plate is {@link #FIELD_INSET} pixels larger than the widget on every side and the
     * widget is offset into it, so the caret, placeholder and typed text stay inside the
     * visible box. The widget is additionally rendered through a scissor on its own rect, so a
     * long pasted token can never bleed over the rounded edge.
     */
    private void drawField(DrawContext context, TextRenderer textRenderer, TextFieldWidget widget, String label,
                           float labelY, int mouseX, int mouseY, float deltaTicks) {
        RenderUtils.text(context, textRenderer, label, this.rightX, labelY,
                ColorUtils.rgba(0x8B95A6, 235), false);

        float x = widget.getX() - FIELD_INSET;
        float y = widget.getY() - FIELD_INSET;
        float width = widget.getWidth() + FIELD_INSET * 2.0F;
        float height = widget.getHeight() + FIELD_INSET * 2.0F;
        boolean focused = widget.isFocused();
        boolean hover = isInside(mouseX, mouseY, x, y, width, height);
        SdfRenderer.container(context, x, y, width, height, 8.0F, Theme.material(),
                ColorUtils.rgba(0xFFFFFF, focused ? 20 : hover ? 15 : 9),
                ColorUtils.rgba(0xFFFFFF, focused ? 10 : 5),
                focused ? Math.max(1.5F, Theme.borderThickness()) : 1.0F);
        if (focused) {
            RenderUtils.roundedBorderGradient(context, x, y, width, height, 8.0F, 1.0F,
                    Theme.left(155), Theme.right(155));
        }

        if (!widget.isVisible()) {
            return;
        }
        int clipLeft = (int) Math.floor(widget.getX());
        int clipTop = (int) Math.floor(widget.getY());
        int clipRight = (int) Math.ceil(widget.getX() + widget.getWidth());
        int clipBottom = (int) Math.ceil(widget.getY() + widget.getHeight());
        context.enableScissor(clipLeft, clipTop, clipRight, clipBottom);
        widget.render(context, mouseX, mouseY, deltaTicks);
        context.disableScissor();
    }

    private void renderMicrosoft(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        RenderUtils.roundedRect(context, this.rightX, this.formTop, this.rightWidth, 56.0F, 7.0F,
                Theme.primary(10));
        RenderUtils.roundedBorder(context, this.rightX, this.formTop, this.rightWidth, 56.0F, 7.0F,
                1.0F, Theme.primary(40));
        RenderUtils.text(context, textRenderer, "Device code sign-in", this.rightX + 10.0F,
                this.formTop + 7.0F, 0xFFF1F8FF, false);
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, "1. Start the login, then copy the code.", this.rightWidth - 20.0F),
                this.rightX + 10.0F, this.formTop + 20.0F, ColorUtils.rgba(0x8B95A6, 225), false);
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, "2. Approve it at microsoft.com/link.", this.rightWidth - 20.0F),
                this.rightX + 10.0F, this.formTop + 31.0F, ColorUtils.rgba(0x8B95A6, 225), false);
        RenderUtils.text(context, textRenderer, "Xbox Live sign-in. No password is stored.",
                this.rightX + 10.0F, this.formTop + 42.0F, ColorUtils.rgba(0x6C7787, 215), false);

        MicrosoftAuthManager microsoft = MicrosoftAuthManager.get();
        MicrosoftAuth.DeviceCode code = microsoft.deviceCode();
        if (code != null) {
            float codeY = this.formTop + 62.0F;
            RenderUtils.roundedRect(context, this.rightX, codeY, this.rightWidth, 46.0F, 6.0F,
                    ColorUtils.rgba(0xFFFFFF, 8));
            RenderUtils.roundedBorderGradient(context, this.rightX, codeY, this.rightWidth, 46.0F, 6.0F,
                    1.0F, Theme.left(60), Theme.right(60));
            RenderUtils.scaledTextCentered(context, textRenderer, code.userCode(),
                    this.rightX + this.rightWidth / 2.0F, codeY + 7.0F, 1.4F, Theme.primary(250), false);
            drawActionButton(context, textRenderer, this.rightX + 4.0F, codeY + 25.0F,
                    this.rightWidth - 8.0F, 16.0F, "Copy Code & Open Browser", mouseX, mouseY, true);
        } else if (microsoft.busy()) {
            RenderUtils.textCentered(context, textRenderer, "Requesting a device code...",
                    this.rightX + this.rightWidth / 2.0F, this.formTop + 72.0F,
                    ColorUtils.rgba(0x8B95A6, 230), false);
        } else {
            RenderUtils.textCentered(context, textRenderer, "No pending login.",
                    this.rightX + this.rightWidth / 2.0F, this.formTop + 72.0F,
                    ColorUtils.rgba(0x6C7787, 220), false);
        }
    }

    private void renderStatusAndAction(DrawContext context, TextRenderer textRenderer, int mouseX, int mouseY) {
        MicrosoftAuthManager microsoft = MicrosoftAuthManager.get();
        boolean microsoftTab = this.mode == Mode.MICROSOFT;
        String line = microsoftTab ? microsoft.status() : this.status;
        int lineColor = microsoftTab ? toneColor(microsoft.tone()) : this.statusColor;
        RenderUtils.text(context, textRenderer,
                RenderUtils.fit(textRenderer, line, this.rightWidth),
                this.rightX, this.actionY - 12.0F, lineColor, false);

        String label;
        boolean enabled;
        if (microsoftTab) {
            label = microsoft.busy() ? "Cancel Login" : "Start Microsoft Login";
            enabled = true;
        } else if (this.mode == Mode.SESSION) {
            label = this.sessionBusy ? "Checking..." : "Login with Token";
            enabled = !this.sessionBusy;
        } else {
            label = "Login Offline";
            enabled = true;
        }
        drawActionButton(context, textRenderer, this.rightX, this.actionY, this.rightWidth, ACTION_HEIGHT,
                label, mouseX, mouseY, enabled);
    }

    /** Maps the detached manager's tone onto this screen's status palette. */
    private static int toneColor(MicrosoftAuthManager.Tone tone) {
        return switch (tone) {
            case SUCCESS -> COLOR_SUCCESS;
            case ERROR -> COLOR_ERROR;
            case INFO -> Theme.primary(240);
            case MUTED -> COLOR_MUTED;
        };
    }

    private void drawActionButton(DrawContext context, TextRenderer textRenderer, float x, float y, float width,
                                  float height, String label, int mouseX, int mouseY, boolean enabled) {
        boolean hover = enabled && isInside(mouseX, mouseY, x, y, width, height);
        SdfRenderer.panel(context, x, y, width, height, Math.min(9.0F, height / 2.0F),
                Theme.material(),
                Theme.left(enabled ? (hover ? 96 : 56) : 14),
                Theme.right(enabled ? (hover ? 96 : 56) : 14),
                enabled ? Math.max(1.2F, Theme.borderThickness()) : 0.8F, true);
        RenderUtils.textCentered(context, textRenderer, label, x + width / 2.0F, y + 6.0F,
                enabled ? (hover ? 0xFFFFFFFF : Theme.primary(245)) : ColorUtils.rgba(0x6C7787, 220),
                false);
    }

    /* ----------------------------------------------------------- interaction */

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            double mouseX = click.x();
            double mouseY = click.y();

            if (isInside(mouseX, mouseY, backX(), backY(), BACK_WIDTH, BACK_HEIGHT)) {
                close();
                return true;
            }

            float gap = 4.0F;
            float tabWidth = (this.rightWidth - gap * 2.0F) / 3.0F;
            for (int index = 0; index < Mode.values().length; index++) {
                float x = this.rightX + index * (tabWidth + gap);
                if (isInside(mouseX, mouseY, x, this.tabsY, tabWidth, TAB_HEIGHT)) {
                    this.mode = Mode.values()[index];
                    clearFieldFocus();
                    return true;
                }
            }

            if (this.mode == Mode.MICROSOFT) {
                if (MicrosoftAuthManager.get().deviceCode() != null
                        && isInside(mouseX, mouseY, this.rightX, this.formTop + 62.0F, this.rightWidth, 46.0F)) {
                    copyAndOpen();
                    return true;
                }
                if (isInside(mouseX, mouseY, this.rightX, this.actionY, this.rightWidth, ACTION_HEIGHT)) {
                    toggleMicrosoft();
                    return true;
                }
            } else if (isInside(mouseX, mouseY, this.rightX, this.actionY, this.rightWidth, ACTION_HEIGHT)) {
                submitForm();
                return true;
            }

            if (isInside(mouseX, mouseY, this.listX, this.listY, this.listWidth, this.listHeight)) {
                handleListClick(mouseX, mouseY);
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    private void handleListClick(double mouseX, double mouseY) {
        List<SavedAccount> accounts = AccountManager.get().accounts();
        for (int index = 0; index < accounts.size(); index++) {
            float rowY = this.listY + index * (ROW_HEIGHT + ROW_GAP) - this.scroll;
            if (!isInside(mouseX, mouseY, this.listX, rowY, this.listWidth, ROW_HEIGHT)) {
                continue;
            }
            SavedAccount account = accounts.get(index);
            float deleteX = this.listX + this.listWidth - 18.0F;
            if (isInside(mouseX, mouseY, deleteX, rowY + 8.0F, 12.0F, 12.0F)) {
                AccountManager.get().remove(account);
                setStatus("Removed " + account.getUsername() + " from saved accounts.", COLOR_MUTED);
            } else {
                AccountManager.get().switchTo(account);
                setStatus(this.client.world == null
                                ? "Now using " + account.getUsername() + "."
                                : "Now using " + account.getUsername() + " - reconnect to apply.",
                        COLOR_SUCCESS);
            }
            return;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (this.maxScroll > 0.5F
                && isInside(mouseX, mouseY, this.listX, this.listY, this.listWidth, this.listHeight)) {
            this.scroll = MathHelper.clamp(this.scroll - (float) verticalAmount * SCROLL_STEP,
                    0.0F, this.maxScroll);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    private void submitForm() {
        if (this.mode == Mode.OFFLINE) {
            submitOffline();
        } else {
            submitSession();
        }
    }

    private void submitOffline() {
        String username = this.offlineName.getText().trim();
        if (!AccountManager.isValidUsername(username)) {
            setStatus("Usernames must be 3-16 letters, numbers or underscores.", COLOR_ERROR);
            return;
        }
        SavedAccount account = AccountManager.offline(username);
        AccountManager.get().remember(account);
        this.offlineName.setText("");
        setStatus(this.client.world == null
                        ? "Now using " + username + " (offline)."
                        : "Now using " + username + " (offline) - reconnect to apply.",
                COLOR_SUCCESS);
    }

    private void submitSession() {
        String token = this.sessionToken.getText().trim();
        if (token.isEmpty()) {
            setStatus("Paste a Minecraft access token.", COLOR_ERROR);
            return;
        }

        this.sessionBusy = true;
        setStatus("Checking the token with Mojang...", Theme.primary(240));
        AccountManager.loginWithSession(token)
                .whenComplete((account, error) -> this.client.execute(() -> {
                    this.sessionBusy = false;
                    if (error == null) {
                        // Applied even if the screen was closed while the token was checked.
                        AccountManager.get().remember(account);
                        this.sessionToken.setText("");
                    }
                    if (this.client.currentScreen != this) {
                        return;
                    }
                    if (error != null) {
                        setStatus(friendly(error), COLOR_ERROR);
                        return;
                    }
                    setStatus(this.client.world == null
                                    ? "Signed in as " + account.getUsername() + "."
                                    : "Signed in as " + account.getUsername() + " - reconnect to apply.",
                            COLOR_SUCCESS);
                }));
    }

    private void toggleMicrosoft() {
        MicrosoftAuthManager microsoft = MicrosoftAuthManager.get();
        if (microsoft.busy()) {
            microsoft.cancel();
        } else {
            // Detached: the login keeps polling after this screen closes.
            microsoft.start();
        }
    }

    private void copyAndOpen() {
        MicrosoftAuth.DeviceCode code = MicrosoftAuthManager.get().deviceCode();
        if (code == null) {
            return;
        }
        this.client.keyboard.setClipboard(code.userCode());
        try {
            handleOpenUri(this.client, this, URI.create(code.verificationUri()));
        } catch (RuntimeException exception) {
            setStatus("Code copied. Open " + code.verificationUri() + " manually.", Theme.primary(240));
            return;
        }
        setStatus("Code copied. Paste it in the browser to continue.", Theme.primary(240));
    }

    private void clearFieldFocus() {
        for (TextFieldWidget widget : fields()) {
            widget.setFocused(false);
        }
        // A hidden widget must also stop receiving keystrokes through the screen's focus.
        this.setFocused((net.minecraft.client.gui.Element) null);
    }

    private void setStatus(String message, int color) {
        this.status = message == null ? "" : message;
        this.statusColor = color;
    }

    /* --------------------------------------------------------------- account */

    private SavedAccount liveAccount() {
        Session session = this.client.getSession();
        UUID uuid = session.getUuidOrNull();
        SavedAccount saved = AccountManager.get().find(uuid);
        if (saved != null) {
            return saved;
        }
        String token = session.getAccessToken();
        AccountType type;
        if (token == null || token.isBlank()) {
            type = AccountType.OFFLINE;
        } else if (session.getClientId().isPresent() || session.getXuid().isPresent()) {
            // Launcher-issued sessions carry the Xbox ids; pasted tokens normally do not.
            type = AccountType.MICROSOFT;
        } else {
            type = AccountType.SESSION;
        }
        UUID fallback = uuid == null ? Uuids.getOfflinePlayerUuid(session.getUsername()) : uuid;
        return SavedAccount.of(session.getUsername(), fallback, token == null ? "" : token,
                type, "", "");
    }

    private SkinTextures skinFor(SavedAccount account) {
        UUID uuid = account.uuidOrNull();
        if (uuid == null) {
            uuid = Uuids.getOfflinePlayerUuid(account.getUsername());
        }
        UUID id = uuid;
        GameProfile profile = new GameProfile(id, account.getUsername());
        Supplier<SkinTextures> supplier = this.skinSuppliers.computeIfAbsent(id, key -> {
            if (account.accountType() == AccountType.OFFLINE) {
                return () -> DefaultSkinHelper.getSkinTextures(profile);
            }
            return this.client.getSkinProvider().supplySkinTextures(profile, true);
        });
        try {
            SkinTextures textures = supplier.get();
            return textures == null ? DefaultSkinHelper.getSkinTextures(profile) : textures;
        } catch (RuntimeException exception) {
            return DefaultSkinHelper.getSkinTextures(profile);
        }
    }

    private static String friendly(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? "The login failed." : message;
    }

    private static boolean isInside(double mouseX, double mouseY, float x, float y, float width, float height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }
}
