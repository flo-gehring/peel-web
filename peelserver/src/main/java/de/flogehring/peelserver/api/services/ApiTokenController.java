package de.flogehring.peelserver.api.services;

import de.flogehring.peelserver.api.data.auth.ApiTokenData.ApiTokenSummary;
import de.flogehring.peelserver.api.data.auth.ApiTokenData.CreateApiToken;
import de.flogehring.peelserver.api.data.auth.ApiTokenData.CreatedApiToken;
import de.flogehring.peelserver.impl.auth.ApiTokenService;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/me/tokens")
public class ApiTokenController {
    private final ApiTokenService tokens;

    @GetMapping
    public List<ApiTokenSummary> listApiTokens(@AuthenticationPrincipal SpringUserDetails user) {
        return tokens.list(user);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<CreatedApiToken> createApiToken(@Valid @RequestBody CreateApiToken request,
                                                          @AuthenticationPrincipal SpringUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(tokens.create(request, user));
    }

    @DeleteMapping("/{tokenId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeApiToken(@PathVariable String tokenId, @AuthenticationPrincipal SpringUserDetails user) {
        tokens.revoke(tokenId, user);
    }
}
