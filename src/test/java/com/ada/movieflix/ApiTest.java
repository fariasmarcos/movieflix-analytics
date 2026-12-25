package com.ada.movieflix;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;

    @BeforeEach
    void prepararBanco() {
        jdbc.sql("TRUNCATE dw.avaliacoes, dw.filmes, dw.usuarios").update();
        jdbc.sql("INSERT INTO dw.usuarios (id, nome, data_nascimento, pais) VALUES (1, 'A*** S***', '1990-01-01', 'Brasil')").update();
        jdbc.sql("INSERT INTO dw.filmes (id, titulo, genero, ano) VALUES (1, 'Central do Brasil', 'Drama', 1998)").update();
    }

    private ResultActions enviar(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void telaEDadosDoDataMartRespondem() throws Exception {
        enviar("/filmes/1/avaliacoes", "{\"usuarioId\":1,\"nota\":4}").andExpect(status().isCreated());
        mvc.perform(get("/index.html")).andExpect(status().isOk());
        for (String caminho : new String[]{"filmes-populares", "faixas-etarias", "paises"}) {
            mvc.perform(get("/analytics/" + caminho)).andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].total_avaliacoes").value(1))
                    .andExpect(jsonPath("$[0].nota_media").value(4.0));
        }
        // Com uma só avaliação, nem o filme nem o gênero entram nos rankings.
        for (String caminho : new String[]{"top10-por-genero", "generos"}) {
            mvc.perform(get("/analytics/" + caminho)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }
    }

    @Test
    void saudeRespondeUp() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void cadastraFilmeComIdForaDaFaixaDoDataLake() throws Exception {
        enviar("/filmes", "{\"titulo\":\" Cidade de Deus \",\"genero\":\"crime\",\"ano\":2002}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(greaterThanOrEqualTo(10000)))
                .andExpect(jsonPath("$.titulo").value("Cidade de Deus"))
                .andExpect(jsonPath("$.genero").value("Crime"));
        mvc.perform(get("/filmes")).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void recusaFilmeInvalido() throws Exception {
        enviar("/filmes", "{\"titulo\":\"\",\"genero\":\"Drama\",\"ano\":1500}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.titulo").exists())
                .andExpect(jsonPath("$.campos.ano").exists());
        enviar("/filmes", "{\"titulo\":\"X\",\"genero\":\"Inexistente\",\"ano\":2000}").andExpect(status().isBadRequest());
        enviar("/filmes", "isto não é json").andExpect(status().isBadRequest());
    }

    @Test
    void reavaliarSubstituiANotaAnterior() throws Exception {
        enviar("/filmes/1/avaliacoes", "{\"usuarioId\":1,\"nota\":2}").andExpect(status().isCreated());
        enviar("/filmes/1/avaliacoes", "{\"usuarioId\":1,\"nota\":5}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.nota").value(5));
        mvc.perform(get("/filmes/1/avaliacoes")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/filmes"))
                .andExpect(jsonPath("$[0].notaMedia").value(5.0))
                .andExpect(jsonPath("$[0].totalAvaliacoes").value(1));
    }

    @Test
    void recusaAvaliacaoInvalida() throws Exception {
        enviar("/filmes/1/avaliacoes", "{\"usuarioId\":1,\"nota\":6}").andExpect(status().isBadRequest());
        enviar("/filmes/1/avaliacoes", "{\"usuarioId\":999,\"nota\":3}").andExpect(status().isNotFound());
        enviar("/filmes/999/avaliacoes", "{\"usuarioId\":1,\"nota\":3}").andExpect(status().isNotFound());
        mvc.perform(get("/filmes/999/avaliacoes")).andExpect(status().isNotFound());
    }
}
