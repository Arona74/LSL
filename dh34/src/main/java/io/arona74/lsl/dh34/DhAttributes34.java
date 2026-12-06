package io.arona74.lsl.dh34;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;

/**
 * Implemented on DH 3.4's ColumnRenderSource by RenderSourceMixin34: its private per data point
 * attribute records (set palette index, fluid amount; RenderDataPointAttributeUtil), which
 * DhLayerMesh34 must widen with the render data when caps need more vertical slots.
 */
public interface DhAttributes34 {
    ByteArrayList lsl$attributes();
}
