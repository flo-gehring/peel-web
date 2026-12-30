package de.flogehring.peelserver.api.services;

import de.flogehring.peelserver.api.data.auth.TutorialState;
import de.flogehring.peelserver.impl.auth.TutorialService;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping(path = "/api/me/tutorial", produces = MediaType.APPLICATION_JSON_VALUE)
public class TutorialController {
    private final TutorialService tutorial;

    @GetMapping
    public TutorialState getTutorial(@AuthenticationPrincipal SpringUserDetails user) {
        return tutorial.get(user.getUserId());
    }

    @PutMapping("/start")
    public TutorialState startTutorial(@Valid @RequestBody StartTutorial request,
                                       @AuthenticationPrincipal SpringUserDetails user) {
        return tutorial.start(user.getUserId(), request.name().trim());
    }

    @PutMapping("/{projectId}/complete")
    public TutorialState completeTutorial(@PathVariable String projectId,
                                          @AuthenticationPrincipal SpringUserDetails user) {
        return tutorial.complete(user.getUserId(), projectId);
    }

    public record StartTutorial(@NotBlank String name) {}
}
