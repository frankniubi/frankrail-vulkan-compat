package ai.frankrail.vulkancompat.mtr;

import org.mtr.mapping.render.object.VertexArray;
import org.mtr.mapping.render.vertex.VertexAttributeState;

/**
 * Duck interface mixed onto package-private {@code org.mtr.mapping.render.batch.BatchManager$RenderCall}.
 */
public interface RenderCallAccess {

	VertexArray frankrail$getVertexArray();

	VertexAttributeState frankrail$getVertexAttributeState();
}
