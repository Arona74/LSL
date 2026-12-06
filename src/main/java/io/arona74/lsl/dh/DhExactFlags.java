package io.arona74.lsl.dh;

/**
 * Whether exact layer heights in Distant Horizons LODs are active (see DhLayerMesh).
 *
 * <p>Set by DhMixinPlugin while mixins load, long before the rest of the mod initialises, so this
 * class has no dependencies. Read by DistantHorizonsCompat: exact heights need the layer blocks
 * kept in DH's data, so the whole-block rounding stands aside when they are on.
 */
public final class DhExactFlags {
    private DhExactFlags() {}

    /** DH is installed at a supported version and dh_exact_layers is on: the DH mixins apply. */
    public static volatile boolean active = false;

    /**
     * dh_exact_layers_color_bits: render heights stay whole blocks and the eighths ride in colour
     * bits (DhLayerMesh), decoded in DH's mesh builder by the *DecodeMixin classes.
     */
    public static volatile boolean colorBits = false;

    /**
     * DH releases whose LodDataBuilder, ColumnBox, LodQuadBuilder, ColumnRenderSource, ... match,
     * by coreapi.ModInfo.VERSION. Tellus's DH fork (3.3.4-tellus.N) has 3.3.4's classes with a
     * wider render data layout (14-bit Y, 7/7/6 colour bits), which DhLayerMesh reads at runtime.
     */
    public static boolean supportedDhVersion(String version) {
        return version.equals("3.3.2") || version.equals("3.3.3") || version.equals("3.3.4")
            || version.startsWith("3.3.4-tellus.");
    }

    /**
     * DH releases the 3.4 mixins (package mixin.dh34, shipped by the Minecraft modules that
     * compile them) were checked against. 3.4 rewrote the mesh builder around block models.
     */
    public static boolean supportedDh34Version(String version) {
        return version.equals("3.4.0");
    }

    /** The 3.4 mixins are the ones applied (set by DhMixinPlugin). */
    public static volatile boolean dh34 = false;
}
