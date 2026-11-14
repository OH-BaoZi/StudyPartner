package demo16.backend.service.word;

import demo16.backend.entity.StudentWordReview;
import demo16.backend.entity.Word;
import demo16.backend.mapper.StudentWordReviewMapper;
import demo16.backend.mapper.WordMapper;
import demo16.backend.util.SrsScheduler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 单词间隔复习（SM-2）调度服务。
 *
 * <p>Phase A 只提供调度底座：记录复习结果、构造「到期复习词优先 + 新词补位」队列。
 * 词汇训练页接入（getRandomWords 换成复习队列）属于后续 Phase C3。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WordReviewService {

    /** 复习队列中新词占比上限：到期词优先，剩余名额给新词 */
    private static final double NEW_WORD_RATIO = 0.4;

    private final StudentWordReviewMapper reviewMapper;
    private final WordMapper wordMapper;

    /**
     * 记录一次单词复习结果并计算下次到期时间。
     *
     * @param quality 质量分 0-5（用 {@link SrsScheduler} 的常量：认识5/模糊3/不认识1）
     */
    public StudentWordReview recordResult(String studentId, Long wordId, int quality) {
        if (studentId == null || studentId.isBlank() || wordId == null) {
            throw new IllegalArgumentException("学生或词汇编号无效");
        }
        if (quality < 0 || quality > 5 || wordMapper.selectById(wordId) == null) {
            throw new IllegalArgumentException("词汇不存在或复习质量无效");
        }
        int q = Math.max(0, Math.min(5, quality));
        LocalDateTime now = LocalDateTime.now();
        StudentWordReview review = reviewMapper.selectByStudentAndWord(studentId, wordId);
        SrsScheduler.NextReview next = review == null
                ? SrsScheduler.next(null, null, null, null, q)
                : SrsScheduler.next(review.getEaseFactor(), review.getIntervalDays(),
                        review.getReps(), review.getLapses(), q);
        if (review == null) {
            review = new StudentWordReview();
            review.setStudentId(studentId);
            review.setWordId(wordId);
            review.setEaseFactor(next.easeFactor());
            review.setIntervalDays(next.intervalDays());
            review.setReps(next.reps());
            review.setLapses(next.lapses());
            review.setDueAt(now.plusDays(next.intervalDays()));
            review.setLastQuality(q);
            review.setLastReviewedAt(now);
            reviewMapper.insert(review);
        } else {
            review.setEaseFactor(next.easeFactor());
            review.setIntervalDays(next.intervalDays());
            review.setReps(next.reps());
            review.setLapses(next.lapses());
            review.setDueAt(now.plusDays(next.intervalDays()));
            review.setLastQuality(q);
            review.setLastReviewedAt(now);
            reviewMapper.update(review);
        }
        log.debug("SM-2 复习记录：studentId={} wordId={} q={} → interval={}d ease={}",
                studentId, wordId, q, next.intervalDays(), next.easeFactor());
        return review;
    }

    /** 到期复习的单词（最久未练优先） */
    public List<Word> dueWords(String studentId, int limit) {
        if (studentId == null || studentId.isBlank() || limit <= 0) {
            return Collections.emptyList();
        }
        List<StudentWordReview> due = reviewMapper.selectDue(studentId, LocalDateTime.now(), limit);
        List<Word> words = new ArrayList<>();
        for (StudentWordReview review : due) {
            Word word = wordMapper.selectById(review.getWordId());
            if (word != null) {
                words.add(word);
            }
        }
        return words;
    }

    /** 到期复习词数（提醒卡/agent 注入用） */
    public int countDue(String studentId) {
        if (studentId == null || studentId.isBlank()) {
            return 0;
        }
        return reviewMapper.countDue(studentId, LocalDateTime.now());
    }

    /**
     * 构造复习队列：到期复习词优先，剩余名额按分类随机抽新词补位。
     * 新词占比不超过 {@link #NEW_WORD_RATIO}，保证复习压力优先消化。
     *
     * @param category 词库分类（CET4/CET6/...），可为空
     * @param size     队列总长度
     */
    public List<Word> buildReviewQueue(String studentId, String category, int size) {
        if (studentId == null || studentId.isBlank() || size <= 0) {
            return Collections.emptyList();
        }
        List<Word> queue = new ArrayList<>();
        int dueQuota = size - (int) Math.floor(size * NEW_WORD_RATIO);
        queue.addAll(dueWords(studentId, dueQuota));
        int newQuota = size - queue.size();
        if (newQuota > 0) {
            // 一次拉全量调度记录做内存过滤，避免逐词查库（N+1）
            Set<Long> scheduledWordIds = reviewMapper.selectByStudent(studentId).stream()
                    .map(StudentWordReview::getWordId)
                    .collect(Collectors.toSet());
            List<Word> fresh = wordMapper.selectRandomByCategory(category, newQuota * 3);
            for (Word w : fresh) {
                if (queue.size() >= size) {
                    break;
                }
                // 跳过已建立调度的词（无论是否到期），避免新词挤掉复习词
                if (w.getId() != null && !scheduledWordIds.contains(w.getId())) {
                    queue.add(w);
                }
            }
        }
        return queue;
    }
}
