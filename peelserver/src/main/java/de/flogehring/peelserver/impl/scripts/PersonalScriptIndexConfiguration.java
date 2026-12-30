package de.flogehring.peelserver.impl.scripts;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;

@Configuration
class PersonalScriptIndexConfiguration {
    @Bean
    InitializingBean personalScriptIndexes(MongoTemplate mongo) {
        return () -> {
            var scripts = mongo.indexOps(PersonalScript.class);
            scripts.createIndex(new Index().on("ownerId", Sort.Direction.ASC).on("name", Sort.Direction.ASC).unique());
            scripts.createIndex(new Index().on("ownerId", Sort.Direction.ASC).on("updatedAt", Sort.Direction.DESC));
        };
    }
}
