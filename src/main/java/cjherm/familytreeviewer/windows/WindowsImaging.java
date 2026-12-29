package cjherm.familytreeviewer.windows;

import com.sun.jna.Function;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;
import com.sun.jna.WString;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.UUID;

/**
 * Reads images JavaFX does not know (TIFF, WebP, AVIF, JPEG XL, camera RAW) with the decoders of Windows (Windows
 * Imaging Component, called through JNA). TIFF is part of Windows; the others are extensions from the Microsoft
 * Store, most of them installed with Windows 11. Without the decoder reading fails with an {@link IOException}.
 * <p>
 * Of several pages only the first is read. The image is turned upright according to its stored orientation, and
 * transparent parts become white. May be called on any thread.
 */
public final class WindowsImaging {

    private static final Pointer FACTORY_CLASS = guid("cacaf262-9370-4615-a13b-9f5539da4c0a");
    private static final Pointer FACTORY_INTERFACE = guid("ec5ec8a9-c395-4314-9c77-54d7a935ff70");
    private static final Pointer FORMAT_32BPP_BGRA = guid("6fddc324-4e03-4bfe-b185-3d77768dc90f");

    private static final int CLSCTX_INPROC_SERVER = 1;
    private static final int GENERIC_READ = 0x80000000;
    private static final int SCALE_FANT = 3;
    private static final short VT_UI2 = 18;

    // positions of the methods in the COM interfaces (wincodec.h)
    private static final int RELEASE = 2;
    private static final int FACTORY_DECODER_FROM_FILE = 3;
    private static final int FACTORY_CONVERTER = 10;
    private static final int FACTORY_SCALER = 11;
    private static final int DECODER_FRAME = 13;
    private static final int SOURCE_SIZE = 3;
    private static final int SOURCE_COPY_PIXELS = 7;
    private static final int FRAME_METADATA = 8;
    private static final int INITIALIZE = 8;
    private static final int METADATA_BY_NAME = 5;

    private static final float JPEG_QUALITY = 0.92f;

    private WindowsImaging() {
    }

    /**
     * Reads an image, scaled down so that no side is longer than {@code maxSide}.
     *
     * @throws IOException if Windows has no decoder for the format or the file cannot be read
     */
    public static BufferedImage read(Path file, int maxSide) throws IOException {
        return read(file, maxSide, 0, true);
    }

    /**
     * Like {@link #read(Path, int)}, then turned.
     *
     * @param quarterTurns how often to turn the image by 90° clockwise (0..3)
     * @param upright      whether to follow the orientation stored in the file first
     */
    static BufferedImage read(Path file, int maxSide, int quarterTurns, boolean upright) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IOException("Image file not found");
        }
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            throw new IOException("Image format needs Windows");
        }
        try {
            // S_OK/S_FALSE: must be balanced; an error means the thread already uses COM in another mode (FX thread)
            boolean initialized = Ole32.INSTANCE.CoInitializeEx(null, 0) >= 0;
            try {
                return turned(readWithCom(file, maxSide, upright), quarterTurns);
            } finally {
                if (initialized) {
                    Ole32.INSTANCE.CoUninitialize();
                }
            }
        } catch (LinkageError e) {
            throw new IOException("Native access failed", e);
        }
    }

    /** Writes an image Windows can read as a JPEG file (for programs that do not know its format). */
    public static void convertToJpeg(Path source, Path target, int maxSide) throws IOException {
        BufferedImage image = read(source, maxSide);
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (OutputStream file = Files.newOutputStream(target);
             ImageOutputStream out = ImageIO.createImageOutputStream(file)) {
            ImageWriteParam quality = writer.getDefaultWriteParam();
            quality.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            quality.setCompressionQuality(JPEG_QUALITY);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), quality);
        } finally {
            writer.dispose();
        }
    }

    private static BufferedImage readWithCom(Path file, int maxSide, boolean upright) throws IOException {
        Deque<Pointer> objects = new ArrayDeque<>();
        try {
            PointerByReference out = new PointerByReference();
            check(Ole32.INSTANCE.CoCreateInstance(FACTORY_CLASS, null, CLSCTX_INPROC_SERVER, FACTORY_INTERFACE, out),
                    "factory");
            Pointer factory = keep(objects, out);
            call(factory, FACTORY_DECODER_FROM_FILE, "decoder", new WString(file.toAbsolutePath().toString()), null,
                    GENERIC_READ, 0, out);
            Pointer decoder = keep(objects, out);
            call(decoder, DECODER_FRAME, "frame", 0, out);
            Pointer frame = keep(objects, out);
            int orientation = upright ? orientation(frame) : 1;

            IntByReference w = new IntByReference();
            IntByReference h = new IntByReference();
            call(frame, SOURCE_SIZE, "size", w, h);
            int width = w.getValue();
            int height = h.getValue();
            if (width <= 0 || height <= 0) {
                throw new IOException("Image without size");
            }

            Pointer source = frame;
            double scale = Math.min(1, (double) maxSide / Math.max(width, height));
            if (scale < 1) {
                width = Math.max(1, (int) Math.round(width * scale));
                height = Math.max(1, (int) Math.round(height * scale));
                call(factory, FACTORY_SCALER, "scaler", out);
                Pointer scaler = keep(objects, out);
                call(scaler, INITIALIZE, "scaling", source, width, height, SCALE_FANT);
                source = scaler;
            }
            call(factory, FACTORY_CONVERTER, "converter", out);
            Pointer converter = keep(objects, out);
            call(converter, INITIALIZE, "conversion", source, FORMAT_32BPP_BGRA, 0, null, 0.0, 0);

            int[] pixels = new int[Math.multiplyExact(width, height)];
            call(converter, SOURCE_COPY_PIXELS, "pixels", null, width * 4, Math.multiplyExact(pixels.length, 4), pixels);
            return upright(pixels, width, height, orientation);
        } catch (ArithmeticException e) {
            throw new IOException("Image too large", e);
        } finally {
            while (!objects.isEmpty()) {
                invoke(objects.pop(), RELEASE);
            }
        }
    }

    /** The EXIF orientation (1–8); 1 if there is none. */
    private static int orientation(Pointer frame) {
        PointerByReference out = new PointerByReference();
        if (invoke(frame, FRAME_METADATA, out) < 0) {
            return 1;
        }
        Pointer metadata = out.getValue();
        try {
            PropVariant value = new PropVariant();
            int result = invoke(metadata, METADATA_BY_NAME, new WString("System.Photo.Orientation"), value);
            if (result < 0) {
                return 1;
            }
            int orientation = value.type == VT_UI2 ? (int) (value.value & 0xFFFF) : 1;
            Ole32.INSTANCE.PropVariantClear(value);
            return orientation >= 1 && orientation <= 8 ? orientation : 1;
        } finally {
            invoke(metadata, RELEASE);
        }
    }

    /** The image turned by 90° clockwise, {@code quarterTurns} times (0..3). */
    static BufferedImage turned(BufferedImage image, int quarterTurns) {
        int orientation = switch (quarterTurns) { // the EXIF orientation that asks for this turn
            case 1 -> 6;
            case 2 -> 3;
            case 3 -> 8;
            default -> 1;
        };
        if (orientation == 1) {
            return image;
        }
        int width = image.getWidth();
        int height = image.getHeight();
        return upright(image.getRGB(0, 0, width, height, null, 0, width), width, height, orientation);
    }

    /** Turns and mirrors the pixels (ARGB) as the EXIF orientation says and puts them on white. */
    static BufferedImage upright(int[] pixels, int width, int height, int orientation) {
        boolean swapped = orientation >= 5;
        int targetWidth = swapped ? height : width;
        int targetHeight = swapped ? width : height;
        BufferedImage image = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        int[] row = new int[targetWidth];
        for (int y = 0; y < targetHeight; y++) {
            for (int x = 0; x < targetWidth; x++) {
                int sx = switch (orientation) {
                    case 2, 3 -> width - 1 - x;
                    case 5, 6 -> y;
                    case 7, 8 -> width - 1 - y;
                    default -> x;
                };
                int sy = switch (orientation) {
                    case 3, 4 -> height - 1 - y;
                    case 5, 8 -> x;
                    case 6, 7 -> height - 1 - x;
                    default -> y;
                };
                row[x] = onWhite(pixels[sy * width + sx]);
            }
            image.setRGB(0, y, targetWidth, 1, row, 0, targetWidth);
        }
        return image;
    }

    private static int onWhite(int argb) {
        int alpha = argb >>> 24;
        if (alpha == 255) {
            return argb;
        }
        int white = 255 * (255 - alpha);
        int r = (((argb >> 16) & 0xFF) * alpha + white) / 255;
        int g = (((argb >> 8) & 0xFF) * alpha + white) / 255;
        int b = ((argb & 0xFF) * alpha + white) / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    // --- COM ---------------------------------------------------------------------

    private static Pointer keep(Deque<Pointer> objects, PointerByReference created) {
        Pointer object = created.getValue();
        objects.push(object);
        return object;
    }

    private static void call(Pointer object, int method, String step, Object... args) throws IOException {
        check(invoke(object, method, args), step);
    }

    private static int invoke(Pointer object, int method, Object... args) {
        Pointer table = object.getPointer(0);
        Function function = Function.getFunction(table.getPointer((long) method * Native.POINTER_SIZE),
                Function.ALT_CONVENTION);
        Object[] all = new Object[args.length + 1];
        all[0] = object;
        System.arraycopy(args, 0, all, 1, args.length);
        return function.invokeInt(all);
    }

    private static void check(int result, String step) throws IOException {
        if (result < 0) {
            throw new IOException("Windows cannot read the image (" + step + ": 0x" + Integer.toHexString(result) + ")");
        }
    }

    /** A GUID in Windows' memory layout: the first three parts little-endian, the rest as written. */
    private static Pointer guid(String text) {
        UUID uuid = UUID.fromString(text);
        long high = uuid.getMostSignificantBits();
        com.sun.jna.Memory memory = new com.sun.jna.Memory(16);
        memory.setInt(0, (int) (high >>> 32));
        memory.setShort(4, (short) (high >>> 16));
        memory.setShort(6, (short) high);
        memory.setLong(8, Long.reverseBytes(uuid.getLeastSignificantBits()));
        return memory;
    }

    /** Windows' PROPVARIANT, as far as it is needed here (24 bytes on 64-bit Windows). */
    @Structure.FieldOrder({"type", "reserved1", "reserved2", "reserved3", "value", "value2"})
    public static class PropVariant extends Structure {
        public short type;
        public short reserved1;
        public short reserved2;
        public short reserved3;
        public long value;
        public Pointer value2;
    }

    private interface Ole32 extends StdCallLibrary {
        Ole32 INSTANCE = Native.load("ole32", Ole32.class);

        int CoInitializeEx(Pointer reserved, int mode);

        void CoUninitialize();

        int CoCreateInstance(Pointer classId, Pointer outer, int context, Pointer interfaceId, PointerByReference out);

        int PropVariantClear(PropVariant value);
    }
}
