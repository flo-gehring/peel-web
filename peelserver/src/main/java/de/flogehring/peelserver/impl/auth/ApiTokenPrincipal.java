package de.flogehring.peelserver.impl.auth;

import de.flogehring.peelserver.api.data.auth.ApiTokenData.Scope;
import de.flogehring.peelserver.impl.project.ProjectId;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import de.flogehring.peelserver.impl.users.UserId;
import de.flogehring.peelserver.impl.users.UserPersistence;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Collection;
import java.util.List;
import java.util.Set;

public final class ApiTokenPrincipal extends SpringUserDetails {
    private final String tokenId;
    private final ProjectId projectId;
    private final Set<Scope> scopes;
    private final List<SimpleGrantedAuthority> authorities;

    ApiTokenPrincipal(UserPersistence user, String tokenId, String projectId, Set<Scope> scopes) {
        super(new UserId(user.getId()), user.getUserPersistenceData());
        this.tokenId = tokenId;
        this.projectId = new ProjectId(projectId);
        this.scopes = Set.copyOf(scopes);
        authorities = scopes.stream().map(scope -> new SimpleGrantedAuthority(scope.name())).toList();
    }

    String tokenId() {
        return tokenId;
    }

    public ProjectId projectId() {
        return projectId;
    }

    public boolean has(Scope scope) {
        return scopes.contains(scope);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }
}
