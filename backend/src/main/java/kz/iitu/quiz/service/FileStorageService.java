package kz.iitu.quiz.service;

import kz.iitu.quiz.exception.InvalidFileException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Stores question images on disk under {@code app.upload-dir}. Files get a random UUID name — the
 * user's original file name is only used to read its extension for validation, never as a path.
 */
@Slf4j
@Service
public class FileStorageService {

    public static final String URL_PREFIX = "/uploads/";
    public static final long MAX_SIZE_BYTES = 5L * 1024 * 1024;

    /** Allowed Content-Type → allowed extensions. */
    static final Map<String, Set<String>> ALLOWED = Map.of(
            "image/png", Set.of("png"),
            "image/jpeg", Set.of("jpg", "jpeg"),
            "image/webp", Set.of("webp"),
            "image/gif", Set.of("gif"));

    private static final Pattern STORED_NAME =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(png|jpg|jpeg|webp|gif)$");

    private final Path root;

    public FileStorageService(@Value("${app.upload-dir:uploads}") String uploadDir) {
        this.root = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create upload directory " + root, e);
        }
    }

    public Path getRoot() {
        return root;
    }

    /** Throws {@link InvalidFileException} unless the file is a PNG/JPEG/WEBP/GIF image up to 5 MB. */
    public String validateImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("validation.image.empty");
        }
        if (file.getSize() > MAX_SIZE_BYTES) {
            throw new InvalidFileException("validation.image.tooLarge", MAX_SIZE_BYTES / (1024 * 1024));
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        Set<String> extensions = ALLOWED.get(contentType);
        String extension = extensionOf(file.getOriginalFilename());
        if (extensions == null || !extensions.contains(extension)) {
            throw new InvalidFileException("validation.image.type");
        }
        if (!hasImageSignature(file, contentType)) {
            throw new InvalidFileException("validation.image.invalid");
        }
        return extension;
    }

    /** Validates and saves the image; returns its public URL ({@code /uploads/<uuid>.<ext>}). */
    public String storeImage(MultipartFile file) {
        String extension = validateImage(file);
        String name = UUID.randomUUID() + "." + extension;
        Path target = root.resolve(name).normalize();
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new InvalidFileException("validation.image.saveFailed");
        }
        return URL_PREFIX + name;
    }

    /**
     * Copies an uploaded image to a new name, so two quizzes never share (and delete) one file.
     * Bundled pictures ({@code /images/...}) are shared as they are; a missing upload gives {@code null}.
     */
    public String copy(String url) {
        Path source = storedFile(url);
        if (source == null) {
            return url;
        }
        if (!Files.exists(source)) {
            return null;
        }
        String name = source.getFileName().toString();
        String copy = UUID.randomUUID() + name.substring(name.lastIndexOf('.'));
        try {
            Files.copy(source, root.resolve(copy));
        } catch (IOException e) {
            throw new InvalidFileException("validation.image.saveFailed");
        }
        return URL_PREFIX + copy;
    }

    /** The file behind {@code /uploads/<name>}, or {@code null} for any other URL. */
    private Path storedFile(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) {
            return null;
        }
        String name = url.substring(URL_PREFIX.length());
        if (!STORED_NAME.matcher(name).matches()) {
            return null;
        }
        Path file = root.resolve(name).normalize();
        return file.startsWith(root) ? file : null;
    }

    /** Deletes a previously stored file; URLs that don't point to our upload folder are ignored. */
    public void delete(String url) {
        Path file = storedFile(url);
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            log.warn("Could not delete {}: {}", file, e.getMessage());
        }
    }

    static String extensionOf(String filename) {
        if (filename == null) {
            return "";
        }
        int dot = filename.lastIndexOf('.');
        return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT).trim();
    }

    /** Magic-byte check so a renamed text file with a fake Content-Type is rejected. */
    private static boolean hasImageSignature(MultipartFile file, String contentType) {
        byte[] head = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.readNBytes(head, 0, head.length);
        } catch (IOException e) {
            return false;
        }
        return switch (contentType) {
            case "image/png" -> read >= 8 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G';
            case "image/jpeg" -> read >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
            case "image/gif" -> read >= 4 && head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8';
            case "image/webp" -> read >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F'
                    && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P';
            default -> false;
        };
    }
}
