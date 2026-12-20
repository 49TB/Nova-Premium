package dev.novapremium.util;

import net.minecraft.client.gui.ScreenRect;

/**
 * Implemented onto {@code DrawContext} by a small mixin so the SDF renderer can pass the
 * exact current scissor rectangle to the GUI renderer. Vanilla does not expose it publicly.
 */
public interface ScissorProvider {
    /** @return the active scissor in screen space, or {@code null} when nothing is clipped */
    ScreenRect nova$currentScissor();
}
