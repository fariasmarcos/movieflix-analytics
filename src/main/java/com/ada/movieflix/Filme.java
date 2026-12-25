package com.ada.movieflix;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "filmes", schema = "dw")
public class Filme {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String titulo;
    private String genero;
    private Integer ano;
    private String pais;
    private String diretor;

    protected Filme() {}

    public Filme(String titulo, String genero, Integer ano, String pais, String diretor) {
        this.titulo = titulo;
        this.genero = genero;
        this.ano = ano;
        this.pais = pais;
        this.diretor = diretor;
    }

    public Long getId() { return id; }
    public String getTitulo() { return titulo; }
    public String getGenero() { return genero; }
    public Integer getAno() { return ano; }
    public String getPais() { return pais; }
    public String getDiretor() { return diretor; }
}
