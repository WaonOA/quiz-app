package kz.iitu.quiz.api.attempt;

import kz.iitu.quiz.dto.TakeQuestionDto;
import kz.iitu.quiz.dto.TakeState;

/** Either the current question (never with correct answers) or the id of the attempt that just finished. */
public record TakeResponse(TakeQuestionDto question, Long finishedAttemptId) {

    public static TakeResponse from(TakeState state) {
        return new TakeResponse(state.question(), state.finishedAttemptId());
    }
}
