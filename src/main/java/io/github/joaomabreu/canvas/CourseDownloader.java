package io.github.joaomabreu.canvas;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.HashSet;
import java.util.Set;

public class CourseDownloader {
    private final CanvasClient client;
    private final Path destination;

    public CourseDownloader(CanvasClient client, Path destination) {
        this.client = client;
        this.destination = destination;
    }

    public DownloadSummary download(Course course) throws IOException, InterruptedException {
        DownloadSummary summary = new DownloadSummary();
        Path courseFolder = destination.resolve(sanitize(course.name()));
        for (CourseModule module : client.getModules(course.id())) {
            String folderName = sanitize(module.position() + " - " + module.name());
            IO.println(folderName);
            downloadModule(course, module, courseFolder.resolve(folderName), summary);
        }
        return summary;
    }

    private void downloadModule(Course course, CourseModule module, Path folder, DownloadSummary summary)
            throws InterruptedException {
        Set<String> usedNames = new HashSet<>();
        try {
            for (ModuleItem item : client.getItems(course.id(), module.id())) {
                switch (item.type()) {
                    case "File" -> downloadItem(item, folder, usedNames, summary);
                    case "SubHeader" -> { }
                    default -> summary.otherItems().add(item);
                }
            }
        } catch (IOException e) {
            addFailure(module.name(), e, summary);
        }
    }

    private void downloadItem(ModuleItem item, Path folder, Set<String> usedNames, DownloadSummary summary)
            throws InterruptedException {
        try {
            CanvasFile file = client.getFile(item.url());
            Path target = folder.resolve(chooseName(file, usedNames));
            if (file.lockedForUser()) {
                throw new IOException("arquivo bloqueado no Canvas");
            }
            if (isUnchanged(file, target)) {
                summary.skipped().add(target);
                return;
            }
            save(file, target);
            summary.downloaded().add(target);
            IO.println("  baixado: " + target.getFileName());
        } catch (IOException e) {
            addFailure(item.title(), e, summary);
        }
    }

    private void save(CanvasFile file, Path target) throws IOException, InterruptedException {
        Files.createDirectories(target.getParent());
        Path part = target.resolveSibling(target.getFileName() + ".part");
        client.download(file.url(), part);
        Files.setLastModifiedTime(part, FileTime.from(file.updatedAt()));
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private boolean isUnchanged(CanvasFile file, Path target) throws IOException {
        return Files.exists(target)
                && Files.size(target) == file.size()
                && Files.getLastModifiedTime(target).toInstant().equals(file.updatedAt());
    }

    private String chooseName(CanvasFile file, Set<String> usedNames) {
        String name = sanitize(file.displayName());
        if (!usedNames.add(name)) {
            name = addId(name, file.id());
            usedNames.add(name);
        }
        return name;
    }

    private String addId(String name, long id) {
        int dot = name.lastIndexOf('.');
        int nameEnd = dot > 0 ? dot : name.length();
        return name.substring(0, nameEnd) + " (" + id + ")" + name.substring(nameEnd);
    }

    private String sanitize(String name) {
        String clean = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").strip();
        return clean.matches("\\.*") ? "_" : clean;
    }

    private void addFailure(String title, IOException error, DownloadSummary summary) {
        String reason = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        summary.failures().add(title + ": " + reason);
        IO.println("  falhou: " + title);
    }
}
