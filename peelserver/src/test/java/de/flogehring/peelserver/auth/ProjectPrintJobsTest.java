package de.flogehring.peelserver.auth;

import de.flogehring.peelserver.api.data.print.jobs.PrintJobId;
import de.flogehring.peelserver.api.data.print.jobs.PrintJobStatus;
import de.flogehring.peelserver.config.PeelModuleTest;
import de.flogehring.peelserver.impl.documenttemplates.DocumentId;
import de.flogehring.peelserver.impl.files.FileContent;
import de.flogehring.peelserver.impl.files.ProjectFile;
import de.flogehring.peelserver.impl.files.ProjectFileRepository;
import de.flogehring.peelserver.impl.filestorage.StorageService;
import de.flogehring.peelserver.impl.printjobs.PrintJobPersistence;
import de.flogehring.peelserver.impl.printjobs.PrintJobRepository;
import de.flogehring.peelserver.impl.project.ProjectId;
import de.flogehring.peelserver.impl.project.ProjectPersistence;
import de.flogehring.peelserver.impl.project.ProjectPersistenceData;
import de.flogehring.peelserver.impl.project.ProjectRepository;
import de.flogehring.peelserver.impl.users.SpringUserDetails;
import de.flogehring.peelserver.impl.users.UserId;
import de.flogehring.peelserver.impl.users.UserPersistenceData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openpdf.text.Paragraph;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static de.flogehring.peelserver.DocumentFixtures.textDocument;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@PeelModuleTest
@AutoConfigureMockMvc
class ProjectPrintJobsTest {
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
    MongoTemplate mongo;
    @Autowired
    StorageService storage;
    @Autowired
    @Qualifier("recoverInterruptedPrintJobs")
    InitializingBean jobRecovery;
    String project, document;
    SpringUserDetails owner, outsider;

    @Test
    void largeCsvAndPdfRoundTripThroughSeaweedFsAndRequireProjectAccess() throws Exception {
        String id = create("Large downloads");
        String csvPath = "/api/print-jobs/" + id + "/data";
        String fileId = id + "_1.pdf";
        String pdfPath = "/api/print-jobs/" + id + "/file/" + fileId;
        byte[] csv = ("label\r\n" + ("x".repeat(1950) + "\r\n").repeat(500)).getBytes(UTF_8);
        mvc.perform(multipart(HttpMethod.PUT, csvPath)
                        .file(new MockMultipartFile("file", "large.csv", "text/csv", csv))
                        .with(user(owner)).with(csrf()))
                .andExpect(status().isOk());

        byte[] attachment = new byte[6 * 1024 * 1024];
        new Random(41).nextBytes(attachment);
        var pdfOutput = new ByteArrayOutputStream();
        try (var pdfDocument = new org.openpdf.text.Document()) {
            var writer = PdfWriter.getInstance(pdfDocument, pdfOutput);
            pdfDocument.open();
            pdfDocument.add(new Paragraph("Large download fixture"));
            writer.addFileAttachment("Fixture data", attachment, null, "fixture.bin");
        }
        byte[] pdf = pdfOutput.toByteArray();
        assertThat(pdf.length).isBetween(6 * 1024 * 1024, 10 * 1024 * 1024);
        storage.uploadFile("print-jobs", fileId, new ByteArrayInputStream(pdf), pdf.length, "application/pdf");
        var job = jobs.findById(id).orElseThrow();
        job.setDocumentIds(List.of(fileId));
        job.updateStatus(PrintJobStatus.COMPLETED);
        jobs.save(job);

        for (String path : List.of(csvPath, pdfPath)) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).with(user(outsider))).andExpect(status().isNotFound());
        }
        mvc.perform(get(csvPath).with(user(owner)))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().bytes(csv));
        mvc.perform(get(pdfPath).with(user(owner)))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("application/pdf"))
                .andExpect(content().bytes(pdf));
    }

    @Test
    void startupRecoveryFailsInterruptedJobsWithoutChangingOtherStatuses() throws Exception {
        for (var status : PrintJobStatus.values()) {
            var job = PrintJobPersistence.init(new PrintJobId(UUID.randomUUID().toString()),
                    new DocumentId(document), new ProjectId(project), status.name(), "Template");
            job.updateStatus(status);
            job.updateFileName("input.csv");
            job.setDocumentIds(List.of("output.pdf"));
            jobs.insert(job);
        }

        jobRecovery.afterPropertiesSet();

        assertThat(jobs.findByProjectId(new ProjectId(project))).hasSize(PrintJobStatus.values().length)
                .allSatisfy(job -> {
                    var data = job.getPrintJobPersistenceData();
                    var originalStatus = PrintJobStatus.valueOf(data.name());
                    boolean interrupted = originalStatus == PrintJobStatus.CALCULATING
                            || originalStatus == PrintJobStatus.PRINTING;
                    assertThat(data.status()).isEqualTo(interrupted ? PrintJobStatus.FAILED : originalStatus);
                    assertThat(data.fileIds()).isEqualTo(interrupted ? List.of() : List.of("output.pdf"));
                    assertThat(data.fileName()).isEqualTo("input.csv");
                });
    }

    @BeforeEach
    void setup() {
        project = UUID.randomUUID().toString();
        document = UUID.randomUUID().toString();
        owner = principal("owner");
        outsider = principal("outsider");
        projects.insert(new ProjectPersistence(project, new ProjectPersistenceData(owner.getUserId(), List.of(), "Project", "")));
        insertDocument(document, "Invoice");
    }

    @Test
    void groupsAllDocumentsIncludingEmptyOnesAndKeepsDeletedDocumentsSeparate() throws Exception {
        insertDocument(UUID.randomUUID().toString(), "Empty");
        String first = create("First");
        mongo.updateFirst(Query.query(Criteria.where("id").is(first)), new Update().set("createdAt", Instant.now().minusSeconds(60)), PrintJobPersistence.class);
        String second = create("Second");
        mvc.perform(get(base()).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.documents.length()").value(2))
                .andExpect(jsonPath("$.documents[0].name").value("Empty"))
                .andExpect(jsonPath("$.documents[0].jobs.length()").value(0))
                .andExpect(jsonPath("$.documents[1].jobs[0].printJobId.id").value(second));
        files.deleteById(document);
        mvc.perform(get(base()).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.documents.length()").value(1))
                .andExpect(jsonPath("$.deletedDocuments[0].documentId").value(document))
                .andExpect(jsonPath("$.deletedDocuments[0].name").value("Invoice"))
                .andExpect(jsonPath("$.deletedDocuments[0].jobs.length()").value(2));
        String replacement = UUID.randomUUID().toString();
        insertDocument(replacement, "Invoice");
        mvc.perform(get(base()).with(user(owner))).andExpect(jsonPath("$.documents[1].documentId").value(replacement))
                .andExpect(jsonPath("$.documents[1].jobs.length()").value(0))
                .andExpect(jsonPath("$.deletedDocuments[0].documentId").value(document));
    }

    @Test
    void snapshotsDocumentNameAndDateAndPreservesThemDuringJobUpdates() throws Exception {
        String id = create(" Job ");
        var job = jobs.findById(id).orElseThrow();
        assertThat(job.getCreatedAt()).isNotNull();
        assertThat(job.getDocumentName()).isEqualTo("Invoice");
        job.updateFileName("data.csv");
        jobs.save(job);
        mongo.updateFirst(Query.query(Criteria.where("id").is(document)), new Update().set("name", "Renamed"), ProjectFile.class);
        mvc.perform(get(base()).with(user(owner))).andExpect(jsonPath("$.documents[0].name").value("Renamed"))
                .andExpect(jsonPath("$.documents[0].jobs[0].documentName").value("Invoice"));
        mvc.perform(get(base() + "/" + id).with(user(owner))).andExpect(jsonPath("$.currentDocumentName").value("Renamed"))
                .andExpect(jsonPath("$.job.name").value("Job"));
        files.deleteById(document);
        mvc.perform(get(base() + "/" + id).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.currentDocumentName").isEmpty()).andExpect(jsonPath("$.job.documentName").value("Invoice"));
        mvc.perform(post("/api/print-jobs/" + id + "/run").with(user(owner)).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void checksProjectBoundariesAndArchiveStateForListDetailAndCreation() throws Exception {
        mvc.perform(get(base())).andExpect(status().isUnauthorized());
        mvc.perform(get(base()).with(user(outsider))).andExpect(status().isNotFound());
        String id = create("Job");
        mvc.perform(get(base() + "/" + id).with(user(outsider))).andExpect(status().isNotFound());
        String other = UUID.randomUUID().toString();
        projects.insert(new ProjectPersistence(other, new ProjectPersistenceData(owner.getUserId(), List.of(), "Other", "")));
        mvc.perform(post("/api/projects/" + other + "/print-jobs").with(user(owner)).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", "Foreign", "documentId", Map.of("id", document))))).andExpect(status().isNotFound());
        mvc.perform(get("/api/projects/" + other + "/print-jobs/" + id).with(user(owner))).andExpect(status().isNotFound());
        mvc.perform(post("/api/projects/" + project + "/archive").with(user(owner)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get(base()).with(user(owner))).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ARCHIVED"));
        mvc.perform(post(base()).with(user(owner)).with(csrf()).contentType("application/json")
                .content(json.writeValueAsString(Map.of("name", "Blocked", "documentId", Map.of("id", document))))).andExpect(status().isConflict());
    }

    @Test
    void handlesJobsWithMissingDatesAndDocumentNamesWithoutChangingStoredData() throws Exception {
        String older = create("Older"), newer = create("Newer");
        mongo.updateFirst(Query.query(Criteria.where("id").is(older)), new Update().unset("createdAt").unset("documentName"), PrintJobPersistence.class);
        mvc.perform(get(base()).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.documents[0].jobs[0].printJobId.id").value(newer))
                .andExpect(jsonPath("$.documents[0].jobs[1].printJobId.id").value(older));
        files.deleteById(document);
        mvc.perform(get(base()).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedDocuments[0].name").value("Invoice"));
        mongo.updateFirst(Query.query(Criteria.where("id").is(newer)), new Update().unset("createdAt").unset("documentName"), PrintJobPersistence.class);
        mvc.perform(get(base()).with(user(owner))).andExpect(status().isOk())
                .andExpect(jsonPath("$.deletedDocuments[0].name").value("Gelöschte Dokumentvorlage"));
        assertThat(mongo.getCollection("printjobs").find(new org.bson.Document("_id", older)).first().containsKey("createdAt")).isFalse();
    }

    private String base() {
        return "/api/projects/" + project + "/print-jobs";
    }

    @Test
    void signInRedirectPreservesProjectPrintJobRoutes() {
        String path = "/projects/" + project + "/print-jobs/job";
        assertThat(de.flogehring.peelserver.impl.auth.AuthLinkService.safeRedirect(path)).isEqualTo(path);
        assertThat(de.flogehring.peelserver.impl.auth.AuthLinkService.safeRedirect("/print-jobs")).isEqualTo("/");
        assertThat(de.flogehring.peelserver.impl.auth.AuthLinkService.safeRedirect("https://example.test")).isEqualTo("/");
    }

    private String create(String name) throws Exception {
        var result = mvc.perform(post(base()).with(user(owner)).with(csrf()).contentType("application/json")
                        .content(json.writeValueAsString(Map.of("name", name, "documentId", Map.of("id", document)))))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asText();
    }

    private void insertDocument(String id, String name) {
        files.insert(new ProjectFile(id, new ProjectId(project), name, "", 0,
                new FileContent.DocumentContent(textDocument(), "config"), Instant.now(), Instant.now()));
    }

    private SpringUserDetails principal(String suffix) {
        return new SpringUserDetails(new UserId(project + suffix), new UserPersistenceData(project + suffix + "@test.example", null));
    }
}
