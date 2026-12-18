package kz.iitu.quiz.dto.live;

/**
 * /user/queue/live/state — full snapshot so a reloaded or reconnected page can restore itself.
 * Fields not relevant to the current status are null. A running self-paced game has the status PACE for the
 * host and QUESTION, REVEAL or DONE (all questions passed) for a player.
 */
public record LiveState(String role,
                        String status,
                        Long sessionId,
                        String quizTitle,
                        String pin,
                        int totalQuestions,
                        int currentIndex,
                        boolean participant,
                        LobbyMessage lobby,
                        QuestionMessage question,
                        boolean eligible,
                        boolean answered,
                        ProgressMessage progress,
                        RevealMessage reveal,
                        PersonalResult personal,
                        FinishedMessage finished,
                        PersonalFinal personalFinal,
                        boolean selfPaced,
                        PaceMessage pace,
                        BoostState boosts,
                        AwayMessage away) {
}
