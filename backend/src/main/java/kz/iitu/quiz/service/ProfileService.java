package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.QuizCardDto;
import kz.iitu.quiz.dto.UserProfileDto;
import kz.iitu.quiz.entity.ProfileCovers;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.exception.FormValidationException;
import kz.iitu.quiz.exception.FormValidationException.FieldMessage;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/** The look of a profile (status, about, cover, own picture) and the profile other people see. */
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserRepository userRepository;
    private final FileStorageService fileStorageService;
    private final QuizService quizService;
    private final CardSetService cardSetService;

    @Transactional
    public void update(Long userId, String status, String bio, String cover) {
        String s = trimToNull(status);
        String b = trimToNull(bio);
        List<FieldMessage> errors = new ArrayList<>();
        if (s != null && s.length() > ProfileCovers.STATUS_MAX) {
            errors.add(new FieldMessage("status", "validation.status.tooLong", ProfileCovers.STATUS_MAX));
        }
        if (b != null && b.length() > ProfileCovers.BIO_MAX) {
            errors.add(new FieldMessage("bio", "validation.bio.tooLong", ProfileCovers.BIO_MAX));
        }
        if (cover != null && !ProfileCovers.ALL.contains(cover)) {
            errors.add(new FieldMessage("cover", "validation.cover.unknown"));
        }
        if (!errors.isEmpty()) {
            throw new FormValidationException(errors);
        }
        User user = load(userId);
        user.setStatus(s);
        user.setBio(b);
        user.setCover(cover);
    }

    /** Saves the picture (checked like question pictures: png, jpeg, webp or gif up to 5 MB) and drops the old one. */
    @Transactional
    public void changeImage(Long userId, MultipartFile file) {
        User user = load(userId);
        String old = user.getAvatarImage();
        user.setAvatarImage(fileStorageService.storeImage(file));
        if (old != null) {
            fileStorageService.delete(old);
        }
    }

    @Transactional
    public void removeImage(Long userId) {
        User user = load(userId);
        if (user.getAvatarImage() != null) {
            fileStorageService.delete(user.getAvatarImage());
            user.setAvatarImage(null);
        }
    }

    @Transactional(readOnly = true)
    public UserProfileDto publicProfile(Long id, Long viewerId) {
        User user = userRepository.findById(id).filter(u -> !u.isGuest())
                .orElseThrow(() -> new NotFoundException("error.404.text"));
        List<QuizCardDto> quizzes = quizService.quizzesByAuthor(id).stream()
                .filter(q -> q.published() && q.publicQuiz()).toList();
        return new UserProfileDto(user.getId(), user.getFullName(), user.getRole(), user.getAvatar(),
                user.getAvatarImage(), user.getStatus(), user.getBio(), user.getCover(), user.getCreatedAt(), quizzes,
                cardSetService.publicSetsOf(id, viewerId));
    }

    private User load(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new NotFoundException("error.404.text"));
    }

    private static String trimToNull(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
