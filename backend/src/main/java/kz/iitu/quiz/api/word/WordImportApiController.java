package kz.iitu.quiz.api.word;

import kz.iitu.quiz.dto.WordImportDto;
import kz.iitu.quiz.service.word.WordImportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Questions and cards from a Word file (multipart part {@code file}). Nothing is saved here. */
@RestController
@RequestMapping("/api/v1/import/word")
@RequiredArgsConstructor
public class WordImportApiController {

    private final WordImportService wordImportService;

    @PostMapping
    public WordImportDto read(@RequestPart("file") MultipartFile file) {
        return wordImportService.read(file);
    }
}
