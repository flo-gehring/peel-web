package de.flogehring.peelserver.auth;

import de.flogehring.peelserver.config.PeelModuleTest;
import de.flogehring.peelserver.impl.auth.ApiTokenService;
import de.flogehring.peelserver.impl.documenttemplates.Document;
import de.flogehring.peelserver.impl.files.FileContent;
import de.flogehring.peelserver.impl.files.ProjectFile;
import de.flogehring.peelserver.impl.files.ProjectFileRepository;
import de.flogehring.peelserver.impl.filestorage.StorageService;
import de.flogehring.peelserver.impl.printjobs.PrintJobRepository;
import de.flogehring.peelserver.impl.printjobs.PrintJobRunner;
import de.flogehring.peelserver.impl.project.ProjectId;
import de.flogehring.peelserver.impl.project.ProjectPersistence;
import de.flogehring.peelserver.impl.project.ProjectPersistenceData;
import de.flogehring.peelserver.impl.project.ProjectRepository;
import de.flogehring.peelserver.impl.renderconfig.ExpressionRenderConfiguration;
import de.flogehring.peelserver.impl.renderconfig.RenderConfigurationService;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import de.flogehring.peelserver.impl.users.UserId;
import de.flogehring.peelserver.impl.users.UserPersistenceData;
import de.flogehring.peelserver.impl.users.UserPersistence;
import de.flogehring.peelserver.impl.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static de.flogehring.peelserver.DocumentFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@PeelModuleTest
@AutoConfigureMockMvc
class ProjectAuthorizationTest {
    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    ProjectRepository projects;
    @Autowired
    ProjectFileRepository files;
    @Autowired
    PrintJobRepository jobs;
    @Autowired
    UserRepository users;
    @Autowired
    MongoTemplate mongo;
    @MockitoBean
    StorageService storage;
    @MockitoBean
    PrintJobRunner runner;
    SpringUserDetails owner, member, outsider;
    ProjectId project, otherProject;
    String scriptId, configId, documentId;

    @BeforeEach
    void setUp() {
        String prefix = UUID.randomUUID().toString();
        owner = principal(prefix + "-owner");
        member = principal(prefix + "-member");
        outsider = principal(prefix + "-outsider");
        project = new ProjectId(prefix + "-project");
        otherProject = new ProjectId(prefix + "-other");
        projects.save(new ProjectPersistence(project.id(), new ProjectPersistenceData(owner.getUserId(), List.of(member.getUserId()), "Project", "")));
        projects.save(new ProjectPersistence(otherProject.id(), new ProjectPersistenceData(outsider.getUserId(), List.of(owner.getUserId()), "Other", "")));
        scriptId = UUID.randomUUID().toString();
        insert(scriptId, "Script", new FileContent.ScriptContent("1 + 2;", java.util.List.of()));
        configId = prefix + "-config";
        var defaults = RenderConfigurationService.toDto(ExpressionRenderConfiguration.defaultConfig());
        insert(configId, "Config", new FileContent.RenderConfigContent(defaults.renderConfigurations(), defaults.namedOverrides()));
        documentId = prefix + "-document";
        insert(documentId, "Document", new FileContent.DocumentContent(doc(calculation(scriptId)), configId));
    }

    @Test
    void filtersProjectsAndRejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/projects/list").with(user(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.projectIdApi.id == '" + otherProject.id() + "')]").isEmpty());
        mvc.perform(get("/api/projects/" + project.id()).with(user(outsider))).andExpect(status().isNotFound());
        mvc.perform(get("/api/projects/" + project.id() + "/files/" + scriptId)).andExpect(status().isUnauthorized());
    }

    @Test
    void managesTokensUsingOnlyTheOwnersSessionAndCsrf() throws Exception {
        var endpoint = "/api/me/tokens";
        mvc.perform(post(endpoint).with(user(owner)).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        var token = token(owner, project, "SCRIPTS_WRITE");
        mvc.perform(get(endpoint).with(user(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].scopes", org.hamcrest.Matchers.containsInAnyOrder("SCRIPTS_READ", "SCRIPTS_WRITE")))
                .andExpect(jsonPath("$[0].token").doesNotExist());
        mvc.perform(bearer(get(endpoint), token)).andExpect(status().isForbidden());
        mvc.perform(delete(endpoint + "/" + token.id()).with(user(member)).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(delete(endpoint + "/" + token.id()).with(user(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(delete(endpoint + "/" + token.id()).with(user(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get(endpoint).with(user(owner))).andExpect(jsonPath("$[0].status").value("REVOKED"));
        mvc.perform(bearer(get("/api/projects/list").with(user(owner)), token)).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokensAndWrongSecretsCannotAuthenticate() throws Exception {
        var token = token(owner, project, "SCRIPTS_READ");
        var query = Query.query(Criteria.where("_id").is(token.id()));
        var stored = mongo.findOne(query, org.bson.Document.class, ApiTokenService.COLLECTION);
        assertThat(stored).doesNotContainKey("token");
        assertThat(stored.get("secretDigest")).isNotNull();
        var wrongSecret = token.secret().substring(0, token.secret().length() - 1)
                + (token.secret().endsWith("A") ? "B" : "A");
        mvc.perform(bearer(get("/api/projects/list"), new IssuedToken(token.id(), wrongSecret)))
                .andExpect(status().isUnauthorized());
        mongo.updateFirst(query, Update.update("expiresAt", Instant.now().minusSeconds(1)), ApiTokenService.COLLECTION);
        mvc.perform(bearer(get("/api/projects/list"), token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/tokens").with(user(owner))).andExpect(jsonPath("$[0].status").value("EXPIRED"));
    }

    @Test
    void filtersFileMetadataAndDetailsByTokenProjectAndStoredType() throws Exception {
        var token = token(owner, project, "DOCUMENTS_READ");
        var endpoint = "/api/projects/" + project.id() + "/files";
        mvc.perform(bearer(get("/api/projects/list"), token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].projectIdApi.id").value(project.id()));
        mvc.perform(bearer(get(endpoint), token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(documentId));
        mvc.perform(bearer(get(endpoint).param("type", "script"), token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(bearer(get(endpoint + "/" + documentId), token)).andExpect(status().isOk());
        mvc.perform(bearer(get(endpoint + "/" + scriptId), token)).andExpect(status().isNotFound());
        mvc.perform(bearer(get("/api/projects/" + otherProject.id()), token)).andExpect(status().isNotFound());
        mvc.perform(bearer(get("/api/projects/" + project.id()), token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.scripts.length()").value(0));
    }

    @Test
    void tokenWritesPreserveVersionChecksAndCannotCrossFileTypes() throws Exception {
        var token = token(owner, project, "SCRIPTS_WRITE", "DOCUMENTS_READ");
        var endpoint = "/api/projects/" + project.id() + "/files";
        var payload = Map.of("name", "Changed", "expectedVersion", 0,
                "content", Map.of("type", "script", "source", "4;", "expectedBindings", List.of()));
        mvc.perform(bearer(put(endpoint + "/" + scriptId).contentType("application/json").content(json.writeValueAsString(payload)), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(bearer(put(endpoint + "/" + scriptId).contentType("application/json").content(
                        json.writeValueAsString(Map.of("name", "Other change", "expectedVersion", 0, "content", payload.get("content")))), token))
                .andExpect(status().isConflict());
        mvc.perform(bearer(put(endpoint + "/" + documentId).contentType("application/json").content(json.writeValueAsString(payload)), token))
                .andExpect(status().isForbidden());
        mvc.perform(bearer(delete(endpoint + "/" + scriptId).param("expectedVersion", "1"), token))
                .andExpect(status().isForbidden());
    }

    @Test
    void previewPermissionCanRenderStoredScriptsWithoutGrantingScriptAccess() throws Exception {
        var token = token(owner, project, "DOCUMENTS_PREVIEW");
        mvc.perform(bearer(post("/api/documents/preview-stored/" + documentId)
                        .contentType("application/json").content("{}"), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pdfData").isNotEmpty());
        mvc.perform(bearer(get("/api/projects/" + project.id() + "/files/" + scriptId), token))
                .andExpect(status().isNotFound());
        mvc.perform(bearer(put("/api/scripts/run"), token)).andExpect(status().isForbidden());
    }

    @Test
    void printJobExecutionDoesNotGrantReadingOrCrossProjectAccess() throws Exception {
        var token = token(owner, project, "PRINT_JOBS_RUN");
        var job = mvc.perform(bearer(post("/api/projects/" + project.id() + "/print-jobs")
                        .contentType("application/json").content(json.writeValueAsString(
                                Map.of("name", "Agent batch", "documentId", Map.of("id", documentId)))), token))
                .andExpect(status().isOk()).andReturn();
        var id = json.readTree(job.getResponse().getContentAsString()).get("id").asText();
        var upload = multipart(org.springframework.http.HttpMethod.PUT, "/api/print-jobs/" + id + "/data")
                .file(new MockMultipartFile("file", "input.csv", "text/csv", "amount\n1".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                .header("Authorization", "Bearer " + token.secret());
        mvc.perform(upload).andExpect(status().isOk());
        mvc.perform(bearer(get("/api/print-jobs/" + id + "/data"), token)).andExpect(status().isForbidden());
        mvc.perform(bearer(get("/api/projects/" + project.id() + "/print-jobs/" + id), token)).andExpect(status().isForbidden());
        var readToken = token(owner, project, "PRINT_JOBS_READ");
        insert(project.id() + "-unused", "Unused document", files.findById(documentId).orElseThrow().content());
        mvc.perform(bearer(get("/api/projects/" + project.id() + "/print-jobs"), readToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.documents.length()").value(1))
                .andExpect(jsonPath("$.documents[0].documentId").value(documentId));
        mvc.perform(bearer(post("/api/print-jobs/" + id + "/run"), readToken)).andExpect(status().isForbidden());
        var foreignToken = token(owner, otherProject, "PRINT_JOBS_RUN");
        mvc.perform(bearer(post("/api/print-jobs/" + id + "/run"), foreignToken)).andExpect(status().isNotFound());
        mvc.perform(bearer(post("/api/print-jobs/" + id + "/run"), token)).andExpect(status().isOk());
        verify(runner).run(argThat(queued -> queued.getId().equals(id)), any());
    }

    @Test
    void tokenLosesProjectAccessAfterMembershipIsRemoved() throws Exception {
        var token = token(member, project, "DOCUMENTS_READ", "RENDER_CONFIGS_READ");
        var path = "/api/projects/" + project.id() + "/files";
        mvc.perform(bearer(get(path), token)).andExpect(status().isOk());
        projects.save(new ProjectPersistence(project.id(),
                new ProjectPersistenceData(owner.getUserId(), List.of(), "Project", "")));
        mvc.perform(bearer(get(path), token)).andExpect(status().isUnauthorized());
        mvc.perform(bearer(get("/api/render-config/default"), token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/tokens").with(user(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PROJECT_ACCESS_REVOKED"));
    }

    @Test
    void tokenKeepsReadAccessWhileArchivedAndCanWriteAfterRestoration() throws Exception {
        var token = token(owner, project, "SCRIPTS_WRITE", "SCRIPTS_RUN", "DOCUMENTS_PREVIEW");
        var path = "/api/projects/" + project.id();
        var scriptPath = path + "/files/" + scriptId;
        var update = Map.of("name", "Changed", "expectedVersion", 0,
                "content", Map.of("type", "script", "source", "4;", "expectedBindings", List.of()));
        var run = Map.of("projectId", Map.of("id", project.id()), "script", "1 + 2;",
                "expectedBindings", List.of(), "bindings", Map.of());
        mvc.perform(post(path + "/archive").with(user(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me/tokens").with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].projectArchived").value(true));
        mvc.perform(bearer(get(scriptPath), token)).andExpect(status().isOk());
        mvc.perform(bearer(body(put(scriptPath), update), token)).andExpect(status().isConflict());
        mvc.perform(bearer(body(put("/api/scripts/run"), run), token)).andExpect(status().isConflict());
        mvc.perform(bearer(body(post("/api/documents/preview-stored/" + documentId), Map.of()), token))
                .andExpect(status().isConflict());
        mvc.perform(post(path + "/restore").with(user(owner)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/me/tokens").with(user(owner)))
                .andExpect(jsonPath("$[0].projectArchived").value(false));
        mvc.perform(bearer(body(put(scriptPath), update), token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void deletingAndDeletedProjectsInvalidateTokensEvenForGlobalDefaults() throws Exception {
        var token = token(owner, project, "RENDER_CONFIGS_READ");
        var defaults = "/api/render-config/default";
        mvc.perform(bearer(get(defaults), token)).andExpect(status().isOk());
        mongo.updateFirst(Query.query(Criteria.where("id").is(project.id())),
                Update.update("state", de.flogehring.peelserver.impl.project.ProjectState.DELETING),
                ProjectPersistence.class);
        mvc.perform(bearer(get(defaults), token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/tokens").with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PROJECT_DELETING"));
        mvc.perform(body(delete("/api/projects/" + project.id()), Map.of("confirmation", "Project"))
                        .with(user(owner)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(bearer(get(defaults), token)).andExpect(status().isUnauthorized());
        mvc.perform(bearer(get("/api/projects/list"), token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me/tokens").with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(token.id()))
                .andExpect(jsonPath("$[0].status").value("PROJECT_DELETED"))
                .andExpect(jsonPath("$[0].projectArchived").value(false));
    }

    private IssuedToken token(SpringUserDetails user, ProjectId targetProject, String... scopes) throws Exception {
        users.save(new UserPersistence(user.getUserId().id(), new UserPersistenceData(user.getUsername(), null)));
        var created = mvc.perform(post("/api/me/tokens").with(user(user)).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", "Agent", "projectId", targetProject.id(), "scopes", scopes))))
                .andExpect(status().isCreated()).andExpect(header().string("Cache-Control", "no-store")).andReturn();
        var result = json.readTree(created.getResponse().getContentAsString());
        return new IssuedToken(result.get("metadata").get("id").asText(), result.get("token").asText());
    }

    private MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, IssuedToken token) {
        return request.header("Authorization", "Bearer " + token.secret());
    }

    private record IssuedToken(String id, String secret) {}

    @Test
    void savedInputContractsSurviveBlockSelectionAndStructuredPreviewResolution() throws Exception {
        var original = files.findById(scriptId).orElseThrow();
        files.save(new ProjectFile(original.id(), original.projectId(), original.name(), original.description(),
                original.version(), new FileContent.ScriptContent("report: { amount * 2; }",
                        List.of(new de.flogehring.peelserver.impl.run.ExpectedBinding("amount", "Net amount"))),
                original.createdAt(), original.updatedAt()));
        mvc.perform(get("/api/projects/" + project.id() + "/files/" + scriptId + "/blocks").with(user(member)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].name").value("report"));
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(member)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("missing_bindings"))
                .andExpect(jsonPath("$.error.details.missingBindings[0]").value("amount"));
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of("amount", 3)).with(user(member)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pdfData").isNotEmpty());
    }

    @Test
    void printJobsHaveTheirOwnProjectAndDoNotExposeForeignFiles() throws Exception {
        var created = mvc.perform(body(post("/api/projects/" + project.id() + "/print-jobs"), Map.of("name", "Job", "documentId", Map.of("id", documentId)))
                .with(user(member))).andExpect(status().isOk()).andReturn();
        String jobId = json.readTree(created.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/projects/" + project.id() + "/print-jobs").with(user(outsider))).andExpect(status().isNotFound());
        mvc.perform(post("/api/print-jobs/" + jobId + "/run").with(user(outsider)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/print-jobs/" + jobId + "/data").with(user(outsider))).andExpect(status().isNotFound());
        mvc.perform(get("/api/print-jobs/" + jobId + "/file/guessed.pdf").with(user(outsider))).andExpect(status().isNotFound());
        mvc.perform(multipart("/api/print-jobs/" + jobId + "/data").file(new MockMultipartFile("file", "test.csv", "text/csv", "a\n1".getBytes()))
                .with(request -> {
                    request.setMethod("PUT");
                    return request;
                }).with(user(outsider)).with(csrf())).andExpect(status().isNotFound());
        verifyNoInteractions(storage);
        verifyNoInteractions(runner);
        assertThat(jobs.findById(jobId).orElseThrow().getPrintJobPersistenceData().status()).isEqualTo(de.flogehring.peelserver.api.data.print.jobs.PrintJobStatus.CREATED);
        var storedJob = jobs.findById(jobId).orElseThrow();
        storedJob.updateFileName("data.csv");
        storedJob.setDocumentIds(List.of("result.pdf"));
        jobs.save(storedJob);
        files.deleteById(documentId);
        mvc.perform(get("/api/projects/" + project.id() + "/print-jobs").with(user(member))).andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedDocuments[0].jobs[0].projectId.id").value(project.id()));
        mvc.perform(post("/api/print-jobs/" + jobId + "/run").with(user(member)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/print-jobs/" + jobId + "/file/guessed.pdf").with(user(member))).andExpect(status().isNotFound());
        verifyNoInteractions(storage);
        when(storage.openFile("print-jobs", "result.pdf")).thenReturn(new java.io.ByteArrayInputStream("pdf".getBytes()));
        mvc.perform(get("/api/print-jobs/" + jobId + "/file/result.pdf").with(user(member)))
                .andExpect(status().isOk()).andExpect(content().bytes("pdf".getBytes()));
        when(storage.openFile("print-jobs", jobId)).thenReturn(new java.io.ByteArrayInputStream("csv".getBytes()));
        mvc.perform(get("/api/print-jobs/" + jobId + "/data").with(user(owner)))
                .andExpect(status().isOk()).andExpect(content().bytes("csv".getBytes()));
    }

    @Test
    void rendersOwnProjectPreviewsAndRejectsForeignPreviewContexts() throws Exception {
        mvc.perform(body(post("/api/documents/preview"), Map.of("projectId", Map.of("id", project.id()),
                "document", doc(calculation(scriptId)), "bindings", Map.of(), "renderConfigId", configId))
                .with(user(member))).andExpect(status().isOk()).andExpect(jsonPath("$.pdfData").isNotEmpty());
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pdfData").isNotEmpty());
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(outsider)))
                .andExpect(status().isNotFound());
        mvc.perform(body(post("/api/documents/preview"), Map.of("projectId", Map.of("id", project.id()),
                "document", textDocument(), "bindings", Map.of(), "renderConfigId", configId))
                .with(user(outsider))).andExpect(status().isNotFound());
    }

    @Test
    void validatesPreviewContextAndMissingReferences() throws Exception {
        mvc.perform(body(post("/api/documents/preview"), Map.of("document", textDocument(), "bindings", Map.of(), "renderConfigId", configId))
                .with(user(owner))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/projects/" + project.id() + "/files/does-not-exist").with(user(owner))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("not_found"));
        files.deleteById(scriptId);
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(member))).andExpect(status().isNotFound());
        verifyNoInteractions(storage, runner);
    }

    @Test
    void checksCurrentMembershipOnEveryRequestAndDispatchesValidJobs() throws Exception {
        mvc.perform(get("/api/projects/" + project.id() + "/files/" + scriptId).with(user(member))).andExpect(status().isOk());
        String jobId = createJob(member);
        var pending = jobs.findById(jobId).orElseThrow();
        pending.updateFileName("input.csv");
        jobs.save(pending);
        mvc.perform(post("/api/print-jobs/" + jobId + "/run").with(user(member)).with(csrf())).andExpect(status().isOk());
        verify(runner).run(argThat(job -> job.getProjectId().equals(project)), argThat(document -> document.scripts().containsKey(scriptId)));
        verify(storage).processFile(eq("print-jobs"), eq(jobId), any());
        clearInvocations(storage);
        projects.save(new ProjectPersistence(project.id(), new ProjectPersistenceData(owner.getUserId(), List.of(), "Project", "")));
        mvc.perform(get("/api/projects/" + project.id() + "/files/" + scriptId).with(user(member))).andExpect(status().isNotFound());
        mvc.perform(get("/api/print-jobs/" + jobId + "/data").with(user(member))).andExpect(status().isNotFound());
        verifyNoInteractions(storage);
    }

    private String createJob(SpringUserDetails user) throws Exception {
        var response = mvc.perform(body(post("/api/projects/" + project.id() + "/print-jobs"), Map.of("name", "Job", "documentId", Map.of("id", documentId)))
                .with(user(user))).andExpect(status().isOk()).andReturn();
        return json.readTree(response.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void storedPreviewAndPrintExecutionRecheckReferenceProjectBoundaries() throws Exception {
        String foreignId = UUID.randomUUID().toString();
        files.insert(new ProjectFile(foreignId,otherProject,"Foreign","",0,new FileContent.ScriptContent("99;", java.util.List.of()),Instant.now(),Instant.now()));
        var document = files.findById(documentId).orElseThrow();
        files.save(new ProjectFile(document.id(), document.projectId(), document.name(), document.description(), document.version(),
                new FileContent.DocumentContent(doc(calculation(foreignId)), configId), document.createdAt(), document.updatedAt()));
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(owner))).andExpect(status().isNotFound());
        String job = createJob(owner);
        mvc.perform(post("/api/print-jobs/" + job + "/run").with(user(owner)).with(csrf())).andExpect(status().isNotFound());
        verifyNoInteractions(runner, storage);
    }

    @Test
    void tablesUseAuthorizedReferencesAndPassAnImmutableTemplateToPrintJobs() throws Exception {
        var original = files.findById(documentId).orElseThrow();
        var tableDocument = doc(table(scriptId));
        files.save(new ProjectFile(original.id(), original.projectId(), original.name(), original.description(), original.version(),
                new FileContent.DocumentContent(tableDocument, configId), original.createdAt(), original.updatedAt()));
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pdfData").isNotEmpty());
        String job = createJob(owner);
        var pending = jobs.findById(job).orElseThrow();
        pending.updateFileName("table.csv");
        jobs.save(pending);
        mvc.perform(post("/api/print-jobs/" + job + "/run").with(user(owner)).with(csrf())).andExpect(status().isOk());
        var captured = org.mockito.ArgumentCaptor.forClass(Document.class);
        verify(runner).run(any(), captured.capture());
        assertThat(captured.getValue().document()).isEqualTo(tableDocument);
        String foreign = UUID.randomUUID().toString();
        files.insert(new ProjectFile(foreign, otherProject, "Foreign", "", 0, new FileContent.ScriptContent("99;", java.util.List.of()), Instant.now(), Instant.now()));
        files.save(new ProjectFile(original.id(), original.projectId(), original.name(), original.description(), original.version(),
                new FileContent.DocumentContent(doc(table(foreign)), configId), original.createdAt(), original.updatedAt()));
        assertThat(captured.getValue().document()).isEqualTo(tableDocument);
        mvc.perform(body(post("/api/documents/preview-stored/" + documentId), Map.of()).with(user(owner))).andExpect(status().isNotFound());
        String invalidJob = createJob(owner);
        mvc.perform(post("/api/print-jobs/" + invalidJob + "/run").with(user(owner)).with(csrf())).andExpect(status().isNotFound());
        verifyNoMoreInteractions(runner);
    }

    private void insert(String id, String name, FileContent content) {
        files.insert(new ProjectFile(id, project, name, "", 0, content, Instant.now(), Instant.now()));
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.with(csrf()).contentType("application/json").content(json.writeValueAsString(body));
    }

    private SpringUserDetails principal(String id) {
        return new SpringUserDetails(new UserId(id), new UserPersistenceData(id + "@example.test", null));
    }
}
