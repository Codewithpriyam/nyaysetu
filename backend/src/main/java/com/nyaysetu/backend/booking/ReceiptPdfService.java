package com.nyaysetu.backend.booking;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.AttributedString;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import javax.imageio.ImageIO;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Service;

@Service
public class ReceiptPdfService {
    private static final Color NAVY = new Color(0x0B1426);
    private static final Color GOLD = new Color(0xC9A45C);
    private static final Color IVORY = new Color(0xFAF7EF);
    private static final Color INK = new Color(0x252525);
    private static final Color GREEN = new Color(0x15803D);
    private static final float WIDTH = PDRectangle.A4.getWidth();
    private static final float HEIGHT = PDRectangle.A4.getHeight();
    private static final float LEFT = 42;
    private static final float RIGHT = WIDTH - LEFT;
    private static final float VALUE_X = 198;
    private static final float SIZE = 10.5f;
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd MMM uuuu, hh:mm a 'IST'", Locale.ENGLISH);
    private static final FontRenderContext METRICS = new FontRenderContext(null, true, true);

    public byte[] generateReceipt(Booking booking) throws IOException {
        Objects.requireNonNull(booking, "booking");
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.getDocumentInformation().setTitle("NyayaSetu | Test payment receipt");
            try (Receipt receipt = new Receipt(document)) {
                receipt.render(booking);
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private static InputStream resource(String path) throws IOException {
        InputStream stream = ReceiptPdfService.class.getResourceAsStream("/" + path);
        if (stream == null) throw new IOException("Missing receipt resource " + path);
        return stream;
    }

    private static String date(LocalDateTime time) {
        // Booking.now() already uses Asia/Kolkata.
        return time == null ? null : DATE.format(time);
    }

    private static boolean present(String value) {
        return value != null && !value.isBlank();
    }

    // PDFBox fonts and images belong to one document only.
    private static final class Receipt implements AutoCloseable {
        private final PDDocument document;
        private final PDType0Font sans;
        private final PDType0Font serif;
        private final Map<String, Font> shapingFonts = new HashMap<>();
        private PDPageContentStream canvas;
        private float y;
        private String section;

        Receipt(PDDocument document) throws IOException {
            this.document = document;
            try (InputStream regular = resource("fonts/receipt/NotoSans-Regular.ttf");
                 InputStream display = resource("fonts/receipt/NotoSerif-Regular.ttf")) {
                sans = PDType0Font.load(document, regular);
                serif = PDType0Font.load(document, display);
            }
        }

        void render(Booking b) throws IOException {
            page();
            try (InputStream input = resource("branding/lady-justice.png")) {
                BufferedImage image = ImageIO.read(input);
                if (image == null) throw new IOException("Invalid Lady Justice artwork");
                PDImageXObject art = LosslessFactory.createFromImage(document, image);
                float scale = Math.min(148f / art.getWidth(), 123f / art.getHeight());
                float w = art.getWidth() * scale;
                float h = art.getHeight() * scale;
                canvas.drawImage(art, RIGHT - w, HEIGHT - 135, w, h);
            }
            boolean recorded = b.paidAt != null || present(b.paymentId);
            String amount = "\u20B9 " + String.format(Locale.ROOT, "%,.2f", BigDecimal.valueOf(b.amount, 2));
            box(LEFT, 214, RIGHT - LEFT, 73, NAVY);
            box(LEFT, 214, 4, 73, GOLD);
            text(sans, 9, GOLD, 61, 237, recorded ? "ORIGINAL AMOUNT PAID" : "BOOKING AMOUNT");
            text(sans, 11, IVORY, 61, 261, !recorded ? "Payment unconfirmed"
                    : b.paidAt == null ? "Payment date unavailable" : "Paid on " + date(b.paidAt));
            float size = Math.min(26, 252000 / sans.getStringWidth(amount));
            text(sans, size, IVORY, RIGHT - 18 - width(amount, size), 261, amount);

            y = 314;
            heading("01    Client & advocate");
            row("Client name", b.name);
            row("Client email", b.email);
            row("Advocate", b.advocate);
            row("Specialization", b.specialization);
            y += 15;
            heading("02    Consultation");
            row("Booking ID", b.id);
            row("Category", b.category);
            row("Duration", b.minutes > 0 ? b.minutes + " minutes" : null);
            if (b.scheduledAt != null) row("Scheduled for", date(b.scheduledAt));
            y += 15;
            heading("03    Transaction");
            row("Razorpay order ID", b.orderId);
            row("Razorpay payment ID", b.paymentId);
            row("Refund status", present(b.refund) ? b.refund : "No status recorded");
            if (present(b.refundId)) row("Refund ID", b.refundId);
        }

        private void page() throws IOException {
            close();
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            canvas = new PDPageContentStream(document, page);
            int number = document.getNumberOfPages();
            box(0, 0, WIDTH, HEIGHT, IVORY);
            watermark();
            box(0, 0, WIDTH, 136, NAVY);
            box(0, 7, WIDTH, 1, GOLD);
            box(0, 135, WIDTH, 3, GOLD);
            text(serif, 37, IVORY, LEFT, 73, "NyayaSetu");
            text(sans, 11, GOLD, LEFT + 2, 100, "Bridging Justice and Accessibility.");
            text(serif, 21, NAVY, LEFT, 177, "PAYMENT RECEIPT");
            box(RIGHT - 114, 155, 114, 26, GOLD);
            text(sans, 10, NAVY, RIGHT - 94, 172, "TEST PAYMENT");
            text(sans, 10, INK, LEFT, 198, "Test payments do not represent actual money transferred.");
            box(LEFT, 766, RIGHT - LEFT, 1, GOLD);
            text(serif, 12, NAVY, LEFT, 790, "www.nyayasetu.website");
            text(sans, 9, INK, LEFT, 809, "This computer-generated receipt requires no signature.");
            text(sans, 9, NAVY, RIGHT - 39, 809, "Page " + number);
            y = 230;
        }

        private void watermark() throws IOException {
            float x = WIDTH / 2;
            canvas.setStrokingColor(new Color(0xF1EBDC));
            canvas.setLineWidth(4);
            line(x, 408, x, 580);
            line(x - 93, 435, x + 93, 435);
            line(x - 37, 581, x + 37, 581);
            line(x - 51, 590, x + 51, 590);
            for (float center : new float[]{x - 85, x + 85}) {
                line(center, 435, center - 39, 513);
                line(center, 435, center + 39, 513);
                line(center - 39, 513, center + 39, 513);
                canvas.curveTo(center + 29, HEIGHT - 553, center - 29, HEIGHT - 553,
                        center - 39, HEIGHT - 513);
            }
            canvas.stroke();
        }

        private void line(float x, float top, float endX, float endTop) throws IOException {
            canvas.moveTo(x, HEIGHT - top);
            canvas.lineTo(endX, HEIGHT - endTop);
        }

        private void heading(String title) throws IOException {
            if (y + 50 > 750) page();
            section = title;
            text(serif, 14, NAVY, LEFT, y, title);
            box(LEFT, y + 8, RIGHT - LEFT, 0.7f, GOLD);
            y += 29;
        }

        private void row(String label, String raw) throws IOException {
            String value = present(raw) ? Normalizer.normalize(raw, Normalizer.Form.NFC)
                    .replaceAll("[\\r\\n\\t]+", " ") : "Not recorded";
            boolean shaped = value.codePoints().anyMatch(cp -> cp >= 0x900 && cp <= 0xd7f);
            Color color = "Refund status".equals(label) && "PROCESSED".equals(value) ? GREEN : INK;
            if (shaped) {
                shapedRow(label, value, color);
            } else {
                int start = 0;
                while (start < value.length()) {
                    int end = start;
                    int space = -1;
                    float length = 0;
                    while (end < value.length()) {
                        int cp = value.codePointAt(end);
                        try {
                            length += width(Character.toString(cp), SIZE);
                        } catch (IllegalArgumentException e) {
                            throw unsupported(cp);
                        }
                        if (length > RIGHT - VALUE_X) break;
                        end += Character.charCount(cp);
                        if (cp == ' ') space = end;
                    }
                    if (end < value.length() && space > start) end = space;
                    startLine(label, start > 0);
                    text(sans, SIZE, color, VALUE_X, y, value.substring(start, end));
                    y += 17;
                    start = end;
                }
            }
            y += 8;
        }

        private void startLine(String label, boolean continued) throws IOException {
            if (y > 745) {
                page();
                heading(section);
                text(sans, 10, NAVY, LEFT, y, label + (continued ? " (cont.)" : ""));
            } else if (!continued) {
                text(sans, 10, NAVY, LEFT, y, label);
            }
        }

        // Use Java's OpenType shaping for Indic clusters. Only these lines are rasterized.
        private void shapedRow(String label, String value, Color color) throws IOException {
            AttributedString content = new AttributedString(value);
            Font previous = null;
            for (int i = 0; i < value.length();) {
                int cp = value.codePointAt(i);
                String script = switch (Character.UnicodeScript.of(cp)) {
                    case DEVANAGARI -> "Devanagari";
                    case BENGALI -> "Bengali";
                    case GURMUKHI -> "Gurmukhi";
                    case GUJARATI -> "Gujarati";
                    case ORIYA -> "Oriya";
                    case TAMIL -> "Tamil";
                    case TELUGU -> "Telugu";
                    case KANNADA -> "Kannada";
                    case MALAYALAM -> "Malayalam";
                    default -> "";
                };
                boolean join = cp == 0x200c || cp == 0x200d;
                Font font = join && previous != null ? previous : font(script);
                if (!join && !font.canDisplay(cp)) throw unsupported(cp);
                int end = i + Character.charCount(cp);
                content.addAttribute(TextAttribute.FONT, font, i, end);
                previous = font;
                i = end;
            }
            LineBreakMeasurer lines = new LineBreakMeasurer(content.getIterator(), METRICS);
            while (lines.getPosition() < value.length()) {
                startLine(label, lines.getPosition() > 0);
                TextLayout layout = lines.nextLayout(RIGHT - VALUE_X - 6);
                int scale = 4;
                var bounds = layout.getPixelBounds(METRICS, 0, 0);
                if (!bounds.isEmpty()) {
                    BufferedImage image = new BufferedImage((bounds.width + 4) * scale,
                            (bounds.height + 4) * scale, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D graphics = image.createGraphics();
                    try {
                        graphics.scale(scale, scale);
                        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                                RenderingHints.VALUE_FRACTIONALMETRICS_ON);
                        graphics.setColor(color);
                        layout.draw(graphics, 2 - bounds.x, 2 - bounds.y);
                    } finally {
                        graphics.dispose();
                    }
                    canvas.drawImage(LosslessFactory.createFromImage(document, image),
                            VALUE_X + bounds.x - 2, HEIGHT - y - bounds.y - bounds.height - 2,
                            bounds.width + 4, bounds.height + 4);
                }
                y += Math.max(18, layout.getAscent() + layout.getDescent() + 2);
            }
        }

        private Font font(String script) throws IOException {
            Font font = shapingFonts.get(script);
            if (font == null) {
                try (InputStream in = resource("fonts/receipt/NotoSans" + script + "-Regular.ttf")) {
                    font = Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(SIZE);
                    shapingFonts.put(script, font);
                } catch (FontFormatException e) {
                    throw new IOException("Invalid receipt font", e);
                }
            }
            return font;
        }

        private IOException unsupported(int cp) {
            return new IOException("Unsupported receipt character U+%04X".formatted(cp));
        }

        private float width(String value, float size) throws IOException {
            return sans.getStringWidth(value) * size / 1000;
        }

        private void box(float x, float top, float w, float h, Color color) throws IOException {
            canvas.setNonStrokingColor(color);
            canvas.addRect(x, HEIGHT - top - h, w, h);
            canvas.fill();
        }

        private void text(PDType0Font font, float size, Color color, float x, float top, String value)
                throws IOException {
            canvas.beginText();
            canvas.setNonStrokingColor(color);
            canvas.setFont(font, size);
            canvas.newLineAtOffset(x, HEIGHT - top);
            canvas.showText(value);
            canvas.endText();
        }

        @Override
        public void close() throws IOException {
            if (canvas != null) {
                canvas.close();
                canvas = null;
            }
        }
    }
}

