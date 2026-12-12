package kz.iitu.quiz.service.word;

import kz.iitu.quiz.dto.WordImportDto;
import kz.iitu.quiz.exception.InvalidFileException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/** Makes questions and study cards from an uploaded Word file. The file itself is not stored. */
@Service
public class WordImportService {

    public WordImportDto read(MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidFileException("validation.word.invalid");
        }
        try {
            return WordParser.parse(WordReader.read(file.getBytes()));
        } catch (IOException e) {
            throw new InvalidFileException("validation.word.invalid");
        }
    }
}
