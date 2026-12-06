/*
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.mixin.dh34;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource;
import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodQuadBuilder;
import com.seibel.distanthorizons.core.dataObjects.render.columnViews.ColumnRenderView;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import io.arona74.lsl.dh.DhEighths;
import io.arona74.lsl.dh.DhLayerMesh;
import io.arona74.lsl.dh.DhStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

/**
 * DH 3.4's mesh builder for a section: carries the section's eighth-unit flag and mesh base to
 * the quad builder (LodVertexMixin34), the culling height (ColumnBoxMixin34) and the height
 * decoding; trims column views (see the 3.3 ColumnBufferMixin); hands block models whole blocks.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.ColumnRenderBufferBuilder", remap = false)
public abstract class ColumnBufferMixin34 {

    @Inject(method = "makeLodRenderData", at = @At("HEAD"), remap = false)
    private static void lsl$begin(LodQuadBuilder builder, ColumnRenderSource source, IClientLevelWrapper level,
                                  AbstractDhApiRenderDefinition definition, ColumnRenderSource[] adjacent,
                                  ColumnRenderSource[][] diagonal, boolean[] sameDetail, CallbackInfo ci) {
        boolean eighths = ((DhEighths) source).lsl$eighths();
        int base = eighths ? ((DhEighths) source).lsl$base() : 0;
        ((DhEighths) builder).lsl$eighths(eighths);
        ((DhEighths) builder).lsl$base(base);
        DhLayerMesh.BUILDING_EIGHTHS.set(eighths);
        DhLayerMesh.beginMesh(base);
        DhStats.STARTS.get()[DhStats.SLOT_MESH] = System.nanoTime();
    }

    /** Each column view cut down to its last real data point (see the 3.3 ColumnBufferMixin). */
    @WrapOperation(
        method = "makeLodRenderData",
        at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/dataObjects/render/ColumnRenderSource;populateColumnView(Lcom/seibel/distanthorizons/core/dataObjects/render/columnViews/ColumnRenderView;II)V", remap = false),
        remap = false
    )
    private static void lsl$trimView(ColumnRenderSource source, ColumnRenderView view, int x, int z, Operation<Void> original) {
        original.call(source, view, x, z);
        if (DhStats.skipTrim) return;
        int size = view.size;
        while (size > 0) {
            long point = view.get(size - 1);
            if (RenderDataPointUtil.doesDataPointExist(point) && !DhLayerMesh.meshZeroHeight(point)) break;
            size--;
        }
        view.size = size;
    }

    /**
     * A block model's point in whole blocks. Its height reaches the builder in the mesh's eighths
     * (ColumnBufferDecodeMixin34), while DH's model code works per block and compares with
     * neighbouring heights it reads undecoded. Models are never refined, so their bounds are
     * whole blocks; LodVertexMixin34 leaves model vertices as they are.
     */
    @ModifyArgs(
        method = "addRenderDataPointToBuilder",
        at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/ColumnModel;addModelQuadsToBuilder(Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/LodQuadBuilder;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/IClientLevelWrapper;Lcom/seibel/distanthorizons/core/dataObjects/render/textures/BlockRenderSet;ZZSSSSIIIBBBJJLcom/seibel/distanthorizons/core/dataObjects/render/textures/BlockRenderSet;Lcom/seibel/distanthorizons/core/dataObjects/render/textures/BlockRenderSet;[Lcom/seibel/distanthorizons/core/dataObjects/render/columnViews/ColumnRenderView;Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/AdjacentColumnSets;[Z[B)V", remap = false),
        remap = false
    )
    private static void lsl$modelInBlocks(Args args) {
        DhEighths builder = (DhEighths) args.get(0);
        if (!builder.lsl$eighths()) return;
        int base = builder.lsl$base();
        short min = args.get(6);
        short height = args.get(8);
        int minBlock = (min >> 3) + base;
        int maxBlock = (min + height + 7 >> 3) + base;
        args.set(6, (short) minBlock);
        args.set(8, (short) (maxBlock - minBlock));
    }

    @WrapOperation(
        method = "makeLodRenderData",
        at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/LodQuadBuilder;mergeQuads()V", remap = false),
        remap = false
    )
    private static void lsl$timeMerge(LodQuadBuilder builder, Operation<Void> original) {
        long start = System.nanoTime();
        original.call(builder);
        DhStats.MERGE.add(start);
        DhStats.QUADS.add(builder.getCurrentOpaqueQuadsCount() + builder.getCurrentTransparentQuadsCount());
    }

    @Inject(method = "makeLodRenderData", at = @At("RETURN"), remap = false)
    private static void lsl$end(LodQuadBuilder builder, ColumnRenderSource source, IClientLevelWrapper level,
                                AbstractDhApiRenderDefinition definition, ColumnRenderSource[] adjacent,
                                ColumnRenderSource[][] diagonal, boolean[] sameDetail, CallbackInfo ci) {
        DhLayerMesh.BUILDING_EIGHTHS.remove();
        DhLayerMesh.beginMesh(0);
        DhStats.MESH.add(DhStats.STARTS.get()[DhStats.SLOT_MESH]);
    }
}
