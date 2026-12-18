package kz.iitu.quiz.service;

import kz.iitu.quiz.dto.cardset.CardSetDto;
import kz.iitu.quiz.dto.cardset.CardSetPage;
import kz.iitu.quiz.dto.cardset.CardSetRequest;
import kz.iitu.quiz.dto.cardset.LearnDto;
import kz.iitu.quiz.entity.Card;
import kz.iitu.quiz.entity.CardProgress;
import kz.iitu.quiz.entity.CardSet;
import kz.iitu.quiz.entity.User;
import kz.iitu.quiz.exception.AccessDeniedException;
import kz.iitu.quiz.exception.ConflictException;
import kz.iitu.quiz.exception.NotFoundException;
import kz.iitu.quiz.repository.CardProgressRepository;
import kz.iitu.quiz.repository.CardSetRepository;
import kz.iitu.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Users' own sets of study cards and the "Learn" mode over them. */
@Service
@RequiredArgsConstructor
@Transactional
public class CardSetService {

    /** So many cards are learned at a time; a new one joins when another is learned. */
    static final int ROUND = 7;
    static final int OPTIONS = 4;

    private final CardSetRepository cardSetRepository;
    private final CardProgressRepository progressRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    // ---------------------------------------------------------------- sets

    @Transactional(readOnly = true)
    public List<CardSetDto> list(Long userId) {
        return summaries(cardSetRepository.findForUser(userId), userId);
    }

    /** The public sets someone made, newest first, as {@code viewerId} sees them. */
    @Transactional(readOnly = true)
    public List<CardSetDto> publicSetsOf(Long ownerId, Long viewerId) {
        return summaries(cardSetRepository.findForUser(ownerId).stream()
                .filter(s -> s.isShared() && s.getOwner().getId().equals(ownerId)).toList(), viewerId);
    }

    /** One page of everyone's public sets, optionally filtered by a search text. */
    @Transactional(readOnly = true)
    public CardSetPage catalog(String query, int page, int size, Long userId) {
        int pageSize = Math.min(Math.max(size, 1), QuizService.CATALOG_MAX_PAGE_SIZE);
        Page<CardSet> result = cardSetRepository.findCatalog(QuizService.likePattern(query),
                PageRequest.of(Math.max(page, 0), pageSize));
        return new CardSetPage(summaries(result.getContent(), userId), result.getNumber(), pageSize,
                result.getTotalElements(), result.getTotalPages());
    }

    private List<CardSetDto> summaries(List<CardSet> sets, Long userId) {
        if (sets.isEmpty()) {
            return List.of();
        }
        Map<Long, Integer> cards = counts(cardSetRepository.cardCounts(sets));
        Map<Long, Integer> learned = counts(progressRepository.learnedCounts(userId, CardProgress.LEARNED));
        return sets.stream().map(s -> dto(s, userId, cards.getOrDefault(s.getId(), 0),
                learned.getOrDefault(s.getId(), 0), null)).toList();
    }

    @Transactional(readOnly = true)
    public CardSetDto get(Long setId, Long userId) {
        CardSet set = loadOpen(setId, userId);
        Map<Long, CardProgress> progress = progress(setId, userId);
        List<CardSetDto.CardDto> cards = set.getCards().stream().map(c -> new CardSetDto.CardDto(c.getId(), c.getTerm(),
                c.getDefinition(), isLearned(progress.get(c.getId())))).toList();
        return dto(set, userId, cards.size(), (int) cards.stream().filter(CardSetDto.CardDto::learned).count(), cards);
    }

    public Long create(CardSetRequest request, Long userId) {
        CardSet set = new CardSet(userRepository.getReferenceById(userId));
        fill(set, request);
        return cardSetRepository.save(set).getId();
    }

    public void update(Long setId, CardSetRequest request, Long userId) {
        fill(loadOwn(setId, userId), request);
    }

    public void delete(Long setId, Long userId) {
        cardSetRepository.delete(loadOwn(setId, userId));
    }

    private void fill(CardSet set, CardSetRequest request) {
        set.setTitle(request.title().strip());
        set.setDescription(request.description() == null || request.description().isBlank()
                ? null : request.description().strip());
        set.setShared(request.shared());
        set.setUpdatedAt(LocalDateTime.now(clock));

        Map<Long, Card> old = set.getCards().stream().filter(c -> c.getId() != null)
                .collect(Collectors.toMap(Card::getId, Function.identity()));
        List<Card> cards = new ArrayList<>();
        for (CardSetRequest.CardRequest row : request.cards()) {
            // An unknown id (or the same one twice) is simply a new card.
            Card card = row.id() == null ? null : old.remove(row.id());
            if (card == null) {
                card = new Card(set);
            }
            card.setTerm(row.term().strip());
            card.setDefinition(row.definition().strip());
            card.setOrderIndex(cards.size());
            cards.add(card);
        }
        set.getCards().clear();
        set.getCards().addAll(cards);
    }

    // ---------------------------------------------------------------- Learn mode

    @Transactional(readOnly = true)
    public LearnDto learn(Long setId, Long userId) {
        CardSet set = loadOpen(setId, userId);
        Map<Long, CardProgress> progress = progress(setId, userId);
        int learned = (int) progress.values().stream().filter(CardProgress::isLearned).count();
        int recognized = (int) progress.values().stream().filter(p -> p.getLevel() == CardProgress.RECOGNIZED).count();
        return new LearnDto(set.getTitle(), set.getCards().size(), recognized, learned,
                current(set, progress).map(c -> question(set, c, progress.get(c.getId()))).orElse(null));
    }

    /** @param answer the chosen or typed term; blank = "I don't know" */
    public LearnDto.Result answer(Long setId, Long cardId, String answer, Long userId) {
        User user = userRepository.findLockedById(userId)
                .orElseThrow(() -> new NotFoundException("error.404.text"));
        CardSet set = loadOpen(setId, userId);
        Map<Long, CardProgress> progress = progress(setId, userId);
        // Only the question on the screen: an answer sent twice must not count twice.
        Card card = current(set, progress).filter(c -> c.getId().equals(cardId))
                .orElseThrow(() -> new ConflictException("error.cardSet.notCurrent"));
        boolean correct = acceptedTerms(set, card).contains(AnswerChecker.normalize(answer));
        CardProgress item = progress.getOrDefault(cardId, new CardProgress(user, card));
        item.answered(correct, LocalDateTime.now(clock));
        progressRepository.save(item);
        return new LearnDto.Result(correct, card.getTerm(), item.isLearned());
    }

    public void restart(Long setId, Long userId) {
        loadOpen(setId, userId);
        progressRepository.deleteByUserAndSet(userId, setId);
    }

    /** Among the first cards that are not learned: a new one, otherwise the one answered longest ago. */
    private static Optional<Card> current(CardSet set, Map<Long, CardProgress> progress) {
        return set.getCards().stream().filter(c -> !isLearned(progress.get(c.getId()))).limit(ROUND)
                .min(Comparator.comparing(c -> Optional.ofNullable(progress.get(c.getId()))
                        .map(CardProgress::getAnsweredAt).orElse(LocalDateTime.MIN)));
    }

    private static LearnDto.LearnQuestion question(CardSet set, Card card, CardProgress progress) {
        List<String> options = List.of();
        if (progress == null || progress.getLevel() == 0) {
            options = options(set, card, new Random(card.getId() * 31 + (progress == null ? 0 : progress.getAnswers())));
        }
        return new LearnDto.LearnQuestion(card.getId(), card.getDefinition(), options);
    }

    /** The right term among others; empty (the term is typed) when the set has no other terms. */
    private static List<String> options(CardSet set, Card card, Random random) {
        Set<String> used = new HashSet<>(acceptedTerms(set, card));
        List<Card> others = new ArrayList<>(set.getCards());
        Collections.shuffle(others, random);
        List<String> options = new ArrayList<>();
        for (Card other : others) {
            if (options.size() < OPTIONS - 1 && used.add(AnswerChecker.normalize(other.getTerm()))) {
                options.add(other.getTerm());
            }
        }
        if (options.isEmpty()) {
            return options;
        }
        options.add(random.nextInt(options.size() + 1), card.getTerm());
        return options;
    }

    /** Cards with the same definition cannot be told apart, so the term of any of them is right. */
    private static Set<String> acceptedTerms(CardSet set, Card card) {
        String definition = AnswerChecker.normalize(card.getDefinition());
        return set.getCards().stream().filter(c -> AnswerChecker.normalize(c.getDefinition()).equals(definition))
                .map(c -> AnswerChecker.normalize(c.getTerm())).collect(Collectors.toSet());
    }

    // ---------------------------------------------------------------- helpers

    private Map<Long, CardProgress> progress(Long setId, Long userId) {
        return progressRepository.findByUserAndSet(userId, setId).stream()
                .collect(Collectors.toMap(p -> p.getCard().getId(), Function.identity()));
    }

    private static boolean isLearned(CardProgress progress) {
        return progress != null && progress.isLearned();
    }

    private static Map<Long, Integer> counts(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(r -> (Long) r[0], r -> ((Long) r[1]).intValue()));
    }

    private static CardSetDto dto(CardSet set, Long userId, int cards, int learned, List<CardSetDto.CardDto> rows) {
        return new CardSetDto(set.getId(), set.getTitle(), set.getDescription(), set.getOwner().getId(),
                set.getOwner().getFullName(),
                isOwner(set, userId), set.isShared(), cards, learned, rows);
    }

    private static boolean isOwner(CardSet set, Long userId) {
        return set.getOwner().getId().equals(userId);
    }

    private CardSet load(Long setId) {
        return cardSetRepository.findById(setId).orElseThrow(() -> new NotFoundException("error.cardSet.notFound"));
    }

    private CardSet loadOpen(Long setId, Long userId) {
        CardSet set = load(setId);
        if (!set.isShared() && !isOwner(set, userId)) {
            throw new AccessDeniedException("error.cardSet.private");
        }
        return set;
    }

    private CardSet loadOwn(Long setId, Long userId) {
        CardSet set = load(setId);
        if (!isOwner(set, userId)) {
            throw new AccessDeniedException("error.cardSet.notOwner");
        }
        return set;
    }
}
