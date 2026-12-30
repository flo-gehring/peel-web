package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peelserver.api.data.scripts.PersonalScriptData.*;
import de.flogehring.peelserver.impl.monitoring.OperationMetrics;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import de.flogehring.peelserver.impl.auth.SessionIdentity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping(path = "/api/me/playground/scripts", produces = "application/json")
@RequiredArgsConstructor
public class PersonalScriptController {
    private final PersonalScriptService scripts;
    private final OperationMetrics metrics;

    @GetMapping
    public List<PersonalScriptSummary> listPersonalScripts(@AuthenticationPrincipal SpringUserDetails user) {
        return scripts.list(SessionIdentity.requireOwner(user));
    }

    @GetMapping("/{id}")
    public PersonalScriptDetail getPersonalScript(@PathVariable String id, @AuthenticationPrincipal SpringUserDetails user) {
        return scripts.get(SessionIdentity.requireOwner(user), id);
    }

    @PostMapping(consumes = "application/json")
    public PersonalScriptDetail createPersonalScript(@Valid @RequestBody PersonalScriptCreate body, @AuthenticationPrincipal SpringUserDetails user) {
        return metrics.measure("personal_script_save", () -> scripts.create(SessionIdentity.requireOwner(user), body));
    }

    @PutMapping(path = "/{id}", consumes = "application/json")
    public PersonalScriptDetail updatePersonalScript(@PathVariable String id, @Valid @RequestBody PersonalScriptChange body, @AuthenticationPrincipal SpringUserDetails user) {
        return metrics.measure("personal_script_save", () -> scripts.update(SessionIdentity.requireOwner(user), id, body));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePersonalScript(@PathVariable String id, @RequestParam @PositiveOrZero long expectedVersion, @AuthenticationPrincipal SpringUserDetails user) {
        scripts.delete(SessionIdentity.requireOwner(user), id, expectedVersion);
    }
}
