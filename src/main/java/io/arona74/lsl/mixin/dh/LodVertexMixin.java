/*
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in compat/dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.mixin.dh;

import io.arona74.lsl.dh.DhEighths;
import io.arona74.lsl.dh.DhLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Packs vertex Y as whole block + eighths for sections rewritten in eighths (DhLayerMesh.packVertexY):
 * two bits of eighths ride in the Y short, the third in the vertex meta short (written right after).
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodQuadBuilder", remap = false)
public abstract class LodVertexMixin implements DhEighths {
    @Unique
    private boolean lsl$eighths;
    @Unique
    private int lsl$base;
    /** Meta bits of the vertex being written (set by its Y, read by its meta). */
    @Unique
    private short lsl$metaBits;

    @Override
    public boolean lsl$eighths() {
        return lsl$eighths;
    }

    @Override
    public void lsl$eighths(boolean eighths) {
        this.lsl$eighths = eighths;
    }

    @Override
    public int lsl$base() {
        return lsl$base;
    }

    @Override
    public void lsl$base(int base) {
        this.lsl$base = base;
    }

    @ModifyVariable(method = "putVertex", at = @At("HEAD"), argsOnly = true, ordinal = 1, remap = false)
    private short lsl$packY(short y) {
        if (!lsl$eighths) {
            lsl$metaBits = 0;
            return y;
        }
        int eighths = y + lsl$base * 8;
        lsl$metaBits = DhLayerMesh.vertexMetaBits(eighths);
        return DhLayerMesh.packVertexY(eighths);
    }

    /** x, y, z, then the meta short (light + micro offset, bits 14-15 unused by DH and Iris). */
    @ModifyArg(
        method = "putVertex",
        at = @At(value = "INVOKE", target = "Ljava/nio/ByteBuffer;putShort(S)Ljava/nio/ByteBuffer;", ordinal = 3, remap = false),
        remap = false
    )
    private short lsl$packMeta(short meta) {
        return (short) (meta | lsl$metaBits);
    }
}
