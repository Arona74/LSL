/*
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.mixin.dh34;

import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import io.arona74.lsl.dh.DhStats;
import io.arona74.lsl.dh34.DhLayerMesh34;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rewrites each freshly built section of DH 3.4 render data in eighths of a block (DhLayerMesh34.refine). */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.transformers.FullDataToRenderDataTransformer", remap = false)
public abstract class RenderTransformMixin34 {

    @Inject(method = "transformFullDataToRenderSource", at = @At("HEAD"), remap = false)
    private static void lsl$timeStart(CallbackInfoReturnable<ColumnRenderSource> cir) {
        DhStats.STARTS.get()[DhStats.SLOT_TRANSFORM] = System.nanoTime();
    }

    @Inject(method = "transformFullDataToRenderSource", at = @At("RETURN"), cancellable = true, remap = false)
    private static void lsl$refine(FullDataSourceV2 full, IClientLevelWrapper level, AbstractDhApiRenderDefinition definition,
                                   CallbackInfoReturnable<ColumnRenderSource> cir) {
        DhStats.DH_TRANSFORM.add(DhStats.STARTS.get()[DhStats.SLOT_TRANSFORM]);
        ColumnRenderSource source = cir.getReturnValue();
        // Colour-bit mode only: every section must be refined (its colour bits cleared), skip or not.
        if (full == null || level == null || source == null) return;
        long start = System.nanoTime();
        try {
            cir.setReturnValue(DhLayerMesh34.refine(full, level, definition, source));
            DhStats.REFINE.add(start);
        } catch (RuntimeException | Error failure) {
            DhStats.REFINE.fail();
            source.close();
            throw failure;
        }
    }
}
