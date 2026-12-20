package dev.novapremium.util;

import net.minecraft.client.gui.DrawContext;
import org.joml.Matrix3x2fStack;

import java.util.Random;

/**
 * Procedural marble veins for the Nova Premium ClickGUI backdrop.
 * <p>
 * The veins are layered translucent strokes in the active theme's primary/secondary colours
 * at low alpha (18..28), drawn as rotated, round-capped SDF capsules through
 * {@link SdfRenderer}. Every capsule is kept at least {@code cornerRadius + 2.5} pixels inside
 * the window rectangle, so a vein can never touch or cross a rounded corner, and the window
 * rectangle is scissored as a second guard. The seed is fixed, so the pattern is part of the
 * window art and never flickers between frames.
 */
public final class MarbleVeins {
    /** Fixed pattern seed ("NOVA"). */
    private static final long SEED = 0x4E4F5641L;
    /** Wide, faint mineral bands that give the plate depth. */
    private static final int WIDE_VEINS = 3;
    /** Crisp, brighter veins with occasional hairline branches. */
    private static final int CRISP_VEINS = 8;
    /** Margin kept between the window edge and every vein point. */
    private static final float EDGE_INSET = 2.5F;

    private MarbleVeins() {
    }

    /**
     * Paints the vein layer for the modal at {@code (panelX, panelY)} with the given size and
     * rounded-corner radius. The caller must have already filled the modal plate underneath.
     */
    public static void render(DrawContext context, float panelX, float panelY, float panelWidth,
                              float panelHeight, float cornerRadius) {
        float inset = cornerRadius + EDGE_INSET;
        float left = panelX + inset;
        float top = panelY + inset;
        float right = panelX + panelWidth - inset;
        float bottom = panelY + panelHeight - inset;
        if (right - left < 60.0F || bottom - top < 60.0F) {
            return;
        }
        context.enableScissor((int) Math.floor(panelX), (int) Math.floor(panelY),
                (int) Math.ceil(panelX + panelWidth), (int) Math.ceil(panelY + panelHeight));
        Random random = new Random(SEED);

        for (int index = 0; index < WIDE_VEINS; index++) {
            float startX = left + random.nextFloat() * (right - left) * 0.3F;
            float startY = top + random.nextFloat() * (bottom - top);
            float angle = (random.nextFloat() - 0.5F) * 0.8F + (index == 1 ? 0.55F : -0.35F);
            drawVein(context, random, startX, startY, angle, left, top, right, bottom,
                    5.0F + random.nextFloat() * 3.0F, 18, index % 2 == 0, false);
        }
        for (int index = 0; index < CRISP_VEINS; index++) {
            float startX = left + random.nextFloat() * (right - left) * 0.45F;
            float startY = top + random.nextFloat() * (bottom - top);
            float angle = (random.nextFloat() - 0.5F) * 1.0F
                    + (index % 4 == 0 ? 0.5F : index % 4 == 1 ? -0.45F : 0.0F);
            float thickness = 1.0F + random.nextFloat() * 1.5F;
            int alpha = 20 + random.nextInt(9);
            drawVein(context, random, startX, startY, angle, left, top, right, bottom,
                    thickness, alpha, index % 2 == 1, true);
        }
        context.disableScissor();
    }

    private static void drawVein(DrawContext context, Random random, float startX, float startY,
                                 float baseAngle, float left, float top, float right, float bottom,
                                 float thickness, int alpha, boolean secondary,
                                 boolean allowBranches) {
        float step = 7.0F + random.nextFloat() * 4.0F;
        int steps = 12 + random.nextInt(15);
        float wobble = 0.45F + random.nextFloat() * 0.65F;
        float phase = random.nextFloat() * 6.2832F;
        float phase2 = random.nextFloat() * 6.2832F;
        int color = secondary ? Theme.right(alpha) : Theme.left(alpha);
        float x = startX;
        float y = startY;
        for (int i = 0; i < steps; i++) {
            float t = i * 0.5F;
            float angle = baseAngle + (float) Math.sin(t + phase) * wobble
                    + (float) Math.sin(t * 2.3F + phase2) * wobble * 0.3F;
            float nextX = x + (float) Math.cos(angle) * step;
            float nextY = y + (float) Math.sin(angle) * step;
            if (nextX < left || nextX > right || nextY < top || nextY > bottom) {
                break;
            }
            float taper = 0.72F + 0.28F * (0.5F + 0.5F * (float) Math.sin(t * 0.8F + phase2));
            drawSegment(context, x, y, nextX, nextY, Math.max(0.7F, thickness * taper), color);
            if (allowBranches && i > 2 && random.nextFloat() < 0.09F) {
                float branchAngle = angle + (random.nextBoolean() ? 1.0F : -1.0F)
                        * (0.45F + random.nextFloat() * 0.55F);
                drawVein(context, random, nextX, nextY, branchAngle, left, top, right, bottom,
                        0.7F + random.nextFloat() * 0.5F, 18 + random.nextInt(4), !secondary, false);
            }
            x = nextX;
            y = nextY;
        }
    }

    /** One rotated, round-capped SDF capsule from {@code (x0, y0)} to {@code (x1, y1)}. */
    private static void drawSegment(DrawContext context, float x0, float y0, float x1, float y1,
                                    float thickness, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length <= 0.01F) {
            return;
        }
        float t = Math.max(0.8F, thickness);
        float angle = (float) Math.atan2(dy, dx);
        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x0, y0);
        matrices.rotate(angle);
        SdfRenderer.rect(context, -t * 0.5F, -t * 0.5F, length + t, t, t * 0.5F, color);
        matrices.popMatrix();
    }
}
