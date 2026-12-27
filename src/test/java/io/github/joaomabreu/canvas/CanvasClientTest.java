package io.github.joaomabreu.canvas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CanvasClientTest {
    private static final String COURSES = "/api/v1/courses?per_page=100";

    @TempDir
    private Path folder;
    private FakeCanvas canvas;
    private CanvasClient client;

    @BeforeEach
    void setUp() throws IOException {
        canvas = new FakeCanvas();
        client = new CanvasClient(canvas.uri(), "fake-token", Duration.ofMillis(1));
    }

    @AfterEach
    void tearDown() {
        canvas.stop();
    }

    @Test
    void followsNextLinksUntilTheLastPage() throws Exception {
        String secondPage = "/api/v1/courses?page=bookmark:abc&per_page=100";
        canvas.respond(COURSES, 200, "[{\"id\":1,\"name\":\"Algorithms\"}]", Map.of("Link",
                "<%s>; rel=\"current\",<%s>; rel=\"next\"".formatted(canvas.url(COURSES), canvas.url(secondPage))));
        canvas.respond(secondPage, 200, "[{\"id\":2,\"name\":\"Databases\"}]", Map.of("Link",
                "<%s>; rel=\"current\",<%s>; rel=\"first\"".formatted(canvas.url(secondPage), canvas.url(COURSES))));

        List<Course> courses = client.getCourses();

        assertEquals(List.of(new Course(1, "Algorithms"), new Course(2, "Databases")), courses);
    }

    @Test
    void ignoresCoursesWithoutName() throws Exception {
        canvas.respond(COURSES, 200, "[{\"id\":1,\"access_restricted_by_date\":true},{\"id\":2,\"name\":\"Databases\"}]");

        List<Course> courses = client.getCourses();

        assertEquals(List.of(new Course(2, "Databases")), courses);
    }

    @Test
    void sendsTokenAndUserAgentToCanvas() throws Exception {
        canvas.respond(COURSES, 200, "[]");

        client.getCourses();

        FakeCanvas.Request request = canvas.requestsTo(COURSES).getFirst();
        assertEquals("Bearer fake-token", request.authorization());
        assertEquals("canvas-lms-downloader/1.0", request.userAgent());
    }

    @Test
    void doesNotSendTokenWhenDownloadRedirectsToAnotherHost() throws Exception {
        Path target = folder.resolve("slides.pdf");
        canvas.respond("/files/1/download", 302, "", Map.of("Location", canvas.otherHostUrl("/storage/1")));
        canvas.respond("/storage/1", 200, "content");

        client.download(canvas.url("/files/1/download"), target);

        assertEquals("content", Files.readString(target));
        assertEquals("Bearer fake-token", canvas.requestsTo("/files/1/download").getFirst().authorization());
        assertNull(canvas.requestsTo("/storage/1").getFirst().authorization());
    }

    @Test
    void doesNotSendTokenWhenUrlPointsToAnotherHost() throws Exception {
        canvas.respond("/storage/1", 200, "content");

        client.download(canvas.otherHostUrl("/storage/1"), folder.resolve("slides.pdf"));

        assertNull(canvas.requestsTo("/storage/1").getFirst().authorization());
    }

    @Test
    void retriesAfterTooManyRequests() throws Exception {
        canvas.respond(COURSES, 429, "");
        canvas.respond(COURSES, 200, "[{\"id\":1,\"name\":\"Algorithms\"}]");

        List<Course> courses = client.getCourses();

        assertEquals(List.of(new Course(1, "Algorithms")), courses);
    }

    @Test
    void givesUpAfterThreeRetries() {
        canvas.respond(COURSES, 429, "");

        assertThrows(IOException.class, () -> client.getCourses());

        assertEquals(4, canvas.requestsTo(COURSES).size());
    }

    @Test
    void reportsInvalidTokenOnUnauthorized() {
        canvas.respond(COURSES, 401, "", Map.of("WWW-Authenticate", "Bearer realm=\"canvas-lms\""));

        assertThrows(InvalidTokenException.class, () -> client.getCourses());
    }

    @Test
    void reportsErrorWhenResponseIsNotJson() {
        canvas.respond(COURSES, 200, "<html>login</html>");

        assertThrows(IOException.class, () -> client.getCourses());
    }
}
