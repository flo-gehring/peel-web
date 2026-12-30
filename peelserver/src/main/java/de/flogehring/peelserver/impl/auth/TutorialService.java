package de.flogehring.peelserver.impl.auth;

import de.flogehring.peelserver.api.data.auth.TutorialState;
import de.flogehring.peelserver.impl.project.ProjectAccessService;
import de.flogehring.peelserver.impl.project.ProjectId;
import de.flogehring.peelserver.impl.project.ProjectPersistence;
import de.flogehring.peelserver.impl.project.ProjectPersistenceData;
import de.flogehring.peelserver.impl.project.ProjectRepository;
import de.flogehring.peelserver.impl.users.UserId;
import de.flogehring.peelserver.impl.users.UserPersistence;
import de.flogehring.peelserver.impl.users.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static de.flogehring.peelserver.api.data.auth.TutorialState.Status.*;

@Service
@RequiredArgsConstructor
public class TutorialService {
    private final UserRepository users;
    private final ProjectRepository projects;
    private final ProjectAccessService projectAccess;
    private final MongoTemplate mongo;

    public TutorialState get(UserId user) {
        var state = users.findById(user.id()).orElseThrow(ProjectAccessService::notFound).getTutorial();
        return state == null ? new TutorialState(NOT_STARTED, null) : state;
    }

    public TutorialState start(UserId user, String name) {
        // A retry can reuse the same project even if the account update failed after insertion.
        var id = new ProjectId(UUID.nameUUIDFromBytes(
                ("peel:interest-tutorial:" + user.id()).getBytes(StandardCharsets.UTF_8)).toString());
        return projectAccess.locked(id, () -> {
            var state = get(user);
            if (state.status() != NOT_STARTED) return state;
            if (!projects.existsById(id.id())) {
                projects.insert(new ProjectPersistence(id.id(), new ProjectPersistenceData(user, List.of(), name, "")));
            }
            return save(user, new TutorialState(IN_PROGRESS, id.id()));
        });
    }

    public TutorialState complete(UserId user, String projectId) {
        var id = new ProjectId(projectId);
        return projectAccess.locked(id, () -> {
            var state = get(user);
            if (!projectId.equals(state.projectId())) throw ProjectAccessService.notFound();
            if (state.status() == COMPLETED) return state;
            projectAccess.requireActive(projectAccess.requireProjectAccess(id, user));
            return save(user, new TutorialState(COMPLETED, projectId));
        });
    }

    private TutorialState save(UserId user, TutorialState state) {
        var result = mongo.updateFirst(Query.query(Criteria.where("id").is(user.id())),
                new Update().set("tutorial", state), UserPersistence.class);
        if (result.getMatchedCount() == 0) throw ProjectAccessService.notFound();
        return state;
    }
}
