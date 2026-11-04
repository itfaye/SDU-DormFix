package kz.sdu.dormfix.service;

import kz.sdu.dormfix.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

/** Saves uploaded photos to disk and returns the public URL to fetch them back. */
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    private static final long MAX_SIZE = 10 * 1024 * 1024; // 10 MB

    private final Path root;

    public FileStorageService(@Value("${app.uploads-dir:uploads}") String dir) {
        this.root = Path.of(dir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Can't create uploads directory: " + root, e);
        }
    }

    public String store(MultipartFile file) {
        if (file.isEmpty()) throw ApiException.badRequest("Empty file");
        if (file.getSize() > MAX_SIZE) throw ApiException.badRequest("Photo is too large (max 10 MB)");
        String type = file.getContentType();
        if (type == null || !ALLOWED.contains(type)) throw ApiException.badRequest("Only JPEG, PNG, WEBP or GIF photos are allowed");

        String ext = switch (type) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".gif";
        };
        String name = UUID.randomUUID() + ext;
        try {
            Files.copy(file.getInputStream(), root.resolve(name));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to save uploaded file", e);
        }
        return "/uploads/" + name;
    }
}