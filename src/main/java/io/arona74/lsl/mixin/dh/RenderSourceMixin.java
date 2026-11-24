package io.arona74.lsl.mixin.dh;

import io.arona74.lsl.dh.DhEighths;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

/** Remembers on a section's render data whether DhLayerMesh rewrote it in eighths. */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.ColumnRenderSource", remap = false)
public abstract class RenderSourceMixin implements DhEighths {
    @Unique
    private boolean lsl$eighths;

    @Override
    public boolean lsl$eighths() {
        return lsl$eighths;
    }

    @Override
    public void lsl$eighths(boolean eighths) {
        this.lsl$eighths = eighths;
    }

    @Unique
    private int lsl$base;

    @Override
    public int lsl$base() {
        return lsl$base;
    }

    @Override
    public void lsl$base(int base) {
        this.lsl$base = base;
    }
}
