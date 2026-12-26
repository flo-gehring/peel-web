package de.flogehring.peelserver.impl.auth;

import de.flogehring.peelserver.api.data.auth.ApiTokenData.ApiTokenSummary;
import de.flogehring.peelserver.api.data.auth.ApiTokenData.CreateApiToken;
import de.flogehring.peelserver.api.data.auth.ApiTokenData.CreatedApiToken;
import de.flogehring.peelserver.api.data.auth.ApiTokenData.Scope;
import de.flogehring.peelserver.api.data.auth.ApiTokenData.Status;
import de.flogehring.peelserver.impl.project.ProjectAccessService;
import de.flogehring.peelserver.impl.project.ProjectId;
import de.flogehring.peelserver.impl.project.ProjectPersistence;
import de.flogehring.peelserver.impl.project.ProjectRepository;
import de.flogehring.peelserver.impl.project.ProjectState;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import de.flogehring.peelserver.impl.users.UserId;
import de.flogehring.peelserver.impl.users.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ApiTokenService {
    public static final String COLLECTION = "personal-api-tokens";
    private static final String PREFIX = "peel_pat_";
    private static final Pattern TOKEN = Pattern.compile(PREFIX + "([a-f0-9-]{36})\\.([A-Za-z0-9_-]{43})");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final MongoTemplate mongo;
    private final ProjectAccessService projects;
    private final ProjectRepository projectRepository;
    private final UserRepository users;

    public CreatedApiToken create(CreateApiToken request, SpringUserDetails user) {
        var project = projects.requireProjectAccess(new ProjectId(request.projectId()), user.getUserId());
        var scopes = normalizeScopes(request.scopes());
        var now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        var id = UUID.randomUUID().toString();
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var token = new StoredApiToken(id, user.getUserId().id(), request.projectId(), request.name().strip(),
                scopes, digest(secret), now, now.plus(request.expiresInDays() == null ? 30 : request.expiresInDays(),
                ChronoUnit.DAYS), null);
        mongo.insert(token);
        return new CreatedApiToken(summary(token, now, project, user.getUserId()), PREFIX + id + "." + secret);
    }

    public List<ApiTokenSummary> list(SpringUserDetails user) {
        var now = Instant.now();
        var query = Query.query(Criteria.where("userId").is(user.getUserId().id()))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"));
        var tokens = mongo.find(query, StoredApiToken.class);
        if (tokens.isEmpty()) return List.of();
        var projectIds = tokens.stream().map(StoredApiToken::projectId).distinct().toList();
        var byId = projectRepository.findAllById(projectIds).stream()
                .collect(Collectors.toMap(ProjectPersistence::getId, Function.identity()));
        return tokens.stream().map(token -> summary(token, now, byId.get(token.projectId()), user.getUserId())).toList();
    }

    public void revoke(String id, SpringUserDetails user) {
        var owned = Criteria.where("id").is(id).and("userId").is(user.getUserId().id());
        var revoked = mongo.updateFirst(Query.query(owned.and("revokedAt").is(null)),
                Update.update("revokedAt", Instant.now()), StoredApiToken.class);
        if (revoked.getMatchedCount() == 0 && !mongo.exists(
                Query.query(Criteria.where("id").is(id).and("userId").is(user.getUserId().id())), StoredApiToken.class)) {
            throw ProjectAccessService.notFound();
        }
    }

    Optional<ApiTokenPrincipal> authenticate(String value) {
        var matcher = TOKEN.matcher(value);
        if (!matcher.matches()) return Optional.empty();
        var token = mongo.findById(matcher.group(1), StoredApiToken.class);
        if (token == null || token.status(Instant.now()) != Status.ACTIVE
                || !MessageDigest.isEqual(token.secretDigest(), digest(matcher.group(2)))) {
            return Optional.empty();
        }
        var userId = new UserId(token.userId());
        // Check before creating a principal because some Bearer routes serve project-independent defaults.
        if (projectRepository.findAccessibleById(token.projectId(), userId)
                .filter(project -> project.getState() != ProjectState.DELETING).isEmpty()) return Optional.empty();
        return users.findById(token.userId()).map(user ->
                new ApiTokenPrincipal(user, token.id(), token.projectId(), token.scopes()));
    }

    private ApiTokenSummary summary(StoredApiToken token, Instant now, ProjectPersistence project, UserId userId) {
        Status status = token.status(now);
        boolean archived = false;
        if (project == null) {
            status = Status.PROJECT_DELETED;
        } else if (!projects.isOwner(project, userId) && !project.getPersistenceData().members().contains(userId)) {
            if (status == Status.ACTIVE) status = Status.PROJECT_ACCESS_REVOKED;
        } else if (project.getState() == ProjectState.DELETING) {
            status = Status.PROJECT_DELETING;
        } else {
            archived = project.getState() == ProjectState.ARCHIVED;
        }
        return new ApiTokenSummary(token.id(), token.name(), token.projectId(), token.scopes(), token.createdAt(),
                token.expiresAt(), status, archived);
    }

    private static Set<Scope> normalizeScopes(Set<Scope> requested) {
        var scopes = EnumSet.copyOf(requested);
        if (scopes.contains(Scope.SCRIPTS_WRITE)) scopes.add(Scope.SCRIPTS_READ);
        if (scopes.contains(Scope.DOCUMENTS_WRITE)) scopes.add(Scope.DOCUMENTS_READ);
        if (scopes.contains(Scope.RENDER_CONFIGS_WRITE)) scopes.add(Scope.RENDER_CONFIGS_READ);
        return scopes;
    }

    private static byte[] digest(String secret) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }

    @Document(COLLECTION)
    record StoredApiToken(
            @Id String id, String userId, String projectId, String name, Set<Scope> scopes, byte[] secretDigest,
            Instant createdAt, Instant expiresAt, Instant revokedAt
    ) {
        Status status(Instant now) {
            if (revokedAt != null) return Status.REVOKED;
            return expiresAt.isAfter(now) ? Status.ACTIVE : Status.EXPIRED;
        }
    }
}
