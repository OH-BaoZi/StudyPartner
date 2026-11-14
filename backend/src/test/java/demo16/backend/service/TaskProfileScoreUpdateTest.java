package demo16.backend.service;

import demo16.backend.entity.StudentProfile;
import demo16.backend.service.impl.PlanReflectionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TaskProfileScoreUpdateTest {
    private static final List<String> SCORE_FIELDS = List.of("vocabularyScore", "grammarScore",
            "readingScore", "listeningScore", "writingScore", "speakingScore");

    private final PlanReflectionServiceImpl service = new PlanReflectionServiceImpl();
    private final DiagnosisService diagnosis = mock(DiagnosisService.class);
    private StudentProfile profile;

    @BeforeEach
    void setup() {
        profile = new StudentProfile();
        profile.setStudentId("s1");
        for (String field : SCORE_FIELDS) ReflectionTestUtils.setField(profile, field, 60);
        ReflectionTestUtils.setField(service, "diagnosisService", diagnosis);
        when(diagnosis.getStudentProfile("s1")).thenAnswer(call -> profile);
    }

    @ParameterizedTest(name = "{0}: initial {2}, exercise {3}, expected {4}")
    @MethodSource("scoreCases")
    void updatesOnlyMatchingDimensionWithoutChangingTheLoadedProfile(String type, String field,
            Integer initial, int taskScore, int expected) {
        ReflectionTestUtils.setField(profile, field, initial);

        assertTrue(service.updateFromTaskResult("s1", type, taskScore));

        ArgumentCaptor<StudentProfile> saved = ArgumentCaptor.forClass(StudentProfile.class);
        verify(diagnosis).saveStudentProfile(saved.capture(), eq("TASK"));
        assertEquals(expected, ReflectionTestUtils.getField(saved.getValue(), field));
        assertEquals(initial, ReflectionTestUtils.getField(profile, field));
        for (String other : SCORE_FIELDS) {
            if (!other.equals(field)) {
                assertEquals(60, ReflectionTestUtils.getField(saved.getValue(), other), other);
            }
        }
    }

    private static Stream<Arguments> scoreCases() {
        return Stream.of(
                new String[]{"VOCABULARY", "vocabularyScore"},
                new String[]{"GRAMMAR", "grammarScore"},
                new String[]{"READING", "readingScore"},
                new String[]{"LISTENING", "listeningScore"},
                new String[]{"WRITING", "writingScore"},
                new String[]{"TRANSLATION", "writingScore"},
                new String[]{"SPEAKING", "speakingScore"})
                .flatMap(dimension -> Stream.of(
                        Arguments.of(dimension[0], dimension[1], 0, 80, 80),
                        Arguments.of(dimension[0], dimension[1], null, 80, 80),
                        Arguments.of(dimension[0], dimension[1], 55, 30, 49),
                        Arguments.of(dimension[0], dimension[1], 55, 80, 61),
                        Arguments.of(dimension[0], dimension[1], 55, 0, 41)));
    }

    @Test
    void usesQuarterWeightAfterTheFirstExerciseEstablishesAScore() {
        profile.setListeningScore(0);
        doAnswer(call -> {
            profile = call.getArgument(0);
            return null;
        }).when(diagnosis).saveStudentProfile(any(StudentProfile.class), eq("TASK"));

        assertTrue(service.updateFromTaskResult("s1", "LISTENING", 80));
        assertEquals(80, profile.getListeningScore());

        assertTrue(service.updateFromTaskResult("s1", "LISTENING", 40));
        assertEquals(70, profile.getListeningScore());
        verify(diagnosis, times(2)).saveStudentProfile(any(StudentProfile.class), eq("TASK"));
    }
}
