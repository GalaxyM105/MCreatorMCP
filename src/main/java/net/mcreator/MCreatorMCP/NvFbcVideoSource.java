/*
 * NVIDIA framebuffer capture source used by realtime video verification.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package net.mcreator.MCreatorMCP;

import java.io.IOException;
import java.lang.foreign.AddressLayout;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;
import java.nio.channels.WritableByteChannel;
import java.util.concurrent.locks.LockSupport;

/**
 * Linux/NVIDIA framebuffer capture through NvFBC.
 *
 * <p>x11grab copies the scanout framebuffer through the X server and can stall
 * in bursts while the GPU is rendering dense Minecraft scenes. NvFBC is the
 * driver-supported capture path for that case. All NvFBC calls for one
 * instance must happen on the single thread that drives it, because the
 * driver context is thread-affine; {@link NvFbcCaptureMain} therefore runs
 * the whole lifecycle on its main thread inside a dedicated minimal JVM.</p>
 */
final class NvFbcVideoSource implements AutoCloseable {
	private static final Linker LINKER = Linker.nativeLinker();
	private static final ValueLayout.OfInt INT = ValueLayout.JAVA_INT;
	private static final ValueLayout.OfLong LONG = ValueLayout.JAVA_LONG;
	private static final AddressLayout ADDRESS = ValueLayout.ADDRESS;

	// NvFBC 1.7 versioned structure constants. The ABI is stable and the
	// driver validates these values before accepting a call.
	private static final int NVFBC_VERSION = 0x107;
	private static final int CREATE_HANDLE_PARAMS_VER = 0x7020028;
	private static final int CREATE_CAPTURE_PARAMS_VER = 0x7060040;
	private static final int TOSYS_SETUP_PARAMS_VER = 0x7030030;
	private static final int TOSYS_GRAB_PARAMS_VER = 0x7020018;
	private static final int DESTROY_PARAMS_VER = 0x7010004;

	private final Arena arena;
	private final MethodHandle toSysGrab;
	private final MethodHandle destroyCapture;
	private final MethodHandle destroyHandle;
	private final MemorySegment grabParams;
	private final MemorySegment frameInfo;
	private final MemorySegment bufferPointer;
	private final long sessionHandle;
	private final int width;
	private final int height;
	private boolean closed;

	NvFbcVideoSource(int width, int height) throws Throwable {
		this.width = width;
		this.height = height;
		arena = Arena.ofShared();
		try {
			SymbolLookup library = SymbolLookup.libraryLookup("libnvidia-fbc.so.1", arena);
			MemorySegment createInstanceSymbol = library.findOrThrow("NvFBCCreateInstance");
			MethodHandle createInstance = downcall(createInstanceSymbol, FunctionDescriptor.of(INT, ADDRESS));
			MemorySegment functions = arena.allocate(176);
			functions.set(INT, 0, NVFBC_VERSION);
			check((int) createInstance.invokeExact(functions), "NvFBCCreateInstance");

			MethodHandle createHandle = downcall(functions.get(ADDRESS, 16), FunctionDescriptor.of(INT, ADDRESS, ADDRESS));
			MethodHandle createCapture = downcall(functions.get(ADDRESS, 40), FunctionDescriptor.of(INT, LONG, ADDRESS));
			MethodHandle toSysSetup = downcall(functions.get(ADDRESS, 56), FunctionDescriptor.of(INT, LONG, ADDRESS));
			toSysGrab = downcall(functions.get(ADDRESS, 64), FunctionDescriptor.of(INT, LONG, ADDRESS));
			destroyCapture = downcall(functions.get(ADDRESS, 48), FunctionDescriptor.of(INT, LONG, ADDRESS));
			destroyHandle = downcall(functions.get(ADDRESS, 24), FunctionDescriptor.of(INT, LONG, ADDRESS));
			MethodHandle bindContext = downcall(functions.get(ADDRESS, 112), FunctionDescriptor.of(INT, LONG, ADDRESS));

			MemorySegment sessionPointer = arena.allocate(8);
			MemorySegment handleParams = arena.allocate(40);
			handleParams.set(INT, 0, CREATE_HANDLE_PARAMS_VER);
			check((int) createHandle.invokeExact(sessionPointer, handleParams), "NvFBCCreateHandle");
			sessionHandle = sessionPointer.get(LONG, 0);

			MemorySegment captureParams = arena.allocate(64);
			captureParams.set(INT, 0, CREATE_CAPTURE_PARAMS_VER);
			captureParams.set(INT, 4, 0); // NVFBC_CAPTURE_TO_SYS
			captureParams.set(INT, 8, 2); // NVFBC_TRACKING_SCREEN
			captureParams.set(INT, 16, 0);
			captureParams.set(INT, 20, 0);
			captureParams.set(INT, 24, width);
			captureParams.set(INT, 28, height);
			captureParams.set(INT, 32, width);
			captureParams.set(INT, 36, height);
			captureParams.set(INT, 40, 0); // no cursor composition
			captureParams.set(INT, 44, 0); // automatic modeset recovery
			captureParams.set(INT, 48, 1); // round frame size
			captureParams.set(INT, 52, 16); // 16 ms display-server sampling
			captureParams.set(INT, 56, 0); // sampling model, not push model
			captureParams.set(INT, 60, 0); // direct capture not required
			check((int) createCapture.invokeExact(sessionHandle, captureParams), "NvFBCCreateCaptureSession");

			bufferPointer = arena.allocate(8);
			MemorySegment setupParams = arena.allocate(48);
			setupParams.set(INT, 0, TOSYS_SETUP_PARAMS_VER);
			setupParams.set(INT, 4, 2); // NVFBC_BUFFER_FORMAT_NV12
			setupParams.set(ADDRESS, 8, bufferPointer);
			setupParams.set(INT, 16, 0); // no diffmap
			setupParams.set(INT, 32, 0);
			check((int) toSysSetup.invokeExact(sessionHandle, setupParams), "NvFBCToSysSetUp");

			// Bind the driver context on this thread before the first grab; all
			// later grabs must run on this same thread.
			MemorySegment bind = arena.allocate(4);
			bind.set(INT, 0, DESTROY_PARAMS_VER);
			check((int) bindContext.invokeExact(sessionHandle, bind), "NvFBCBindContext");

			frameInfo = arena.allocate(48);
			grabParams = arena.allocate(24);
			grabParams.set(INT, 0, TOSYS_GRAB_PARAMS_VER);
			grabParams.set(INT, 4, 1); // NVFBC_TOSYS_GRAB_FLAGS_NOWAIT
			grabParams.set(ADDRESS, 8, frameInfo);
			grabParams.set(INT, 16, 0);
			grabFrame();
		} catch (Throwable t) {
			closeQuietly();
			throw t;
		}
	}

	private static MethodHandle downcall(MemorySegment function, FunctionDescriptor descriptor) {
		return LINKER.downcallHandle(function, descriptor);
	}

	private static void check(int status, String operation) throws IOException {
		if (status != 0) throw new IOException(operation + " failed with NvFBC status " + status);
	}

	private void grabFrame() throws Throwable {
		check((int) toSysGrab.invokeExact(sessionHandle, grabParams), "NvFBCToSysGrabFrame");
	}

	/**
	 * Grabs frames at a fixed realtime cadence and writes them to {@code channel}.
	 * Runs entirely on the calling thread and allocates nothing per frame beyond
	 * the small ByteBuffer view object.
	 */
	void pumpTo(WritableByteChannel channel, int frameRate, double inputSeconds) throws Throwable {
		long intervalNanos = 1_000_000_000L / frameRate;
		long started = System.nanoTime();
		long end = started + (long) (inputSeconds * 1_000_000_000.0);
		long next = started;
		long iterations = 0;
		long grabSlowCount = 0;
		long writeSlowCount = 0;
		long lateCount = 0;
		long notNewCount = 0;
		long missedFrameCount = 0;
		long driverMissedTotal = 0;
		long previousFrameCounter = -1;
		long previousIterationStart = -1;
		long longGrabGapCount = 0;
		long maxGrabGapNanos = 0;
		long maxGrabNanos = 0;
		long maxWriteNanos = 0;
		long maxLatenessNanos = 0;
		try {
		while (System.nanoTime() < end) {
			long iterationStart = System.nanoTime();
			if (previousIterationStart >= 0) {
				long gap = iterationStart - previousIterationStart;
				if (gap > maxGrabGapNanos) maxGrabGapNanos = gap;
				if (gap > intervalNanos * 2) longGrabGapCount++;
			}
			previousIterationStart = iterationStart;
			grabFrame();
			long grabNanos = System.nanoTime() - iterationStart;
			if (grabNanos > maxGrabNanos) maxGrabNanos = grabNanos;
			if (grabNanos > 8_000_000L) grabSlowCount++;
			if (frameInfo.get(INT, 16) == 0) notNewCount++;
			long frameCounter = frameInfo.get(INT, 12) & 0xffffffffL;
			driverMissedTotal = frameInfo.get(INT, 32) & 0xffffffffL;
			if (previousFrameCounter >= 0 && frameCounter > previousFrameCounter + 1) {
				missedFrameCount += frameCounter - previousFrameCounter - 1;
			}
			if (frameCounter != previousFrameCounter) previousFrameCounter = frameCounter;
			int byteSize = frameInfo.get(INT, 8);
			MemorySegment frame = bufferPointer.get(ADDRESS, 0).reinterpret(byteSize);
			ByteBuffer bytes = frame.asByteBuffer();
			long writeStart = System.nanoTime();
			while (bytes.hasRemaining()) channel.write(bytes);
			long writeNanos = System.nanoTime() - writeStart;
			if (writeNanos > maxWriteNanos) maxWriteNanos = writeNanos;
			if (writeNanos > 8_000_000L) writeSlowCount++;
			iterations++;
			next += intervalNanos;
			long sleepNanos = next - System.nanoTime();
			if (sleepNanos > 0) {
				LockSupport.parkNanos(sleepNanos);
			} else {
				lateCount++;
				long lateness = -sleepNanos;
				if (lateness > maxLatenessNanos) maxLatenessNanos = lateness;
			}
		}
		} finally {
				lastPumpStats = "{\"iterations\":" + iterations + ",\"grabSlowCount\":" + grabSlowCount
				+ ",\"writeSlowCount\":" + writeSlowCount + ",\"lateCount\":" + lateCount
				+ ",\"notNewCount\":" + notNewCount + ",\"missedFrameCount\":" + missedFrameCount
				+ ",\"driverMissedTotal\":" + driverMissedTotal + ",\"maxGrabNanos\":" + maxGrabNanos
				+ ",\"maxWriteNanos\":" + maxWriteNanos + ",\"maxLatenessNanos\":" + maxLatenessNanos
				+ ",\"longGrabGapCount\":" + longGrabGapCount + ",\"maxGrabGapNanos\":" + maxGrabGapNanos + "}";
		}
	}

	private volatile String lastPumpStats;

	String lastPumpStats() {
		return lastPumpStats;
	}

	@Override public synchronized void close() {
		closeQuietly();
	}

	private synchronized void closeQuietly() {
		if (closed) return;
		closed = true;
		try {
			MemorySegment destroy = arena.allocate(4);
			destroy.set(INT, 0, DESTROY_PARAMS_VER);
			destroyCapture.invokeExact(sessionHandle, destroy);
		} catch (Throwable ignored) {
		}
		try {
			MemorySegment destroy = arena.allocate(4);
			destroy.set(INT, 0, DESTROY_PARAMS_VER);
			destroyHandle.invokeExact(sessionHandle, destroy);
		} catch (Throwable ignored) {
		}
		try {
			arena.close();
		} catch (Throwable ignored) {
		}
	}
}
