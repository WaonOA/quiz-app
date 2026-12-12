package kz.iitu.quiz.dto.live;

/** /user/queue/live/result — the student's own outcome for the revealed question. */
public record PersonalResult(Long questionId,
                             boolean eligible,
                             boolean answered,
                             boolean graded,
                             boolean correct,
                             int points,
                             int score,
                             int place,
                             int participants,
                             int streak) {
}
