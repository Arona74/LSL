package io.arona74.lsl.dh;

/**
 * Implemented on DH's ColumnRenderSource (a section's render data) and LodQuadBuilder (its mesh
 * builder) by mixins: whether the section was rewritten in eighths of a block (DhLayerMesh), and
 * the whole-block Y its mesh is built relative to (DhLayerMesh.meshBase, 0 below 4096 blocks).
 */
public interface DhEighths {
    boolean lsl$eighths();

    void lsl$eighths(boolean eighths);

    int lsl$base();

    void lsl$base(int base);
}
