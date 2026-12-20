package dev.novapremium.util;

import net.minecraft.client.network.ServerInfo;

import java.util.Iterator;
import java.util.List;

/** Constants and pinning logic for the Maceful advertisement in the multiplayer server list. */
public final class FeaturedServer {
    public static final String NAME = "Maceful";
    public static final String ADDRESS = "maceful.net";
    public static final String RENT_TOOLTIP = "Contact @49tb on Discord to rent your own";

    private FeaturedServer() {
    }

    /** Whether {@code info} is the featured entry, matched by address so renames cannot hide it. */
    public static boolean isFeatured(ServerInfo info) {
        return info != null && ADDRESS.equalsIgnoreCase(info.address);
    }

    /**
     * Moves the featured server to index 0 of the in-memory list, reusing an existing
     * {@code maceful.net} entry and deleting duplicates. The list is never written to disk
     * here; it is just reordered before the widget builds its rows.
     */
    public static void pinInto(List<ServerInfo> entries) {
        if (entries == null) {
            return;
        }

        ServerInfo featured = null;
        Iterator<ServerInfo> iterator = entries.iterator();
        while (iterator.hasNext()) {
            ServerInfo entry = iterator.next();
            if (!isFeatured(entry)) {
                continue;
            }
            if (featured == null) {
                featured = entry;
            } else {
                iterator.remove();
            }
        }

        if (featured == null) {
            featured = new ServerInfo(NAME, ADDRESS, ServerInfo.ServerType.OTHER);
        }
        // The address is the identity of the ad; always restore the advertised name.
        featured.name = NAME;
        featured.address = ADDRESS;

        entries.remove(featured);
        entries.add(0, featured);
    }
}
