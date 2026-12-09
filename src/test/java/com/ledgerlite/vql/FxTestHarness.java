package com.ledgerlite.vql;

import javafx.application.Platform;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Shared JavaFX toolkit initializer and pure-Java PNG snapshot writer for JUnit 5 tests.
 */
public final class FxTestHarness {

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private FxTestHarness() {
    }

    public static void ensureToolkitStarted() throws InterruptedException {
        if (STARTED.compareAndSet(false, true)) {
            CountDownLatch latch = new CountDownLatch(1);
            try {
                Platform.startup(latch::countDown);
            } catch (IllegalStateException alreadyRunning) {
                latch.countDown();
            }
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for JavaFX Platform startup.");
            }
            Platform.setImplicitExit(false);
        }
    }

    public static void runOnFxThread(ThrowingRunnable task) throws Throwable {
        ensureToolkitStarted();
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });

        if (!latch.await(15, TimeUnit.SECONDS)) {
            throw new AssertionError("Timed out executing task on JavaFX Application Thread.");
        }
        if (failure.get() != null) {
            throw failure.get();
        }
    }

    /**
     * Writes a JavaFX WritableImage to a standard RGBA PNG file using only JDK classes.
     */
    public static void writePng(WritableImage image, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        PixelReader reader = image.getPixelReader();

        ByteArrayOutputStream raw = new ByteArrayOutputStream(height * (1 + width * 4));
        for (int y = 0; y < height; y++) {
            raw.write(0); // filter type 0 (None)
            for (int x = 0; x < width; x++) {
                int argb = reader.getArgb(x, y);
                raw.write((argb >> 16) & 0xFF); // R
                raw.write((argb >> 8) & 0xFF);  // G
                raw.write(argb & 0xFF);         // B
                raw.write((argb >>> 24) & 0xFF);// A
            }
        }

        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        try (DeflaterOutputStream dos = new DeflaterOutputStream(compressed, new Deflater(Deflater.DEFAULT_COMPRESSION))) {
            dos.write(raw.toByteArray());
        }

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.write(new byte[]{(byte) 137, 80, 78, 71, 13, 10, 26, 10}); // PNG signature

        ByteArrayOutputStream ihdr = new ByteArrayOutputStream();
        try (DataOutputStream dos = new DataOutputStream(ihdr)) {
            dos.writeInt(width);
            dos.writeInt(height);
            dos.writeByte(8); // bit depth
            dos.writeByte(6); // color type RGBA
            dos.writeByte(0); // compression
            dos.writeByte(0); // filter
            dos.writeByte(0); // interlace
        }
        writeChunk(png, "IHDR", ihdr.toByteArray());
        writeChunk(png, "IDAT", compressed.toByteArray());
        writeChunk(png, "IEND", new byte[0]);

        Files.write(target, png.toByteArray());
    }

    private static void writeChunk(ByteArrayOutputStream out, String type, byte[] data) throws IOException {
        byte[] typeBytes = type.getBytes(StandardCharsets.US_ASCII);
        DataOutputStream dos = new DataOutputStream(out);
        dos.writeInt(data.length);
        dos.write(typeBytes);
        dos.write(data);

        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(data);
        dos.writeInt((int) crc.getValue());
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Throwable;
    }
}
