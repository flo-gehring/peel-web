package de.flogehring.peelserver.impl.users;

import de.flogehring.peelserver.api.data.auth.TutorialState;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("users")
@Getter
public class UserPersistence {


    @Id
    private String id;
    private UserPersistenceData userPersistenceData;
    private @Nullable TutorialState tutorial;

    public UserPersistence(String id, UserPersistenceData userPersistenceData) {
        this.id = id;
        this.userPersistenceData = userPersistenceData;
    }
}
