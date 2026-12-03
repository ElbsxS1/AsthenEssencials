package br.asthen.essentials.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Append-only log of player reports: one line per report, so the names of suspects stay on disk. */
public final class Reports {
    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final Path file;

    public Reports(Path file) {
        this.file = file;
    }

    public synchronized void add(String denunciante, String suspeito, String motivo) {
        String linha = "[" + LocalDateTime.now().format(FORMATO) + "] SUSPEITO: " + limpar(suspeito)
                + " | DENUNCIANTE: " + limpar(denunciante) + " | MOTIVO: " + limpar(motivo)
                + System.lineSeparator();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, linha, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException("cannot write " + file + ": " + e.getMessage(), e);
        }
    }

    private static String limpar(String texto) {
        return texto.replace('\r', ' ').replace('\n', ' ');
    }
}
