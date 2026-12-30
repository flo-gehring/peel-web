package de.flogehring.peelserver.impl.scripts;

import de.flogehring.peelserver.impl.run.ExpectedBinding;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import java.time.Instant;
import java.util.List;

@Document("personal-scripts")
public record PersonalScript(@Id String id, String ownerId, String name, String source,
        List<ExpectedBinding> expectedBindings, String bindingsJson, long version,
        Instant createdAt, Instant updatedAt) {}
