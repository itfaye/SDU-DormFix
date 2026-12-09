package kz.sdu.dormfix.service;

import kz.sdu.dormfix.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Saves uploaded photos to disk and returns the public URL to fetch them back. */
@Service
public class FileStorageService {

    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    /** The only URLs a request or comment may reference: files this service produced. */
    private static final Pattern OWN_UPLOAD = Pattern.compile(
            "^/uploads/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp|gif)$");
    private static final int MAX_PHOTOS = 5;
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

        // The Content-Type header is chosen by the client, so look at the real bytes as well.
        String ext;
        try (var in = file.getInputStream()) {
            ext = detectExtension(in.readNBytes(12));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded file", e);
        }
        if (ext == null) throw ApiException.badRequest("The file is not a valid JPEG, PNG, WEBP or GIF image");

        String name = UUID.randomUUID() + ext;
        try (var in = file.getInputStream()) {
            Files.copy(in, root.resolve(name));
        } catch (IOException e) {
            throw new IllegalStateException("Failed to save uploaded file", e);
        }
        return "/uploads/" + name;
    }

    /** Returns ".jpg", ".png", ".webp" or ".gif" from the file signature, or null for anything else. */
    static String detectExtension(byte[] h) {
        if (h.length >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF) return ".jpg";
        if (h.length >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A) return ".png";
        if (h.length >= 6 && h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8'
                && (h[4] == '7' || h[4] == '9') && h[5] == 'a') return ".gif";
        if (h.length >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') return ".webp";
        return null;
    }

    /** Removes uploaded photos from the disk (used when the requests they belong to are deleted). Never throws. */
    public void delete(java.util.Collection<String> urls) {
        for (String u : urls) {
            if (u == null || !OWN_UPLOAD.matcher(u).matches()) continue;
            try {
                Path file = root.resolve(u.substring("/uploads/".length())).normalize();
                if (file.startsWith(root)) Files.deleteIfExists(file);
            } catch (IOException | RuntimeException ignored) {
                // a photo that cannot be removed now is not worth failing the deletion
            }
        }
    }

    /**
     * Photo URLs sent by the client must be files uploaded through this service. Anything else
     * (external addresses, "javascript:" and so on) would be shown to other users, so it is rejected.
     */
    public static List<String> requireOwnUploads(List<String> urls) {
        if (urls == null || urls.isEmpty()) return List.of();
        if (urls.size() > MAX_PHOTOS) throw ApiException.badRequest("Up to " + MAX_PHOTOS + " photos");
        for (String u : urls) {
            if (u == null || !OWN_UPLOAD.matcher(u).matches()) throw ApiException.badRequest("Invalid photo link");
        }
        return List.copyOf(urls);
    }
}