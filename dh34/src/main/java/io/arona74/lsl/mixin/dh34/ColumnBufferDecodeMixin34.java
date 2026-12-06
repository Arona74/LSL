package io.arona74.lsl.mixin.dh34;

import io.arona74.lsl.dh.DhLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * The render data heights DH 3.4's ColumnRenderBufferBuilder reads, in eighths of a block (see
 * ColumnBoxDecodeMixin34).
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.ColumnRenderBufferBuilder", remap = false)
public abstract class ColumnBufferDecodeMixin34 {

    @Redirect(method = {"makeLodRenderData", "addRenderDataPointToBuilder"}, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;getYMin(J)S", remap = false), remap = false)
    private static short lsl$meshYMin(long data) {
        return DhLayerMesh.meshYMin(data);
    }

    @Redirect(method = {"makeLodRenderData", "addRenderDataPointToBuilder"}, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;getYMax(J)S", remap = false), remap = false)
    private static short lsl$meshYMax(long data) {
        return DhLayerMesh.meshYMax(data);
    }

    @Redirect(method = {"makeLodRenderData", "addRenderDataPointToBuilder"}, at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;hasZeroHeight(J)Z", remap = false), remap = false)
    private static boolean lsl$meshZeroHeight(long data) {
        return DhLayerMesh.meshZeroHeight(data);
    }
}
