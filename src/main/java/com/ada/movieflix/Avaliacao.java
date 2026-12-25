package com.ada.movieflix;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "avaliacoes", schema = "dw")
public class Avaliacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long filmeId;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;
    private Integer nota;
    private Instant avaliadoEm;

    protected Avaliacao() {}

    public Long getId() { return id; }
    public Long getFilmeId() { return filmeId; }
    public Usuario getUsuario() { return usuario; }
    public Integer getNota() { return nota; }
    public Instant getAvaliadoEm() { return avaliadoEm; }
}
