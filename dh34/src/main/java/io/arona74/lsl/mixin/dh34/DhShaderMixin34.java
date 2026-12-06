package io.arona74.lsl.mixin.dh34;

import io.arona74.lsl.dh.DhLayerMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * DH 3.4's OpenGL terrain vertex shader. With the sub-block vertex format the eighths ride in
 * DH's own offsets and nothing is needed; the plain format (used while a shader pack is on, should
 * DH's own shader ever draw it) carries packed heights (LodVertexMixin34), decoded here. Blaze3D
 * always uses the sub-block format.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.common.render.openGl.glObject.shader.GlShader", remap = false)
public abstract class DhShaderMixin34 {
    private static final String PATH = "assets/distanthorizons/shaders/terrain/gl/vert.vert";
    private static final String ANCHOR = "vec3 position = vec3(vPosition.xyz);";

    @Inject(method = "loadFile", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private static void lsl$decodeY(String path, boolean absolute, CallbackInfoReturnable<String> cir) {
        String source = cir.getReturnValue();
        if (absolute || source == null || !path.equals(PATH) || source.contains("lslPlainY")) return;
        if (!source.contains(ANCHOR)) {
            io.arona74.lsl.Lsl.LOGGER.warn("[LSL/DH] unknown DH terrain shader layout: plain-format heights left undecoded");
            return;
        }
        cir.setReturnValue(source.replace(ANCHOR, ANCHOR
            + "\n    /* lslPlainY */ if (!uHasOffsetData) position.y = " + DhLayerMesh.decodeY("vPosition", "vPosition.a") + ";"));
    }
}
