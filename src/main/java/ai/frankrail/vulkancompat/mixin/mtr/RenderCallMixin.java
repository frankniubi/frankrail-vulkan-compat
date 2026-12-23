package ai.frankrail.vulkancompat.mixin.mtr;

import ai.frankrail.vulkancompat.mtr.RenderCallAccess;
import org.mtr.mapping.render.object.VertexArray;
import org.mtr.mapping.render.vertex.VertexAttributeState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(targets = "org.mtr.mapping.render.batch.BatchManager$RenderCall", remap = false)
public abstract class RenderCallMixin implements RenderCallAccess {

	@Shadow
	@Final
	public VertexArray vertexArray;

	@Shadow
	@Final
	public VertexAttributeState vertexAttributeState;

	@Override
	public VertexArray frankrail$getVertexArray() {
		return vertexArray;
	}

	@Override
	public VertexAttributeState frankrail$getVertexAttributeState() {
		return vertexAttributeState;
	}
}
