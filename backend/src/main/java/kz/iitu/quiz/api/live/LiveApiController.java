package kz.iitu.quiz.api.live;

import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.live.LiveSessionInfo;
import kz.iitu.quiz.service.LiveSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Creating and joining a Live session. The game itself runs over STOMP at {@code /ws-api}
 * (CONNECT with {@code Authorization: Bearer <access token>}); destinations are the same as for the pages.
 */
@RestController
@RequestMapping("/api/v1/live")
@RequiredArgsConstructor
public class LiveApiController {

    public record SessionRef(Long sessionId) {
    }

    public record JoinRequest(String pin) {
    }

    private final LiveSessionService liveSessionService;

    @PostMapping
    public SessionRef start(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long quizId) {
        return new SessionRef(liveSessionService.start(quizId, me.getId()));
    }

    @GetMapping("/{id}/host")
    public LiveSessionInfo host(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return liveSessionService.getHostInfo(id, me.getId());
    }

    @PostMapping("/join")
    public SessionRef join(@RequestBody JoinRequest request) {
        return new SessionRef(liveSessionService.findActiveSessionIdByPin(request.pin()));
    }

    @GetMapping("/{id}/player")
    public LiveSessionInfo player(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return liveSessionService.getPlayerInfo(id, me.getId());
    }
}
