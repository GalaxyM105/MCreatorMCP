/*
 * Standalone NvFBC capture pump process for realtime video verification.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.mcreator.MCreatorMCP;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Dedicated realtime capture pump.
 *
 * <p>The pump must not share a JVM with the MCreator IDE: IDE garbage
 * collection pauses and its low (nice +10) scheduling priority stall the
 * frame feed often enough to violate strict timestamp validation during
 * visually heavy captures. This main class is launched as a tiny standalone
 * JVM with serial GC and almost no allocation, writing NV12 frames at a fixed
 * cadence to stdout, which the plugin connects to ffmpeg through a FIFO.</p>
 *
 * <p>Arguments: {@code width height frameRate inputSeconds statusFile}. The
 * status file receives {@code ready} after the first successful grab or
 * {@code error:<message>} if initialization fails, so the caller can fall
 * back to x11grab deterministically. Only frame bytes are ever written to
 * stdout.</p>
 */
public final class NvFbcCaptureMain {
	private NvFbcCaptureMain() {
	}

	public static void main(String[] args) {
		Path statusFile = Paths.get(args[4]);
		NvFbcVideoSource source = null;
		try {
			raiseSchedulingPriority();
			int width = Integer.parseInt(args[0]);
			int height = Integer.parseInt(args[1]);
			int frameRate = Integer.parseInt(args[2]);
			double inputSeconds = Double.parseDouble(args[3]);
			source = new NvFbcVideoSource(width, height);
			Files.write(statusFile, "ready".getBytes(StandardCharsets.US_ASCII));
			FileOutputStream stdout = new FileOutputStream(FileDescriptor.out);
			WritableByteChannel out = Channels.newChannel(stdout);
			try {
				source.pumpTo(out, frameRate, inputSeconds);
				stdout.flush();
			} finally {
				writeStats(statusFile, source);
				source.close();
			}
		} catch (Throwable t) {
			writeStats(statusFile, source);
			// A broken pipe after ffmpeg reaches its output duration is the
			// normal shutdown path and must not overwrite the ready status.
			if (!isBrokenPipe(t)) {
				try {
					Files.write(statusFile, ("error:" + t).getBytes(StandardCharsets.UTF_8));
				} catch (Throwable ignored) {
				}
				System.exit(2);
			}
		}
	}

	private static void writeStats(Path statusFile, NvFbcVideoSource source) {
		try {
			if (source != null && source.lastPumpStats() != null) {
				Files.write(Paths.get(statusFile + ".stats"), source.lastPumpStats().getBytes(StandardCharsets.UTF_8));
			}
		} catch (Throwable ignored) {
		}
	}

	private static boolean isBrokenPipe(Throwable t) {
		while (t != null) {
			if (t instanceof IOException && String.valueOf(t.getMessage()).contains("Broken pipe")) return true;
			t = t.getCause();
		}
		return false;
	}

	private static void raiseSchedulingPriority() {
		long pid = ProcessHandle.current().pid();
		try {
			new ProcessBuilder("sudo", "-n", "renice", "-n", "-10", "-p", String.valueOf(pid)).start().waitFor();
		} catch (Throwable ignored) {
		}
		try {
			new ProcessBuilder("sudo", "-n", "chrt", "-a", "-f", "-p", "10", String.valueOf(pid)).start().waitFor();
		} catch (Throwable ignored) {
		}
	}
}
