package io.github.joaomabreu.canvas;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;

public class CanvasClient {
    private static final String USER_AGENT = "canvas-lms-downloader/1.0";
    private static final int MAX_RETRIES = 3;
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(60);
    private static final Pattern NEXT_LINK = Pattern.compile("<([^>]+)>;\\s*rel=\"next\"");

    private final URI canvasUri;
    private final String token;
    private final Duration retryDelay;
    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    private final JsonMapper mapper = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .build();

    public CanvasClient(URI canvasUri, String token, Duration retryDelay) {
        this.canvasUri = canvasUri;
        this.token = token;
        this.retryDelay = retryDelay;
    }

    public List<Course> getCourses() throws IOException, InterruptedException {
        return getAllPages("/api/v1/courses?per_page=100", Course[].class).stream()
                .filter(course -> course.name() != null)
                .toList();
    }

    public List<CourseModule> getModules(long courseId) throws IOException, InterruptedException {
        return getAllPages("/api/v1/courses/%d/modules?per_page=100".formatted(courseId), CourseModule[].class);
    }

    public List<ModuleItem> getItems(long courseId, long moduleId) throws IOException, InterruptedException {
        String path = "/api/v1/courses/%d/modules/%d/items?per_page=100".formatted(courseId, moduleId);
        return getAllPages(path, ModuleItem[].class);
    }

    public CanvasFile getFile(String url) throws IOException, InterruptedException {
        return readJson(get(URI.create(url)), CanvasFile.class);
    }

    public void download(String url, Path target) throws IOException, InterruptedException {
        try (InputStream body = get(URI.create(url)).body()) {
            Files.copy(body, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private <T> List<T> getAllPages(String path, Class<T[]> pageType) throws IOException, InterruptedException {
        List<T> results = new ArrayList<>();
        Optional<URI> page = Optional.of(canvasUri.resolve(path));
        while (page.isPresent()) {
            HttpResponse<InputStream> response = get(page.get());
            results.addAll(List.of(readJson(response, pageType)));
            page = findNextPage(response);
        }
        return results;
    }

    private Optional<URI> findNextPage(HttpResponse<InputStream> response) {
        String links = response.headers().firstValue("Link").orElse("");
        return NEXT_LINK.matcher(links).results()
                .map(match -> URI.create(match.group(1)))
                .findFirst();
    }

    private <T> T readJson(HttpResponse<InputStream> response, Class<T> type) throws IOException {
        try (InputStream body = response.body()) {
            return mapper.readValue(body, type);
        } catch (JacksonException e) {
            throw new IOException("o Canvas devolveu uma resposta que não é o JSON esperado");
        }
    }

    private HttpResponse<InputStream> get(URI uri) throws IOException, InterruptedException {
        HttpResponse<InputStream> response = send(uri);
        for (int retry = 1; response.statusCode() == 429 && retry <= MAX_RETRIES; retry++) {
            response.body().close();
            Thread.sleep(retryDelay.multipliedBy(retry));
            response = send(uri);
        }
        if (response.statusCode() != 200) {
            response.body().close();
            throwError(response);
        }
        return response;
    }

    private void throwError(HttpResponse<InputStream> response) throws IOException {
        int status = response.statusCode();
        if (status == 401 && response.headers().firstValue("WWW-Authenticate").isPresent()) {
            throw new InvalidTokenException();
        }
        switch (status) {
            case 401, 403 -> throw new IOException("acesso negado (HTTP %d)".formatted(status));
            case 429 -> throw new IOException("limite de requisições do Canvas atingido (HTTP 429)");
            default -> throw new IOException("HTTP " + status);
        }
    }

    private HttpResponse<InputStream> send(URI uri) throws IOException, InterruptedException {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri)
                .timeout(RESPONSE_TIMEOUT)
                .header("User-Agent", USER_AGENT);
        if (canvasUri.getAuthority().equalsIgnoreCase(uri.getAuthority())) {
            request.header("Authorization", "Bearer " + token);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
    }
}
