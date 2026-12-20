package com.nyaysetu.backend.service;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

public class PrivateFiles {
    public record Stored(String name, String type) {}

    public static Stored store(MultipartFile file, String folder, Long owner, boolean allowPdf) throws IOException {
        String original = file.getOriginalFilename();
        if (original == null || original.length() > 240 || file.isEmpty() || file.getSize() > 5242880)
            throw new IllegalArgumentException("Choose a file up to 5 MB");
        byte[] bytes = file.getBytes();
        String header = HexFormat.of().formatHex(bytes, 0, Math.min(bytes.length, 12));
        String extension;
        if (header.startsWith("89504e470d0a1a0a")) extension = "png";
        else if (header.startsWith("ffd8ff")) extension = "jpg";
        else if (header.matches("52494646.{8}57454250")) extension = "webp";
        else if (allowPdf && header.startsWith("255044462d")) extension = "pdf";
        else throw new IllegalArgumentException("Unsupported file content");
        String lower = original.toLowerCase(Locale.ROOT);
        if (!lower.endsWith("." + extension) && !(extension.equals("jpg") && lower.endsWith(".jpeg")))
            throw new IllegalArgumentException("File extension does not match content");
        String name = UUID.randomUUID() + "." + extension;
        var dir = Files.createDirectories(Path.of("uploads", folder, owner.toString()));
        Files.write(dir.resolve(name), bytes, StandardOpenOption.CREATE_NEW);
        return new Stored(name, switch (extension) {
            case "pdf" -> "application/pdf";
            case "jpg" -> "image/jpeg";
            default -> "image/" + extension;
        });
    }

    public static ResponseEntity<?> download(String folder, Long owner, String name) {
        if (name == null || !name.matches("[a-f0-9-]{36}[.](pdf|png|jpg|webp)")) return ResponseEntity.notFound().build();
        var file = new FileSystemResource(Path.of("uploads", folder, owner.toString(), name));
        if (!file.isReadable()) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().header("Content-Disposition", "attachment")
                .header("Cache-Control", "no-store").body(file);
    }
}
