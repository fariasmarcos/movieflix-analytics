package com.ada.movieflix;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class FilmeController {

    public record NovoFilme(
            @NotBlank @Size(max = 200) String titulo,
            @NotBlank String genero,
            @NotNull @Min(1888) @Max(2100) Integer ano,
            @Size(max = 80) String pais,
            @Size(max = 200) String diretor) {}

    public record NovaAvaliacao(@NotNull Long usuarioId, @NotNull @Min(1) @Max(5) Integer nota) {}

    public record AvaliacaoResposta(Long id, Long filmeId, Long usuarioId, String usuario,
                                    Integer nota, Instant avaliadoEm) {
        static AvaliacaoResposta de(Avaliacao a) {
            return new AvaliacaoResposta(a.getId(), a.getFilmeId(), a.getUsuario().getId(),
                    a.getUsuario().getNome(), a.getNota(), a.getAvaliadoEm());
        }
    }

    private final FilmeRepository filmes;
    private final UsuarioRepository usuarios;
    private final AvaliacaoRepository avaliacoes;

    public FilmeController(FilmeRepository filmes, UsuarioRepository usuarios, AvaliacaoRepository avaliacoes) {
        this.filmes = filmes;
        this.usuarios = usuarios;
        this.avaliacoes = avaliacoes;
    }

    @GetMapping("/generos")
    public List<String> generos() {
        return Generos.TODOS;
    }

    @GetMapping("/filmes")
    public List<FilmeResumo> listar() {
        return filmes.listarComMedia();
    }

    @PostMapping("/filmes")
    @ResponseStatus(HttpStatus.CREATED)
    public Filme cadastrar(@Valid @RequestBody NovoFilme novo) {
        String genero = Generos.padronizar(novo.genero()).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Gênero inválido. Use um destes: " + String.join(", ", Generos.TODOS)));
        return filmes.save(new Filme(novo.titulo().trim(), genero, novo.ano(),
                textoOuNulo(novo.pais()), textoOuNulo(novo.diretor())));
    }

    @GetMapping("/filmes/{id}/avaliacoes")
    public List<AvaliacaoResposta> avaliacoes(@PathVariable Long id) {
        exigirFilme(id);
        return avaliacoes.listarDoFilme(id).stream().map(AvaliacaoResposta::de).toList();
    }

    @PostMapping("/filmes/{id}/avaliacoes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public AvaliacaoResposta avaliar(@PathVariable Long id, @Valid @RequestBody NovaAvaliacao nova) {
        exigirFilme(id);
        if (!usuarios.existsById(nova.usuarioId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado");
        }
        avaliacoes.avaliar(id, nova.usuarioId(), nova.nota());
        return AvaliacaoResposta.de(avaliacoes.buscar(id, nova.usuarioId()).orElseThrow());
    }

    private void exigirFilme(Long id) {
        if (!filmes.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Filme não encontrado");
        }
    }

    private static String textoOuNulo(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
