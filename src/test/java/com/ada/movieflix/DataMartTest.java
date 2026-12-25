package com.ada.movieflix;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DataMartTest {

    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void prepararBanco() {
        jdbc.execute("TRUNCATE dw.avaliacoes, dw.filmes, dw.usuarios");
        // 12 usuários: os 6 primeiros do Brasil com 20 anos, os demais de Portugal com 40.
        jdbc.execute("""
                INSERT INTO dw.usuarios (id, nome, data_nascimento, pais)
                SELECT i, 'U***', CURRENT_DATE - make_interval(years => CASE WHEN i <= 6 THEN 20 ELSE 40 END),
                       CASE WHEN i <= 6 THEN 'Brasil' ELSE 'Portugal' END
                FROM generate_series(1, 12) i""");
    }

    private void filme(long id, String genero, int avaliacoes, int nota) {
        jdbc.update("INSERT INTO dw.filmes (id, titulo, genero, ano) VALUES (?, ?, ?, 2000)", id, "Filme " + id, genero);
        jdbc.update("INSERT INTO dw.avaliacoes (usuario_id, filme_id, nota) SELECT i, ?, ? FROM generate_series(1, ?) i",
                id, nota, avaliacoes);
    }

    private List<Long> top(String genero) {
        return jdbc.queryForList("SELECT filme_id FROM mart.top10_filmes_por_genero WHERE genero = ? ORDER BY posicao",
                Long.class, genero);
    }

    @Test
    void top10ExigeDezAvaliacoesEDesempataPelaQuantidade() {
        filme(1, "Drama", 9, 5);   // nota máxima, mas poucas avaliações
        filme(2, "Drama", 10, 4);
        filme(3, "Drama", 12, 4);
        filme(4, "Drama", 10, 5);
        filme(5, "Terror", 10, 1);
        assertEquals(List.of(4L, 3L, 2L), top("Drama"));
        assertEquals(List.of(5L), top("Terror"));
    }

    @Test
    void top10LimitaCadaGeneroADezFilmes() {
        for (int id = 1; id <= 11; id++) filme(id, "Drama", 10, 3);
        assertEquals(10, top("Drama").size());
    }

    @Test
    void resumePorFaixaEtariaPaisEGenero() {
        filme(1, "Drama", 12, 4);
        filme(2, "Crime", 6, 1); // só brasileiros de 20 anos
        assertEquals("2.50", valor("SELECT nota_media FROM mart.nota_media_por_faixa_etaria WHERE faixa_etaria = '18 a 24'"));
        assertEquals("4.00", valor("SELECT nota_media FROM mart.nota_media_por_faixa_etaria WHERE faixa_etaria = '35 a 44'"));
        assertEquals("12", valor("SELECT total_avaliacoes FROM mart.avaliacoes_por_pais WHERE pais = 'Brasil'"));
        assertEquals("6", valor("SELECT total_avaliacoes FROM mart.avaliacoes_por_pais WHERE pais = 'Portugal'"));
        assertEquals("1.00", valor("SELECT nota_media FROM mart.desempenho_generos WHERE genero = 'Crime'"));
    }

    private String valor(String sql) {
        return jdbc.queryForObject(sql, String.class);
    }
}
