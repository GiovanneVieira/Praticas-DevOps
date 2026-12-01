package com.example.gamificacao.grupo_7.catalogo.repository;

import com.example.gamificacao.grupo_7.catalogo.Curso;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface CursoRepository extends JpaRepository<Curso, Long> {

    /**
     * Filtro combinado do catalogo (paginado): cursos de qualquer uma das
     * categorias e/ou os que nao tem categoria, e cujo titulo contenha o texto
     * buscado (sem diferenciar maiusculas). Cada teste e desativado pelo
     * respectivo booleano quando o filtro nao foi informado. Ordenada por
     * rating (nulos por ultimo).
     */
    @Query(
            value = """
                    select c from curso c
                    where (:comCategorias = false or lower(c.categoria) in :categorias)
                      and (:semCategoria = false or coalesce(trim(c.categoria), '') = '')
                      and (:comTitulo = false or lower(c.titulo) like lower(concat('%', :titulo, '%')))
                    order by coalesce(c.rating, 0) desc, coalesce(c.visualizacoes, 0) desc, c.id
                    """,
            countQuery = """
                    select count(c) from curso c
                    where (:comCategorias = false or lower(c.categoria) in :categorias)
                      and (:semCategoria = false or coalesce(trim(c.categoria), '') = '')
                      and (:comTitulo = false or lower(c.titulo) like lower(concat('%', :titulo, '%')))
                    """)
    Page<Curso> filtrar(
            @Param("categorias") Collection<String> categorias,
            @Param("comCategorias") boolean comCategorias,
            @Param("semCategoria") boolean semCategoria,
            @Param("titulo") String titulo,
            @Param("comTitulo") boolean comTitulo,
            Pageable pageable);

    @Query("select distinct c.categoria from curso c where c.categoria is not null order by c.categoria")
    List<String> listarCategorias();

    String ORDEM_POR_RATING =
            "order by coalesce(c.rating, 0) desc, coalesce(c.visualizacoes, 0) desc, c.id";

    /** Ranking de rating (desempate por visualizacoes e id) excluindo os cursos recebidos. */
    @Query("select c from curso c where c.id not in :ids " + ORDEM_POR_RATING)
    List<Curso> melhoresForaDe(@Param("ids") Collection<Long> ids, Limit limit);

    /** Ranking de rating (desempate por visualizacoes e id) do catalogo inteiro. */
    @Query("select c from curso c " + ORDEM_POR_RATING)
    List<Curso> melhoresAvaliados(Limit limit);
}
