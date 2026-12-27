package io.github.joaomabreu.canvas;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class FakeCanvas {
    record Request(String path, String authorization, String userAgent) {
    }

    private record Response(int status, String body, Map<String, String> headers) {
    }

    private final HttpServer server;
    private final Map<String, List<Response>> responses = new HashMap<>();
    private final List<Request> requests = new ArrayList<>();

    FakeCanvas() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::handle);
        server.start();
    }

    void respond(String path, int status, String body) {
        respond(path, status, body, Map.of());
    }

    void respond(String path, int status, String body, Map<String, String> headers) {
        responses.computeIfAbsent(path, key -> new ArrayList<>()).add(new Response(status, body, headers));
    }

    String url(String path) {
        return "http://localhost:" + server.getAddress().getPort() + path;
    }

    String otherHostUrl(String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    URI uri() {
        return URI.create(url(""));
    }

    List<Request> requestsTo(String path) {
        return requests.stream().filter(request -> request.path().equals(path)).toList();
    }

    void stop() {
        server.stop(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().toString();
        requests.add(new Request(
                path,
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("User-Agent")));

        Response response = nextResponse(path);
        byte[] body = response.body().getBytes();
        response.headers().forEach(exchange.getResponseHeaders()::add);
        exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private Response nextResponse(String path) {
        List<Response> queue = responses.getOrDefault(path, List.of(new Response(404, "", Map.of())));
        return queue.size() > 1 ? queue.removeFirst() : queue.getFirst();
    }
}
