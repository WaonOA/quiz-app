package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.QuizCardDto;
import kz.iitu.quiz.dto.SearchResultDto;
import kz.iitu.quiz.dto.cardset.CardSetDto;
import kz.iitu.quiz.dto.classroom.ClassroomDto;
import kz.iitu.quiz.entity.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * One search over quizzes, card sets and classes. Each user finds only what they may open: their own quizzes
 * and sets, the public ones, and the classes they teach or belong to.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchService {

    /** At most this many results of each kind. */
    static final int LIMIT = 8;

    private final QuizService quizService;
    private final CardSetService cardSetService;
    private final ClassroomService classroomService;

    public SearchResultDto search(String query, Long userId, Role role) {
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        if (needle.length() < 2) {
            return SearchResultDto.empty();
        }
        List<QuizCardDto> ownQuizzes = role == Role.TEACHER
                ? quizService.quizzesByAuthor(userId).stream()
                        .filter(q -> matches(needle, q.title(), q.description())).toList()
                : List.of();
        List<QuizCardDto> quizzes = merged(ownQuizzes, quizService.catalog(null, needle, 0, LIMIT).items(),
                QuizCardDto::id);

        List<CardSetDto> ownSets = cardSetService.list(userId).stream()
                .filter(s -> matches(needle, s.title(), s.description())).toList();
        List<CardSetDto> sets = merged(ownSets, cardSetService.catalog(needle, 0, LIMIT, userId).items(),
                CardSetDto::id);

        List<ClassroomDto> classes = classroomService.myClasses(userId, role).stream()
                .filter(c -> matches(needle, c.name(), c.teacherName())).limit(LIMIT).toList();
        List<Long> mine = ownQuizzes.stream().map(QuizCardDto::id).filter(id -> quizzes.stream()
                .anyMatch(q -> q.id().equals(id))).toList();
        return new SearchResultDto(quizzes, mine, sets, classes);
    }

    private static boolean matches(String needle, String... texts) {
        for (String text : texts) {
            if (text != null && text.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    /** Own results first, then the public ones that are not already there; at most {@link #LIMIT}. */
    private static <T> List<T> merged(List<T> own, List<T> open, Function<T, Long> id) {
        Map<Long, T> all = new LinkedHashMap<>();
        for (T item : own) {
            all.putIfAbsent(id.apply(item), item);
        }
        for (T item : open) {
            all.putIfAbsent(id.apply(item), item);
        }
        return new ArrayList<>(all.values()).subList(0, Math.min(LIMIT, all.size()));
    }
}
