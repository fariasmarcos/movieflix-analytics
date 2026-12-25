package com.ada.movieflix.etl;

import com.ada.movieflix.Generos;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** TRANSFORM: converte cada linha bruta em um registro válido, ou em vazio quando deve ser rejeitada. */
final class Transformacao {

    record FilmeDw(long id, String imdbId, String titulo, String genero, int ano, String pais, String diretor) {}

    record UsuarioDw(long id, String nome, LocalDate nascimento, String pais) {}

    record AvaliacaoDw(long id, long usuarioId, long filmeId, int nota, OffsetDateTime avaliadoEm) {}

    private static final Map<String, String> GENEROS = Map.ofEntries(
            Map.entry("Action", "Ação"), Map.entry("Animation", "Animação"), Map.entry("Adventure", "Aventura"),
            Map.entry("Biography", "Biografia"), Map.entry("Comedy", "Comédia"), Map.entry("Crime", "Crime"),
            Map.entry("Documentary", "Documentário"), Map.entry("Drama", "Drama"), Map.entry("Fantasy", "Fantasia"),
            Map.entry("Sci-Fi", "Ficção Científica"), Map.entry("Romance", "Romance"),
            Map.entry("Thriller", "Suspense"), Map.entry("Horror", "Terror"));

    private static final Map<String, String> PAISES = Map.ofEntries(
            Map.entry("argentina", "Argentina"), Map.entry("australia", "Austrália"), Map.entry("brazil", "Brasil"),
            Map.entry("brasil", "Brasil"), Map.entry("spain", "Espanha"), Map.entry("espanha", "Espanha"),
            Map.entry("united states", "Estados Unidos"), Map.entry("estados unidos", "Estados Unidos"),
            Map.entry("france", "França"), Map.entry("frança", "França"), Map.entry("hong kong", "Hong Kong"),
            Map.entry("india", "Índia"), Map.entry("italy", "Itália"), Map.entry("japan", "Japão"),
            Map.entry("japão", "Japão"), Map.entry("mexico", "México"), Map.entry("méxico", "México"),
            Map.entry("portugal", "Portugal"), Map.entry("united kingdom", "Reino Unido"),
            Map.entry("south korea", "Coreia do Sul"), Map.entry("taiwan", "Taiwan"));

    private Transformacao() {}

    // id,imdb_id,title,year,genre,country,director,runtime,imdb_rating
    static Optional<FilmeDw> filme(List<String> c) {
        return tentar(c, 9, l -> new FilmeDw(id(l.get(0)), opcional(l.get(1)), obrigatorio(l.get(2)),
                genero(l.get(4)), ano(l.get(3)), pais(opcional(l.get(5))), opcional(l.get(6))));
    }

    // id,nome,data_nascimento,pais
    static Optional<UsuarioDw> usuario(List<String> c) {
        return tentar(c, 4, l -> {
            LocalDate nascimento = LocalDate.parse(l.get(2));
            exigir(nascimento.isBefore(LocalDate.now()) && nascimento.getYear() >= 1900);
            return new UsuarioDw(id(l.get(0)), mascarar(obrigatorio(l.get(1))), nascimento, pais(obrigatorio(l.get(3))));
        });
    }

    // id,usuario_id,filme_id,nota,avaliado_em (horário em UTC)
    static Optional<AvaliacaoDw> avaliacao(List<String> c) {
        return tentar(c, 5, l -> {
            int nota = Integer.parseInt(l.get(3));
            exigir(nota >= 1 && nota <= 5);
            return new AvaliacaoDw(id(l.get(0)), id(l.get(1)), id(l.get(2)), nota,
                    LocalDateTime.parse(l.get(4)).atOffset(ZoneOffset.UTC));
        });
    }

    /** Pseudonimização (LGPD): "Maria Silva" vira "M*** S***". */
    static String mascarar(String nome) {
        StringBuilder sb = new StringBuilder();
        for (String parte : nome.trim().split("\\s+")) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(parte.charAt(0)).append("***");
        }
        return sb.toString();
    }

    private static <T> Optional<T> tentar(List<String> campos, int quantidade, Function<List<String>, T> conversao) {
        if (campos.size() != quantidade) return Optional.empty();
        try {
            return Optional.of(conversao.apply(campos));
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            return Optional.empty();
        }
    }

    /** A OMDb lista vários gêneros; o primeiro é tratado como o principal. */
    private static String genero(String bruto) {
        String principal = primeiro(obrigatorio(bruto));
        return Generos.padronizar(GENEROS.getOrDefault(principal, principal)).orElseThrow(IllegalArgumentException::new);
    }

    private static String pais(String bruto) {
        if (bruto == null) return null;
        String principal = primeiro(bruto);
        return PAISES.getOrDefault(principal.toLowerCase(), principal);
    }

    private static String primeiro(String lista) {
        return lista.split(",")[0].trim();
    }

    private static int ano(String s) {
        int ano = Integer.parseInt(s);
        exigir(ano >= 1888 && ano <= 2100);
        return ano;
    }

    private static long id(String s) {
        long id = Long.parseLong(s);
        exigir(id > 0);
        return id;
    }

    private static String obrigatorio(String s) {
        String valor = opcional(s);
        exigir(valor != null);
        return valor;
    }

    private static String opcional(String s) {
        return s.isBlank() || s.equalsIgnoreCase("N/A") || s.equalsIgnoreCase("NULL") ? null : s.trim();
    }

    private static void exigir(boolean condicao) {
        if (!condicao) throw new IllegalArgumentException();
    }
}
