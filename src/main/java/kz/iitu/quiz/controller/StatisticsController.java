package kz.iitu.quiz.controller;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.StatsPeriod;
import kz.iitu.quiz.service.StatisticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class StatisticsController {

    private final StatisticsService statisticsService;

    @GetMapping("/statistics")
    public String statistics(@AuthenticationPrincipal AppUserDetails me,
                             @RequestParam(name = "quizId", required = false) Long quizId,
                             @RequestParam(name = "period", defaultValue = "ALL") StatsPeriod period,
                             Model model) {
        model.addAttribute("stats", statisticsService.getStatistics(me.getId(), quizId, period));
        model.addAttribute("periods", StatsPeriod.values());
        return "statistics";
    }
}
