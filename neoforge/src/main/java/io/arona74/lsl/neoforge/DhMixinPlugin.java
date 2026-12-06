package io.arona74.lsl.neoforge;

import io.arona74.lsl.LslConfig;
import io.arona74.lsl.dh.DhExactFlags;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.util.List;
import java.util.Set;

/**
 * Gates the Distant Horizons mixins (exact layer heights, see DhLayerMesh); the NeoForge twin of
 * the Fabric plugin. They apply only to DH versions whose internals were checked against them, and
 * only when dh_exact_layers is on; anything else leaves DH to the public-API rounding.
 *
 * <p>Runs while mixins load, before Minecraft's blocks exist: reads LslConfig (Gson only) and
 * inspects class bytes, nothing that would load a game class.
 */
public final class DhMixinPlugin implements IMixinConfigPlugin {

    private boolean enabled;

    /**
     * Two configs use this plugin, each with its own instance: lsl.dh.mixins.json (DH 3.3.x,
     * package mixin.dh) and lsl.dh34.mixins.json (DH 3.4, package mixin.dh34). At most one
     * matches the installed DH.
     */
    @Override
    public void onLoad(String mixinPackage) {
        LslNeoForgeConfig.load();
        boolean dh34Config = mixinPackage.endsWith(".dh34");
        String version = dhVersion();
        boolean versionMatches = version != null
            && (dh34Config ? DhExactFlags.supportedDh34Version(version) : DhExactFlags.supportedDhVersion(version));
        enabled = LslNeoForgeConfig.isLoaded("distanthorizons") && !GenDh.present()
            && LslConfig.dhExactLayers && versionMatches;
        if (!enabled) return;
        DhExactFlags.active = true;
        DhExactFlags.dh34 = dh34Config;
        // DH 3.4 supports only the colour-bit encoding (see the Fabric plugin).
        DhExactFlags.colorBits = LslConfig.dhExactLayersColorBits || dh34Config;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!enabled) return false;
        if (mixinClassName.endsWith("DecodeMixin") && !DhExactFlags.colorBits) return false;
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(targetClassName) != null;
        } catch (Exception e) {
            return false;
        }
    }

    /** DH's coreapi.ModInfo.VERSION, read from the class bytes, or null. */
    private static String dhVersion() {
        try {
            ClassNode info = MixinService.getService().getBytecodeProvider()
                .getClassNode("com.seibel.distanthorizons.coreapi.ModInfo");
            for (FieldNode field : info.fields) {
                if (field.name.equals("VERSION") && field.value instanceof String version) {
                    return version;
                }
            }
        } catch (Exception ignored) {
            // No DH, or a layout we do not know: leave DH alone.
        }
        return null;
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
