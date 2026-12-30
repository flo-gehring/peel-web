package de.flogehring.peelserver.auth;

import de.flogehring.peelserver.config.PeelModuleTest;
import de.flogehring.peelserver.impl.project.ProjectRepository;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import de.flogehring.peelserver.impl.users.UserId;
import de.flogehring.peelserver.impl.users.UserPersistence;
import de.flogehring.peelserver.impl.users.UserPersistenceData;
import de.flogehring.peelserver.impl.users.UserRepository;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@PeelModuleTest
@AutoConfigureMockMvc
class TutorialLifecycleTest {
    private static final String TUTORIAL = "/api/me/tutorial";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired ProjectRepository projects;

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void storesTheLifecycleOnTheAccountAndKeepsItAfterProjectDeletion(boolean finish) throws Exception {
        var account = newAccount();
        var other = newAccount();
        mvc.perform(get(TUTORIAL)).andExpect(status().isUnauthorized());
        mvc.perform(get(TUTORIAL).with(user(account)))
                .andExpect(jsonPath("$.status").value("NOT_STARTED"));
        mvc.perform(put(TUTORIAL + "/start").with(user(account)).with(csrf())
                        .contentType("application/json").content("{\"name\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put(TUTORIAL + "/missing/complete").with(user(account)).with(csrf()))
                .andExpect(status().isNotFound());

        var start = put(TUTORIAL + "/start").with(user(account)).with(csrf())
                .contentType("application/json").content("{\"name\":\"Practice\"}");
        var response = mvc.perform(start).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS")).andReturn();
        var projectId = json.readTree(response.getResponse().getContentAsString()).path("projectId").asString();
        mvc.perform(start).andExpect(jsonPath("$.projectId").value(projectId));
        assertThat(projects.findAccessibleByUser(account.getUserId())).hasSize(1);
        var complete = TUTORIAL + "/" + projectId + "/complete";
        mvc.perform(put(complete).with(user(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(put(complete).with(user(account))).andExpect(status().isForbidden());
        if (finish) {
            mvc.perform(put(complete).with(user(account)).with(csrf()))
                    .andExpect(jsonPath("$.status").value("COMPLETED"));
        }

        var project = "/api/projects/" + projectId;
        mvc.perform(post(project + "/archive").with(user(account)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete(project).with(user(account)).with(csrf())
                        .contentType("application/json").content("{\"confirmation\":\"Practice\"}"))
                .andExpect(status().isNoContent());
        var expectedStatus = finish ? "COMPLETED" : "IN_PROGRESS";
        mvc.perform(get(TUTORIAL).with(user(account)))
                .andExpect(jsonPath("$.status").value(expectedStatus));
        mvc.perform(start).andExpect(jsonPath("$.status").value(expectedStatus));
        assertThat(projects.findAccessibleByUser(account.getUserId())).isEmpty();
        mvc.perform(get(TUTORIAL).with(user(other)))
                .andExpect(jsonPath("$.status").value("NOT_STARTED"));
    }

    private SpringUserDetails newAccount() {
        var data = new UserPersistenceData(UUID.randomUUID() + "@example.test", null);
        var saved = users.insert(new UserPersistence(null, data));
        return new SpringUserDetails(new UserId(saved.getId()), data);
    }
}
