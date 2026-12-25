package com.ada.movieflix.etl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Leitor de CSV com suporte a campos entre aspas (ex.: "Crime, Drama"). */
final class Csv {

    private Csv() {}

    /** Devolve as linhas de dados; falha se o cabeçalho não for o esperado. */
    static List<List<String>> ler(Path arquivo, String cabecalho) throws IOException {
        List<String> linhas = Files.readAllLines(arquivo);
        String primeira = linhas.isEmpty() ? "" : linhas.getFirst().replace("\uFEFF", "").trim();
        if (!primeira.equals(cabecalho)) {
            throw new IllegalArgumentException("Cabeçalho inesperado em " + arquivo.getFileName()
                    + ": esperado '" + cabecalho + "'");
        }
        return linhas.stream().skip(1).filter(l -> !l.isBlank()).map(Csv::separar).toList();
    }

    static List<String> separar(String linha) {
        List<String> campos = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean entreAspas = false;
        for (int i = 0; i < linha.length(); i++) {
            char c = linha.charAt(i);
            if (c == '"' && entreAspas && i + 1 < linha.length() && linha.charAt(i + 1) == '"') {
                campo.append('"');
                i++;
            } else if (c == '"') {
                entreAspas = !entreAspas;
            } else if (c == ',' && !entreAspas) {
                campos.add(campo.toString().trim());
                campo.setLength(0);
            } else {
                campo.append(c);
            }
        }
        campos.add(campo.toString().trim());
        return campos;
    }
}
