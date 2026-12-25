package com.ada.movieflix;

/** Filme com a média (nula se ainda não houver notas) e o total de avaliações. */
public record FilmeResumo(Long id, String titulo, String genero, Integer ano, String pais,
                          String diretor, Double notaMedia, Long totalAvaliacoes) {}
