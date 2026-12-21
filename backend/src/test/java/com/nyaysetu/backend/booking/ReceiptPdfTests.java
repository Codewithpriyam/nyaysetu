package com.nyaysetu.backend.booking;

import com.nyaysetu.backend.model.User;
import jakarta.persistence.EntityManager;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ReceiptPdfTests {
    @Autowired BookingController controller;
    @Autowired ReceiptPdfService receipts;
    @Autowired EntityManager db;
    private final User client = new User();
    private final Booking b = new Booking();

    @BeforeEach
    void fixture() {
        client.setId(81L);
        b.clientId = client.getId();
        b.id = "f842cad7-739c-4d32-948e-15b42f128da3";
        b.name = "Ananya Rao";
        b.email = "ananya.rao@example.com";
        b.advocate = "Adv. Vikram Mehta";
        b.specialization = "Civil litigation";
        b.category = "Property disputes";
        b.minutes = 45;
        b.paidAt = LocalDateTime.of(2026, 12, 18, 15, 25);
        b.scheduledAt = b.paidAt.plusDays(2);
        b.amount = 152575;
        b.orderId = "order_Example123456";
        b.paymentId = "pay_Example123456";
        b.refund = "PROCESSED";
        b.refundId = "rfnd_Example123456";
        b.problem = b.mobile = b.address = b.meeting = "PRIVATE_FIELD";
        db.persist(b);
    }

    @Test
    void downloadsValidA4ReceiptAndWritesFictionalPreview() throws IOException {
        var response = controller.receipt(client, b.id);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        var headers = response.getHeaders();
        assertEquals(MediaType.APPLICATION_PDF, headers.getContentType());
        assertEquals("no-store", headers.getCacheControl());
        assertTrue(headers.getContentDisposition().isAttachment());
        assertEquals("NyayaSetu_Receipt_" + b.id + ".pdf", headers.getContentDisposition().getFilename());
        byte[] bytes = response.getBody();
        assertNotNull(bytes);
        try (var pdf = Loader.loadPDF(bytes)) {
            assertEquals(1, pdf.getNumberOfPages());
            var page = pdf.getPage(0).getMediaBox();
            assertEquals(PDRectangle.A4.getWidth(), page.getWidth(), 0.01);
            assertEquals(PDRectangle.A4.getHeight(), page.getHeight(), 0.01);
            String text = new PDFTextStripper().getText(pdf);
            for (String field : new String[]{"PAYMENT RECEIPT", "TEST PAYMENT", "do not represent actual money",
                    b.name, b.email, b.advocate, b.specialization, b.category, b.id, "45 minutes",
                    "18 Dec 2026, 03:25 PM IST", "20 Dec 2026", b.orderId, b.paymentId,
                    "ORIGINAL AMOUNT PAID", "\u20B9 1,525.75", "Refund status", b.refund, b.refundId}) {
                assertTrue(text.contains(field), field);
            }
            assertFalse(text.contains("PRIVATE_FIELD"));
        }
        Files.write(Path.of("target", "receipt-preview.pdf"), bytes);
    }

    @Test
    void rejectsUnpaidBooking() {
        b.paidAt = null;
        assertNotFound();
    }

    @Test
    void concealsBookingFromAnotherClient() {
        client.setId(82L);
        assertNotFound();
    }

    private void assertNotFound() {
        var error = assertThrows(ResponseStatusException.class, () -> controller.receipt(client, b.id));
        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
    }

    @Test
    void preservesLongIdsAcrossPagesWithMissingOptionalFields() throws IOException {
        b.scheduledAt = null;
        b.refund = b.refundId = b.specialization = null;
        b.name = "W".repeat(250);
        b.email = "M".repeat(232) + "@example.com";
        b.orderId = "order_" + "Q".repeat(245);
        b.paymentId = "pay_" + "Z".repeat(245);
        try (var pdf = Loader.loadPDF(controller.receipt(client, b.id).getBody())) {
            assertTrue(pdf.getNumberOfPages() > 1);
            String text = new PDFTextStripper().getText(pdf);
            assertTrue(text.contains("No status recorded"));
            assertFalse(text.contains("Refund ID"));
            assertFalse(text.contains("Scheduled for"));
            assertTrue(text.contains("order_"));
            assertTrue(text.contains("pay_"));
            assertEquals(245, text.chars().filter(c -> c == 'Q').count());
            assertEquals(245, text.chars().filter(c -> c == 'Z').count());
        }
    }

    @Test
    void embedsShapedIndianNamesAlongsideArtwork() throws IOException {
        b.name = "अनन्या शर्मा";
        b.advocate = "அருண் குமார்";
        try (var pdf = Loader.loadPDF(controller.receipt(client, b.id).getBody())) {
            var resources = pdf.getPage(0).getResources();
            int images = 0;
            for (var key : resources.getXObjectNames()) {
                if (resources.getXObject(key) instanceof PDImageXObject image) {
                    assertTrue(image.getWidth() > 40);
                    images++;
                }
            }
            assertEquals(3, images);
        }
    }

    @Test
    void unsupportedGlyphFailsWithoutLeakingDetails() {
        b.name = "Confidential \uD83D\uDE80";
        assertThrows(IOException.class, () -> receipts.generateReceipt(b));
        var response = controller.receipt(client, b.id);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNull(response.getBody());
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertFalse(response.getHeaders().getContentDisposition().isAttachment());
    }
}