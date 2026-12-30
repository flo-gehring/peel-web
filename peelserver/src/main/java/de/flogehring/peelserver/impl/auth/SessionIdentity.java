package de.flogehring.peelserver.impl.auth;

import de.flogehring.peelserver.impl.users.SpringUserDetails;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Personal resources are only accessible with an interactive user session. */
public final class SessionIdentity {
    private SessionIdentity() {}

    public static String requireOwner(SpringUserDetails user) {
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (user instanceof ApiTokenPrincipal) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return user.getUserId().id();
    }
}
