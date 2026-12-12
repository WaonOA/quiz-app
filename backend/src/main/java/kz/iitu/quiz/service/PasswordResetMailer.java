package kz.iitu.quiz.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Sends the password reset link in the user's language. */
@Slf4j
@Component
public class PasswordResetMailer {

    private record Letter(String subject, String text) {
    }

    private static final Map<String, Letter> LETTERS = Map.of(
            "ru", new Letter("Новый пароль для !Quiz", """
                    Чтобы задать новый пароль, откройте ссылку (она действует один час):

                    %s

                    Если вы не просили сменить пароль, ничего не делайте."""),
            "kk", new Letter("!Quiz үшін жаңа құпиясөз", """
                    Жаңа құпиясөз орнату үшін сілтемені ашыңыз (ол бір сағат жарамды):

                    %s

                    Құпиясөзді ауыстыруды сұрамаған болсаңыз, ештеңе істемеңіз."""),
            "en", new Letter("A new password for !Quiz", """
                    Open the link to set a new password (it works for one hour):

                    %s

                    If you did not ask for this, do nothing."""));

    private final ObjectProvider<JavaMailSender> sender;
    private final String publicUrl;
    private final String from;
    private final boolean logLinks;

    public PasswordResetMailer(ObjectProvider<JavaMailSender> sender,
                               @Value("${app.public-url}") String publicUrl,
                               @Value("${app.mail.from:}") String from,
                               @Value("${app.mail.log-links:false}") boolean logLinks) {
        this.sender = sender;
        this.publicUrl = publicUrl;
        this.from = from;
        this.logLinks = logLinks;
    }

    /** In the background: how long a letter takes must not show whether the account exists. */
    public void send(String email, String language, String token) {
        // After #, so the token does not get into server logs.
        String link = publicUrl + "/reset#" + token;
        JavaMailSender mail = sender.getIfAvailable();
        if (mail == null) {
            if (logLinks) {
                log.warn("No mail server is configured. Password reset link: {}", link);
            } else {
                log.error("A password reset was requested, but no mail server is configured");
            }
            return;
        }
        Letter letter = LETTERS.getOrDefault(language == null ? "ru" : language, LETTERS.get("ru"));
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(email);
        message.setSubject(letter.subject());
        message.setText(letter.text().formatted(link));
        CompletableFuture.runAsync(() -> mail.send(message)).exceptionally(e -> {
            log.error("The password reset letter was not sent", e);
            return null;
        });
    }
}
