package kz.iitu.quiz.api.classroom;

import jakarta.validation.Valid;
import kz.iitu.quiz.api.quiz.JoinRequest;
import kz.iitu.quiz.config.AppUserDetails;
import kz.iitu.quiz.dto.classroom.*;
import kz.iitu.quiz.service.ClassroomService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Classes and assignments. Roles are checked in ApiSecurityConfig, ownership in the service. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ClassroomApiController {

    public record IdResponse(Long id) {
    }

    private final ClassroomService classroomService;

    @GetMapping("/classes")
    public List<ClassroomDto> classes(@AuthenticationPrincipal AppUserDetails me) {
        return classroomService.myClasses(me.getId(), me.getRole());
    }

    @PostMapping("/classes")
    @ResponseStatus(HttpStatus.CREATED)
    public IdResponse create(@AuthenticationPrincipal AppUserDetails me, @Valid @RequestBody ClassroomRequest request) {
        return new IdResponse(classroomService.create(request.name(), me.getId()));
    }

    @GetMapping("/classes/{id}")
    public ClassroomDetailsDto details(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return classroomService.details(id, me.getId());
    }

    @DeleteMapping("/classes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        classroomService.delete(id, me.getId());
    }

    @DeleteMapping("/classes/{id}/students/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeStudent(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                              @PathVariable Long studentId) {
        classroomService.removeStudent(id, studentId, me.getId());
    }

    @PostMapping("/classes/{id}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public IdResponse assign(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                             @Valid @RequestBody AssignmentRequest request) {
        return new IdResponse(classroomService.assign(id, request, me.getId()));
    }

    @DeleteMapping("/classes/{id}/assignments/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAssignment(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                                 @PathVariable Long assignmentId) {
        classroomService.deleteAssignment(id, assignmentId, me.getId());
    }

    // ---- student ----

    @PostMapping("/classes/join")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void join(@AuthenticationPrincipal AppUserDetails me, @RequestBody JoinRequest request) {
        classroomService.join(request.code(), me.getId());
    }

    @DeleteMapping("/classes/{id}/membership")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        classroomService.leave(id, me.getId());
    }

    @GetMapping("/assignments")
    public List<StudentAssignmentDto> assignments(@AuthenticationPrincipal AppUserDetails me) {
        return classroomService.assignmentsOf(me.getId());
    }
}
