package com.ada.movieflix;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FilmeRepository extends JpaRepository<Filme, Long> {

    @Query("""
            select new com.ada.movieflix.FilmeResumo(
                f.id, f.titulo, f.genero, f.ano, f.pais, f.diretor, avg(a.nota), count(a.id))
            from Filme f left join Avaliacao a on a.filmeId = f.id
            group by f.id, f.titulo, f.genero, f.ano, f.pais, f.diretor
            order by f.titulo, f.id
            """)
    List<FilmeResumo> listarComMedia();
}
