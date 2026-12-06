package io.arona74.lsl.mixin.dh34;

import io.arona74.lsl.dh.DhEighths;
import io.arona74.lsl.dh34.DhAttributes34;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Remembers on a section's render data whether DhLayerMesh34 rewrote it in eighths, and hands it
 * DH 3.4's private attribute records (set palette index, fluid amount per data point).
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource", remap = false)
public abstract class RenderSourceMixin34 implements DhEighths, DhAttributes34 {
    @Shadow(remap = false)
    @Final
    private ByteArrayList attributeContainer;

    @Unique
    private boolean lsl$eighths;
    @Unique
    private int lsl$base;

    @Override
    public ByteArrayList lsl$attributes() {
        return attributeContainer;
    }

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
}
