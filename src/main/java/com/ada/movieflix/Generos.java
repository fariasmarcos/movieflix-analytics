package com.ada.movieflix;

import java.util.List;
import java.util.Optional;

/** Lista única de gêneros, para que "drama" e "Drama" não virem grupos diferentes no Data Mart. */
public final class Generos {

    public static final List<String> TODOS = List.of(
            "Ação", "Animação", "Aventura", "Biografia", "Comédia", "Crime", "Documentário",
            "Drama", "Fantasia", "Ficção Científica", "Romance", "Suspense", "Terror");

    private Generos() {}

    public static Optional<String> padronizar(String genero) {
        if (genero == null) return Optional.empty();
        return TODOS.stream().filter(g -> g.equalsIgnoreCase(genero.trim())).findFirst();
    }
}
