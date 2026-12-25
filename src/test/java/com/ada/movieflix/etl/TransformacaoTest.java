package com.ada.movieflix.etl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransformacaoTest {

    @Test
    void separaCamposEntreAspas() {
        assertEquals(List.of("1", "Crime, Drama", "a \"b\"", ""), Csv.separar("1,\"Crime, Drama\",\"a \"\"b\"\"\","));
    }

    @Test
    void traduzGeneroEPaisPrincipais() {
        var filme = Transformacao.filme(Csv.separar(
                "46,tt0317248,City of God,2004,\"Crime, Drama\",\"Brazil, France\",N/A,130 min,8.6")).orElseThrow();
        assertEquals("Crime", filme.genero());
        assertEquals("Brasil", filme.pais());
        assertEquals(null, filme.diretor());
    }

    @Test
    void mascaraNomeEPadronizaPais() {
        var usuario = Transformacao.usuario(Csv.separar("1,Maria Silva,1990-01-31, BRASIL ")).orElseThrow();
        assertEquals("M*** S***", usuario.nome());
        assertEquals("Brasil", usuario.pais());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1,Ana,1990-01-01,", "1,,1990-01-01,Brasil", "1,Ana,2090-01-01,Brasil",
            "1,Ana,31/12/1990,Brasil", "x,Ana,1990-01-01,Brasil", "1,Ana"})
    void rejeitaUsuarioInvalido(String linha) {
        assertTrue(Transformacao.usuario(Csv.separar(linha)).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1,1,1,0,2026-01-01T10:00:00", "1,1,1,6,2026-01-01T10:00:00", "1,1,1,,2026-01-01T10:00:00",
            "1,1,1,4,ontem", "1,1,1,4.5,2026-01-01T10:00:00"})
    void rejeitaAvaliacaoInvalida(String linha) {
        assertTrue(Transformacao.avaliacao(Csv.separar(linha)).isEmpty());
    }
}
