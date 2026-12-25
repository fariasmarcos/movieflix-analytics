package com.ada.movieflix.etl;

import com.ada.movieflix.etl.Transformacao.AvaliacaoDw;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ETL do Data Lake (CSV) para o schema dw. Cada arquivo é uma transação: entra por inteiro ou nada entra.
 * ON CONFLICT DO NOTHING permite repetir a carga sem duplicar nem sobrescrever o que veio da aplicação.
 */
@Service
public class EtlService {

    public record Resultado(String arquivo, int lidas, int inseridas, int ignoradas, int rejeitadas) {}

    private static final Logger log = LoggerFactory.getLogger(EtlService.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transacao;

    public EtlService(JdbcTemplate jdbc, TransactionTemplate transacao) {
        this.jdbc = jdbc;
        this.transacao = transacao;
    }

    public List<Resultado> executar(Path diretorio) {
        UUID execucao = UUID.randomUUID();
        // A ordem importa: avaliações dependem de filmes e usuários.
        return List.of(
                carregar(execucao, diretorio.resolve("movies.csv"), "filmes",
                        "id,imdb_id,title,year,genre,country,director,runtime,imdb_rating",
                        () -> Transformacao::filme,
                        "INSERT INTO dw.filmes (id, imdb_id, titulo, genero, ano, pais, diretor) VALUES (?,?,?,?,?,?,?) ON CONFLICT DO NOTHING",
                        f -> new Object[]{f.id(), f.imdbId(), f.titulo(), f.genero(), f.ano(), f.pais(), f.diretor()}),
                carregar(execucao, diretorio.resolve("users.csv"), "usuarios",
                        "id,nome,data_nascimento,pais",
                        () -> Transformacao::usuario,
                        "INSERT INTO dw.usuarios (id, nome, data_nascimento, pais) VALUES (?,?,?,?) ON CONFLICT DO NOTHING",
                        u -> new Object[]{u.id(), u.nome(), u.nascimento(), u.pais()}),
                carregar(execucao, diretorio.resolve("ratings.csv"), "avaliacoes",
                        "id,usuario_id,filme_id,nota,avaliado_em",
                        this::avaliacaoComReferenciasValidas,
                        "INSERT INTO dw.avaliacoes (id, usuario_id, filme_id, nota, avaliado_em) VALUES (?,?,?,?,?) ON CONFLICT DO NOTHING",
                        a -> new Object[]{a.id(), a.usuarioId(), a.filmeId(), a.nota(), a.avaliadoEm()}));
    }

    private <T> Resultado carregar(UUID execucao, Path arquivo, String tabela, String cabecalho,
                                   Supplier<Function<List<String>, Optional<T>>> transformacao,
                                   String insert, Function<T, Object[]> parametros) {
        OffsetDateTime inicio = OffsetDateTime.now();
        String nome = arquivo.getFileName().toString();
        try {
            Resultado resultado = transacao.execute(status -> {
                // Bloqueia só gravações concorrentes, para o ajuste da sequência ser seguro.
                jdbc.execute("LOCK TABLE dw." + tabela + " IN SHARE ROW EXCLUSIVE MODE");

                List<List<String>> brutas = lerCsv(arquivo, cabecalho);
                List<Object[]> validas = brutas.stream().map(transformacao.get()).flatMap(Optional::stream)
                        .map(parametros).toList();
                int inseridas = Arrays.stream(jdbc.batchUpdate(insert, validas)).sum();
                ajustarSequencia(tabela);

                Resultado r = new Resultado(nome, brutas.size(), inseridas,
                        validas.size() - inseridas, brutas.size() - validas.size());
                registrar(execucao, tabela, "SUCESSO", r, null, inicio);
                return r;
            });
            log.info("ETL {} -> dw.{}: {} lidas, {} inseridas, {} já existentes, {} rejeitadas", nome, tabela,
                    resultado.lidas(), resultado.inseridas(), resultado.ignoradas(), resultado.rejeitadas());
            return resultado;
        } catch (RuntimeException e) {
            // A transação foi desfeita; a falha é registrada em separado.
            registrar(execucao, tabela, "FALHA", new Resultado(nome, 0, 0, 0, 0), e.toString(), inicio);
            throw e;
        }
    }

    private Function<List<String>, Optional<AvaliacaoDw>> avaliacaoComReferenciasValidas() {
        Set<Long> usuarios = ids("usuarios");
        Set<Long> filmes = ids("filmes");
        return campos -> Transformacao.avaliacao(campos)
                .filter(a -> usuarios.contains(a.usuarioId()) && filmes.contains(a.filmeId()));
    }

    private Set<Long> ids(String tabela) {
        return new HashSet<>(jdbc.queryForList("SELECT id FROM dw." + tabela, Long.class));
    }

    /** O próximo ID passa a ser maior que todos os existentes, sem nunca recuar a sequência. */
    private void ajustarSequencia(String tabela) {
        String sequencia = "dw." + tabela + "_id_seq";
        jdbc.queryForObject("SELECT setval('" + sequencia + "', GREATEST("
                + "(SELECT COALESCE(MAX(id), 0) + 1 FROM dw." + tabela + "), "
                + "(SELECT last_value + CASE WHEN is_called THEN 1 ELSE 0 END FROM " + sequencia + ")), false)", Long.class);
    }

    private void registrar(UUID execucao, String tabela, String status, Resultado r, String erro, OffsetDateTime inicio) {
        jdbc.update("""
                INSERT INTO dw.cargas_etl (execucao_id, arquivo, tabela_destino, status, linhas_lidas, linhas_inseridas,
                    linhas_ignoradas, linhas_rejeitadas, mensagem_erro, iniciado_em, finalizado_em)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """, execucao, r.arquivo(), "dw." + tabela, status, r.lidas(), r.inseridas(), r.ignoradas(),
                r.rejeitadas(), erro, inicio, OffsetDateTime.now());
    }

    private static List<List<String>> lerCsv(Path arquivo, String cabecalho) {
        try {
            return Csv.ler(arquivo, cabecalho);
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler " + arquivo.getFileName(), e);
        }
    }
}
