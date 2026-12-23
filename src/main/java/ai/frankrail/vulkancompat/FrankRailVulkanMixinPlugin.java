package ai.frankrail.vulkancompat;

import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Auto-activates FrankRail Vulkan compatibility mixins ONLY when VulkanMod is loaded.
 * On OpenGL / Sodium profiles this plugin disables every mixin for 100% zero-touch behavior.
 */
public final class FrankRailVulkanMixinPlugin implements IMixinConfigPlugin {

	private static final Logger LOGGER = LoggerFactory.getLogger("frankrail-vulkan-compat");

	private boolean vulkanLoaded;
	private boolean mtrLoaded;
	private boolean jcmLoaded;
	private boolean slideshowLoaded;
	private boolean voxelmapLoaded;

	@Override
	public void onLoad(String mixinPackage) {
		final FabricLoader loader = FabricLoader.getInstance();
		this.vulkanLoaded = loader.isModLoaded("vulkanmod");
		if (this.vulkanLoaded && System.getProperty("org.lwjgl.system.stackSize") == null) {
			// Modern RTX 50-series / 2026 Vulkan drivers expose 250+ VkExtensionProperties (>64 KB default LWJGL stack).
			System.setProperty("org.lwjgl.system.stackSize", "1024");
		}
		this.mtrLoaded = loader.isModLoaded("mtr");
		this.jcmLoaded = loader.isModLoaded("jsblock");
		this.slideshowLoaded = loader.isModLoaded("slideshow");
		this.voxelmapLoaded = loader.isModLoaded("voxelmap");
		LOGGER.info("[frankrail-vulkan-compat] MixinPlugin loaded: vulkanmod={} mtr={} jcm={} slideshow={} voxelmap={}",
				vulkanLoaded, mtrLoaded, jcmLoaded, slideshowLoaded, voxelmapLoaded);
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (!vulkanLoaded) {
			return false;
		}
		if (mixinClassName.contains(".mixin.mtr.")) {
			return mtrLoaded;
		}
		if (mixinClassName.contains(".mixin.jcm.")) {
			return jcmLoaded;
		}
		if (mixinClassName.contains(".mixin.slideshow.")) {
			return slideshowLoaded;
		}
		if (mixinClassName.contains(".mixin.voxelmap.")) {
			return voxelmapLoaded;
		}
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
