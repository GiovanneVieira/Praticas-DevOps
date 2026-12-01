package com.example.gamificacao.grupo_7.matricula.service;

import com.example.gamificacao.grupo_7.matricula.CursoJaMatriculadoException;
import com.example.gamificacao.grupo_7.matricula.MatriculaCriadaEvent;
import com.example.gamificacao.grupo_7.matricula.MatriculaNotFoundException;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaResponseDTO;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaRequestDTO;
import com.example.gamificacao.grupo_7.matricula.repository.MatriculaRepository;
import com.example.gamificacao.grupo_7.matricula.mapper.MatriculaMapper;
import com.example.gamificacao.grupo_7.matricula.model.Matricula;
import com.example.gamificacao.grupo_7.aluno.AlunoNotFoundException;
import com.example.gamificacao.grupo_7.aluno.Aluno;
import com.example.gamificacao.grupo_7.aluno.AlunoRepository;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import com.example.gamificacao.grupo_7.recomendacao.service.RecomendacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/**
 * Responsavel pelo ciclo de vida das matriculas: matricular o aluno em um
 * curso do catalogo e listar as matriculas de um aluno.
 */
@Service
@RequiredArgsConstructor
public class MatriculaService {

    private final MatriculaRepository matriculaRepository;
    private final AlunoRepository alunoRepository;
    private final CursoService cursoService;
    private final MatriculaMapper matriculaMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final RecomendacaoService recomendacaoService;

    @Transactional
    public MatriculaResponseDTO matricularAluno(UUID alunoId, MatriculaRequestDTO requestDTO){
        var aluno = this.buscaAluno(alunoId);
        var curso = this.cursoService.exigePorId(requestDTO.cursoId());
        if (this.matriculaRepository.existsByAlunoIdAndCursoId(alunoId, curso.getId())){
            throw new CursoJaMatriculadoException("O aluno ja esta matriculado no curso " + curso.getTitulo());
        }
        var matricula = this.matriculaRepository.save(this.matriculaMapper.toEntity(aluno, curso));
        this.eventPublisher.publishEvent(new MatriculaCriadaEvent(alunoId, curso.getId()));
        return this.matriculaMapper.toResponseDTO(matricula);
    }

    public List<MatriculaResponseDTO> listarMatriculas(UUID alunoId){
        this.buscaAluno(alunoId);
        return this.matriculaRepository.findAllByAlunoId(alunoId)
                .stream()
                .map(this.matriculaMapper::toResponseDTO)
                .toList();
    }

    /**
     * Desistencia de curso: remove a matricula do historico do aluno (o curso
     * do catalogo permanece). Serve tanto para desistir de um curso em
     * andamento quanto para apagar um concluido/reprovado.
     */
    @Transactional
    public void desistirMatricula(UUID alunoId, UUID matriculaId){
        this.buscaAluno(alunoId);
        var matricula = this.buscaMatricula(alunoId, matriculaId);
        this.matriculaRepository.delete(matricula);
    }

    /** Recomendacoes do aluno excluindo qualquer curso em que ele ja se matriculou. */
    public List<CursoRecomendadoDTO> recomendar(UUID alunoId, int limite, String interesse){
        this.buscaAluno(alunoId);
        return this.recomendacaoService.recomendarPara(
                alunoId, limite, new HashSet<>(this.matriculaRepository.findCursoIdsByAlunoId(alunoId)), interesse);
    }

    private Aluno buscaAluno(UUID alunoId){
        return this.alunoRepository.findById(alunoId)
                .orElseThrow(() -> new AlunoNotFoundException("Aluno com id " + alunoId + " nao encontrado"));
    }

    private Matricula buscaMatricula(UUID alunoId, UUID matriculaId){
        return this.matriculaRepository.findByIdAndAlunoId(matriculaId, alunoId)
                .orElseThrow(() -> new MatriculaNotFoundException(
                        "Matricula " + matriculaId + " nao encontrada para o aluno " + alunoId));
    }

}
