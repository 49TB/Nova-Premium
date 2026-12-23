package dev.novapremium.util;

/**
 * The four flagship surface materials rendered by the Nova Premium SDF shader.
 * <p>
 * Every material owns a stable shader id (the {@code uMaterial} branch in
 * {@code sdf_rounded_rect.fsh}), a display name used by the Theme selector, default fill and
 * border colours, and a default sheen multiplier. A theme can mix any wallpaper and accent
 * palette with any material, and every {@link SdfRenderer} call automatically shades itself
 * with the active theme material unless a call names another one explicitly (the Theme preset
 * cards do this to preview each material live).
 */
public enum SurfaceMaterial {
    LIQUID_GLASS(0, "Liquid Glass", 0x8C8FA8BD, 0x99D8EBFF, 0.85F),
    LIQUID_GOLD(1, "Liquid Gold", 0xE6B84A2B, 0xFFFFE7A8, 1.00F),
    LIQUID_SILVER(2, "Liquid Silver", 0xB8C8D2E0, 0xFFF4F8FF, 0.95F),
    DIAMOND(3, "Diamond", 0x9CC9E8F4, 0xE8E6F7FF, 1.10F);

    private final int shaderId;
    private final String displayName;
    private final int defaultFillArgb;
    private final int defaultBorderArgb;
    private final float defaultSheen;

    SurfaceMaterial(int shaderId, String displayName, int defaultFillArgb,
                    int defaultBorderArgb, float defaultSheen) {
        this.shaderId = shaderId;
        this.displayName = displayName;
        this.defaultFillArgb = defaultFillArgb;
        this.defaultBorderArgb = defaultBorderArgb;
        this.defaultSheen = defaultSheen;
    }

    /** Branch id uploaded to the shader as {@code uMaterial}. */
    public int shaderId() {
        return this.shaderId;
    }

    public String getDisplayName() {
        return this.displayName;
    }

    public int defaultFillArgb() {
        return this.defaultFillArgb;
    }

    public int defaultBorderArgb() {
        return this.defaultBorderArgb;
    }

    public float defaultSheen() {
        return this.defaultSheen;
    }

    /** Looks up a material by shader id; unknown ids fall back to Liquid Glass. */
    public static SurfaceMaterial byShaderId(int id) {
        for (SurfaceMaterial material : values()) {
            if (material.shaderId == id) {
                return material;
            }
        }
        return LIQUID_GLASS;
    }

    /** Looks up a material by display name; unknown names fall back to Liquid Glass. */
    public static SurfaceMaterial byDisplayName(String name) {
        if (name != null) {
            for (SurfaceMaterial material : values()) {
                if (material.displayName.equalsIgnoreCase(name)) {
                    return material;
                }
            }
        }
        return LIQUID_GLASS;
    }

    public static String[] displayNames() {
        SurfaceMaterial[] materials = values();
        String[] names = new String[materials.length];
        for (int i = 0; i < materials.length; i++) {
            names[i] = materials[i].displayName;
        }
        return names;
    }
}
