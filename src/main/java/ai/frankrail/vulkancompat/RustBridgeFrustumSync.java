package ai.frankrail.vulkancompat;

import net.minecraft.client.render.Frustum;
import net.minecraft.util.math.Vec3d;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Optional zero-hard-dependency bridge syncing VulkanMod's live {@link Frustum} and camera coordinates
 * into {@code ai.frankrail.rustbridge.ClientRenderFrustum} when {@code frankrail-rust-bridge} is installed.
 */
public final class RustBridgeFrustumSync {

	private static final Logger LOGGER = LoggerFactory.getLogger("frankrail-vulkan-compat");

	private static final MethodHandle SET_ACTIVE_FRUSTUM;
	private static final MethodHandle SET_CAMERA_POS;
	private static final boolean AVAILABLE;

	static {
		MethodHandle setFrustum = null;
		MethodHandle setCam = null;
		boolean ok = false;
		try {
			final Class<?> cls = Class.forName("ai.frankrail.rustbridge.ClientRenderFrustum");
			final MethodHandles.Lookup lookup = MethodHandles.publicLookup();
			setFrustum = lookup.findStatic(cls, "setActiveFrustum", MethodType.methodType(void.class, Frustum.class));
			setCam = lookup.findStatic(cls, "setCameraPos", MethodType.methodType(void.class, double.class, double.class, double.class));
			ok = true;
			LOGGER.info("[frankrail-vulkan-compat] Linked ClientRenderFrustum sync bridge (frankrail-rust-bridge detected).");
		} catch (ClassNotFoundException ignored) {
			// frankrail-rust-bridge not installed — silently no-op
		} catch (Throwable t) {
			LOGGER.warn("[frankrail-vulkan-compat] Could not bind ClientRenderFrustum bridge: {}", t.toString());
		}
		SET_ACTIVE_FRUSTUM = setFrustum;
		SET_CAMERA_POS = setCam;
		AVAILABLE = ok;
	}

	private RustBridgeFrustumSync() {
	}

	public static void sync(Frustum frustum, Vec3d camPos) {
		if (!AVAILABLE) {
			return;
		}
		try {
			if (frustum != null) {
				SET_ACTIVE_FRUSTUM.invokeExact(frustum);
			}
			if (camPos != null) {
				SET_CAMERA_POS.invokeExact(camPos.x, camPos.y, camPos.z);
			}
		} catch (Throwable ignored) {
		}
	}
}
