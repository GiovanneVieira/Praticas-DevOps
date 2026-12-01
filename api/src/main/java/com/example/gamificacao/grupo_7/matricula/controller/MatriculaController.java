package com.example.gamificacao.grupo_7.matricula.controller;

import com.example.gamificacao.grupo_7.matricula.service.MatriculaService;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaResponseDTO;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaRequestDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Validated
public class MatriculaController {

    private final MatriculaService matriculaService;

    @PostMapping("/alunos/{alunoId}/matriculas")
    public ResponseEntity<MatriculaResponseDTO> postMatricula(
            @PathVariable UUID alunoId,
            @RequestBody
            @Valid
            MatriculaRequestDTO requestDTO
    ){
        var matricula = this.matriculaService.matricularAluno(alunoId, requestDTO);
        return ResponseEntity.status(HttpStatus.CREATED).body(matricula);
    }

    @GetMapping("/alunos/{alunoId}/matriculas")
    public ResponseEntity<List<MatriculaResponseDTO>> getMatriculas(@PathVariable UUID alunoId){
        var matriculas = this.matriculaService.listarMatriculas(alunoId);
        return ResponseEntity.status(HttpStatus.OK).body(matriculas);
    }

    /**
     * Recomendacoes para o aluno, sem repetir cursos em que ele ja se
     * matriculou. Matricula conhece o historico; a escolha e do modulo de
     * recomendacao. {@code interesse} (opcional) e um texto livre do aluno que o
     * servico de ML usa para buscar nos documentos institucionais (RAG).
     */
    @GetMapping("/alunos/{alunoId}/recomendacoes")
    public ResponseEntity<List<CursoRecomendadoDTO>> getRecomendacoes(
            @PathVariable UUID alunoId,
            @RequestParam(defaultValue = "6") @Min(1) @Max(100) Integer limit,
            @RequestParam(required = false) @jakarta.validation.constraints.Size(max = 300) String interesse
    ){
        var recomendacoes = this.matriculaService.recomendar(alunoId, limit, interesse);
        return ResponseEntity.status(HttpStatus.OK).body(recomendacoes);
    }

    @DeleteMapping("/alunos/{alunoId}/matriculas/{matriculaId}")
    public ResponseEntity<Void> deleteMatricula(
            @PathVariable UUID alunoId,
            @PathVariable UUID matriculaId
    ){
        this.matriculaService.desistirMatricula(alunoId, matriculaId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

}
