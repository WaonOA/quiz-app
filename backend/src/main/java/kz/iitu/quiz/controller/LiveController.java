package kz.iitu.quiz.controller;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.i18n.Messages;
import kz.iitu.quiz.service.LiveSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Pages of the Live mode; the game itself runs over WebSocket (see LiveSocketController). */
@Controller
@RequestMapping("/live")
@RequiredArgsConstructor
public class LiveController {

    private final LiveSessionService liveSessionService;
    private final Messages messages;

    @PostMapping("/start/{quizId}")
    public String start(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long quizId) {
        return "redirect:/live/" + liveSessionService.start(quizId, me.getId()) + "/host";
    }

    @GetMapping("/{id}/host")
    public String host(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, Model model) {
        model.addAttribute("live", liveSessionService.getHostInfo(id, me.getId()));
        return "live-host";
    }

    @PostMapping("/join")
    public String join(@RequestParam("pin") String pin, RedirectAttributes redirect) {
        try {
            return "redirect:/live/" + liveSessionService.findActiveSessionIdByPin(pin) + "/play";
        } catch (NotFoundException e) {
            redirect.addFlashAttribute("liveError", messages.get(e));
            return "redirect:/dashboard";
        }
    }

    @GetMapping("/{id}/play")
    public String play(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id, Model model) {
        model.addAttribute("live", liveSessionService.getPlayerInfo(id, me.getId()));
        return "live-player";
    }
}
