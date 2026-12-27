package io.github.joaomabreu.canvas;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public record DownloadSummary(
        List<Path> downloaded, List<Path> skipped, List<String> failures, List<ModuleItem> otherItems) {

    public DownloadSummary() {
        this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }
}
