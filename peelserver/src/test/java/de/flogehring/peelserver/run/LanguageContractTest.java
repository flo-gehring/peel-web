package de.flogehring.peelserver.run;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.docker.compose.enabled=false", "spring.mail.host=localhost",
        "peel.auth.public-base-url=http://localhost:5173", "peel.auth.mail-from=noreply@peel.test",
        "minio.url=http://localhost:9000", "minio.access.name=testing", "minio.access.secret=testing-secret"
})
@AutoConfigureMockMvc
class LanguageContractTest {

    @Autowired MockMvc mvc;
    @MockitoBean(name = "projectAccessIndexes") InitializingBean projectIndexes;
    @MockitoBean(name = "personalScriptIndexes") InitializingBean personalIndexes;
    @MockitoBean(name = "userEmailIndex") InitializingBean userIndex;
    @MockitoBean(name = "recoverInterruptedPrintJobs")
    InitializingBean jobRecovery;
    @MockitoBean de.flogehring.peelserver.impl.auth.ApiTokenService tokens;

    @Test void exportsFullContractWithAnalysisAndRequiredInputs() throws Exception {
        var principal = new de.flogehring.peelserver.impl.users.SpringUserDetails(
                new de.flogehring.peelserver.impl.users.UserId("language-contract"),
                new de.flogehring.peelserver.impl.users.UserPersistenceData("contract@example.test", null));
        var response = mvc.perform(get("/v3/api-docs")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/scripts/analyze'].post").exists())
                .andExpect(jsonPath("$.paths['/api/playground/analyze'].post").exists())
                .andExpect(jsonPath("$.paths['/api/playground/run'].put").exists())
                .andExpect(jsonPath("$.paths['/api/me/playground/run'].put").exists())
                .andExpect(jsonPath("$.paths['/api/me/playground/scripts/{id}'].delete").exists())
                .andExpect(jsonPath("$.components.schemas.PlaygroundRunRequest.properties.projectId").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.PlaygroundRunRequest.properties.bindings.type").value("object"))
                .andExpect(jsonPath("$.components.schemas.RunRequest.properties.bindings.type").value("object"))
                .andExpect(jsonPath("$.paths['/api/me/tokens'].get").exists())
                .andExpect(jsonPath("$.paths['/api/me/tokens'].post.responses['201']").exists())
                .andExpect(jsonPath("$.paths['/api/me/tokens/{tokenId}'].delete.responses['204']").exists())
                .andExpect(jsonPath("$.components.schemas.ApiTokenScope.enum",
                        org.hamcrest.Matchers.hasItems("DOCUMENTS_PREVIEW", "PRINT_JOBS_RUN", "RENDER_CONFIGS_WRITE")))
                .andExpect(jsonPath("$.components.schemas.Symbol.properties.kind.enum",
                        org.hamcrest.Matchers.containsInAnyOrder("VARIABLE", "PARAMETER", "FUNCTION")))
                .andExpect(jsonPath("$.components.schemas.Symbol.properties.origin.enum",
                        org.hamcrest.Matchers.containsInAnyOrder("LOCAL", "EXTERNAL", "RUNTIME")))
                .andExpect(jsonPath("$.components.schemas.Occurrence.properties.role.enum",
                        org.hamcrest.Matchers.containsInAnyOrder("DECLARATION", "REFERENCE", "ASSIGNMENT", "CALL")))
                .andExpect(jsonPath("$.components.schemas.Diagnostic.properties.severity.enum",
                        org.hamcrest.Matchers.containsInAnyOrder("WARNING", "ERROR")))
                .andExpect(jsonPath("$.components.schemas.Diagnostic.properties.code.enum",
                        org.hamcrest.Matchers.containsInAnyOrder("SYNTAX_ERROR", "UNKNOWN_NAME",
                                "UNDECLARED_ASSIGNMENT", "DUPLICATE_DECLARATION", "UNINITIALIZED_VARIABLE",
                                "RETURN_OUTSIDE_FUNCTION", "DUPLICATE_BLOCK_NAME")))
                .andExpect(jsonPath("$.paths['/api/scripts/validate']").doesNotExist())
                .andExpect(jsonPath("$.components.schemas.ScriptContent.properties.expectedBindings").exists())
                .andExpect(jsonPath("$.components.schemas.RunRequest.properties.expectedBindings").exists())
                .andExpect(jsonPath("$.components.schemas.DocumentContent.properties.document").exists())
                .andExpect(jsonPath("$.components.schemas.DocumentContent.properties.templateHtml").doesNotExist())
                .andExpect(jsonPath("$.paths['/api/projects/{projectId}/files/{fileId}/blocks'].get").exists())
                .andExpect(jsonPath("$.paths['/api/print-jobs/{id}/data'].get.responses['200'].content['text/csv'].schema.format").value("binary"))
                .andExpect(jsonPath("$.paths['/api/print-jobs/{id}/file/{fileId}'].get.responses['200'].content['application/pdf'].schema.format").value("binary"))
                .andReturn().getResponse().getContentAsString();
        Files.writeString(Path.of("build/openapi.json"), response);
    }

    @Test void playgroundComputesWithoutProjectAndKeepsSessionBoundaries() throws Exception {
        var principal = new de.flogehring.peelserver.impl.users.SpringUserDetails(
                new de.flogehring.peelserver.impl.users.UserId("playground-account"),
                new de.flogehring.peelserver.impl.users.UserPersistenceData("playground@example.test", null));
        var body = "{\"script\":\"amount * 2;\",\"expectedBindings\":[{\"name\":\"amount\",\"description\":\"\"}],\"bindings\":{\"amount\":5}}";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/playground/run")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.value").value(10))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/playground/run")
                        .contentType("application/json").content(body)).andExpect(status().isForbidden());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/me/playground/run")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json").content(body)).andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/me/playground/run")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(principal))
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json").content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.value").value(10));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/playground/analyze")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json").content("{\"script\":\"amount;\",\"expectedBindings\":[{\"name\":\"amount\",\"description\":\"\"}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.symbols[?(@.name=='amount')].origin").value("EXTERNAL"));
        mvc.perform(get("/api/me/playground/scripts")).andExpect(status().isUnauthorized());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/playground/run")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json").content(" ".repeat(128 * 1024 + 1)))
                .andExpect(status().isPayloadTooLarge());
    }

    @Test void projectBearerTokensCannotAccessEitherPlayground() throws Exception {
        var token = org.mockito.Mockito.mock(de.flogehring.peelserver.impl.auth.ApiTokenPrincipal.class);
        org.mockito.Mockito.when(org.springframework.test.util.ReflectionTestUtils
                        .<java.util.Optional<de.flogehring.peelserver.impl.auth.ApiTokenPrincipal>>invokeMethod(tokens, "authenticate", "test-token"))
                .thenReturn(java.util.Optional.of(token));
        var body = "{\"script\":\"1;\",\"expectedBindings\":[],\"bindings\":{}}";
        for (String route : java.util.List.of("/api/playground/run", "/api/me/playground/run"))
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(route)
                            .header("Authorization", "Bearer test-token").contentType("application/json").content(body))
                    .andExpect(status().isForbidden());
        mvc.perform(get("/api/me/playground/scripts").header("Authorization", "Bearer test-token"))
                .andExpect(status().isForbidden());
    }

    @Test void exactNumericValuesSurviveHttpAndChildProcess() throws Exception {
        var body = "{\"script\":\"amount;\",\"expectedBindings\":[],\"bindings\":{\"amount\":0.1234567890123456789}}";
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/playground/run")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf())
                        .contentType("application/json").content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.value").value("0.1234567890123456789"));
    }
}
