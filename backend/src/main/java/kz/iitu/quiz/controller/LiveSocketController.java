package kz.iitu.quiz.controller;

import kz.iitu.quiz.dto.live.BoostRequest;
import kz.iitu.quiz.dto.live.StartRequest;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.live.AnswerRequest;
import kz.iitu.quiz.dto.live.LiveError;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.MessageCode;
import kz.iitu.quiz.service.LiveSessionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * STOMP endpoints of a Live session ({@code /app/live/{id}/...}). Roles are enforced by WebSocketSecurityConfig;
 * host / participant membership of the specific session is checked in LiveSessionService.
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class LiveSocketController {

    private final LiveSessionService live;

    @MessageMapping("/live/{id}/join")
    public void join(@DestinationVariable Long id, Principal principal) {
        live.join(id, user(principal));
    }

    @MessageMapping("/live/{id}/start")
    public void start(@DestinationVariable Long id, @Payload(required = false) StartRequest request,
                      Principal principal) {
        live.startGame(id, user(principal).getId(), request != null && Boolean.TRUE.equals(request.selfPaced()),
                request != null && Boolean.TRUE.equals(request.bonuses()));
    }

    @MessageMapping("/live/{id}/next")
    public void next(@DestinationVariable Long id, Principal principal) {
        live.next(id, user(principal).getId());
    }

    @MessageMapping("/live/{id}/reveal")
    public void reveal(@DestinationVariable Long id, Principal principal) {
        live.revealNow(id, user(principal).getId());
    }

    @MessageMapping("/live/{id}/finish")
    public void finish(@DestinationVariable Long id, Principal principal) {
        live.finish(id, user(principal).getId());
    }

    @MessageMapping("/live/{id}/end")
    public void end(@DestinationVariable Long id, Principal principal) {
        live.end(id, user(principal).getId());
    }

    @MessageMapping("/live/{id}/answer")
    public void answer(@DestinationVariable Long id, @Payload AnswerRequest request, Principal principal) {
        live.answer(id, user(principal), request.questionId(), request.optionIds(), request.texts());
    }

    @MessageMapping("/live/{id}/advance")
    public void advance(@DestinationVariable Long id, Principal principal) {
        live.advance(id, user(principal));
    }

    @MessageMapping("/live/{id}/boost")
    public void boost(@DestinationVariable Long id, @Payload BoostRequest request, Principal principal) {
        live.boost(id, user(principal), request.boost());
    }

    @MessageMapping("/live/{id}/left")
    public void left(@DestinationVariable Long id, Principal principal) {
        live.leftPage(id, user(principal));
    }

    @MessageMapping("/live/{id}/sync")
    public void sync(@DestinationVariable Long id, Principal principal) {
        live.sync(id, user(principal));
    }

    @MessageExceptionHandler
    @SendToUser(destinations = "/queue/live/error", broadcast = false)
    public LiveError handleError(Exception e) {
        // Only message keys go to the client; it shows them in the user's own language.
        if (e instanceof MessageCode coded) {
            return new LiveError(coded.getCode());
        }
        log.warn("Live message failed", e);
        return new LiveError("live.error.generic");
    }

    private static AppUserDetails user(Principal principal) {
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof AppUserDetails user) {
            return user;
        }
        throw new AccessDeniedException("live.error.loginAgain");
    }
}
