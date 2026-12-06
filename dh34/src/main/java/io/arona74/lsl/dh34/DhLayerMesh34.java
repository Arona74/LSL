/*
 * Exact layer heights in Distant Horizons 3.4 LODs.
 *
 * Adapted from Geostep (verdantlayers) 1.3, MIT License, Copyright (c) 2026 Verdant Layers contributors.
 * The full license text is in dh/DhLayerMesh.java and THIRD_PARTY_NOTICES.md.
 */
package io.arona74.lsl.dh34;

import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.AbstractDhApiRenderDefinition;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource;
import com.seibel.distanthorizons.core.dataObjects.render.textures.BlockRenderRegistry;
import com.seibel.distanthorizons.core.dataObjects.render.textures.BlockRenderSet;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPosMutable;
import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import com.seibel.distanthorizons.core.util.LodUtil;
import com.seibel.distanthorizons.core.util.RenderDataPointAttributeUtil;
import com.seibel.distanthorizons.core.util.RenderDataPointUtil;
import com.seibel.distanthorizons.core.wrapperInterfaces.IWrapperFactory;
import com.seibel.distanthorizons.core.wrapperInterfaces.block.IBlockStateWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IBiomeWrapper;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import io.arona74.lsl.LslConfig;
import io.arona74.lsl.dh.DhEighths;
import io.arona74.lsl.dh.DhLayerMesh;
import io.arona74.lsl.dh.DhLayers;
import io.arona74.lsl.dh.DhStats;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/**
 * {@link DhLayerMesh#refine} for Distant Horizons 3.4: the same caps, in a render source whose
 * per data point attributes (block render set, fluid amount) replaced 3.3's texture palette.
 *
 * <p>3.4 draws blocks that are not full cubes with their own model, at block detail and with the
 * vertex format that carries sub-block offsets (no shader pack, or Blaze3D). A layer DH draws as
 * a model already has its exact height, so it gets no cap: caps only go where DH draws a box
 * (lower detail, shader packs, block models off, LODs saved before 3.4).
 *
 * <p>Only the colour-bit encoding is used here (DhMixinPlugin forces it on 3.4): DH's model code
 * reads render data heights outside the mesh call sites LSL decodes, and those must stay whole
 * blocks.
 */
public final class DhLayerMesh34 {
    private DhLayerMesh34() {}

    private static final int WIDTH = DhLayerMesh.WIDTH;
    private static final int RECORD = RenderDataPointAttributeUtil.RECORD_SIZE_IN_BYTES;

    public static ColumnRenderSource refine(FullDataSourceV2 full, IClientLevelWrapper level,
                                            AbstractDhApiRenderDefinition definition, ColumnRenderSource source) {
        if (source == null || source.isEmpty() || ((DhEighths) source).lsl$eighths()) return source;
        if (!DhLayerMesh.heightSupported(level)) return source;

        boolean modelsDrawn = definition != null
            && BlockRenderRegistry.modelsDrawnAtDetailLevel(source.getDataDetailLevel(), definition);
        Work work = new Work(full, level, source);
        int baseX = DhSectionPos.getMinCornerBlockX(full.getPos());
        int baseZ = DhSectionPos.getMinCornerBlockZ(full.getPos());
        int detail = full.getDataDetailLevel();
        int capCount = 0;
        int slotsBefore = source.maxVerticalSliceCount;

        for (int x = 0; x < WIDTH; x++) {
            for (int z = 0; z < WIDTH; z++) {
                int stride = source.maxVerticalSliceCount;
                int offset = (x * WIDTH + z) * stride;
                long[] nativeData = source.renderDataContainer.elements();

                int nativeCount = 0;
                while (nativeCount < stride) {
                    long value = nativeData[offset + nativeCount];
                    if (!RenderDataPointUtil.doesDataPointExist(value)
                            || RenderDataPointUtil.getYMax(value) <= RenderDataPointUtil.getYMin(value)) break;
                    nativeCount++;
                }

                work.modelColumn = modelsDrawn && source.columnDrawsModels(x, z);
                work.readNatives(x, z, nativeCount);
                collectCaps(work, full, x, z, nativeData, offset, nativeCount);

                if (work.count == 0) {
                    // Same slots: the attributes stay where they are.
                    for (int i = 0; i < nativeCount; i++) {
                        nativeData[offset + i] = DhLayerMesh.scaled(nativeData[offset + i]);
                    }
                    Arrays.fill(nativeData, offset + nativeCount, offset + stride, 0L);
                } else {
                    work.position.setX(baseX + (x << detail));
                    work.position.setZ(baseZ + (z << detail));
                    LongColumn result = mergeCaps(work, full, level, nativeData, offset, nativeCount);

                    if (result.size > stride) {
                        grow(source, result.size);
                        stride = source.maxVerticalSliceCount;
                        offset = (x * WIDTH + z) * stride;
                        nativeData = source.renderDataContainer.elements();
                    }
                    System.arraycopy(result.data, 0, nativeData, offset, result.size);
                    Arrays.fill(nativeData, offset + result.size, offset + stride, 0L);
                    for (int i = 0; i < result.size; i++) {
                        source.setDataPointAttributes(x, z, i, result.sets[i], result.fluids[i], result.waterlogged[i]);
                    }
                    for (int i = result.size; i < stride; i++) {
                        source.setDataPointAttributes(x, z, i, BlockRenderRegistry.FLAT_SET_ID, LodUtil.NO_FLUID_AMOUNT, false);
                    }
                    capCount += work.count;
                    DhStats.CAP_COLUMNS.increment();
                    DhStats.CAPS_MAX_COLUMN.accumulate(work.count);
                }

                int columnIndex = x * WIDTH + z;
                source.voidRenderDataContainer.set(columnIndex, DhLayerMesh.scaled(source.voidRenderDataContainer.getLong(columnIndex)));
            }
        }

        ((DhEighths) source).lsl$base(DhLayerMesh.meshBase(level, source));
        ((DhEighths) source).lsl$eighths(true);
        DhStats.SLOTS_BEFORE.add(slotsBefore);
        DhStats.SLOTS_AFTER.add(source.maxVerticalSliceCount);
        DhStats.SLOTS_MAX.accumulate(source.maxVerticalSliceCount);
        DhStats.CAPS.add(capCount);
        DhLayerMesh.announce(level, capCount);
        return source;
    }

    /** The visible partial layers of one column, top down, into {@code work}. */
    private static void collectCaps(Work work, FullDataSourceV2 full, int x, int z, long[] nativeData, int offset, int nativeCount) {
        work.count = 0;
        LongArrayList column = full.getColumnAtRelPos(x, z);
        if (nativeCount == 0 || column == null) return;
        int visibleIndex = 0;

        for (int i = 0; i < column.size(); i++) {
            long value = column.getLong(i);
            LayerInfo layer = work.info(FullDataPointUtil.getId(value));
            if (layer.eighths == 0) continue;
            // DH draws this one with its own model, at its real height.
            if (work.modelColumn && layer.model) continue;
            int bottom = FullDataPointUtil.getBottomY(value);
            // Vanilla snow on a dry partial layer is drawn with that layer's cap (below); snow on
            // anything else gets a cap of its own.
            if (layer.snow && restsOnDryLayer(work, column, i, bottom)) continue;

            int top = bottom + FullDataPointUtil.getHeight(value);
            // Only the top block of the run (see DhLayerMesh.collectCaps).
            int y = top - 1;
            while (visibleIndex < nativeCount && RenderDataPointUtil.getYMin(nativeData[offset + visibleIndex]) > y) {
                visibleIndex++;
            }
            if (visibleIndex >= nativeCount) return;
            long visible = nativeData[offset + visibleIndex];
            // DH drops snow of 1-3 layers and colours the block under it instead.
            int visibleTop = layer.snow && layer.eighths <= 3 ? y : y + 1;
            if (RenderDataPointUtil.getYMax(visible) < visibleTop) continue;

            // Vanilla snow resting on the layer is drawn as part of its cap.
            LayerInfo snow = null;
            long snowValue = 0L;
            if (!layer.wet && i > 0) {
                long above = column.getLong(i - 1);
                if (FullDataPointUtil.getBottomY(above) == y + 1) {
                    LayerInfo candidate = work.info(FullDataPointUtil.getId(above));
                    if (candidate.snow && !(work.modelColumn && candidate.model)) {
                        snow = candidate;
                        snowValue = above;
                    }
                }
            }
            // DH's own look for this block (colour, render set, material), as in 3.3. A set drawn
            // as a model would turn the cap into that model: the layer's full block stands in.
            short set = work.nativeSets[visibleIndex];
            if (work.modelColumn && work.isModelSet(set)) set = layer.set;
            work.append(y, value, layer, snowValue, snow, RenderDataPointUtil.getColor(visible), set,
                RenderDataPointUtil.getBlockMaterialId(visible));
        }
    }

    private static boolean restsOnDryLayer(Work work, LongArrayList column, int i, int bottom) {
        if (i + 1 >= column.size()) return false;
        long below = column.getLong(i + 1);
        if (FullDataPointUtil.getBottomY(below) + FullDataPointUtil.getHeight(below) != bottom) return false;
        LayerInfo layer = work.info(FullDataPointUtil.getId(below));
        return layer.eighths > 0 && !layer.snow && !layer.wet && !(work.modelColumn && layer.model);
    }

    /** DH's column with each cap's block cut out and the caps inserted, sorted top down. */
    private static LongColumn mergeCaps(Work work, FullDataSourceV2 full, IClientLevelWrapper level,
                                        long[] nativeData, int offset, int nativeCount) {
        LongColumn remaining = work.remaining;
        LongColumn caps = work.caps;
        LongColumn result = work.result;
        remaining.size = 0;
        caps.size = 0;
        result.size = 0;

        int firstCut = 0;
        for (int i = 0; i < nativeCount; i++) {
            long value = nativeData[offset + i];
            short set = work.nativeSets[i];
            int fluid = work.nativeFluids[i];
            boolean wet = work.nativeWaterlogged[i];
            int bottom = RenderDataPointUtil.getYMin(value) * 8;
            int cursor = RenderDataPointUtil.getYMax(value) * 8;
            while (firstCut < work.count && work.bottoms[firstCut] * 8 >= cursor) firstCut++;
            for (int cut = firstCut; cut < work.count; cut++) {
                int cutBottom = work.bottoms[cut] * 8;
                int cutTop = cutBottom + (work.snows[cut] == null ? 8 : 16);
                if (cutTop <= bottom) break;
                if (cutBottom < cursor) {
                    remaining.add(value, set, fluid, wet, Math.max(bottom, cutTop), cursor);
                    cursor = Math.max(bottom, Math.min(cursor, cutBottom));
                }
            }
            remaining.add(value, set, fluid, wet, bottom, cursor);
        }

        for (int i = 0; i < work.count; i++) {
            LayerInfo layer = work.layers[i];
            long value = work.values[i];
            int y = work.bottoms[i];
            int bottom = y * 8;
            int top = bottom + layer.eighths;
            int sky = FullDataPointUtil.getSkyLight(value);
            int light = FullDataPointUtil.getBlockLight(value);
            work.position.setY(y + level.getMinHeight());
            boolean nativeLook = work.colors[i] != 0;
            int color = nativeLook ? work.colors[i] | 0xFF000000
                : level.getBlockColor(work.position, layer.biome, full, layer.appearance) | 0xFF000000;
            short set = nativeLook ? work.sets[i] : layer.set;
            byte material = nativeLook ? work.materials[i] : layer.material;
            work.capSets[i] = set;

            if (layer.wet) {
                work.water();
                int waterColor = work.waterColors.computeIfAbsent(layer.biome,
                    biome -> level.getBlockColor(work.position, biome, full, work.water));
                caps.add(DhLayerMesh.point(top, bottom + 8, waterColor, sky, light, EDhApiBlockMaterial.WATER.index),
                    work.waterSet, LodUtil.MAX_FLUID_AMOUNT, false, top, bottom + 8);
            }

            LayerInfo snow = work.snows[i];
            if (snow != null) {
                work.position.setY(y + 1 + level.getMinHeight());
                int snowColor = work.snowColors.computeIfAbsent(snow.biome,
                    biome -> level.getBlockColor(work.position, biome, full, snow.appearance) | 0xFF000000);
                long snowValue = work.snowValues[i];
                int snowTop = top + snow.eighths;
                caps.add(DhLayerMesh.point(top, snowTop, snowColor, FullDataPointUtil.getSkyLight(snowValue),
                    FullDataPointUtil.getBlockLight(snowValue), EDhApiBlockMaterial.SNOW.index),
                    snow.set, LodUtil.NO_FLUID_AMOUNT, false, top, snowTop);
            }

            long cap = DhLayerMesh.point(bottom, top, color, sky, light, material);
            work.capPoints[i] = cap;
            caps.add(cap, set, LodUtil.NO_FLUID_AMOUNT, false, bottom, top);
        }

        LongColumn natives = LslConfig.dhLayerSides ? paintSides(work, remaining) : remaining;
        int a = 0, b = 0;
        while (a < natives.size || b < caps.size) {
            boolean takeNative = b == caps.size
                || a < natives.size && DhLayerMesh.yMax8(natives.data[a]) >= DhLayerMesh.yMax8(caps.data[b]);
            LongColumn input = takeNative ? natives : caps;
            int index = takeNative ? a++ : b++;
            long value = input.data[index];
            result.add(value, input.sets[index], input.fluids[index], input.waterlogged[index],
                DhLayerMesh.yMin8(value), DhLayerMesh.yMax8(value));
        }
        return result;
    }

    /** dh_layer_sides, as in DhLayerMesh.paintSides. */
    private static LongColumn paintSides(Work work, LongColumn remaining) {
        LongColumn out = work.sides;
        out.size = 0;
        for (int r = 0; r < remaining.size; r++) {
            long value = remaining.data[r];
            int min = DhLayerMesh.yMin8(value);
            int max = DhLayerMesh.yMax8(value);
            int cap = RenderDataPointUtil.getAlpha(value) == 255 ? capOn(work, max) : -1;
            // A block DH draws as a model (a slab under the layer) stays whole: models are per block.
            if (cap >= 0 && work.modelColumn && work.isModelSet(remaining.sets[r])) cap = -1;
            if (cap < 0) {
                out.add(value, remaining.sets[r], remaining.fluids[r], remaining.waterlogged[r], min, max);
                continue;
            }
            LayerInfo layer = work.layers[cap];
            int sideBottom = Math.max(min, max - (8 - layer.eighths));
            out.add(work.capPoints[cap], work.capSets[cap], LodUtil.NO_FLUID_AMOUNT, false, sideBottom, max);
            out.add(value, remaining.sets[r], remaining.fluids[r], remaining.waterlogged[r], min, sideBottom);
        }
        return out;
    }

    private static int capOn(Work work, int y) {
        for (int i = 0; i < work.count; i++) {
            if (!work.layers[i].wet && work.bottoms[i] * 8 == y) return i;
        }
        return -1;
    }

    /** More vertical slots per column: caps add segments. Render data and attributes move together. */
    private static void grow(ColumnRenderSource source, int required) {
        int old = source.maxVerticalSliceCount;
        int next = Math.max(required, old + Math.max(1, old / 2));
        source.renderDataContainer.size(WIDTH * WIDTH * next);
        ByteArrayList attributes = ((DhAttributes34) source).lsl$attributes();
        attributes.size(WIDTH * WIDTH * next * RECORD);
        long[] data = source.renderDataContainer.elements();
        byte[] records = attributes.elements();
        for (int column = WIDTH * WIDTH - 1; column >= 0; column--) {
            System.arraycopy(data, column * old, data, column * next, old);
            Arrays.fill(data, column * next + old, (column + 1) * next, 0L);
            System.arraycopy(records, column * old * RECORD, records, column * next * RECORD, old * RECORD);
            Arrays.fill(records, (column * next + old) * RECORD, (column + 1) * next * RECORD, (byte) 0);
        }
        source.maxVerticalSliceCount = next;
    }

    // ========== Working state ==========

    private static final class LayerInfo {
        static final LayerInfo NONE = new LayerInfo();
        int eighths;
        boolean wet;
        boolean snow;
        /** DH 3.4 would draw this block with its model (where models are drawn at all). */
        boolean model;
        byte material;
        short set;
        IBlockStateWrapper appearance;
        IBiomeWrapper biome;
    }

    private static final class LongColumn {
        long[] data = new long[16];
        short[] sets = new short[16];
        int[] fluids = new int[16];
        boolean[] waterlogged = new boolean[16];
        int size;

        void add(long value, short set, int fluid, boolean wet, int min, int max) {
            if (max <= min) return;
            if (size == data.length) {
                int length = size * 2;
                data = Arrays.copyOf(data, length);
                sets = Arrays.copyOf(sets, length);
                fluids = Arrays.copyOf(fluids, length);
                waterlogged = Arrays.copyOf(waterlogged, length);
            }
            data[size] = DhLayerMesh.withBounds(value, min, max);
            sets[size] = set;
            fluids[size] = fluid;
            waterlogged[size] = wet;
            size++;
        }
    }

    private static final class Work {
        final FullDataSourceV2 full;
        final IClientLevelWrapper level;
        final ColumnRenderSource source;
        final LayerInfo[] infos;
        final DhBlockPosMutable position = new DhBlockPosMutable();
        final LongColumn remaining = new LongColumn();
        final LongColumn caps = new LongColumn();
        final LongColumn result = new LongColumn();
        final LongColumn sides = new LongColumn();
        /** Whether DH draws block models in the column being refined. */
        boolean modelColumn;
        /** Whether a render set has model quads, per set id (the registry lookup is synchronized). */
        final Int2BooleanOpenHashMap modelSets = new Int2BooleanOpenHashMap();
        /** The column's native data point attributes, by slot. */
        short[] nativeSets = new short[16];
        int[] nativeFluids = new int[16];
        boolean[] nativeWaterlogged = new boolean[16];
        int[] bottoms = new int[16];
        long[] values = new long[16];
        long[] capPoints = new long[16];
        short[] capSets = new short[16];
        /** DH's own render set and material for each cap's block (collectCaps). */
        short[] sets = new short[16];
        byte[] materials = new byte[16];
        long[] snowValues = new long[16];
        LayerInfo[] layers = new LayerInfo[16];
        LayerInfo[] snows = new LayerInfo[16];
        int[] colors = new int[16];
        final java.util.Map<IBiomeWrapper, Integer> waterColors = new java.util.HashMap<>();
        final java.util.Map<IBiomeWrapper, Integer> snowColors = new java.util.HashMap<>();
        IBlockStateWrapper water;
        short waterSet;
        int count;

        Work(FullDataSourceV2 full, IClientLevelWrapper level, ColumnRenderSource source) {
            this.full = full;
            this.level = level;
            this.source = source;
            this.infos = new LayerInfo[full.mapping.size()];
        }

        void readNatives(int x, int z, int nativeCount) {
            if (nativeSets.length < nativeCount) {
                nativeSets = new short[nativeCount];
                nativeFluids = new int[nativeCount];
                nativeWaterlogged = new boolean[nativeCount];
            }
            for (int i = 0; i < nativeCount; i++) {
                nativeSets[i] = (short) source.getPaletteSetId(source.getDataPointPaletteIndex(x, z, i));
                nativeFluids[i] = source.getDataPointFluidAmount(x, z, i);
                nativeWaterlogged[i] = source.isDataPointWaterlogged(x, z, i);
            }
        }

        boolean isModelSet(short set) {
            int id = set & 0xFFFF;
            if (modelSets.containsKey(id)) return modelSets.get(id);
            BlockRenderSet renderSet = BlockRenderRegistry.INSTANCE.getRenderSet(id);
            boolean model = renderSet != null && renderSet.modelQuads.length != 0;
            modelSets.put(id, model);
            return model;
        }

        /** What a mapping id is: a partial layer, vanilla snow, or neither. */
        LayerInfo info(int id) {
            if (id < 0 || id >= infos.length) return LayerInfo.NONE;
            LayerInfo cached = infos[id];
            if (cached != null) return cached;

            IBlockStateWrapper wrapped = full.mapping.getBlockStateWrapper(id);
            if (!(wrapped.getWrappedMcObject() instanceof BlockState state)) return infos[id] = LayerInfo.NONE;
            boolean snow = state.getBlock() == Blocks.SNOW;
            int eighths = snow ? state.getValue(SnowLayerBlock.LAYERS) : DhLayers.partialEighths(state);
            if (eighths == 0 || eighths >= 8) return infos[id] = LayerInfo.NONE;

            LayerInfo info = new LayerInfo();
            info.snow = snow;
            info.eighths = eighths;
            info.biome = full.mapping.getBiomeWrapper(id);
            info.wet = !snow && DhLayers.isWaterlogged(state);
            info.model = BlockRenderRegistry.usesModel(wrapped);
            BlockState appearance = snow ? state.setValue(SnowLayerBlock.LAYERS, 8) : DhLayers.appearanceOf(state);
            info.appearance = (IBlockStateWrapper) DhApi.Delayed.wrapperFactory.getBlockStateWrapper(new Object[]{appearance}, level);
            info.material = snow ? EDhApiBlockMaterial.SNOW.index : info.appearance.getMaterialId();
            info.set = source.hasSetIds()
                ? BlockRenderRegistry.INSTANCE.getOrRegisterBlockStateSetId(info.appearance, level)
                : BlockRenderRegistry.FLAT_SET_ID;
            return infos[id] = info;
        }

        void append(int bottom, long value, LayerInfo layer, long snowValue, LayerInfo snow, int nativeColor,
                    short nativeSet, byte nativeMaterial) {
            if (count == bottoms.length) {
                int size = count * 2;
                colors = Arrays.copyOf(colors, size);
                bottoms = Arrays.copyOf(bottoms, size);
                values = Arrays.copyOf(values, size);
                capPoints = Arrays.copyOf(capPoints, size);
                capSets = Arrays.copyOf(capSets, size);
                sets = Arrays.copyOf(sets, size);
                materials = Arrays.copyOf(materials, size);
                snowValues = Arrays.copyOf(snowValues, size);
                layers = Arrays.copyOf(layers, size);
                snows = Arrays.copyOf(snows, size);
            }
            bottoms[count] = bottom;
            values[count] = value;
            layers[count] = layer;
            snowValues[count] = snowValue;
            snows[count] = snow;
            colors[count] = nativeColor;
            sets[count] = nativeSet;
            materials[count] = nativeMaterial;
            count++;
        }

        void water() {
            if (water != null) return;
            water = ((IWrapperFactory) DhApi.Delayed.wrapperFactory).getWaterBlockStateWrapper(level);
            waterSet = source.hasSetIds()
                ? BlockRenderRegistry.INSTANCE.getOrRegisterBlockStateSetId(water, level)
                : BlockRenderRegistry.FLAT_SET_ID;
        }
    }
}
