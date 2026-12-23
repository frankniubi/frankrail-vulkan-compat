package ai.frankrail.vulkancompat.mixin.jcm;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lx862.jcm.mapping.LoaderImplClient;
import com.lx862.mtrscripting.core.util.GraphicsTexture;
import org.lwjgl.system.MemoryUtil;
import org.mtr.mapping.holder.NativeImageBackedTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;

/**
 * Eliminates JCM 2.2.3's only 2 direct OpenGL calls ({@code GL33.glGetInteger} + {@code GL33.glTexParameteriv}
 * for {@code GL_TEXTURE_SWIZZLE_RGBA}) by performing an exact CPU R<->B channel swap during {@code copyBuffer}.
 */
@Mixin(value = GraphicsTexture.class, remap = false)
public abstract class JcmGraphicsTextureMixin {

	@WrapOperation(
			method = "lambda$new$0",
			at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33;glGetInteger(I)I")
	)
	private int frankrail$skipGlGetTexBinding(int pname, Operation<Integer> original) {
		return 0;
	}

	@WrapOperation(
			method = "lambda$new$0",
			at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33;glTexParameteriv(II[I)V")
	)
	private void frankrail$skipGlSwizzle(int target, int pname, int[] params, Operation<Void> original) {
	}

	@WrapOperation(
			method = "lambda$new$0",
			at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;_bindTexture(I)V")
	)
	private void frankrail$skipRestoreBindZero(int texture, Operation<Void> original) {
	}

	@Inject(method = "copyBuffer", at = @At("HEAD"), cancellable = true)
	private static void frankrail$copyBufferWithCpuSwizzle(
			BufferedImage srcImage, NativeImageBackedTexture dstTexture,
			int dstX, int dstY, int srcX, int srcY,
			int copyW, int copyH, int dstW, int dstH, int srcW, int srcH,
			CallbackInfo ci
	) {
		final int[] srcPixels = ((DataBufferInt) srcImage.getRaster().getDataBuffer()).getData();
		final long ptr = LoaderImplClient.getNativeImagePointer(dstTexture.getImage());
		final IntBuffer dstBuf = MemoryUtil.memByteBuffer(ptr, dstW * dstH * 4).asIntBuffer();

		int srcRow = srcY * srcW + srcX;
		int dstRow = dstY * dstW + dstX;
		for (int y = 0; y < copyH; y++) {
			for (int x = 0; x < copyW; x++) {
				final int argb = srcPixels[srcRow + x];
				final int abgr = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >>> 16) & 0xFF);
				dstBuf.put(dstRow + x, abgr);
			}
			srcRow += srcW;
			dstRow += dstW;
		}
		ci.cancel();
	}
}
