package com.example.gamificacao.grupo_7.catalogo;

import jakarta.persistence.*;
import lombok.*;

/**
 * Curso do catalogo (RF01). Um curso existe por si mesmo e e compartilhado
 * por todas as matriculas; o que e proprio de cada aluno (status, nota,
 * avaliacao) mora na Matricula. Os dados vem do dataset institucional
 * (services/course-ml/data/Online_Courses.csv), importado pela migracao
 * V2__catalogo.sql (gerada por tools/build-catalog.py); o id e a posicao
 * ordinal da linha no dataset, a mesma regra que o servico de ML usa.
 */
@Entity(name = "curso")
@Table(name = "cursos")
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
public class Curso {

    @Id
    private Long id;

    @Column(name = "titulo", nullable = false)
    private String titulo;

    @Column(name = "categoria")
    private String categoria;

    @Column(name = "sub_categoria")
    private String subCategoria;

    /** Media das avaliacoes do dataset (0 a 5). Nulo quando o curso nao tem. */
    @Column(name = "rating")
    private Double rating;

    /** Quantidade de alunos que ja visualizaram o curso no dataset. */
    @Column(name = "visualizacoes")
    private Long visualizacoes;

    @Column(name = "skills", columnDefinition = "text")
    private String skills;

    @Column(name = "nivel")
    private String nivel;

    @Column(name = "duracao")
    private String duracao;

    @Column(name = "url", length = 1024)
    private String url;

}
