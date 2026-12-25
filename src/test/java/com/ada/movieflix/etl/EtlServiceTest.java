package com.ada.movieflix.etl;

import static org.hamcrest.Matchers.greaterThan;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ada.movieflix.MovieflixApplication;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EtlServiceTest {

    @Autowired EtlService etl;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Value("${spring.datasource.url}") String url;
    @TempDir Path lake;

    @BeforeEach
    void prepararBanco() {
        jdbc.execute("TRUNCATE dw.avaliacoes, dw.filmes, dw.usuarios, dw.cargas_etl RESTART IDENTITY");
    }

    private void gravarLake(long idFilme, long idUsuario, long idAvaliacao) throws Exception {
        Files.writeString(lake.resolve("movies.csv"), """
                id,imdb_id,title,year,genre,country,director,runtime,imdb_rating
                %d,tt1,Filme Um,2000,"Drama, Romance",Brazil,Alguém,100 min,8.0
                """.formatted(idFilme));
        Files.writeString(lake.resolve("users.csv"), """
                id,nome,data_nascimento,pais
                %d,Maria Silva,1990-01-01,Brasil
                """.formatted(idUsuario));
        Files.writeString(lake.resolve("ratings.csv"), """
                id,usuario_id,filme_id,nota,avaliado_em
                %d,%d,%d,2,2026-01-01T10:00:00
                """.formatted(idAvaliacao, idUsuario, idFilme));
    }

    private long contar(String tabela) {
        return jdbc.queryForObject("SELECT count(*) FROM dw." + tabela, Long.class);
    }

    private ResultActions enviar(String caminho, String json) throws Exception {
        return mvc.perform(post(caminho).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void carregaOBancoVazioCriandoAEstrutura() throws Exception {
        int filmesNoCsv = Files.readAllLines(Path.of("datalake/raw/movies.csv")).size() - 1;
        jdbc.execute("DROP DATABASE IF EXISTS movieflix_vazio WITH (FORCE)");
        jdbc.execute("CREATE DATABASE movieflix_vazio");
        String urlVazio = url.substring(0, url.lastIndexOf('/')) + "/movieflix_vazio";

        // Igual ao contêiner do ETL: só este processo toca o banco, sem a aplicação web.
        try (var contexto = new SpringApplicationBuilder(MovieflixApplication.class).profiles("etl")
                .run("--spring.datasource.url=" + urlVazio)) {
            var vazio = contexto.getBean(JdbcTemplate.class);
            assertEquals(filmesNoCsv, vazio.queryForObject("SELECT count(*) FROM dw.filmes", Integer.class));
            assertEquals(120, vazio.queryForObject("SELECT count(*) FROM dw.usuarios", Integer.class));
            assertEquals(2000, vazio.queryForObject("SELECT count(*) FROM dw.avaliacoes", Integer.class));
            assertEquals(6, vazio.queryForObject("SELECT count(DISTINCT genero) FROM dw.filmes", Integer.class));
            assertTrue(vazio.queryForObject(
                    "SELECT min(n) FROM (SELECT count(*) AS n FROM dw.filmes GROUP BY genero) g", Integer.class) >= 10);
        }
        jdbc.execute("DROP DATABASE movieflix_vazio WITH (FORCE)");
    }

    @Test
    void cadastrosDepoisDaCargaNaoColidemComIdsDoCsv() throws Exception {
        gravarLake(10_000, 10_000, 10_000); // justamente o primeiro ID que a aplicação usaria
        etl.executar(lake);

        enviar("/filmes", "{\"titulo\":\"Novo\",\"genero\":\"Drama\",\"ano\":2020}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(10_001));
        enviar("/filmes/10001/avaliacoes", "{\"usuarioId\":10000,\"nota\":4}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(greaterThan(10_000)));
    }

    @Test
    void repetirACargaNaoRecuaASequencia() throws Exception {
        gravarLake(1, 1, 1);
        etl.executar(lake);
        enviar("/filmes", "{\"titulo\":\"A\",\"genero\":\"Drama\",\"ano\":2020}").andExpect(jsonPath("$.id").value(10_000));
        jdbc.update("DELETE FROM dw.filmes WHERE id = 10000");
        etl.executar(lake);
        enviar("/filmes", "{\"titulo\":\"B\",\"genero\":\"Drama\",\"ano\":2020}").andExpect(jsonPath("$.id").value(10_001));
    }

    @Test
    void repetirACargaPreservaANotaDadaNaAplicacao() throws Exception {
        gravarLake(1, 1, 1);
        etl.executar(lake);
        enviar("/filmes/1/avaliacoes", "{\"usuarioId\":1,\"nota\":5}").andExpect(status().isCreated());

        List<EtlService.Resultado> segunda = etl.executar(lake);

        assertEquals(5, jdbc.queryForObject("SELECT nota FROM dw.avaliacoes", Integer.class));
        assertEquals(1, contar("filmes"));
        assertEquals(1, contar("usuarios"));
        assertEquals(1, contar("avaliacoes"));
        assertTrue(segunda.stream().allMatch(r -> r.inseridas() == 0 && r.ignoradas() == 1));
    }

    @Test
    void registraMetadadosERejeitaReferenciaInexistente() throws Exception {
        gravarLake(1, 1, 1);
        Files.writeString(lake.resolve("ratings.csv"), Files.readString(lake.resolve("ratings.csv"))
                + "2,999,1,4,2026-01-01T10:00:00\n");
        etl.executar(lake);

        assertEquals(3, contar("cargas_etl"));
        var carga = jdbc.queryForMap("SELECT * FROM dw.cargas_etl WHERE arquivo = 'ratings.csv'");
        assertEquals("SUCESSO", carga.get("status"));
        assertEquals(2, carga.get("linhas_lidas"));
        assertEquals(1, carga.get("linhas_inseridas"));
        assertEquals(1, carga.get("linhas_rejeitadas"));
    }

    @Test
    void falhaFicaRegistradaEOArquivoNaoEntraPelaMetade() throws Exception {
        gravarLake(1, 1, 1);
        Files.writeString(lake.resolve("users.csv"), "cabecalho,errado\n1,2\n");

        assertThrows(IllegalArgumentException.class, () -> etl.executar(lake));

        assertEquals(0, contar("usuarios"));
        var carga = jdbc.queryForMap("SELECT * FROM dw.cargas_etl WHERE arquivo = 'users.csv'");
        assertEquals("FALHA", carga.get("status"));
        assertTrue(carga.get("mensagem_erro").toString().contains("Cabeçalho inesperado"));
    }
}
