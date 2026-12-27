package io.github.joaomabreu.canvas;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

public class Main {
    private static final Duration RETRY_DELAY = Duration.ofSeconds(5);

    public static void main(String[] args) throws InterruptedException {
        try {
            run(args);
        } catch (InvalidTokenException | IllegalArgumentException e) {
            exitWithError(e.getMessage());
        } catch (IOException e) {
            exitWithError("Não foi possível acessar o Canvas: " + e);
        }
    }

    private static void run(String[] args) throws IOException, InterruptedException {
        CanvasClient client = new CanvasClient(readCanvasUrl(), readToken(), RETRY_DELAY);
        Path destination = args.length > 0 ? Path.of(args[0]) : Path.of(System.getProperty("user.home"), "canvas");

        Course course = chooseCourse(client.getCourses());
        DownloadSummary summary = new CourseDownloader(client, destination).download(course);
        printSummary(summary);
    }

    private static URI readCanvasUrl() {
        URI url = URI.create(readVariable("CANVAS_URL"));
        if (url.getHost() == null) {
            throw new IllegalArgumentException("CANVAS_URL deve ser uma URL completa, como https://canvas.exemplo.com");
        }
        return url;
    }

    private static String readToken() {
        String token = readVariable("CANVAS_TOKEN");
        if (!token.matches("[!-~]+")) {
            throw new IllegalArgumentException("CANVAS_TOKEN contém espaços ou caracteres inválidos.");
        }
        return token;
    }

    private static String readVariable(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Defina a variável de ambiente " + name + ".");
        }
        return value.strip();
    }

    private static Course chooseCourse(List<Course> courses) {
        if (courses.isEmpty()) {
            throw new IllegalArgumentException("Nenhuma matéria encontrada.");
        }
        for (int i = 0; i < courses.size(); i++) {
            IO.println((i + 1) + ". " + courses.get(i).name());
        }
        while (true) {
            String answer = IO.readln("Número da matéria: ");
            if (answer == null) {
                throw new IllegalArgumentException("Nenhuma matéria escolhida.");
            }
            if (answer.strip().matches("[1-9]\\d{0,3}") && Integer.parseInt(answer.strip()) <= courses.size()) {
                return courses.get(Integer.parseInt(answer.strip()) - 1);
            }
            IO.println("Digite um número de 1 a " + courses.size() + ".");
        }
    }

    private static void printSummary(DownloadSummary summary) {
        IO.println();
        IO.println("Baixados: " + summary.downloaded().size());
        IO.println("Pulados: " + summary.skipped().size());
        IO.println("Falhas: " + summary.failures().size());
        summary.failures().forEach(failure -> IO.println("  " + failure));

        if (!summary.otherItems().isEmpty()) {
            IO.println("Itens não baixados:");
            summary.otherItems().forEach(item ->
                    IO.println("  [" + item.type() + "] " + item.title() + " - " + item.htmlUrl()));
        }
    }

    private static void exitWithError(String message) {
        System.err.println(message);
        System.exit(1);
    }
}
