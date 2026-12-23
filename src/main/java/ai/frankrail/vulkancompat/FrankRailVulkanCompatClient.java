package ai.frankrail.vulkancompat;

import ai.frankrail.vulkancompat.mtr.MtrVulkanBackend;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.util.ScreenshotRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Client entrypoint for {@code frankrail-vulkan-compat}.
 * Also provides an opt-in visual verification screenshot tour via {@code -Dfrankrail.vk.screenshots=<dir>}.
 */
public final class FrankRailVulkanCompatClient implements ClientModInitializer {

	public static final Logger LOGGER = LoggerFactory.getLogger("frankrail-vulkan-compat");

	private record Shot(String fileName, double x, double y, double z, float yaw, float pitch, int settleTicks) {}

	private static final Shot[] SHOTS = new Shot[] {
			new Shot("vk_shuyuan_north.png", 205.5, 77.0, -372.5, -90.0f, 8.0f, 80),
			new Shot("vk_shuyuan_rails_closeup.png", 145.5, 74.0, -370.5, -90.0f, 18.0f, 60),
			new Shot("vk_duhui_center.png", 262.5, 88.0, -372.5, -90.0f, 15.0f, 80),
			new Shot("vk_duhui_station_closeup.png", 292.5, 84.0, -370.5, -90.0f, 12.0f, 60)
	};

	private static int shotPhase = -1;
	private static int shotIndex = 0;
	private static int shotLimit = SHOTS.length;
	private static String shotPrefix = "";
	private static int waitTicks = 0;
	private static boolean stopAfterShots = false;

	@Override
	public void onInitializeClient() {
		final boolean vkLoaded = FabricLoader.getInstance().isModLoaded("vulkanmod");
		LOGGER.info("[frankrail-vulkan-compat] v0.1.1 initialized (vulkanmod={})", vkLoaded);

		final String shotDirProp = System.getProperty("frankrail.vk.screenshots");
		if (shotDirProp != null && !shotDirProp.isEmpty()) {
			stopAfterShots = Boolean.parseBoolean(System.getProperty("frankrail.vk.screenshots.stop", "true"));
			shotPrefix = System.getProperty("frankrail.vk.screenshots.prefix", "");
			shotLimit = Math.max(1, Math.min(SHOTS.length, Integer.getInteger("frankrail.vk.screenshots.limit", SHOTS.length)));
			final Path shotDir = Path.of(shotDirProp);
			try {
				Files.createDirectories(shotDir);
			} catch (Exception e) {
				LOGGER.error("[frankrail-vulkan-compat] Failed to create screenshot dir {}", shotDir, e);
				return;
			}
			shotPhase = 0;
			ClientTickEvents.END_CLIENT_TICK.register(client -> tickScreenshots(client, shotDir));
		}
	}

	private static void tickScreenshots(MinecraftClient client, Path shotDir) {
		final ClientPlayerEntity player = client.player;
		if (player == null || client.world == null || shotPhase < 0) {
			return;
		}
		if (shotPhase == 0) {
			player.networkHandler.sendChatCommand("gamemode spectator");
			player.networkHandler.sendChatCommand("time set 6000");
			player.networkHandler.sendChatCommand("gamerule doDaylightCycle false");
			player.networkHandler.sendChatCommand("weather clear 100000");
			shotIndex = 0;
			teleportToShot(player, SHOTS[0]);
			waitTicks = SHOTS[0].settleTicks() + 140; // extra initial world/chunk/train warmup
			shotPhase = 1;
			LOGGER.info("[frankrail-vulkan-compat] Starting visual screenshot tour -> {}", shotDir);
			return;
		}
		if (shotPhase == 1) {
			final Shot shot = SHOTS[shotIndex];
			player.setVelocity(0, 0, 0);
			player.refreshPositionAndAngles(shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch());
			player.setHeadYaw(shot.yaw());
			if (--waitTicks > 0) {
				if (waitTicks == 2 && client.inGameHud != null) {
					client.inGameHud.getChatHud().clear(false);
				}
				return;
			}
			final File outDir = shotDir.toFile();
			final String outName = shotPrefix + shot.fileName();
			ScreenshotRecorder.saveScreenshot(outDir, outName, client.getFramebuffer(), text ->
					LOGGER.info("[frankrail-vulkan-compat] Saved screenshot {}/{} (MTR Vulkan draws={}, meshes={}): {}",
							shotDir, outName, MtrVulkanBackend.getDrawCallCount(), MtrVulkanBackend.getUploadedMeshCount(), text.getString()));
			shotIndex++;
			if (shotIndex >= shotLimit) {
				shotPhase = 2;
				waitTicks = 20;
			} else {
				teleportToShot(player, SHOTS[shotIndex]);
				waitTicks = SHOTS[shotIndex].settleTicks();
			}
			return;
		}
		if (shotPhase == 2) {
			if (--waitTicks <= 0) {
				shotPhase = -1;
				LOGGER.info("[frankrail-vulkan-compat] Visual screenshot tour complete! stats: draws={} uploadedMeshes={}",
						MtrVulkanBackend.getDrawCallCount(), MtrVulkanBackend.getUploadedMeshCount());
				if (stopAfterShots) {
					client.scheduleStop();
				}
			}
		}
	}

	private static void teleportToShot(ClientPlayerEntity player, Shot shot) {
		player.networkHandler.sendChatCommand(String.format(Locale.ROOT,
				"tp @s %.1f %.1f %.1f %.1f %.1f", shot.x(), shot.y(), shot.z(), shot.yaw(), shot.pitch()));
	}
}
