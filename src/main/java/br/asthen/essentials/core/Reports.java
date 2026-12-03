package br.asthen.essentials.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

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

    /** One line of the log. */
    public record Report(String quando, String suspeito, String denunciante, String motivo) {
    }

    /** Every report in the log, newest first. Lines that do not match the format are skipped. */
    public synchronized List<Report> list() {
        List<Report> out = new ArrayList<>();
        if (!Files.exists(file)) return out;
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("cannot read " + file + ": " + e.getMessage(), e);
        }
        for (String l : lines) {
            Report r = parse(l);
            if (r != null) out.add(r);
        }
        Collections.reverse(out);
        return out;
    }

    static Report parse(String line) {
        final String s1 = "] SUSPEITO: ", s2 = " | DENUNCIANTE: ", s3 = " | MOTIVO: ";
        if (!line.startsWith("[")) return null;
        int a = line.indexOf(s1), b = line.indexOf(s2, a), c = line.indexOf(s3, b);
        if (a < 0 || b < 0 || c < 0) return null;
        return new Report(line.substring(1, a), line.substring(a + s1.length(), b),
                line.substring(b + s2.length(), c), line.substring(c + s3.length()));
    }

    private static String limpar(String texto) {
        return texto.replace('\r', ' ').replace('\n', ' ');
    }
}
