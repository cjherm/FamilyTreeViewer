package cjherm.familytreeviewer.windows;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.spi.URLStreamHandlerProvider;
import java.nio.file.Path;

/**
 * Addresses {@code ftvimage:<longest side>:<file address>} for images read by {@link WindowsImaging}: opening one
 * gives the image as BMP. So JavaFX loads these formats like any other image, in the background and with its own
 * error handling. Java finds this class through {@code META-INF/services}.
 */
public final class ImageUrl extends URLStreamHandlerProvider {

    private static final String PROTOCOL = "ftvimage";

    /** The address of the image, scaled down so that no side is longer than {@code maxSide}. */
    public static String of(Path file, int maxSide) {
        return PROTOCOL + ":" + maxSide + ":" + file.toUri();
    }

    @Override
    public URLStreamHandler createURLStreamHandler(String protocol) {
        return !PROTOCOL.equals(protocol) ? null : new URLStreamHandler() {
            @Override
            protected URLConnection openConnection(URL url) {
                return new Connection(url);
            }
        };
    }

    private static final class Connection extends URLConnection {

        Connection(URL url) {
            super(url);
        }

        @Override
        public void connect() {
            // nothing to connect to: the file is read in getInputStream
        }

        @Override
        public InputStream getInputStream() throws IOException {
            String[] parts = url.toExternalForm().split(":", 3);
            BufferedImage image;
            try {
                image = WindowsImaging.read(Path.of(URI.create(parts[2])), Integer.parseInt(parts[1]));
            } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
                throw new IOException("Not an image address", e);
            }
            // 24 bits per pixel, the kind of BMP every reader knows
            BufferedImage plain = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
            Graphics2D g = plain.createGraphics();
            g.drawImage(image, 0, 0, null);
            g.dispose();
            ByteArrayOutputStream out = new ByteArrayOutputStream(plain.getWidth() * plain.getHeight() * 3 + 1024);
            ImageIO.write(plain, "bmp", out);
            return new ByteArrayInputStream(out.toByteArray());
        }
    }
}
