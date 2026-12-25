package com.ada.movieflix;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Expõe as views do Data Mart para a tela. */
@RestController
@RequestMapping("/analytics")
public class AnalyticsController {

    private final JdbcTemplate jdbc;

    public AnalyticsController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/filmes-populares")
    public List<Map<String, Object>> filmesPopulares() {
        return jdbc.queryForList("""
                SELECT titulo, genero, total_avaliacoes, nota_media FROM mart.desempenho_filmes
                WHERE total_avaliacoes > 0
                ORDER BY total_avaliacoes DESC, nota_media DESC, titulo LIMIT 5""");
    }

    @GetMapping("/top10-por-genero")
    public List<Map<String, Object>> top10PorGenero() {
        return jdbc.queryForList("SELECT * FROM mart.top10_filmes_por_genero ORDER BY genero, posicao");
    }

    @GetMapping("/generos")
    public List<Map<String, Object>> generos() {
        // Mesmo mínimo do top 10: uma única nota 5 não pode eleger o melhor gênero.
        return jdbc.queryForList("""
                SELECT * FROM mart.desempenho_generos WHERE total_avaliacoes >= 10
                ORDER BY nota_media DESC, total_avaliacoes DESC""");
    }

    @GetMapping("/faixas-etarias")
    public List<Map<String, Object>> faixasEtarias() {
        return jdbc.queryForList("""
                SELECT * FROM mart.nota_media_por_faixa_etaria
                ORDER BY CASE faixa_etaria WHEN 'Até 17' THEN 0 ELSE 1 END, faixa_etaria""");
    }

    @GetMapping("/paises")
    public List<Map<String, Object>> paises() {
        return jdbc.queryForList("SELECT * FROM mart.avaliacoes_por_pais ORDER BY total_avaliacoes DESC, pais");
    }
}
