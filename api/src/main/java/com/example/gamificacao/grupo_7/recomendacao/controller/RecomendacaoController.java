package com.example.gamificacao.grupo_7.recomendacao.controller;

import com.example.gamificacao.grupo_7.recomendacao.TreinamentoDTO;
import com.example.gamificacao.grupo_7.recomendacao.service.RecomendacaoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor

public class RecomendacaoController {

    private final RecomendacaoService recomendacaoService;

    /** 202: a solicitacao foi aceita; o andamento acompanha em GET (RF05). */
    @PostMapping("/alunos/{alunoId}/treinamentos")
    public ResponseEntity<TreinamentoDTO> postTreinamento(@PathVariable UUID alunoId){
        var treinamento = this.recomendacaoService.solicitarTreinamento(alunoId);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(treinamento);
    }

    @GetMapping("/alunos/{alunoId}/treinamentos")
    public ResponseEntity<List<TreinamentoDTO>> getTreinamentos(@PathVariable UUID alunoId){
        return ResponseEntity.ok(this.recomendacaoService.listarTreinamentos(alunoId));
    }
}
