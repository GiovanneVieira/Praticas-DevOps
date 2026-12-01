package com.example.gamificacao.grupo_7.recomendacao.repository;

import com.example.gamificacao.grupo_7.recomendacao.Treinamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TreinamentoRepository extends JpaRepository<Treinamento, UUID> {

    List<Treinamento> findAllByAlunoIdOrderBySolicitadoEmDesc(UUID alunoId);
}
