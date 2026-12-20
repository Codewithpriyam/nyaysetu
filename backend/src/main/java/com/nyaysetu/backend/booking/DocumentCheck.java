package com.nyaysetu.backend.booking;

import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

final class DocumentCheck {
    static void add(Booking b, MultipartFile part, jakarta.persistence.EntityManager db) {
        String name = part.getOriginalFilename();
        if (name == null || name.length() > 180 || name.matches("(?s).*[\\\\/\\p{Cntrl}].*")
                || part.isEmpty() || part.getSize() > 5 * 1024 * 1024)
            throw new ResponseStatusException(BAD_REQUEST);
        BookingContent content = new BookingContent();
        try {
            content.bytes = part.getBytes();
            if (!valid(name.toLowerCase(Locale.ROOT), content.bytes)) throw new IOException();
        } catch (IOException | RuntimeException ex) {
            throw new ResponseStatusException(BAD_REQUEST, "Invalid document");
        }
        content.id = UUID.randomUUID().toString();
        db.persist(content);
        b.files.put(content.id, name);
    }

    static boolean valid(String name, byte[] data) throws IOException {
        if (data.length < 8) return false;
        String header = HexFormat.of().formatHex(data,0,8);
        if (name.endsWith(".pdf")) return header.startsWith("255044462d");
        if (name.endsWith(".png")) return header.equals("89504e470d0a1a0a");
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return header.startsWith("ffd8ff");
        if (name.endsWith(".doc") && header.equals("d0cf11e0a1b11ae1")) {
            try (var fs = new POIFSFileSystem(new ByteArrayInputStream(data))) {
                var root = fs.getRoot();
                if (root.hasEntry("Macros") || root.hasEntry("VBA") || !root.hasEntry("WordDocument")) return false;
                try (var stream = fs.createDocumentInputStream("WordDocument")) {
                    return stream.read() == 0xec && stream.read() == 0xa5;
                }
            }
        }
        if (!name.endsWith(".docx") || !header.startsWith("504b0304")) return false;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(data))) {
            boolean word = false, types = false;
            int total = 0, count = 0;
            for (ZipEntry entry; (entry=zip.getNextEntry()) != null;) {
                String path = entry.getName();
                if (++count > 512 || path.contains("..") || path.toLowerCase(Locale.ROOT).contains("vbaproject")) return false;
                byte[] body = zip.readNBytes(20*1024*1024 - total + 1);
                if ((total += body.length) > 20*1024*1024) return false;
                if (path.equals("word/document.xml"))
                    word = new String(body, java.nio.charset.StandardCharsets.UTF_8).contains("<w:document");
                if (path.equals("[Content_Types].xml"))
                    types = new String(body, java.nio.charset.StandardCharsets.UTF_8)
                            .contains("application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml");
            }
            return word && types;
        }
    }
}
