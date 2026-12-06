/*
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.mixin.dh34;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainVertexFormat;
import com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodQuadBuilder;
import com.seibel.distanthorizons.core.dataObjects.render.textures.BlockRenderSet;
import com.seibel.distanthorizons.core.enums.EDhDirection;
import io.arona74.lsl.dh.DhEighths;
import io.arona74.lsl.dh.DhLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/**
 * Vertex heights of DH 3.4 box quads in eighth-unit sections.
 *
 * <ul>
 *   <li>Sub-block vertex format (no shader pack, or Blaze3D): DH's own offset in 256ths carries
 *       the eighths, so DH's shaders need no change. DH's lowered fluid corners (one block down,
 *       plus an offset) are folded in.</li>
 *   <li>Plain format (shader packs): whole block + eighths packed in the Y and meta shorts
 *       (DhLayerMesh.packVertexY), decoded by the Iris shader patch.</li>
 * </ul>
 * Block model vertices are written by DH's putModelQuad in whole blocks (ColumnBufferMixin34) and
 * left alone.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodQuadBuilder", remap = false)
public abstract class LodVertexMixin34 implements DhEighths {
    @Shadow(remap = false)
    private EDhApiTerrainVertexFormat vertexFormat;

    @Unique
    private boolean lsl$eighths;
    @Unique
    private int lsl$base;
    /** Meta bits of the box vertex being written (plain format), read as its meta is written. */
    @Unique
    private short lsl$metaBits;
    /** Set while a waterlogged model's water is re-added in whole blocks. */
    @Unique
    private boolean lsl$inBlocks;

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

    @WrapOperation(
        method = "putQuad",
        at = @At(value = "INVOKE", target = "Lcom/seibel/distanthorizons/core/dataObjects/render/bufferBuilding/LodQuadBuilder;putVertex(Ljava/nio/ByteBuffer;SSSIBBBBSIIIBBBBBBS)V", remap = false),
        remap = false
    )
    private void lsl$boxVertex(LodQuadBuilder self, ByteBuffer bb, short x, short y, short z, int color,
                               byte normalIndex, byte material, byte sky, byte block, short tile,
                               int mx, int my, int mz, byte subX, byte subY, byte subZ,
                               byte flags, byte u, byte v, short normal, Operation<Void> original) {
        if (!lsl$eighths) {
            original.call(self, bb, x, y, z, color, normalIndex, material, sky, block, tile, mx, my, mz,
                subX, subY, subZ, flags, u, v, normal);
            return;
        }
        int eighths = y + lsl$base * 8;
        if (vertexFormat == EDhApiTerrainVertexFormat.POS_META_COLOR_MATERIAL_NORMAL_TEXTURE_OFFSET) {
            // DH lowers a fluid corner as vertexY - 1 (a block, but an eighth here) + subY/256.
            int y256 = subY != 0 ? (eighths + 1) * 32 - 256 + (subY & 0xFF) : eighths * 32;
            original.call(self, bb, x, (short) (y256 >> 8), z, color, normalIndex, material, sky, block, tile, mx, my, mz,
                subX, (byte) (y256 & 0xFF), subZ, flags, u, v, normal);
            return;
        }
        lsl$metaBits = DhLayerMesh.vertexMetaBits(eighths);
        try {
            original.call(self, bb, x, DhLayerMesh.packVertexY(eighths), z, color, normalIndex, material, sky, block, tile,
                mx, my, mz, subX, subY, subZ, flags, u, v, normal);
        } finally {
            lsl$metaBits = 0;
        }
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

    /**
     * The water around a waterlogged block model is cut out of the model's sides one block at a
     * time and written as model pieces (putModelQuad): its bounds go in whole blocks.
     */
    @Inject(method = "addQuadAdj", at = @At("HEAD"), cancellable = true, remap = false)
    private void lsl$waterAroundModel(EDhDirection dir, short x, short y, short z, short width, short height,
                                      int color, short faceTextureId, byte irisBlockMaterialId, byte skyLight,
                                      byte blockLight, short topDrops, BlockRenderSet waterloggedModelSet,
                                      boolean cutOut, CallbackInfo ci) {
        if (!lsl$eighths || lsl$inBlocks || waterloggedModelSet == null || waterloggedModelSet.getSideShape(dir) == null) return;
        int minBlock = (y >> 3) + lsl$base;
        int maxBlock = (y + height + 7 >> 3) + lsl$base;
        lsl$inBlocks = true;
        try {
            ((LodQuadBuilder) (Object) this).addQuadAdj(dir, x, (short) minBlock, z, width, (short) (maxBlock - minBlock),
                color, faceTextureId, irisBlockMaterialId, skyLight, blockLight, topDrops, waterloggedModelSet, cutOut);
        } finally {
            lsl$inBlocks = false;
        }
        ci.cancel();
    }
}
