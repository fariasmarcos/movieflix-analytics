package com.ada.movieflix;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AvaliacaoRepository extends JpaRepository<Avaliacao, Long> {

    @Query("select a from Avaliacao a join fetch a.usuario where a.filmeId = :filmeId order by a.avaliadoEm desc, a.id desc")
    List<Avaliacao> listarDoFilme(Long filmeId);

    @Query("select a from Avaliacao a join fetch a.usuario where a.filmeId = :filmeId and a.usuario.id = :usuarioId")
    Optional<Avaliacao> buscar(Long filmeId, Long usuarioId);

    /** Uma nota por usuário e filme: avaliar de novo substitui a nota anterior. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO dw.avaliacoes (usuario_id, filme_id, nota) VALUES (:usuarioId, :filmeId, :nota)
            ON CONFLICT (usuario_id, filme_id) DO UPDATE SET nota = excluded.nota, avaliado_em = now()
            """)
    void avaliar(Long filmeId, Long usuarioId, Integer nota);
}
