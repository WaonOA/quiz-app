package kz.iitu.quiz.api.stats;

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

    @GetMapping("/api/v1/statistics")
    public StatisticsDto statistics(@AuthenticationPrincipal AppUserDetails me,
                                    @RequestParam(name = "quizId", required = false) Long quizId,
                                    @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period) {
        return statisticsService.getStatistics(me.getId(), quizId, period);
    }
}
