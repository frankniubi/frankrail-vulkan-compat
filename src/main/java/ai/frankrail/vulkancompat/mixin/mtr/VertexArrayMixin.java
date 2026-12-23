package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.VulkanVertexArrayAccess;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.mtr.mapping.render.batch.MaterialProperties;
import org.mtr.mapping.render.model.Mesh;
import org.mtr.mapping.render.object.IndexBuffer;
import org.mtr.mapping.render.object.VertexArray;
import org.mtr.mapping.render.object.VertexBuffer;
import org.mtr.mapping.render.vertex.VertexAttributeMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.annotation.Nullable;

/**
 * Strips GL33 VAO creation/binding/drawing from MTR {@link VertexArray} and retains a reference
 * to {@code mesh.vertexBuffer} so {@link ai.frankrail.vulkancompat.mtr.MtrVulkanBackend} can bind
 * both the Vulkan VBO and IBO natively. Handles shared-buffer clones without double-freeing.
 */
@Mixin(value = VertexArray.class, remap = false)
public abstract class VertexArrayMixin implements VulkanVertexArrayAccess {

	@Shadow
	@Final
	public IndexBuffer indexBuffer;

	@Unique
	@Nullable
	private VertexBuffer frankrail$meshVertexBuffer;

	@Unique
	private boolean frankrail$ownsBuffers;

	@WrapOperation(
			method = "<init>(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33;glGenVertexArrays()I")
	)
	private int frankrail$skipGenVao(Operation<Integer> original) {
		return 0;
	}

	@WrapOperation(
			method = "<init>(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/GL33;glBindVertexArray(I)V")
	)
	private void frankrail$skipBindVao(int vao, Operation<Void> original) {
	}

	@WrapOperation(
			method = "<init>(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At(value = "INVOKE", target = "Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;setupAttributesToVao(Lorg/mtr/mapping/render/object/VertexBuffer;)V")
	)
	private void frankrail$skipSetupVao(VertexAttributeMapping mapping, VertexBuffer vb, Operation<Void> original) {
	}

	@WrapOperation(
			method = "<init>(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At(value = "INVOKE", target = "Lorg/mtr/mapping/render/object/IndexBuffer;bind(I)V")
	)
	private void frankrail$skipBindIbo(IndexBuffer ib, int target, Operation<Void> original) {
	}

	@WrapOperation(
			method = "<init>(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At(value = "INVOKE", target = "Lorg/mtr/mapping/render/object/VertexArray;unbind()V")
	)
	private void frankrail$skipUnbindInCtor(Operation<Void> original) {
	}

	@Inject(
			method = "<init>(Lorg/mtr/mapping/render/model/Mesh;Lorg/mtr/mapping/render/vertex/VertexAttributeMapping;)V",
			at = @At("RETURN")
	)
	private void frankrail$captureMeshVb(Mesh mesh, VertexAttributeMapping mapping, CallbackInfo ci) {
		this.frankrail$meshVertexBuffer = mesh.vertexBuffer;
		this.frankrail$ownsBuffers = true;
	}

	@Inject(
			method = "<init>(Lorg/mtr/mapping/render/object/VertexArray;Lorg/mtr/mapping/render/batch/MaterialProperties;)V",
			at = @At("RETURN")
	)
	private void frankrail$copySharedVb(VertexArray other, MaterialProperties materialProperties, CallbackInfo ci) {
		this.frankrail$meshVertexBuffer = ((VulkanVertexArrayAccess) (Object) other).frankrail$getMeshVertexBuffer();
		this.frankrail$ownsBuffers = false;
	}

	@Inject(method = "bind", at = @At("HEAD"), cancellable = true)
	private void frankrail$skipBind(CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "unbind", at = @At("HEAD"), cancellable = true)
	private static void frankrail$skipUnbind(CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "draw", at = @At("HEAD"), cancellable = true)
	private void frankrail$skipDraw(CallbackInfo ci) {
		ci.cancel();
	}

	@Inject(method = "close", at = @At("HEAD"), cancellable = true)
	private void frankrail$vkClose(CallbackInfo ci) {
		if (frankrail$ownsBuffers) {
			if (frankrail$meshVertexBuffer != null) {
				frankrail$meshVertexBuffer.close();
				frankrail$meshVertexBuffer = null;
			}
			if (indexBuffer != null) {
				indexBuffer.close();
			}
		}
		ci.cancel();
	}

	@Override
	@Nullable
	public VertexBuffer frankrail$getMeshVertexBuffer() {
		return frankrail$meshVertexBuffer;
	}
}
