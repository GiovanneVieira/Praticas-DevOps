package com.example.gamificacao.grupo_7.matricula.repository;

import com.example.gamificacao.grupo_7.matricula.model.Matricula;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MatriculaRepository extends JpaRepository<Matricula, UUID> {

    List<Matricula> findAllByAlunoId(UUID alunoId);

    Optional<Matricula> findByIdAndAlunoId(UUID matriculaId, UUID alunoId);

    boolean existsByAlunoIdAndCursoId(UUID alunoId, Long cursoId);

    /** Ids dos cursos em que o aluno ja tem matricula, em qualquer status. */
    @Query("select m.curso.id from Matricula m where m.aluno.id = :alunoId")
    List<Long> findCursoIdsByAlunoId(UUID alunoId);
}
