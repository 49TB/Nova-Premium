package dev.novapremium.module.modules;

import dev.novapremium.module.Category;
import dev.novapremium.module.Module;

/**
 * The Nova Premium badge drawn immediately before the local player's name.
 * <p>
 * This module only owns the switch: the actual glyph is inserted into the names by
 * {@link dev.novapremium.util.NameBadge}, which the chat, tab list and nametag mixins call. Because the
 * badge is a font glyph in the player's own {@code Text}, every consumer lays it out with the
 * normal text pass, so it can never overlap a head, a team prefix or the name itself.
 */
public final class BeforeNameIconModule extends Module {
    public BeforeNameIconModule() {
        super("Before Name Icon", Category.COSMETICS,
                "Draws the Nova Premium badge just before your name in chat, the tab list and your nametag.",
                true);
    }

    /** A badge is not a HUD element; keep it out of the ArrayList. */
    @Override
    public boolean isHudListed() {
        return false;
    }
}
