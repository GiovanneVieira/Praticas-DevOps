package com.example.gamificacao.grupo_7.matricula.service;

import com.example.gamificacao.grupo_7.matricula.CursoJaMatriculadoException;
import com.example.gamificacao.grupo_7.matricula.MatriculaNotFoundException;
import com.example.gamificacao.grupo_7.recomendacao.service.RecomendacaoService;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaResponseDTO;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaRequestDTO;
import com.example.gamificacao.grupo_7.matricula.repository.MatriculaRepository;
import com.example.gamificacao.grupo_7.matricula.mapper.MatriculaMapper;
import com.example.gamificacao.grupo_7.matricula.model.Matricula;
import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.CursoNotFoundException;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.shared.CursoStatus;
import com.example.gamificacao.grupo_7.shared.Plano;
import com.example.gamificacao.grupo_7.aluno.AlunoNotFoundException;
import com.example.gamificacao.grupo_7.aluno.Aluno;
import com.example.gamificacao.grupo_7.aluno.model.RA;
import com.example.gamificacao.grupo_7.aluno.AlunoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class MatriculaServiceTest {

    private static final UUID ALUNO_ID = UUID.randomUUID();
    private static final UUID MATRICULA_ID = UUID.randomUUID();
    private static final long CURSO_ID = 42L;

    @Mock
    MatriculaRepository matriculaRepository;
    @Mock
    AlunoRepository alunoRepository;
    @Mock
    CursoService cursoService;
    @Mock
    RecomendacaoService recomendacaoService;
    @Mock
    MatriculaMapper matriculaMapper;
    @Mock
    ApplicationEventPublisher eventPublisher;

    @InjectMocks
    MatriculaService matriculaService;

    private Aluno buildAluno(){
        return Aluno.builder()
                .id(ALUNO_ID)
                .name("Aluno Teste")
                .email("aluno@teste.com")
                .password("123456")
                .ra(new RA("2026123"))
                .plano(Plano.BASICO)
                .moedas(0)
                .build();
    }

    private Curso buildCurso(){
        return Curso.builder().id(CURSO_ID).titulo("Curso Teste").rating(4.5).build();
    }

    private Matricula buildMatricula(Aluno aluno, Curso curso, CursoStatus status){
        return Matricula.builder()
                .id(MATRICULA_ID)
                .aluno(aluno)
                .curso(curso)
                .status(status)
                .notaFinal(0.0)
                .build();
    }

    @Test
    void deveMatricularAlunoEmCursoDoCatalogo(){
        var aluno = this.buildAluno();
        var curso = this.buildCurso();
        var matricula = this.buildMatricula(aluno, curso, CursoStatus.INICIADO);

        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
        when(this.cursoService.exigePorId(CURSO_ID)).thenReturn(curso);
        when(this.matriculaMapper.toEntity(aluno, curso)).thenReturn(matricula);
        when(this.matriculaRepository.save(matricula)).thenReturn(matricula);
        when(this.matriculaMapper.toResponseDTO(matricula))
                .thenReturn(new MatriculaResponseDTO(MATRICULA_ID, CURSO_ID, "Curso Teste", "Categoria", CursoStatus.INICIADO, 0.0, null));

        var resposta = this.matriculaService.matricularAluno(ALUNO_ID, new MatriculaRequestDTO(CURSO_ID));

        assertEquals(MATRICULA_ID, resposta.id());
        assertEquals(CURSO_ID, resposta.cursoId());
        assertEquals(CursoStatus.INICIADO, resposta.status());
        verify(this.eventPublisher).publishEvent(any(com.example.gamificacao.grupo_7.matricula.MatriculaCriadaEvent.class));
    }

    /** Os ids do catalogo comecam em 0 (posicao da linha no dataset): zero e um curso valido. */
    @Test
    void cursoDeIdZeroDeveSerAceito(){
        var aluno = this.buildAluno();
        var curso = Curso.builder().id(0L).titulo("Primeiro curso do dataset").build();
        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
        when(this.cursoService.exigePorId(0L)).thenReturn(curso);
        var matricula = this.buildMatricula(aluno, curso, CursoStatus.INICIADO);
        when(this.matriculaMapper.toEntity(aluno, curso)).thenReturn(matricula);
        when(this.matriculaRepository.save(matricula)).thenReturn(matricula);
        when(this.matriculaMapper.toResponseDTO(matricula))
                .thenReturn(new MatriculaResponseDTO(MATRICULA_ID, 0L, "Primeiro curso do dataset", "Categoria", CursoStatus.INICIADO, 0.0, null));

        assertEquals(0L, this.matriculaService.matricularAluno(ALUNO_ID, new MatriculaRequestDTO(0L)).cursoId());
    }

    @Test
    void naoDeveMatricularDuasVezesNoMesmoCurso(){
        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(this.buildAluno()));
        when(this.cursoService.exigePorId(CURSO_ID)).thenReturn(this.buildCurso());
        when(this.matriculaRepository.existsByAlunoIdAndCursoId(ALUNO_ID, CURSO_ID)).thenReturn(true);

        assertThrows(CursoJaMatriculadoException.class,
                () -> this.matriculaService.matricularAluno(ALUNO_ID, new MatriculaRequestDTO(CURSO_ID)));
        verify(this.matriculaRepository, never()).save(any(Matricula.class));
    }

    @Test
    void deveLancarExcecaoQuandoCursoNaoExiste(){
        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(this.buildAluno()));
        when(this.cursoService.exigePorId(999L)).thenThrow(new CursoNotFoundException("Curso 999 nao encontrado"));

        assertThrows(CursoNotFoundException.class,
                () -> this.matriculaService.matricularAluno(ALUNO_ID, new MatriculaRequestDTO(999L)));
    }

    @Test
    void deveListarMatriculasDoAluno(){
        var aluno = this.buildAluno();
        var matricula = this.buildMatricula(aluno, this.buildCurso(), CursoStatus.CONCLUIDO);

        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
        when(this.matriculaRepository.findAllByAlunoId(ALUNO_ID)).thenReturn(List.of(matricula));
        when(this.matriculaMapper.toResponseDTO(matricula))
                .thenReturn(new MatriculaResponseDTO(MATRICULA_ID, CURSO_ID, "Curso Teste", "Categoria", CursoStatus.CONCLUIDO, 9.0, 5));

        var matriculas = this.matriculaService.listarMatriculas(ALUNO_ID);

        assertEquals(1, matriculas.size());
        assertEquals(CursoStatus.CONCLUIDO, matriculas.getFirst().status());
        assertEquals(5, matriculas.getFirst().avaliacao());
    }

    @Test
    void deveLancarExcecaoQuandoAlunoNaoExisteAoMatricular(){
        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.empty());

        assertThrows(AlunoNotFoundException.class,
                () -> this.matriculaService.matricularAluno(ALUNO_ID, new MatriculaRequestDTO(CURSO_ID)));
        verify(this.matriculaRepository, never()).save(any(Matricula.class));
    }

    /**
     * Desistencia (GREEN do endpoint de remocao):
     *
     *   Dado um aluno com uma matricula em seu historico
     *   Quando ele desiste do curso
     *   Entao a matricula e removida do repositorio (o curso do catalogo fica)
     */
    @Test
    void deveDesistirDeMatriculaERemoverDoHistorico(){
        var aluno = this.buildAluno();
        var matricula = this.buildMatricula(aluno, this.buildCurso(), CursoStatus.INICIADO);

        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
        when(this.matriculaRepository.findByIdAndAlunoId(MATRICULA_ID, ALUNO_ID)).thenReturn(Optional.of(matricula));

        this.matriculaService.desistirMatricula(ALUNO_ID, MATRICULA_ID);

        verify(this.matriculaRepository).delete(matricula);
    }

    @Test
    void deveLancarExcecaoQuandoMatriculaNaoExisteAoDesistir(){
        var aluno = this.buildAluno();
        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
        when(this.matriculaRepository.findByIdAndAlunoId(MATRICULA_ID, ALUNO_ID)).thenReturn(Optional.empty());

        assertThrows(MatriculaNotFoundException.class,
                () -> this.matriculaService.desistirMatricula(ALUNO_ID, MATRICULA_ID));
        verify(this.matriculaRepository, never()).delete(any(Matricula.class));
    }

    /**
     * TDD4 - progresso persistido (guarda de regressao da desistencia):
     *
     *   Dado um aluno com 5 cursos concluidos no progresso persistido
     *   Quando ele apaga um curso concluido do historico (desistencia)
     *   Entao a matricula e removida do repositorio
     *   E o progresso persistido permanece 5 (progresso conquistado nao se apaga)
     */
    @Test
    void naoDeveReduzirProgressoPersistidoAoApagarCursoConcluidoDoHistorico(){
        var aluno = this.buildAluno();
        aluno.setCursosConcluidos(5);
        var matricula = this.buildMatricula(aluno, this.buildCurso(), CursoStatus.CONCLUIDO);

        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(aluno));
        when(this.matriculaRepository.findByIdAndAlunoId(MATRICULA_ID, ALUNO_ID)).thenReturn(Optional.of(matricula));

        this.matriculaService.desistirMatricula(ALUNO_ID, MATRICULA_ID);

        verify(this.matriculaRepository).delete(matricula);
        assertEquals(5, aluno.getCursosConcluidos(), "Apagar curso do historico nao deve reduzir o progresso");
        verify(this.alunoRepository, never()).save(any(Aluno.class));
    }

    /** As recomendacoes do aluno excluem todo curso em que ele ja se matriculou. */
    @Test
    void recomendacoesDevemExcluirCursosJaMatriculados(){
        when(this.alunoRepository.findById(ALUNO_ID)).thenReturn(Optional.of(this.buildAluno()));
        when(this.matriculaRepository.findCursoIdsByAlunoId(ALUNO_ID)).thenReturn(List.of(7L, 9L));
        when(this.recomendacaoService.recomendarPara(eq(ALUNO_ID), anyInt(), anySet(), eq("liderar equipe"))).thenReturn(List.of());

        this.matriculaService.recomendar(ALUNO_ID, 6, "liderar equipe");

        verify(this.recomendacaoService).recomendarPara(
                ALUNO_ID, 6, java.util.Set.of(7L, 9L), "liderar equipe");
    }
}
