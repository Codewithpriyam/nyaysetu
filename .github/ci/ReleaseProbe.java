package com.nyaysetu.backend.booking;

import com.github.luben.zstd.Zstd;
import net.jpountz.lz4.LZ4Factory;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.xerial.snappy.Snappy;

import java.awt.image.BufferedImage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;

// Compiled outside the application. Run against the actual image's JRE and packaged libraries.
public final class ReleaseProbe {
    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("http")) {
            verifyHttp();
            return;
        }
        require(Runtime.version().feature() == 17, "Expected Java 17");
        verifyReceipt();
        verifyCodecs();
    }

    private static void verifyReceipt() throws Exception {
        var booking = new Booking();
        booking.id = "ci-fictional";
        booking.name = "अनन्या शर्मा";
        booking.advocate = "அருண் குமார்";
        booking.email = "ci@example.invalid";
        booking.amount = 152575;
        booking.minutes = 45;
        booking.paidAt = LocalDateTime.of(2026, 1, 8, 11, 30);
        byte[] bytes = new ReceiptPdfService().generateReceipt(booking);
        try (var pdf = Loader.loadPDF(bytes)) {
            require(pdf.getNumberOfPages() == 1, "Unexpected page count");
            String text = new PDFTextStripper().getText(pdf);
            require(text.contains("PAYMENT RECEIPT") && text.contains("TEST PAYMENT")
                    && text.contains("₹ 1,525.75"), "Receipt text or currency missing");
            var resources = pdf.getPage(0).getResources();
            int labels = 0;
            boolean artwork = false;
            for (var key : resources.getXObjectNames()) {
                if (!(resources.getXObject(key) instanceof PDImageXObject image)) continue;
                if (image.getWidth() == 900 && image.getHeight() == 890) {
                    artwork = true;
                } else {
                    require(hasInk(image.getImage()), "Blank shaped name");
                    labels++;
                }
            }
            require(artwork && labels == 2, "Missing artwork or Indian-script name");
        }
        System.out.println("PDFBox, headless font rendering, Devanagari and Tamil passed");
    }

    private static boolean hasInk(BufferedImage image) {
        int ink = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int pixel = image.getRGB(x, y);
                if ((pixel >>> 24) > 128 && (pixel & 255) < 160) ink++;
            }
        }
        return image.getWidth() > 40 && ink > 100;
    }

    private static void verifyCodecs() throws Exception {
        byte[] data = "fictional-event-42".repeat(256).getBytes(StandardCharsets.UTF_8);
        var lz4 = LZ4Factory.nativeInstance();
        byte[] compressed = lz4.fastCompressor().compress(data);
        require(Arrays.equals(data, lz4.fastDecompressor().decompress(compressed, data.length)), "LZ4");
        require(Arrays.equals(data, Snappy.uncompress(Snappy.compress(data))), "Snappy");
        require(Arrays.equals(data, Zstd.decompress(Zstd.compress(data), data.length)), "Zstd");
        System.out.println("Native LZ4, Snappy and Zstandard round trips passed");
    }

    private static void verifyHttp() throws Exception {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        for (String path : new String[]{"/bookings", "/bookings/ci-fictional/receipt",
                "/payments/razorpay/webhook", "/email/resend/webhook"}) {
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8080/api/v1" + path))
                    .timeout(Duration.ofSeconds(10));
            if (path.endsWith("/webhook")) {
                request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}"));
            }
            var response = client.send(request.build(), HttpResponse.BodyHandlers.discarding());
            require(response.statusCode() == 401, path + " expected 401, received " + response.statusCode());
            var headers = response.headers();
            require(headers.firstValue("X-Frame-Options").orElse("").equals("DENY"), "Frame policy");
            require(headers.firstValue("X-Content-Type-Options").orElse("").equals("nosniff"), "MIME policy");
            require(headers.firstValue("Content-Security-Policy").orElse("").contains("default-src 'self'"), "CSP");
            require(headers.firstValue("Referrer-Policy").orElse("").equals("strict-origin-when-cross-origin"),
                    "Referrer policy");
            System.out.println(path + " returned 401 with security headers");
        }
    }

    private static void require(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
