package io.arona74.lsl.mixin.dh34;

import io.arona74.lsl.dh.DhLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The render data heights DH 3.4's ColumnBox reads, in eighths of a block (whole block * 8 + the
 * eighths DhLayerMesh keeps in the colour bits). Only at these call sites: DH's model code and
 * fluid surfaces keep reading whole blocks.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.ColumnBox", remap = false)
public abstract class ColumnBoxDecodeMixin34 {

    @Redirect(method = {"addBoxQuadsToBuilder", "makeAdjVerticalQuad"}, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;getYMin(J)S", remap = false), remap = false)
    private static short lsl$meshYMin(long data) {
        return DhLayerMesh.meshYMin(data);
    }

    @Redirect(method = {"addBoxQuadsToBuilder", "makeAdjVerticalQuad"}, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;getYMax(J)S", remap = false), remap = false)
    private static short lsl$meshYMax(long data) {
        return DhLayerMesh.meshYMax(data);
    }

    @Redirect(method = {"addBoxQuadsToBuilder", "makeAdjVerticalQuad"}, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;hasZeroHeight(J)Z", remap = false), remap = false)
    private static boolean lsl$meshZeroHeight(long data) {
        return DhLayerMesh.meshZeroHeight(data);
    }
}
