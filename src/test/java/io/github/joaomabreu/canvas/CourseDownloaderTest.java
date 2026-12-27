package io.github.joaomabreu.canvas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CourseDownloaderTest {
    private static final Course COURSE = new Course(1, "Databases");
    private static final String MODULES = "/api/v1/courses/1/modules?per_page=100";
    private static final String ITEMS = "/api/v1/courses/1/modules/10/items?per_page=100";
    private static final String UPDATED_AT = "2026-03-01T12:00:00Z";

    @TempDir
    private Path destination;
    private Path moduleFolder;
    private FakeCanvas canvas;
    private CourseDownloader downloader;

    @BeforeEach
    void setUp() throws IOException {
        canvas = new FakeCanvas();
        canvas.respond(MODULES, 200, "[{\"id\":10,\"name\":\"SQL\",\"position\":1}]");
        moduleFolder = destination.resolve("Databases").resolve("1 - SQL");
        CanvasClient client = new CanvasClient(canvas.uri(), "fake-token", Duration.ofMillis(1));
        downloader = new CourseDownloader(client, destination);
    }

    @AfterEach
    void tearDown() {
        canvas.stop();
    }

    @Test
    void savesFileInModuleFolderWithCanvasDate() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "]");
        respondFile(100, "slides.pdf", "content", UPDATED_AT);

        downloader.download(COURSE);

        Path file = moduleFolder.resolve("slides.pdf");
        assertEquals("content", Files.readString(file));
        assertEquals(Instant.parse(UPDATED_AT), Files.getLastModifiedTime(file).toInstant());
        assertFalse(Files.exists(moduleFolder.resolve("slides.pdf.part")));
    }

    @Test
    void downloadsOnlyFilesAndListsOtherItems() throws Exception {
        canvas.respond(ITEMS, 200, """
                [%s,
                 {"type":"Page","title":"Welcome","html_url":"https://canvas.example/pages/1"},
                 {"type":"SubHeader","title":"Week 1"}]
                """.formatted(fileItem(100)));
        respondFile(100, "slides.pdf", "content", UPDATED_AT);

        DownloadSummary summary = downloader.download(COURSE);

        assertEquals(List.of(moduleFolder.resolve("slides.pdf")), summary.downloaded());
        assertEquals(List.of(new ModuleItem("Welcome", "Page", null, "https://canvas.example/pages/1")),
                summary.otherItems());
    }

    @Test
    void skipsUnchangedFile() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "]");
        respondFile(100, "slides.pdf", "content", UPDATED_AT);
        downloader.download(COURSE);

        DownloadSummary summary = downloader.download(COURSE);

        assertEquals(List.of(moduleFolder.resolve("slides.pdf")), summary.skipped());
        assertTrue(summary.downloaded().isEmpty());
        assertEquals(1, canvas.requestsTo("/files/100/download").size());
    }

    @Test
    void downloadsAgainWhenFileWasUpdated() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "]");
        respondFile(100, "slides.pdf", "version 1", UPDATED_AT);
        respondFile(100, "slides.pdf", "version 2", "2026-03-02T12:00:00Z");
        downloader.download(COURSE);

        downloader.download(COURSE);

        assertEquals("version 2", Files.readString(moduleFolder.resolve("slides.pdf")));
    }

    @Test
    void addsIdWhenNameIsRepeatedInModule() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "," + fileItem(200) + "]");
        respondFile(100, "slides.pdf", "first", UPDATED_AT);
        respondFile(200, "slides.pdf", "second", UPDATED_AT);

        downloader.download(COURSE);

        assertEquals("first", Files.readString(moduleFolder.resolve("slides.pdf")));
        assertEquals("second", Files.readString(moduleFolder.resolve("slides (200).pdf")));
    }

    @Test
    void replacesInvalidCharactersInFileName() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "]");
        respondFile(100, "../list 1: joins?.pdf", "content", UPDATED_AT);

        downloader.download(COURSE);

        assertTrue(Files.exists(moduleFolder.resolve(".._list 1_ joins_.pdf")));
    }

    @Test
    void recordsForbiddenAndLockedFilesAndContinues() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "," + fileItem(200) + "," + fileItem(300) + "]");
        canvas.respond("/api/v1/courses/1/files/100", 403, "");
        canvas.respond("/api/v1/courses/1/files/200", 200,
                "{\"id\":200,\"display_name\":\"exam.pdf\",\"url\":\"\",\"locked_for_user\":true}");
        respondFile(300, "slides.pdf", "content", UPDATED_AT);

        DownloadSummary summary = downloader.download(COURSE);

        assertEquals(List.of("File 100: acesso negado (HTTP 403)", "File 200: arquivo bloqueado no Canvas"),
                summary.failures());
        assertEquals(List.of(moduleFolder.resolve("slides.pdf")), summary.downloaded());
    }

    @Test
    void recordsFileWithoutPermissionAndContinues() throws Exception {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "," + fileItem(200) + "]");
        canvas.respond("/api/v1/courses/1/files/100", 401, "");
        respondFile(200, "slides.pdf", "content", UPDATED_AT);

        DownloadSummary summary = downloader.download(COURSE);

        assertEquals(List.of("File 100: acesso negado (HTTP 401)"), summary.failures());
        assertEquals(List.of(moduleFolder.resolve("slides.pdf")), summary.downloaded());
    }

    @Test
    void stopsWhenTokenIsInvalid() {
        canvas.respond(ITEMS, 200, "[" + fileItem(100) + "]");
        canvas.respond("/api/v1/courses/1/files/100", 401, "",
                Map.of("WWW-Authenticate", "Bearer realm=\"canvas-lms\""));

        assertThrows(InvalidTokenException.class, () -> downloader.download(COURSE));
    }

    private String fileItem(long id) {
        return "{\"type\":\"File\",\"title\":\"File %d\",\"url\":\"%s\"}"
                .formatted(id, canvas.url("/api/v1/courses/1/files/" + id));
    }

    private void respondFile(long id, String name, String content, String updatedAt) {
        String downloadPath = "/files/" + id + "/download";
        canvas.respond("/api/v1/courses/1/files/" + id, 200, """
                {"id":%d,"display_name":"%s","size":%d,"url":"%s","updated_at":"%s","locked_for_user":false}
                """.formatted(id, name, content.length(), canvas.url(downloadPath), updatedAt));
        canvas.respond(downloadPath, 200, content);
    }
}
