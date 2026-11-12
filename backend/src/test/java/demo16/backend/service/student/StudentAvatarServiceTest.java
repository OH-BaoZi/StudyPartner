package demo16.backend.service.student;

import demo16.backend.common.ResourceNotFoundException;
import demo16.backend.dto.StudentUpdateDTO;
import demo16.backend.entity.Student;
import demo16.backend.mapper.StudentMapper;
import demo16.backend.service.impl.StudentServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.nio.file.Files;
import java.nio.file.Path;

import static demo16.backend.service.student.AvatarStorageServiceTest.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class StudentAvatarServiceTest {
    @TempDir Path directory;
    StudentMapper mapper;
    AvatarStorageService storage;
    StudentAvatarService service;
    Student student;
    String previousUrl;

    @BeforeEach
    void setUp() throws Exception {
        mapper = mock(StudentMapper.class);
        storage = new AvatarStorageService(directory.toString());
        service = new StudentAvatarService(mapper, storage);
        previousUrl = storage.store(image("png"));
        student = new Student();
        student.setId("student-a");
        student.setNickname("学员");
        student.setAvatarUrl(previousUrl);
        when(mapper.selectByIdForUpdate("student-a")).thenReturn(student);
        when(mapper.updateAvatar(eq("student-a"), anyString())).thenReturn(1);
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) complete(TransactionSynchronization.STATUS_ROLLED_BACK);
    }

    @Test
    void deletesPreviousAvatarOnlyAfterCommitAndUpdatesOnlyAuthenticatedStudentsAvatar() throws Exception {
        Student updated = service.updateAvatar("student-a", image("jpeg"));
        String newUrl = updated.getAvatarUrl();
        assertNotEquals(previousUrl, newUrl);
        assertTrue(storage.load(fileName(previousUrl)).exists());
        assertTrue(storage.load(fileName(newUrl)).exists());
        verify(mapper).selectByIdForUpdate("student-a");
        verify(mapper).updateAvatar("student-a", newUrl);
        verify(mapper, never()).update(any());
        complete(TransactionSynchronization.STATUS_COMMITTED);
        assertThrows(ResourceNotFoundException.class, () -> storage.load(fileName(previousUrl)));
        assertTrue(storage.load(fileName(newUrl)).exists());
    }

    @Test
    void databaseFailureRollsBackNewFileAndKeepsPreviousAvatar() throws Exception {
        when(mapper.updateAvatar(eq("student-a"), anyString())).thenThrow(new IllegalStateException("database unavailable"));
        assertThrows(IllegalStateException.class, () -> service.updateAvatar("student-a", image("png")));
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertEquals(previousUrl, student.getAvatarUrl());
        assertTrue(storage.load(fileName(previousUrl)).exists());
        try (var files = Files.list(directory)) { assertEquals(1, files.count()); }
    }

    @Test
    void failedCommitAlsoRemovesNewFile() throws Exception {
        String newUrl = service.updateAvatar("student-a", image("png")).getAvatarUrl();
        complete(TransactionSynchronization.STATUS_ROLLED_BACK);
        assertTrue(storage.load(fileName(previousUrl)).exists());
        assertThrows(ResourceNotFoundException.class, () -> storage.load(fileName(newUrl)));
    }

    @Test
    void uncertainCommitKeepsBothFilesSoAnEffectiveAvatarCannotBeDeleted() throws Exception {
        String newUrl = service.updateAvatar("student-a", image("png")).getAvatarUrl();
        complete(TransactionSynchronization.STATUS_UNKNOWN);
        assertTrue(storage.load(fileName(previousUrl)).exists());
        assertTrue(storage.load(fileName(newUrl)).exists());
    }

    @Test
    void missingStudentNeverCreatesFile() throws Exception {
        assertThrows(ResourceNotFoundException.class, () -> service.updateAvatar("missing", image("png")));
        verify(mapper, never()).updateAvatar(eq("missing"), anyString());
        try (var files = Files.list(directory)) { assertEquals(1, files.count()); }
    }

    @Test
    void ordinaryProfileUpdateDoesNotWriteAnOldAvatarBack() {
        var profiles = new StudentServiceImpl();
        ReflectionTestUtils.setField(profiles, "studentMapper", mapper);
        when(mapper.selectById("student-a")).thenReturn(student);
        var dto = new StudentUpdateDTO();
        dto.setNickname("新昵称");
        profiles.update("student-a", dto);
        verify(mapper).update(argThat(changes -> "student-a".equals(changes.getId())
                && "新昵称".equals(changes.getNickname()) && changes.getAvatarUrl() == null));
    }

    @Test
    void emptyProfileUpdateRemainsANoOp() {
        var profiles = new StudentServiceImpl();
        ReflectionTestUtils.setField(profiles, "studentMapper", mapper);
        when(mapper.selectById("student-a")).thenReturn(student);
        assertSame(student, profiles.update("student-a", new StudentUpdateDTO()));
        verify(mapper, never()).update(any());
    }

    private void complete(int status) {
        var callbacks = TransactionSynchronizationManager.getSynchronizations();
        TransactionSynchronizationManager.clearSynchronization();
        callbacks.forEach(callback -> callback.afterCompletion(status));
    }
}
