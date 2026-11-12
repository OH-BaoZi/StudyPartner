package demo16.backend.controller;

import demo16.backend.common.Result;
import demo16.backend.security.CurrentUser;
import demo16.backend.service.student.AvatarStorageService;
import demo16.backend.service.student.StudentAvatarService;
import demo16.backend.vo.student.StudentVO;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/student")
public class StudentAvatarController {
    private final CurrentUser currentUser;
    private final StudentAvatarService avatarService;
    private final AvatarStorageService storage;

    public StudentAvatarController(CurrentUser currentUser, StudentAvatarService avatarService, AvatarStorageService storage) {
        this.currentUser = currentUser;
        this.avatarService = avatarService;
        this.storage = storage;
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<StudentVO> upload(@RequestParam(value = "file", required = false) MultipartFile file) {
        return Result.success(StudentVO.from(avatarService.updateAvatar(currentUser.requiredStudentId(), file)));
    }

    // 图片使用随机文件名公开读取，使 img 标签无需携带登录凭证。
    @GetMapping("/avatars/{fileName}")
    public ResponseEntity<Resource> image(@PathVariable String fileName) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic())
                .body(storage.load(fileName));
    }
}
