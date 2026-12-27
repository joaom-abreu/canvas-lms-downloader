package io.github.joaomabreu.canvas;

public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException() {
        super("O token do Canvas é inválido ou expirou. Gere um novo e atualize CANVAS_TOKEN.");
    }
}
