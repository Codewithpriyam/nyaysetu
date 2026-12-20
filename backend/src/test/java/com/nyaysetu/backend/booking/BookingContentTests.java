package com.nyaysetu.backend.booking;

import org.junit.jupiter.api.Test;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import java.io.*;
import java.time.LocalDateTime;
import java.util.zip.*;
import static org.junit.jupiter.api.Assertions.*;

class BookingContentTests {
    @Test void wordContainersNeedWordContent() throws Exception {
        var out = new ByteArrayOutputStream();
        try (var fs = new POIFSFileSystem()) {
            fs.createDocument(new ByteArrayInputStream(new byte[]{(byte)0xec,(byte)0xa5}),"WordDocument");
            fs.writeFilesystem(out);
        }
        assertTrue(DocumentCheck.valid("file.doc",out.toByteArray()));
        assertFalse(DocumentCheck.valid("file.docx",out.toByteArray()));
        out.reset();
        try (var zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("<Override ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>".getBytes());
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write("<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"/>".getBytes());
        }
        assertTrue(DocumentCheck.valid("file.docx",out.toByteArray()));
        assertFalse(DocumentCheck.valid("file.doc",out.toByteArray()));
    }

    @Test void emailContainsIstJoinButtonAndEscapedClientFields() {
        var b = new Booking();
        b.name = "Client <script>";
        b.advocate = "Selected advocate";
        b.specialization = "Civil law";
        b.id = "example";
        b.scheduledAt = LocalDateTime.of(2030,1,1,14,30);
        b.minutes = 20;
        b.meeting = "https://meet.google.com/abc-defg-hij";
        var body = MailTemplate.render(b,MailEvent.Kind.SCHEDULED,"https://site.example",false).html();
        assertTrue(body.contains("02:30 PM IST"));
        assertTrue(body.contains("JOIN MEETING"));
        assertTrue(body.contains(b.meeting));
        assertTrue(body.contains(b.specialization));
        assertFalse(body.contains("<script>"));
        b.reason = "Conflict";
        assertFalse(MailTemplate.render(b,MailEvent.Kind.REJECTED,"https://site.example",false).html().contains(b.meeting));
    }
}
