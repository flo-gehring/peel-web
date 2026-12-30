package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peelserver.api.data.scripts.PersonalScriptData.*;
import de.flogehring.peelserver.api.error.ResourceNotFoundException;
import de.flogehring.peelserver.impl.files.FileConflictException;
import de.flogehring.peelserver.impl.run.ScriptInputLimits;
import de.flogehring.peelserver.impl.run.ExpectedBinding;
import de.flogehring.peelserver.impl.run.PlaygroundLimits;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;

@Service
public class PersonalScriptService {
    private static final ScriptInputLimits DRAFT_LIMITS = new ScriptInputLimits(65536, 262144, 256, 65536);
    private final MongoTemplate mongo;
    private final int maxPerUser;
    // The deployment has one backend. Bounded striped locks serialize the count + insert quota.
    private final ReentrantLock[] createLocks = IntStream.range(0, 128).mapToObj(i -> new ReentrantLock()).toArray(ReentrantLock[]::new);

    public PersonalScriptService(MongoTemplate mongo, @Value("${peel.playground.max-personal-scripts:100}") int maxPerUser) {
        this.mongo = mongo;
        if (maxPerUser < 1) throw new IllegalArgumentException("Personal script limit must be positive");
        this.maxPerUser = maxPerUser;
    }

    public List<PersonalScriptSummary> list(String owner) {
        var q = Query.query(Criteria.where("ownerId").is(owner)).with(Sort.by(Sort.Direction.DESC, "updatedAt"));
        q.fields().include("id", "name", "version", "createdAt", "updatedAt");
        return mongo.find(q, PersonalScript.class).stream().map(s ->
                new PersonalScriptSummary(s.id(), s.name(), s.version(), s.createdAt(), s.updatedAt())).toList();
    }

    public PersonalScriptDetail get(String owner, String id) {
        return detail(require(owner, id));
    }

    public PersonalScriptDetail create(String owner, PersonalScriptCreate request) {
        var name = validate(request.name(), request.source(), request.expectedBindings(), request.bindingsJson());
        String id = request.id().toString();
        var lock = createLocks[Math.floorMod(owner.hashCode(), createLocks.length)];
        lock.lock();
        try {
            var existing = mongo.findOne(owned(owner, id), PersonalScript.class);
            if (existing != null) return repeatedCreate(existing, name, request);
            if (mongo.count(Query.query(Criteria.where("ownerId").is(owner)), PersonalScript.class) >= maxPerUser)
                throw new FileConflictException("personal_script_limit", "Personal script limit reached.", Map.of());
            try {
                var now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
                return detail(mongo.insert(new PersonalScript(id, owner, name, request.source(),
                        request.expectedBindings(), request.bindingsJson(), 0, now, now)));
            } catch (DuplicateKeyException exception) {
                var concurrent = mongo.findOne(owned(owner, id), PersonalScript.class);
                if (concurrent != null) return repeatedCreate(concurrent, name, request);
                // Do not reveal whether the ID belongs to another account.
                throw nameConflict();
            }
        } finally {
            lock.unlock();
        }
    }

    public PersonalScriptDetail update(String owner, String id, PersonalScriptChange change) {
        var name = validate(change.name(), change.source(), change.expectedBindings(), change.bindingsJson());
        var current = require(owner, id);
        if (same(current, name, change.source(), change.expectedBindings(), change.bindingsJson())) return detail(current);
        if (current.version() != change.expectedVersion()) throw versionConflict(current);
        var update = new Update().set("name", name).set("source", change.source())
                .set("expectedBindings", change.expectedBindings()).set("bindingsJson", change.bindingsJson())
                .set("updatedAt", Instant.now()).inc("version", 1);
        try {
            var saved = mongo.findAndModify(versioned(owner, id, change.expectedVersion()), update,
                    FindAndModifyOptions.options().returnNew(true), PersonalScript.class);
            if (saved != null) return detail(saved);
        } catch (DuplicateKeyException exception) {
            throw nameConflict();
        }
        var latest = require(owner, id);
        if (same(latest, name, change.source(), change.expectedBindings(), change.bindingsJson())) return detail(latest);
        throw versionConflict(latest);
    }

    public void delete(String owner, String id, long expectedVersion) {
        var current = require(owner, id);
        if (current.version() != expectedVersion) throw versionConflict(current);
        if (mongo.remove(versioned(owner, id, expectedVersion), PersonalScript.class).getDeletedCount() == 0) {
            var latest = mongo.findOne(owned(owner, id), PersonalScript.class);
            if (latest != null) throw versionConflict(latest);
        }
    }

    private PersonalScript require(String owner, String id) {
        var found = mongo.findOne(owned(owner, id), PersonalScript.class);
        if (found == null) throw new ResourceNotFoundException("Resource not found");
        return found;
    }

    private static Query owned(String owner, String id) {
        return Query.query(Criteria.where("id").is(id).and("ownerId").is(owner));
    }

    private static Query versioned(String owner, String id, long version) {
        return owned(owner, id).addCriteria(Criteria.where("version").is(version));
    }

    private static String validate(String name, String source, List<ExpectedBinding> expected, String bindingsJson) {
        if (name == null || name.strip().isEmpty() || name.strip().length() > 120)
            throw new IllegalArgumentException("Script name must contain 1 to 120 characters");
        DRAFT_LIMITS.validate(source, expected, PlaygroundLimits::tooLarge);
        // A saved draft may contain incomplete JSON. Execution always validates the parsed object.
        if (bindingsJson == null || bindingsJson.getBytes(StandardCharsets.UTF_8).length > 128 * 1024)
            throw PlaygroundLimits.tooLarge("Bindings");
        return name.strip();
    }

    private static PersonalScriptDetail repeatedCreate(PersonalScript existing, String name, PersonalScriptCreate request) {
        if (existing.version() == 0 && same(existing, name, request.source(), request.expectedBindings(), request.bindingsJson()))
            return detail(existing);
        throw new FileConflictException("file_already_exists", "This script ID already exists. Creation never overwrites a script.", Map.of());
    }

    private static boolean same(PersonalScript script, String name, String source, List<ExpectedBinding> expected, String bindingsJson) {
        return script.name().equals(name) && script.source().equals(source)
                && script.expectedBindings().equals(expected) && script.bindingsJson().equals(bindingsJson);
    }

    private static PersonalScriptDetail detail(PersonalScript s) {
        return new PersonalScriptDetail(s.id(), s.name(), s.source(), s.expectedBindings(), s.bindingsJson(), s.version(), s.createdAt(), s.updatedAt());
    }

    private static FileConflictException versionConflict(PersonalScript script) {
        return new FileConflictException("file_version_conflict", "This script has changed.", Map.of("currentVersion", script.version()));
    }

    private static FileConflictException nameConflict() {
        return new FileConflictException("personal_script_name_conflict", "A script with this name already exists, or the ID cannot be used.", Map.of());
    }
}
