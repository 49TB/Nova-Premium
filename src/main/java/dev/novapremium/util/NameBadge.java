package dev.novapremium.util;

import dev.novapremium.NovaPremiumClient;
import dev.novapremium.module.ModuleManager;
import dev.novapremium.module.modules.BeforeNameIconModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.CharacterVisitor;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The Nova Premium logo that sits directly before the local player's name.
 * <p>
 * The name text never contains a picture. {@code assets/novapremium/font/icon.json} maps the
 * private-use code point {@code U+E000} to a {@code space} provider of exactly
 * {@value #BADGE_ADVANCE} pixels, so the chat wrapper, the tab list column measurement and the
 * nametag plate all reserve the right gap without ever rasterising a small copy of the mark.
 * The gap is then filled by {@link BadgeLogo}, the dedicated 591x673
 * {@code assets/novapremium/textures/nova-logo-clean-transparent.png} emblem:
 * <ul>
 *   <li>the quad is drawn at the texture's native size and the matrix scales it down, so the
 *       complete {@code 0.0..1.0} UV range is sampled, never a corner or an atlas cell;</li>
 *   <li>{@link BadgeLogo} registers the PNG with a {@code GL_LINEAR} sampler and a single mip
 *       level, matching the smooth, unblurred filtering of the branded screens;</li>
 *   <li>only this badge uses the clean emblem; the watermark, loading screen, title screen and
 *       every other UI logo still use {@code logo.png}.</li>
 * </ul>
 * <p>
 * Each surface gets the quad through its own hook: {@code PlayerListHud.render} for the tab
 * list, {@code ChatHud}'s two text backends for chat, and
 * {@code PlayerEntityRenderer.renderLabelIfPresent} for the 3D nametag. The nametag has no
 * {@link DrawContext}, so it submits the same texture through the text render layer's matrix
 * and vertex format, using the label's own billboard transform and centring.
 */
public final class NameBadge {
    /** Private-use code point reserved for the layout gap by the mod's font provider. */
    public static final char GLYPH_CHAR = '\uE000';
    /** The same code point as a string, ready for {@link Text#literal(String)}. */
    public static final String GLYPH = String.valueOf(GLYPH_CHAR);
    /** Font that maps {@link #GLYPH} to the space advance in {@code font/icon.json}. */
    public static final Identifier FONT = Identifier.of(NovaPremiumClient.MOD_ID, "icon");

    /** Height of the logo quad in GUI pixels. */
    public static final float BADGE_HEIGHT = 10.0F;
    /**
     * Horizontal advance reserved by {@code icon.json}. It is
     * {@code round(BadgeLogo.widthFor(BADGE_HEIGHT))}, rounded up so the name never clips the
     * mark.
     */
    public static final int BADGE_ADVANCE = 9;
    /** Centres the ten-pixel logo on the nine-pixel text line. */
    private static final int BADGE_TOP_OFFSET = -1;

    /**
     * The colours live in the texture. The style only has to select the icon font, and the
     * decorations are cleared so a bold or underlined name cannot alter the reserved advance.
     */
    private static final Style BADGE_STYLE = Style.EMPTY
            .withFont(new StyleSpriteSource.Font(FONT))
            .withColor(Formatting.WHITE)
            .withBold(false)
            .withItalic(false)
            .withUnderline(false)
            .withStrikethrough(false);

    private NameBadge() {
    }

    /** A fresh badge run: {@link Text} nodes are mutable, so each insertion needs its own. */
    public static MutableText badge() {
        return Text.literal(GLYPH).setStyle(BADGE_STYLE);
    }

    /** Whether the "Before Name Icon" module is on and a player exists to badge. */
    public static boolean isActive() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.player == null) {
            return false;
        }
        ModuleManager manager = NovaPremiumClient.getModuleManager();
        if (manager == null) {
            return false;
        }
        BeforeNameIconModule module = manager.get(BeforeNameIconModule.class);
        return module != null && module.isEnabled();
    }

    /** The local player's name as the server and the tab list spell it. */
    public static String localName() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null) {
            return "";
        }
        if (client.player != null) {
            String name = client.player.getGameProfile().name();
            if (name != null && !name.isEmpty()) {
                return name;
            }
        }
        return client.getSession() == null ? "" : client.getSession().getUsername();
    }

    /** Whether a tab list entry belongs to the local player. */
    public static boolean isLocal(PlayerListEntry entry) {
        MinecraftClient client = MinecraftClient.getInstance();
        return client != null && client.player != null && entry != null
                && entry.getProfile() != null
                && client.player.getUuid().equals(entry.getProfile().id());
    }

    /**
     * Prepends the reserved gap to a whole name, used for the 3D nametag where the label is one
     * text plate and the logo sits at its left edge.
     */
    public static Text prefix(Text name) {
        if (name == null || !isActive()) {
            return name;
        }
        return Text.empty().append(badge()).append(name);
    }

    /**
     * Rewrites a chat message, inserting the reserved gap before every standalone occurrence of
     * the local player's name while preserving each run's original style.
     * <p>
     * The message is walked through {@link Text#visit}, which hands back the effective style for
     * every run, so nothing is lost: colours, team formatting, hover text and click events are
     * all part of {@link Style} and are copied onto the rebuilt runs.
     */
    public static Text decorateChat(Text message) {
        if (message == null || !isActive()) {
            return message;
        }
        String name = localName();
        if (name.isEmpty() || !message.getString().contains(name)) {
            return message;
        }

        MutableText rebuilt = Text.empty();
        message.visit((style, run) -> {
            appendRuns(rebuilt, style, run, name);
            return Optional.<Object>empty();
        }, Style.EMPTY);
        return rebuilt;
    }

    private static void appendRuns(MutableText target, Style style, String run, String name) {
        int from = 0;
        int index;
        while ((index = run.indexOf(name, from)) >= 0) {
            int end = index + name.length();
            if (isStandalone(run, index, end)) {
                if (index > from) {
                    target.append(Text.literal(run.substring(from, index)).setStyle(style));
                }
                target.append(badge());
                target.append(Text.literal(name).setStyle(style));
            } else {
                // Part of a longer word (for example "Steve" inside "Stevejobs"): keep it plain.
                target.append(Text.literal(run.substring(from, end)).setStyle(style));
            }
            from = end;
        }
        if (from < run.length()) {
            target.append(Text.literal(run.substring(from)).setStyle(style));
        }
    }

    /** A match only counts when it is not glued to another word character. */
    private static boolean isStandalone(String run, int start, int endExclusive) {
        boolean openStart = start == 0 || !isWordChar(run.charAt(start - 1));
        boolean openEnd = endExclusive >= run.length() || !isWordChar(run.charAt(endExclusive));
        return openStart && openEnd;
    }

    private static boolean isWordChar(char character) {
        return Character.isLetterOrDigit(character) || character == '_';
    }

    /** Whether a tab list or nametag text starts with the reserved badge run. */
    public static boolean hasBadge(Text text) {
        return text != null && text.getString().startsWith(GLYPH);
    }

    /**
     * Draws the tab list logo into the gap at {@code x}/{@code y}. The caller measures the name,
     * which already contains the {@value #BADGE_ADVANCE}-pixel advance, so the quad needs no
     * extra layout work of its own.
     */
    public static void drawTabListBadge(DrawContext context, Text text, int x, int y) {
        if (context != null && hasBadge(text)) {
            BadgeLogo.draw(context, x, y + BADGE_TOP_OFFSET, BADGE_HEIGHT, 1.0F);
        }
    }

    /**
     * Draws one logo for every badge run in a chat line. The width of the runs before each gap
     * is measured with the live {@link TextRenderer}, so a team prefix or a non-default font
     * still leaves the quad exactly where the text expects it.
     */
    public static void drawChatBadges(DrawContext context, TextRenderer renderer, OrderedText text,
                                      int y, float opacity) {
        if (context == null || renderer == null || text == null || !containsBadge(text)) {
            return;
        }
        new BadgeVisitor(context, renderer, y, opacity).draw(text);
    }

    private static boolean containsBadge(OrderedText text) {
        boolean[] found = {false};
        text.accept((index, style, codePoint) -> {
            if (codePoint == GLYPH_CHAR) {
                found[0] = true;
                return false;
            }
            return true;
        });
        return found[0];
    }

    /**
     * Fills the gap in a 3D nametag with the same full-resolution emblem. The label renderer
     * centres its text on {@code nameLabelPos} after translating, rotating to the camera and
     * scaling by {@code 0.025}; these steps reproduce that transform and submit the quad through
     * the text render layer, so the mark is part of the nametag plate rather than a screen
     * overlay that would lag behind the camera.
     */
    public static void drawNameTagBadge(PlayerEntityRenderState state, MatrixStack matrices,
                                        OrderedRenderCommandQueue queue, CameraRenderState camera) {
        if (state == null || state.displayName == null || state.nameLabelPos == null || camera == null) {
            return;
        }
        if (!hasBadge(state.displayName) || !BadgeLogo.prepare()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer renderer = client == null ? null : client.textRenderer;
        if (renderer == null) {
            return;
        }

        // The label's own y: the extra-ears offset applies to both label lines.
        float labelY = state.extraEars ? -10.0F : 0.0F;
        float left = -renderer.getWidth(state.displayName) / 2.0F;
        float top = labelY + BADGE_TOP_OFFSET;
        float right = left + BadgeLogo.widthFor(BADGE_HEIGHT);
        float bottom = top + BADGE_HEIGHT;
        int light = state.light;

        matrices.push();
        if (state.playerName != null) {
            // PlayerEntityRenderer moves the display-name line down when a player-name line is
            // present; reproduce it so the mark stays on the same plate as the text.
            matrices.translate(0.0D, 9.0D * 1.15D * 0.025D, 0.0D);
        }
        matrices.push();
        matrices.translate(state.nameLabelPos.x, state.nameLabelPos.y + 0.5D, state.nameLabelPos.z);
        matrices.multiply(camera.orientation);
        matrices.scale(0.025F, -0.025F, 0.025F);

        // One depth-tested draw, in the same text layer the label uses. The logo occupies the
        // reserved gap to the left of the name, so it never draws over the letters.
        submitQuad(queue, RenderLayers.text(BadgeLogo.TEXTURE), matrices,
                left, top, right, bottom, light, 0xFFFFFFFF);

        matrices.pop();
        matrices.pop();
    }

    private static void submitQuad(OrderedRenderCommandQueue queue, RenderLayer layer,
                                   MatrixStack matrices, float x0, float y0, float x1, float y1,
                                   int light, int color) {
        queue.submitCustom(matrices, layer, (entry, vertices) -> {
            // Text-layer vertices run top-left, bottom-left, bottom-right, top-right, with v=0
            // at the top of the texture. The full 0..1 range is used in both directions.
            vertices.vertex(entry, x0, y0, 0.001F).color(color).texture(0.0F, 0.0F).light(light);
            vertices.vertex(entry, x0, y1, 0.001F).color(color).texture(0.0F, 1.0F).light(light);
            vertices.vertex(entry, x1, y1, 0.001F).color(color).texture(1.0F, 1.0F).light(light);
            vertices.vertex(entry, x1, y0, 0.001F).color(color).texture(1.0F, 0.0F).light(light);
        });
    }

    /** Walks a chat line once, measuring the text between badge runs and painting each gap. */
    private static final class BadgeVisitor implements CharacterVisitor {
        private final DrawContext context;
        private final TextRenderer renderer;
        private final int y;
        private final float opacity;
        private final List<OrderedText> run = new ArrayList<>();
        private float x;

        private BadgeVisitor(DrawContext context, TextRenderer renderer, int y, float opacity) {
            this.context = context;
            this.renderer = renderer;
            this.y = y;
            this.opacity = opacity;
        }

        private void draw(OrderedText text) {
            text.accept(this);
        }

        @Override
        public boolean accept(int index, Style style, int codePoint) {
            if (codePoint == GLYPH_CHAR) {
                flushRun();
                BadgeLogo.draw(this.context, Math.round(this.x), this.y + BADGE_TOP_OFFSET,
                        BADGE_HEIGHT, this.opacity);
                this.x += BADGE_ADVANCE;
            } else {
                this.run.add(OrderedText.styledForwardsVisitedString(
                        new String(Character.toChars(codePoint)), style));
            }
            return true;
        }

        private void flushRun() {
            if (!this.run.isEmpty()) {
                this.x += this.renderer.getWidth(OrderedText.concat(this.run));
                this.run.clear();
            }
        }
    }
}
