package ai.frankrail.vulkancompat.mixin.slideshow;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.vulkanmod.gl.GlTexture;
import org.lwjgl.opengl.GLCapabilities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.teacon.slides.texture.AnimatedTextureProvider;

import java.nio.ByteBuffer;

/**
 * Redirects Slideshow Pro's {@code GL.getCapabilities()} and {@code GL11C} animated texture calls
 * to VulkanMod's {@link GlTexture}.
 */
@Mixin(value = AnimatedTextureProvider.class, remap = false)
public abstract class AnimatedTextureProviderMixin {

	@Shadow
	private static float sMaxAnisotropic;

	@Inject(method = "<init>([B)V", at = @At("HEAD"))
	private void frankrail$disableAnisoProbe(byte[] data, CallbackInfo ci) {
		if (sMaxAnisotropic < 0.0f) {
			sMaxAnisotropic = 0.0f;
		}
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL;getCapabilities()Lorg/lwjgl/opengl/GLCapabilities;"))
	private GLCapabilities frankrail$skipCaps(Operation<GLCapabilities> original) {
		return null;
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glGetFloat(I)F"))
	private float frankrail$skipGetFloat(int pname, Operation<Float> original) {
		return 1.0f;
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glGenTextures()I"))
	private int frankrail$genTextures(Operation<Integer> original) {
		return GlTexture.genTextureId();
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glTexParameteri(III)V"))
	private void frankrail$texParamI(int target, int pname, int param, Operation<Void> original) {
		GlTexture.texParameteri(target, pname, param);
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glTexParameterf(IIF)V"))
	private void frankrail$texParamF(int target, int pname, float param, Operation<Void> original) {
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glPixelStorei(II)V"))
	private void frankrail$pixelStoreInit(int pname, int param, Operation<Void> original) {
	}

	@WrapOperation(method = "<init>([B)V", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glTexImage2D(IIIIIIIILjava/nio/ByteBuffer;)V"))
	private void frankrail$texImage2D(int target, int level, int internalformat, int width, int height, int border, int format, int type, ByteBuffer pixels, Operation<Void> original) {
		GlTexture.texImage2D(target, level, internalformat, width, height, border, format, type, pixels);
	}

	@WrapOperation(method = "updateAndGet", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glPixelStorei(II)V"))
	private void frankrail$pixelStoreUpdate(int pname, int param, Operation<Void> original) {
	}

	@WrapOperation(method = "updateAndGet", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL11C;glTexSubImage2D(IIIIIIIILjava/nio/ByteBuffer;)V"))
	private void frankrail$texSubImage2D(int target, int level, int xoffset, int yoffset, int width, int height, int format, int type, ByteBuffer pixels, Operation<Void> original) {
		GlTexture.texSubImage2D(target, level, xoffset, yoffset, width, height, format, type, pixels);
	}
}
