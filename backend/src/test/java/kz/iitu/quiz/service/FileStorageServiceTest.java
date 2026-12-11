package kz.iitu.quiz.service;

import kz.iitu.quiz.exception.InvalidFileException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageServiceTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0};

    @TempDir
    Path dir;
    private FileStorageService storage;

    @BeforeEach
    void setUp() {
        storage = new FileStorageService(dir.toString());
    }

    @Test
    void storesImageUnderRandomUuidName() throws Exception {
        MockMultipartFile file = new MockMultipartFile("image", "../../etc/My Photo.PNG", "image/png", PNG);

        String url = storage.storeImage(file);

        assertThat(url).matches("/uploads/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.png");
        assertThat(url).doesNotContain("Photo").doesNotContain("..");
        Path stored = dir.resolve(url.substring("/uploads/".length()));
        assertThat(Files.readAllBytes(stored)).isEqualTo(PNG);
        assertThat(storage.storeImage(file)).isNotEqualTo(url);
    }

    @Test
    void rejectsNonImages() {
        assertThatThrownBy(() -> storage.storeImage(
                new MockMultipartFile("image", "notes.txt", "text/plain", "hello".getBytes())))
                .isInstanceOf(InvalidFileException.class);
        assertThatThrownBy(() -> storage.storeImage(
                new MockMultipartFile("image", "script.svg", "image/svg+xml", "<svg/>".getBytes())))
                .isInstanceOf(InvalidFileException.class);
    }

    @Test
    void rejectsMismatchedExtensionOrFakeContent() {
        // Content-Type says PNG but the extension doesn't match.
        assertThatThrownBy(() -> storage.storeImage(new MockMultipartFile("image", "a.exe", "image/png", PNG)))
                .isInstanceOf(InvalidFileException.class);
        // Extension and type say PNG but the bytes are text.
        assertThatThrownBy(() -> storage.storeImage(
                new MockMultipartFile("image", "a.png", "image/png", "not really a png".getBytes())))
                .isInstanceOf(InvalidFileException.class);
    }

    @Test
    void rejectsTooLargeAndEmptyFiles() {
        byte[] big = new byte[(int) FileStorageService.MAX_SIZE_BYTES + 1];
        System.arraycopy(PNG, 0, big, 0, PNG.length);
        assertThatThrownBy(() -> storage.storeImage(new MockMultipartFile("image", "big.png", "image/png", big)))
                .isInstanceOf(InvalidFileException.class).hasMessage("validation.image.tooLarge");
        assertThatThrownBy(() -> storage.storeImage(new MockMultipartFile("image", "e.png", "image/png", new byte[0])))
                .isInstanceOf(InvalidFileException.class);
    }

    @Test
    void deletesOnlyOwnFiles() throws Exception {
        String url = storage.storeImage(new MockMultipartFile("image", "a.png", "image/png", PNG));
        Path stored = dir.resolve(url.substring("/uploads/".length()));
        Path outside = Files.writeString(dir.getParent().resolve("keep-" + System.nanoTime() + ".png"), "x");

        storage.delete("/uploads/../" + outside.getFileName());
        storage.delete("/images/demo/triangle.png");
        storage.delete(url);

        assertThat(stored).doesNotExist();
        assertThat(outside).exists();
        Files.deleteIfExists(outside);
    }
}
