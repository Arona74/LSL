/*
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.mixin.dh34;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalShortRef;
import io.arona74.lsl.dh.DhLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * DH 3.4's side faces in an eighth-unit section. Where DH steps by one height unit meaning one
 * block, the unit is an eighth here: those steps are widened to eight.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.ColumnBox", remap = false)
public abstract class ColumnBoxMixin34 {

    private static final String MAKE_ADJ = "Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/ColumnBox;makeAdjVerticalQuad(Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/LodQuadBuilder;Lcom/seibel/distanthorizons/core/util/objects/pooling/PhantomArrayList/PhantomArrayListCheckout;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;Lcom/seibel/distanthorizons/core/dataObjects/render/columnViews/ColumnRenderView;[SLcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/AdjacentColumnSets;ZILcom/seibel/distanthorizons/core/enums/EDhDirection;SSSSSIIBBSLcom/seibel/distanthorizons/core/dataObjects/render/textures/BlockRenderSet;)V";
    private static final String ADD_FACE = "Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/ColumnBox;tryAddVerticalFaceWithSkyLightToBuilder(Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/LodQuadBuilder;Lcom/seibel/distanthorizons/core/enums/EDhDirection;SSSISBBBZZIISLcom/seibel/distanthorizons/core/dataObjects/render/textures/BlockRenderSet;Z)V";

    /** The cave-culling height compared against eighth-unit faces, in the same (section-relative) eighths. */
    @ModifyArg(method = "addBoxQuadsToBuilder", at = @At(value = "INVOKE", target = MAKE_ADJ, remap = false), index = 7, remap = false)
    private static int lsl$cullingHeight(int value) {
        return DhLayerMesh.BUILDING_EIGHTHS.get() && value != Integer.MIN_VALUE ? DhLayerMesh.meshCullingHeight(value) : value;
    }

    /**
     * Next to a lowered fluid surface DH leaves the fluid's whole top block of this face uncovered
     * ({@code adjMaxY--}): a block is eight units here.
     */
    @WrapOperation(
        method = "makeAdjVerticalQuad",
        at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/util/RenderDataPointUtil;isSurfaceLowered(JJ)Z", remap = false),
        remap = false
    )
    private static boolean lsl$loweredBlock(long data, long above, Operation<Boolean> original,
                                            @Local(name = "adjMaxY") LocalShortRef adjMaxY) {
        boolean lowered = original.call(data, above);
        if (lowered && DhLayerMesh.BUILDING_EIGHTHS.get()) adjMaxY.set((short) (adjMaxY.get() - 7));
        return lowered;
    }

    /**
     * Grass-top-block sides (block detail, sub-block vertex format): DH draws the top block of a
     * grass side with the grass side texture, from the face's top down one unit. Eight here,
     * kept within the segment.
     */
    @ModifyArg(
        method = "makeAdjVerticalQuad",
        at = @At(value = "INVOKE", target = ADD_FACE, ordinal = 0, remap = false),
        index = 13, remap = false
    )
    private static int lsl$grassSideBottom(int bottom, @Local(name = "segment") long segment) {
        return DhLayerMesh.BUILDING_EIGHTHS.get() ? Math.max(segmentStart(segment), bottom - 7) : bottom;
    }

    @ModifyArg(
        method = "makeAdjVerticalQuad",
        at = @At(value = "INVOKE", target = ADD_FACE, ordinal = 1, remap = false),
        index = 13, remap = false
    )
    private static int lsl$grassOverlayBottom(int bottom, @Local(name = "segment") long segment) {
        return DhLayerMesh.BUILDING_EIGHTHS.get() ? Math.max(segmentStart(segment), bottom - 7) : bottom;
    }

    /** The rest of that side starts below the grass block, not one eighth under the top. */
    @ModifyArg(
        method = "makeAdjVerticalQuad",
        at = @At(value = "INVOKE", target = ADD_FACE, ordinal = 2, remap = false),
        index = 12, remap = false
    )
    private static int lsl$belowGrassTop(int top, @Local(name = "segment") long segment,
                                         @Local(name = "grassSideTileId") short grassSideTileId,
                                         @Local(name = "yMax") short yMax) {
        if (!DhLayerMesh.BUILDING_EIGHTHS.get() || grassSideTileId == 0 || segmentEnd(segment) != yMax) return top;
        return Math.max(segmentStart(segment), yMax - 8);
    }

    /** ColumnBox.YSegmentUtil's layout: start Y in bits 0-15, end Y in bits 16-31. */
    private static int segmentStart(long segment) {
        return (short) (segment & 0xFFFF);
    }

    private static int segmentEnd(long segment) {
        return (short) (segment >> 16 & 0xFFFF);
    }
}
