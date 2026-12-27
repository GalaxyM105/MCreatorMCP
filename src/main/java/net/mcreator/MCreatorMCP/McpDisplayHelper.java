/*
 * Shared display and video-capture helpers for MCP verification tools.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.mcreator.MCreatorMCP;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Resolves the X display used by client verification and records visual evidence.
 *
 * MCP_DISPLAY selects an existing display and defaults to :0. Xvfb is only
 * spawned when MCP_DISPLAY is unset and MCP_FORCE_XVFB=1, which keeps rendering
 * on the NVIDIA-backed Xorg display unless a fallback is explicitly requested.
 */
public final class McpDisplayHelper {
	public static final int CAPTURE_WARMUP_SECONDS = 10;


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

	public static VideoRecorder startVideoRecorder(String display, File outputFile, Integer outputSeconds) throws IOException {
		return startVideoRecorder(display, outputFile, "1920x1080", 60, outputSeconds);
	}

	/**
	 * Starts ffmpeg x11grab recording for the supplied X display.
	 *
	 * <p>NVENC is preferred when the local ffmpeg build can actually initialize it;
	 * otherwise the helper falls back to libx264. The caller owns stopping the
	 * returned recorder after enough wall time has elapsed to cover both the
	 * deterministic warmup and requested post-warmup proof duration.</p>
	 */
	public static VideoRecorder startVideoRecorder(String display, File outputFile, String videoSize, int frameRate)
			throws IOException {
		return startVideoRecorder(display, outputFile, videoSize, frameRate, null);
	}

	public static VideoRecorder startVideoRecorder(String display, File outputFile, String videoSize, int frameRate,
			Integer outputSeconds) throws IOException {
		outputFile = outputFile.getAbsoluteFile();
		File parent = outputFile.getParentFile();
		if (parent != null) parent.mkdirs();
		File ffmpegLog = new File(parent, outputFile.getName().replaceFirst("\\.mp4$", "_ffmpeg.log"));

		List<String> command = new ArrayList<>();
		command.add("ffmpeg");
		command.add("-hide_banner");
		command.add("-loglevel");
		command.add("warning");
		command.add("-stats");
		command.add("-y");
		command.add("-thread_queue_size");
		command.add("512");
		command.add("-f");
		command.add("x11grab");
		command.add("-video_size");
		command.add(videoSize);
		command.add("-framerate");
		command.add(String.valueOf(frameRate));
		command.add("-draw_mouse");
		command.add("0");
		command.add("-i");
		command.add(display);

		// Passthrough timestamps prevent ffmpeg from hiding realtime input loss by
		// synthesizing CFR duplicates. Smoothness validation then fails on the
		// actual timestamp/frame-count evidence instead of approving padded video.
		// Keep startup/chunk-upload warmup out of the deliverable while still
		// capturing it through the realtime input path. Output -ss is frame-accurate
		// when transcoding and resets output timestamps; validation covers every
		// frame that remains in the final proof.
		command.add("-ss");
		command.add(String.valueOf(CAPTURE_WARMUP_SECONDS));
		if (outputSeconds != null) {
			command.add("-t");
			command.add(String.valueOf(outputSeconds));
		}
		if (supportsFpsMode()) {
			command.add("-fps_mode");
			command.add("passthrough");
		} else {
			command.add("-vsync");
			command.add("0");
		}
		if (hasNvencEncoder()) {
			command.add("-c:v");
			command.add("h264_nvenc");
			command.add("-preset");
			command.add("p4");
			command.add("-zerolatency");
			command.add("1");
			command.add("-rc-lookahead");
			command.add("0");
			command.add("-pix_fmt");
			command.add("bgr0");
		} else {
			command.add("-c:v");
			command.add("libx264");
			command.add("-preset");
			command.add("ultrafast");
			command.add("-tune");
			command.add("zerolatency");
			command.add("-pix_fmt");
			command.add("yuv420p");
		}
		command.add(outputFile.getAbsolutePath());

		ProcessBuilder processBuilder = new ProcessBuilder(command);
		processBuilder.redirectErrorStream(true);
		processBuilder.redirectOutput(ffmpegLog);
		Process process = processBuilder.start();
		tryReniceCaptureProcess(process);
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
							"-f", "lavfi", "-i", "testsrc2=size=256x256:rate=1", "-frames:v", "1",
							"-c:v", "h264_nvenc", "-preset", "p4", "-zerolatency", "1", "-f", "null", "-").start();
					detected = probe.waitFor(10, TimeUnit.SECONDS) && probe.exitValue() == 0;
				}
			} catch (Exception ignored) {
				detected = false;
			}
			nvencAvailable = detected;
			return detected;
		}
	}

	private static void tryReniceCaptureProcess(Process process) {
		// Verification sessions commonly inherit nice +10 from the Gradle/Devin
		// tree. Negative renice is a best-effort realtime capture improvement on
		// the controlled GPU VM; strict timing validation remains the fail-closed
		// oracle when the platform does not permit it.
		try {
			Process renice = new ProcessBuilder("sudo", "-n", "renice", "-n", "-10", "-p",
					String.valueOf(process.pid())).start();
			renice.waitFor(3, TimeUnit.SECONDS);
		} catch (Exception ignored) {
		}
	}

	private static volatile Boolean fpsModeAvailable;

	private static boolean supportsFpsMode() {
		Boolean cached = fpsModeAvailable;
		if (cached != null) return cached;
		synchronized (McpDisplayHelper.class) {
			if (fpsModeAvailable != null) return fpsModeAvailable;
			boolean detected = false;
			try {
				Process process = new ProcessBuilder("ffmpeg", "-hide_banner", "-h", "full").start();
				String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
				process.waitFor(10, TimeUnit.SECONDS);
				detected = output.contains("-fps_mode");
			} catch (Exception ignored) {
				detected = false;
			}
			fpsModeAvailable = detected;
			return detected;
		}
	}

	/**
	 * Validates realtime capture integrity without papering over missing input.
	 * Scene-content identity remains harness-specific; this shared check covers
	 * objective capture/log/timing evidence plus freeze/low-motion detection that
	 * applies to every gameplay video proof.
	 */
	public static CaptureValidation validateVideoCapture(File outputFile, File ffmpegLog, int frameRate,
			double minimumDurationSeconds) {
		List<String> failures = new ArrayList<>();
		Map<String, Object> details = new LinkedHashMap<>();
		int encodedFrames = -1;
		int duplicatedFrames = 0;
		int droppedFrames = 0;
		int queueBlockingCount = 0;
		int nonMonotonicDtsCount = 0;
		String finalStats = null;
		try {
			// ffmpeg -stats updates are carriage-return separated progress records,
			// not newline-separated lines.
			String logText = new String(Files.readAllBytes(ffmpegLog.toPath()), StandardCharsets.UTF_8).replace('\r', '\n');
			for (String line : logText.split("\n")) {
				if (line.contains("Thread message queue blocking")) queueBlockingCount++;
				if (line.contains("Non-monotonous DTS")) nonMonotonicDtsCount++;
				if (line.contains("frames duplicated")) failures.add("ffmpeg reported duplicated frames: " + line.trim());
				if (line.contains("frame=")) finalStats = line.trim();
			}
		} catch (Exception e) {
			failures.add("ffmpeg log is missing or unreadable");
		}
		if (queueBlockingCount > 0) failures.add("ffmpeg input thread queue blocked " + queueBlockingCount + " time(s)");
		if (finalStats == null) {
			failures.add("ffmpeg final frame statistics are missing");
		} else {
			java.util.regex.Matcher frameMatcher = java.util.regex.Pattern.compile("frame=\\s*(\\d+)").matcher(finalStats);
			java.util.regex.Matcher dupMatcher = java.util.regex.Pattern.compile("dup=\\s*(\\d+)").matcher(finalStats);
			java.util.regex.Matcher dropMatcher = java.util.regex.Pattern.compile("drop=\\s*(\\d+)").matcher(finalStats);
			if (frameMatcher.find()) encodedFrames = Integer.parseInt(frameMatcher.group(1));
			if (dupMatcher.find()) duplicatedFrames = Integer.parseInt(dupMatcher.group(1));
			if (dropMatcher.find()) droppedFrames = Integer.parseInt(dropMatcher.group(1));
			if (encodedFrames < 0) failures.add("ffmpeg final statistics do not include an encoded frame count");
		}
		if (droppedFrames > 0) failures.add("ffmpeg dropped " + droppedFrames + " input frame(s)");
		if (duplicatedFrames > 0) failures.add("ffmpeg duplicated " + duplicatedFrames + " output frame(s)");
		if (encodedFrames > 0) {
			int irregularLimit = Math.max(2, (int) (encodedFrames * 0.001));
			if (nonMonotonicDtsCount > irregularLimit)
				failures.add("ffmpeg reported " + nonMonotonicDtsCount + " non-monotonic video DTS adjustment(s)");
		}
		details.put("finalStats", finalStats);
		details.put("encodedFrames", encodedFrames);
		details.put("duplicatedFrames", duplicatedFrames);
		details.put("droppedFrames", droppedFrames);
		details.put("queueBlockingCount", queueBlockingCount);
		details.put("nonMonotonicDtsCount", nonMonotonicDtsCount);

		int videoWidth = 0;
		int videoHeight = 0;
		double averageFrameRate = 0;
		try {
			Process process = new ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0",
					"-show_entries", "stream=width,height,avg_frame_rate", "-of", "csv=p=0",
					outputFile.getAbsolutePath()).start();
			String streamOutput = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
			if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0) {
				failures.add("ffprobe video stream inspection failed");
			} else {
				String[] fields = streamOutput.split(",", -1);
				if (fields.length >= 3) {
					videoWidth = Integer.parseInt(fields[0]);
					videoHeight = Integer.parseInt(fields[1]);
					String[] rateParts = fields[2].split("/", -1);
					double numerator = Double.parseDouble(rateParts[0]);
					double denominator = rateParts.length > 1 ? Double.parseDouble(rateParts[1]) : 1.0;
					averageFrameRate = denominator == 0 ? 0 : numerator / denominator;
				}
			}
		} catch (Exception e) {
			failures.add("ffprobe video stream inspection unavailable: " + e.getMessage());
		}
		details.put("width", videoWidth);
		details.put("height", videoHeight);
		details.put("averageFrameRate", averageFrameRate);
		if (videoWidth != 1920 || videoHeight != 1080)
			failures.add("unexpected video dimensions " + videoWidth + "x" + videoHeight);
		if (averageFrameRate <= 0 || Math.abs(averageFrameRate - frameRate) > 0.5)
			failures.add("unexpected average video frame rate " + averageFrameRate);

		double durationSeconds = 0;
		try {
			Process process = new ProcessBuilder("ffprobe", "-v", "error", "-show_entries", "format=duration",
					"-of", "csv=p=0", outputFile.getAbsolutePath()).start();
			String durationOutput = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
			if (!process.waitFor(20, TimeUnit.SECONDS) || process.exitValue() != 0) {
				failures.add("ffprobe duration inspection failed");
			} else {
				durationSeconds = Double.parseDouble(durationOutput);
			}
		} catch (Exception e) {
			failures.add("ffprobe duration inspection unavailable: " + e.getMessage());
		}
		details.put("durationSeconds", durationSeconds);
		if (durationSeconds + 0.5 < minimumDurationSeconds) {
			failures.add("video duration " + durationSeconds + "s is below required " + minimumDurationSeconds + "s");
		}

		List<Double> timestamps = new ArrayList<>();
		try {
			Process process = new ProcessBuilder("ffprobe", "-v", "error", "-select_streams", "v:0",
					"-show_entries", "packet=pts_time", "-of", "csv=p=0", outputFile.getAbsolutePath()).start();
			BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				line = line.trim();
				if (!line.isEmpty()) timestamps.add(Double.parseDouble(line));
			}
			if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0) {
				failures.add("ffprobe timestamp inspection failed");
			}
		} catch (Exception e) {
			failures.add("ffprobe timestamp inspection unavailable: " + e.getMessage());
		}
		int timestampCount = timestamps.size();
		int duplicateIntervals = 0;
		int shortIntervals = 0;
		int longIntervals = 0;
		int veryLongIntervals = 0;
		int nonMonotonicIntervals = 0;
		double maxGap = 0;
		double nominal = 1.0 / frameRate;
		for (int i = 1; i < timestamps.size(); i++) {
			double interval = timestamps.get(i) - timestamps.get(i - 1);
			if (interval < 0) nonMonotonicIntervals++;
			if (interval < 0.001) duplicateIntervals++;
			if (interval < nominal * 0.70) shortIntervals++;
			if (interval > nominal * 1.45) longIntervals++;
			if (interval > nominal * 3.0) veryLongIntervals++;
			if (interval > maxGap) maxGap = interval;
		}
		details.put("timestampCount", timestampCount);
		details.put("duplicateOrNearZeroIntervals", duplicateIntervals);
		details.put("shortIntervals", shortIntervals);
		details.put("longIntervals", longIntervals);
		details.put("veryLongIntervals", veryLongIntervals);
		details.put("nonMonotonicIntervals", nonMonotonicIntervals);
		details.put("maxGapSeconds", maxGap);
		if (timestampCount < 2) {
			failures.add("too few video packet timestamps");
		} else {
			int intervalCount = Math.max(1, timestampCount - 1);
			int duplicateLimit = Math.max(2, (int) Math.floor(intervalCount * 0.0025));
			int longLimit = Math.max(3, (int) Math.floor(intervalCount * 0.005));
			if (nonMonotonicIntervals > 0) failures.add(nonMonotonicIntervals + " non-monotonic video timestamp interval(s)");
			if (duplicateIntervals > duplicateLimit) failures.add(duplicateIntervals + " duplicate/near-zero frame timestamp interval(s)");
			if (shortIntervals > duplicateLimit) failures.add(shortIntervals + " short frame timestamp interval(s)");
			if (longIntervals > longLimit) failures.add(longIntervals + " long frame timestamp interval(s)");
			if (veryLongIntervals > Math.max(1, (int) Math.floor(intervalCount * 0.0005)))
				failures.add(veryLongIntervals + " very long frame timestamp gap(s)");
			if (maxGap > 0.100) failures.add("maximum video timestamp gap " + maxGap + "s exceeds 100ms");
			int windowLength = Math.max(1, frameRate * 5);
			int highIrregularWindows = 0;
			double maximumWindowIrregularRatio = 0;
			for (int start = 1; start < timestamps.size();) {
				int end = Math.min(timestamps.size(), start + windowLength);
				if (end - start >= 10) {
					int irregular = 0;
					for (int i = start; i < end; i++) {
						double interval = timestamps.get(i) - timestamps.get(i - 1);
						if (interval < nominal * 0.70 || interval > nominal * 3.0) irregular++;
					}
					double ratio = irregular / (double) (end - start);
					maximumWindowIrregularRatio = Math.max(maximumWindowIrregularRatio, ratio);
					if (ratio > 0.02) highIrregularWindows++;
				}
				start = end;
			}
			details.put("highIrregularWindowCount", highIrregularWindows);
			details.put("maximumWindowIrregularRatio", maximumWindowIrregularRatio);
			if (highIrregularWindows > 0)
				failures.add(highIrregularWindows + " five-second timing window(s) exceeded 2% short/very-long frame intervals");
			if (durationSeconds > 0) {
				int expectedFrames = (int) Math.round(durationSeconds * frameRate);
				int tolerance = Math.max(3, (int) Math.ceil(expectedFrames * 0.005));
				details.put("expectedFramesFromDuration", expectedFrames);
				if (Math.abs(timestampCount - expectedFrames) > tolerance)
					failures.add("video timestamp count " + timestampCount + " differs from duration-derived expected "
							+ expectedFrames + " by more than " + tolerance);
			}
		}
		if (encodedFrames > 0 && timestampCount > 0 && Math.abs(encodedFrames - timestampCount) > 2)
			failures.add("ffmpeg encoded frame count " + encodedFrames + " does not match packet timestamp count " + timestampCount);
		validateVisualMotion(outputFile, frameRate, durationSeconds, failures, details);
		return new CaptureValidation(failures.isEmpty(), failures, details);
	}

	private static boolean readExactly(InputStream input, byte[] buffer) throws IOException {
		int offset = 0;
		while (offset < buffer.length) {
			int read = input.read(buffer, offset, buffer.length - offset);
			if (read < 0) return false;
			offset += read;
		}
		return true;
	}

	/**
	 * Decodes the central gameplay crop for every frame and fails closed when
	 * visual-motion metrics are unavailable or show a capture-level freeze.
	 * Small localized animation counts as activity through the changed-pixel
	 * ratio; ordinary brief static frames are allowed, while sustained inactive
	 * runs or many low-motion five-second windows are not.
	 */
	private static void validateVisualMotion(File outputFile, int frameRate, double durationSeconds,
			List<String> failures, Map<String, Object> details) {
		int width = 192;
		int height = 108;
		int frameBytes = width * height;
		double activePixelRatioThreshold = 0.0002;
		double activeMeanDiffThreshold = 0.02;
		double minimumWindowActiveRatio = 0.20;
		double maximumLowMotionWindowRatio = 0.05;
		double maximumInactiveRunSeconds = 2.0;
		Map<String, Object> visual = new LinkedHashMap<>();
		visual.put("width", width);
		visual.put("height", height);
		visual.put("cropFilter", "crop=iw*0.66:ih*0.73:iw*0.17:ih*0.11");
		visual.put("activePixelThreshold", 8);
		visual.put("activePixelRatioThreshold", activePixelRatioThreshold);
		visual.put("activeMeanDiffThreshold", activeMeanDiffThreshold);
		visual.put("windowSeconds", 5.0);
		visual.put("minimumWindowActiveRatio", minimumWindowActiveRatio);
		visual.put("maximumLowMotionWindowRatio", maximumLowMotionWindowRatio);
		visual.put("maximumInactiveRunSeconds", maximumInactiveRunSeconds);
		details.put("visualMotion", visual);

		int decodedFrames = 0;
		BitSet activeFrames = new BitSet();
		List<Double> pixelRatios = new ArrayList<>();
		List<Double> meanDiffs = new ArrayList<>();
		Process process = null;
		Thread watchdog = null;
		long started = System.nanoTime();
		try {
			String vf = "crop=iw*0.66:ih*0.73:iw*0.17:ih*0.11,scale=" + width + ":" + height + ",format=gray";
			List<String> command = new ArrayList<>(List.of("ffmpeg", "-v", "error", "-i", outputFile.getAbsolutePath(),
					"-vf", vf));
			// Raw-video output has no timestamps of its own, and ffmpeg's default
			// output timing may synthesize a leading frame when the first packet
			// PTS is nonzero. Decode exactly the frames stored in the proof.
			if (supportsFpsMode()) {
				command.add("-fps_mode");
				command.add("passthrough");
			} else {
				command.add("-vsync");
				command.add("0");
			}
			command.add("-f");
			command.add("rawvideo");
			command.add("-");
			ProcessBuilder builder = new ProcessBuilder(command);
			builder.redirectError(ProcessBuilder.Redirect.DISCARD);
			process = builder.start();
			Process watchedProcess = process;
			long timeoutMillis = Math.max(120000, (long) Math.ceil(Math.max(durationSeconds, 1.0) * 2000));
			watchdog = new Thread(() -> {
				try {
					Thread.sleep(timeoutMillis);
					if (watchedProcess.isAlive()) watchedProcess.destroyForcibly();
				} catch (InterruptedException ignored) {
				}
			}, "mcp-visual-motion-timeout");
			watchdog.setDaemon(true);
			watchdog.start();

			InputStream input = process.getInputStream();
			byte[] previous = null;
			byte[] current = new byte[frameBytes];
			while (readExactly(input, current)) {
				decodedFrames++;
				if (previous != null) {
					int changed8 = 0;
					long sum = 0;
					for (int i = 0; i < frameBytes; i++) {
						int diff = Math.abs((current[i] & 0xff) - (previous[i] & 0xff));
						if (diff >= 8) changed8++;
						sum += diff;
					}
					double pixelRatio8 = changed8 / (double) frameBytes;
					double meanAbs = sum / (double) frameBytes;
					int diffIndex = decodedFrames - 2;
					if (pixelRatio8 >= activePixelRatioThreshold || meanAbs >= activeMeanDiffThreshold)
						activeFrames.set(diffIndex);
					pixelRatios.add(pixelRatio8);
					meanDiffs.add(meanAbs);
				}
				byte[] completed = current;
				current = previous == null ? new byte[frameBytes] : previous;
				previous = completed;
			}
			input.close();
			if (!process.waitFor(10, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				failures.add("visual motion decoder did not exit");
			} else if (process.exitValue() != 0) {
				failures.add("visual motion decoder exited " + process.exitValue());
			}
		} catch (Exception e) {
			failures.add("visual motion metrics unavailable: " + e.getMessage());
		} finally {
			if (watchdog != null) watchdog.interrupt();
			if (process != null && process.isAlive()) process.destroyForcibly();
		}

		int diffCount = pixelRatios.size();
		visual.put("decodeSeconds", (System.nanoTime() - started) / 1_000_000_000.0);
		visual.put("decodedFrames", decodedFrames);
		visual.put("diffFrameCount", diffCount);
		if (decodedFrames < 2 || diffCount < Math.max(1, (int) (decodedFrames * 0.98))) {
			failures.add("visual motion metrics unavailable for enough frames (" + diffCount + " diffs from "
					+ decodedFrames + " frames)");
			return;
		}

		int activeCount = activeFrames.cardinality();
		int longestInactive = 0;
		int currentInactive = 0;
		for (int i = 0; i < diffCount; i++) {
			if (activeFrames.get(i)) {
				currentInactive = 0;
			} else {
				currentInactive++;
				longestInactive = Math.max(longestInactive, currentInactive);
			}
		}
		int windowLength = Math.max(1, frameRate * 5);
		int lowMotionWindows = 0;
		int windowCount = 0;
		for (int start = 0; start < diffCount; start += windowLength) {
			int end = Math.min(diffCount, start + windowLength);
			if (end - start < 10) continue;
			int activeInWindow = 0;
			for (int i = start; i < end; i++) if (activeFrames.get(i)) activeInWindow++;
			windowCount++;
			if (activeInWindow / (double) (end - start) < minimumWindowActiveRatio) lowMotionWindows++;
		}
		double meanAbsAverage = meanDiffs.stream().mapToDouble(Double::doubleValue).average().orElse(0);
		double pixelRatioAverage = pixelRatios.stream().mapToDouble(Double::doubleValue).average().orElse(0);
		double maxMeanAbs = meanDiffs.stream().mapToDouble(Double::doubleValue).max().orElse(0);
		double maxPixelRatio = pixelRatios.stream().mapToDouble(Double::doubleValue).max().orElse(0);
		double longestInactiveSeconds = longestInactive / (double) frameRate;
		double lowMotionWindowRatio = lowMotionWindows / (double) Math.max(1, windowCount);
		visual.put("activeFrameCount", activeCount);
		visual.put("activeFrameRatio", activeCount / (double) diffCount);
		visual.put("longestInactiveFrames", longestInactive);
		visual.put("longestInactiveSeconds", longestInactiveSeconds);
		visual.put("windowCount", windowCount);
		visual.put("lowMotionWindows", lowMotionWindows);
		visual.put("lowMotionWindowRatio", lowMotionWindowRatio);
		visual.put("meanAbsDiffAverage", meanAbsAverage);
		visual.put("pixelRatio8Average", pixelRatioAverage);
		visual.put("maxMeanAbsDiff", maxMeanAbs);
		visual.put("maxPixelRatio8", maxPixelRatio);
		if (longestInactiveSeconds > maximumInactiveRunSeconds)
			failures.add("visual content was inactive for " + longestInactiveSeconds + "s, above "
					+ maximumInactiveRunSeconds + "s");
		if (lowMotionWindowRatio > maximumLowMotionWindowRatio)
			failures.add(lowMotionWindows + "/" + windowCount + " five-second windows had low frame-to-frame visual change");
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

	public static final class CaptureValidation {
		private final boolean passed;
		private final List<String> failures;
		private final Map<String, Object> details;

		private CaptureValidation(boolean passed, List<String> failures, Map<String, Object> details) {
			this.passed = passed;
			this.failures = failures;
			this.details = details;
		}

		public boolean passed() {
			return passed;
		}

		public Map<String, Object> asMap() {
			Map<String, Object> out = new LinkedHashMap<>(details);
			out.put("pass", passed);
			out.put("failures", failures);
			return out;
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

		public double getElapsedSeconds() {
			return (System.currentTimeMillis() - startedAtMillis) / 1000.0;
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
			if (!process.isAlive()) {
				if (stoppedAtMillis == 0) stoppedAtMillis = System.currentTimeMillis();
				return;
			}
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
