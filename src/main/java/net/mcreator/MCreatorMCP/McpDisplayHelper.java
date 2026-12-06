/*
 * Shared display and video-capture helpers for MCP verification tools.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.mcreator.MCreatorMCP;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Resolves the X display used by client verification and records visual evidence.
 *
 * MCP_DISPLAY selects an existing display and defaults to :0. Xvfb is only
 * spawned when MCP_DISPLAY is unset and MCP_FORCE_XVFB=1, which keeps rendering
 * on the NVIDIA-backed Xorg display unless a fallback is explicitly requested.
 */
public final class McpDisplayHelper {

	private static final String DEFAULT_DISPLAY = ":0";
	private static volatile Boolean nvencAvailable;

	private McpDisplayHelper() {
	}

	/**
	 * Chooses the display used by Minecraft client verification.
	 *
	 * <p>Normal verification uses {@code MCP_DISPLAY}, then {@code DISPLAY}, then
	 * the GPU Xorg default {@code :0}. Xvfb is started only when explicitly forced;
	 * this preserves real NVIDIA OpenGL rendering unless a compatibility fallback
	 * was deliberately requested.</p>
	 */
	public static DisplaySession resolveDisplay(File workspaceFolder) throws IOException, InterruptedException {
		String configuredDisplay = blankToNull(System.getenv("MCP_DISPLAY"));
		boolean forceXvfb = "1".equals(System.getenv("MCP_FORCE_XVFB"))
				|| Boolean.parseBoolean(System.getenv("MCP_FORCE_XVFB"));

		if (configuredDisplay == null && forceXvfb) {
			return startXvfb(workspaceFolder);
		}
		if (configuredDisplay == null) configuredDisplay = blankToNull(System.getenv("DISPLAY"));

		return new DisplaySession(configuredDisplay != null ? configuredDisplay : DEFAULT_DISPLAY, null, false);
	}

	private static DisplaySession startXvfb(File workspaceFolder) throws IOException, InterruptedException {
		int displayNumber = 99;
		while (new File("/tmp/.X" + displayNumber + "-lock").exists()
				|| new File("/tmp/.X11-unix/X" + displayNumber).exists()) {
			displayNumber++;
		}

		String display = ":" + displayNumber;
		File logsDir = new File(workspaceFolder, "run/logs");
		logsDir.mkdirs();

		Process process = new ProcessBuilder("Xvfb", display, "-screen", "0", "1920x1080x24",
				"-ac", "+extension", "GLX", "+render", "-noreset")
				.redirectOutput(new File(logsDir, "xvfb.log"))
				.redirectError(new File(logsDir, "xvfb_error.log"))
				.start();
		Thread.sleep(1000);
		return new DisplaySession(display, process, true);
	}

	public static File defaultEvidenceFile(File workspaceFolder, String scenarioName) {
		File evidenceDir = new File(workspaceFolder, "run/logs/evidence");
		evidenceDir.mkdirs();
		String safeScenario = scenarioName == null ? "scenario" : scenarioName.replaceAll("[^a-zA-Z0-9_-]", "_");
		String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
		return new File(evidenceDir, safeScenario + "_" + timestamp + ".mp4");
	}

	public static VideoRecorder startVideoRecorder(String display, File outputFile) throws IOException {
		return startVideoRecorder(display, outputFile, "1920x1080", 60);
	}

	/**
	 * Starts ffmpeg x11grab recording for the supplied X display.
	 *
	 * <p>NVENC is preferred when the local ffmpeg build can actually initialize it;
	 * otherwise the helper falls back to libx264. The caller owns stopping the
	 * returned recorder, usually after the client has joined and the requested
	 * in-world capture duration has elapsed.</p>
	 */
	public static VideoRecorder startVideoRecorder(String display, File outputFile, String videoSize, int frameRate)
			throws IOException {
		outputFile = outputFile.getAbsoluteFile();
		File parent = outputFile.getParentFile();
		if (parent != null) parent.mkdirs();
		File ffmpegLog = new File(parent, outputFile.getName().replaceFirst("\\.mp4$", "_ffmpeg.log"));

		List<String> command = new ArrayList<>();
		command.add("ffmpeg");
		command.add("-hide_banner");
		command.add("-loglevel");
		command.add("warning");
		command.add("-y");
		command.add("-f");
		command.add("x11grab");
		command.add("-video_size");
		command.add(videoSize);
		command.add("-framerate");
		command.add(String.valueOf(frameRate));
		command.add("-i");
		command.add(display);

		if (hasNvencEncoder()) {
			command.add("-c:v");
			command.add("h264_nvenc");
			command.add("-preset");
			command.add("p4");
		} else {
			command.add("-c:v");
			command.add("libx264");
			command.add("-preset");
			command.add("fast");
		}
		command.add("-pix_fmt");
		command.add("yuv420p");
		command.add(outputFile.getAbsolutePath());

		ProcessBuilder processBuilder = new ProcessBuilder(command);
		processBuilder.redirectErrorStream(true);
		processBuilder.redirectOutput(ffmpegLog);
		Process process = processBuilder.start();
		return new VideoRecorder(process, outputFile, ffmpegLog);
	}

	private static boolean hasNvencEncoder() {
		Boolean cached = nvencAvailable;
		if (cached != null) return cached;
		synchronized (McpDisplayHelper.class) {
			if (nvencAvailable != null) return nvencAvailable;
			boolean detected = false;
			try {
				Process process = new ProcessBuilder("ffmpeg", "-hide_banner", "-encoders").start();
				String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
				process.waitFor(5, TimeUnit.SECONDS);
				detected = output.contains("h264_nvenc");
				if (detected) {
					Process probe = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error",
							"-f", "lavfi", "-i", "testsrc2=size=64x64:rate=1", "-frames:v", "1",
							"-c:v", "h264_nvenc", "-f", "null", "-").start();
					detected = probe.waitFor(10, TimeUnit.SECONDS) && probe.exitValue() == 0;
				}
			} catch (Exception ignored) {
				detected = false;
			}
			nvencAvailable = detected;
			return detected;
		}
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	public static final class DisplaySession implements AutoCloseable {
		private final String display;
		private final Process ownedProcess;
		private final boolean xvfb;

		private DisplaySession(String display, Process ownedProcess, boolean xvfb) {
			this.display = display;
			this.ownedProcess = ownedProcess;
			this.xvfb = xvfb;
		}

		public String getDisplay() {
			return display;
		}

		public boolean isXvfb() {
			return xvfb;
		}

		@Override
		public void close() {
			if (ownedProcess != null && ownedProcess.isAlive()) {
				ownedProcess.destroyForcibly();
			}
		}
	}

	public static final class VideoRecorder implements AutoCloseable {
		private final Process process;
		private final File outputFile;
		private final File ffmpegLog;
		private final long startedAtMillis;
		private long stoppedAtMillis;

		private VideoRecorder(Process process, File outputFile, File ffmpegLog) {
			this.process = process;
			this.outputFile = outputFile;
			this.ffmpegLog = ffmpegLog;
			this.startedAtMillis = System.currentTimeMillis();
		}

		public File getOutputFile() {
			return outputFile;
		}

		public File getFfmpegLog() {
			return ffmpegLog;
		}

		public double getDurationSeconds() {
			long end = stoppedAtMillis > 0 ? stoppedAtMillis : System.currentTimeMillis();
			return (end - startedAtMillis) / 1000.0;
		}

		public boolean hasVideo() {
			return outputFile.exists() && outputFile.length() > 0;
		}

		@Override
		public void close() {
			if (!process.isAlive()) return;
			try {
				OutputStream stdin = process.getOutputStream();
				stdin.write('q');
				stdin.flush();
			} catch (Exception ignored) {
			}
			try {
				if (!process.waitFor(5, TimeUnit.SECONDS)) {
					process.destroy();
					if (!process.waitFor(3, TimeUnit.SECONDS)) {
						process.destroyForcibly();
					}
				}
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				process.destroyForcibly();
			} finally {
				stoppedAtMillis = System.currentTimeMillis();
			}
		}
	}
}
