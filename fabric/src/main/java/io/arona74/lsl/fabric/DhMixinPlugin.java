package io.arona74.lsl.fabric;

import io.arona74.lsl.LslConfig;
import io.arona74.lsl.dh.DhExactFlags;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Gates the Distant Horizons mixins (exact layer heights, see DhLayerMesh).
 *
 * <p>They reach into DH internals that change between releases, so they apply only to DH versions
 * whose internals were checked against them, and only when dh_exact_layers is on. Anything else
 * leaves DH untouched and the public-API rounding in DistantHorizonsCompat takes over.
 *
 * <p>This runs while mixins load, before Minecraft's blocks exist: it reads LslConfig (Gson only)
 * and inspects class bytes, nothing that would load a game class.
 */
public final class DhMixinPlugin implements IMixinConfigPlugin {

    private boolean enabled;

    /**
     * Two configs use this plugin, each with its own instance: lsl.dh.mixins.json (DH 3.3.x,
     * package mixin.dh) and lsl.dh34.mixins.json (DH 3.4, package mixin.dh34, only in the
     * Minecraft modules that compile it). At most one matches the installed DH.
     */
    @Override
    public void onLoad(String mixinPackage) {
        io.arona74.lsl.fabric.LslFabricConfig.load();
        boolean dh34Config = mixinPackage.endsWith(".dh34");
        String version = dhVersion();
        boolean versionMatches = version != null
            && (dh34Config ? DhExactFlags.supportedDh34Version(version) : DhExactFlags.supportedDhVersion(version));
        boolean dhLoaded = FabricLoader.getInstance().isModLoaded("distanthorizons");
        enabled = dhLoaded && !GenDh.present() && LslConfig.dhExactLayers && versionMatches;
        if (!dh34Config && dhLoaded && LslConfig.dhExactLayers && version != null
                && !DhExactFlags.supportedDhVersion(version) && !DhExactFlags.supportedDh34Version(version)) {
            LOGGER.info("[LSL/DH] Distant Horizons {} has no exact layer height support in LSL: layers are rounded", version);
        }
        if (!enabled) return;
        LOGGER.info("[LSL/DH] exact layer height mixins for Distant Horizons {}", version);
        DhExactFlags.active = true;
        DhExactFlags.dh34 = dh34Config;
        // 3.4's block models read render data heights outside the mesh call sites LSL decodes, so
        // only the colour-bit encoding (heights left whole in DH's fields) is supported there.
        DhExactFlags.colorBits = LslConfig.dhExactLayersColorBits || dh34Config;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!enabled) return false;
        // The height decoding only exists for the colour-bit encoding.
        if (mixinClassName.endsWith("DecodeMixin") && !DhExactFlags.colorBits) return false;
        try {
            // Optional targets (Iris) are skipped when their mod is absent.
            return MixinService.getService().getBytecodeProvider().getClassNode(targetClassName) != null;
        } catch (Exception e) {
            return false;
        }
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("lsl");
    private static final String MOD_INFO = "com/seibel/distanthorizons/coreapi/ModInfo.class";

    /**
     * DH's coreapi.ModInfo.VERSION, read from the class bytes, or null. Taken from DH's own mod
     * jar first: DH's developer API jar (DistantHorizonsApi-*.jar, not meant to be installed)
     * carries its own ModInfo with a different version, and the classpath may find that one.
     */
    private static String dhVersion() {
        String own = FabricLoader.getInstance().getModContainer("distanthorizons")
            .flatMap(container -> container.findPath(MOD_INFO))
            .map(DhMixinPlugin::readVersion)
            .orElse(null);
        if (own != null) return own;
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

    static String readVersion(Path classFile) {
        try (InputStream in = Files.newInputStream(classFile)) {
            ClassNode info = new ClassNode();
            new ClassReader(in).accept(info, ClassReader.SKIP_CODE);
            for (FieldNode field : info.fields) {
                if (field.name.equals("VERSION") && field.value instanceof String version) return version;
            }
        } catch (IOException | RuntimeException ignored) {
            // Unreadable: fall back to the classpath lookup.
        }
        return null;
    }

    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
