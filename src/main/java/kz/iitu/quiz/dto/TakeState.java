package kz.iitu.quiz.dto;

/** Either the next question to show, or the id of the attempt that has just been completed. */
public record TakeState(TakeQuestionDto question, Long finishedAttemptId) {

    public static TakeState question(TakeQuestionDto question) {
        return new TakeState(question, null);
    }

    public static TakeState finished(Long attemptId) {
        return new TakeState(null, attemptId);
    }

    public boolean isFinished() {
        return finishedAttemptId != null;
    }
}
