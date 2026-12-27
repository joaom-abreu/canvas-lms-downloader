package io.github.joaomabreu.canvas;

import java.time.Instant;

public record CanvasFile(long id, String displayName, long size, String url, Instant updatedAt, boolean lockedForUser) {
}
