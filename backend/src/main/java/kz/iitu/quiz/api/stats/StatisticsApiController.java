package kz.iitu.quiz.api.stats;

import kz.iitu.quiz.dto.QuestionAnalysisDto;
import org.springframework.web.bind.annotation.PathVariable;
import kz.iitu.quiz.service.AttemptService;
import kz.iitu.quiz.dto.StudentReportDto;
import kz.iitu.quiz.dto.StudentAttemptDto;
import java.util.List;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.StatisticsDto;
import kz.iitu.quiz.dto.StatsPeriod;
import kz.iitu.quiz.service.StatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Statistics of the teacher's own quizzes. {@code distribution} has 5 counts for the score buckets
 * 0–20, 21–40, 41–60, 61–80, 81–100 (labels are built by the client).
 */
@RestController
@RequiredArgsConstructor
public class StatisticsApiController {

    private final StatisticsService statisticsService;
    private final AttemptService attemptService;

    @GetMapping("/api/v1/statistics")
    public StatisticsDto statistics(@AuthenticationPrincipal AppUserDetails me,
                                    @RequestParam(name = "quizId", required = false) Long quizId,
                                    @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period) {
        return statisticsService.getStatistics(me.getId(), quizId, period);
    }

    @GetMapping("/api/v1/statistics/quizzes/{quizId}/attempts")
    public List<StudentAttemptDto> attempts(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId,
                                            @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period) {
        return statisticsService.attempts(me.getId(), quizId, period);
    }

    /** How hard every question turned out to be and which wrong answer is the most common. */
    @GetMapping("/api/v1/statistics/quizzes/{quizId}/questions")
    public List<QuestionAnalysisDto> questions(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId,
                                               @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period) {
        return statisticsService.questions(me.getId(), quizId, period);
    }

    /** One completed attempt with every answer, for the author of the quiz. */
    @GetMapping("/api/v1/statistics/attempts/{attemptId}")
    public StudentReportDto report(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long attemptId) {
        return attemptService.getReport(attemptId, me.getId());
    }
}
