package de.flogehring.peelserver.auth;

import de.flogehring.peelserver.config.PeelModuleTest;
import de.flogehring.peelserver.impl.users.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@PeelModuleTest
@AutoConfigureMockMvc
class PersonalScriptTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    private static final String BASE = "/api/me/playground/scripts";

    @Test void privateScriptsKeepExactDraftsAndRejectStaleUpdates() throws Exception {
        var a = principal();
        var b = principal();
        String id = UUID.randomUUID().toString();
        String draft = "{\"unfinished\":";
        var create = Map.of("id", id, "name", "Example", "source", "unfinished", "expectedBindings", List.of(), "bindingsJson", draft);
        String payload = json.writeValueAsString(create);
        for (int attempt = 0; attempt < 2; attempt++)
            mvc.perform(post(BASE).with(user(a)).with(csrf()).contentType("application/json").content(payload))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(get(BASE).with(user(b))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        var otherId = UUID.randomUUID().toString();
        var sameName = Map.of("id", otherId, "name", "Example", "source", "other", "expectedBindings", List.of(), "bindingsJson", "{}");
        mvc.perform(post(BASE).with(user(a)).with(csrf()).contentType("application/json").content(json.writeValueAsString(sameName)))
                .andExpect(status().isConflict());
        mvc.perform(post(BASE).with(user(b)).with(csrf()).contentType("application/json").content(json.writeValueAsString(sameName)))
                .andExpect(status().isOk());
        mvc.perform(get(BASE).with(user(a))).andExpect(status().isOk()).andExpect(jsonPath("$[0].source").doesNotExist());
        mvc.perform(get(BASE + "/" + id).with(user(a))).andExpect(status().isOk())
                .andExpect(jsonPath("$.bindingsJson").value(draft)).andExpect(jsonPath("$.ownerId").doesNotExist());
        mvc.perform(get(BASE + "/" + id).with(user(b))).andExpect(status().isNotFound());
        var change = Map.of("name", "Renamed", "source", "1;", "expectedBindings", List.of(),
                "bindingsJson", "{}", "expectedVersion", 0);
        for (var user : List.of(b, a, a)) {
            mvc.perform(put(BASE + "/" + id).with(user(user)).with(csrf()).contentType("application/json")
                            .content(json.writeValueAsString(change)))
                    .andExpect(user == b ? status().isNotFound() : status().isOk());
        }
        mvc.perform(put(BASE + "/" + id).with(user(a)).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", "Stale", "source", "2;", "expectedBindings", List.of(),
                                "bindingsJson", "{}", "expectedVersion", 0))))
                .andExpect(status().isConflict());
        mvc.perform(delete(BASE + "/" + id).with(user(b)).with(csrf()).param("expectedVersion", "1")).andExpect(status().isNotFound());
        mvc.perform(delete(BASE + "/" + id).with(user(a)).with(csrf()).param("expectedVersion", "0")).andExpect(status().isConflict());
        mvc.perform(delete(BASE + "/" + id).with(user(a)).with(csrf()).param("expectedVersion", "1")).andExpect(status().isNoContent());
    }

    private static SpringUserDetails principal() {
        var id = UUID.randomUUID().toString();
        return new SpringUserDetails(new UserId(id), new UserPersistenceData(id + "@example.test", null));
    }
}
