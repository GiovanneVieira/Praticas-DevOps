package com.example.gamificacao.grupo_7.aluno.controller;

import com.example.gamificacao.grupo_7.aluno.dto.LoginRequestDTO;
import com.example.gamificacao.grupo_7.aluno.service.AlunoService;
import com.example.gamificacao.grupo_7.aluno.dto.AlunoResponseDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import jakarta.servlet.http.HttpServletResponse;
import com.example.gamificacao.grupo_7.shared.SessaoCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login simples: recebe email e senha, compara a senha do input com o hash
 * BCrypt armazenado (passwordEncoder.matches) e devolve os dados do aluno
 * quando as credenciais sao validas (401 caso contrario).
 */
@RestController
@RequiredArgsConstructor
public class LoginController {

    private final AlunoService alunoService;
    private final SessaoCookie sessaoCookie;

    @PostMapping("/login")
    public ResponseEntity<AlunoResponseDTO> postLogin(
            @RequestBody
            @Valid
            LoginRequestDTO requestDTO,
            HttpServletResponse response
    ){
        var aluno = this.alunoService.login(requestDTO);
        SessaoCookie.escrever(response, this.sessaoCookie.criar(aluno.token()));
        return ResponseEntity.status(HttpStatus.OK).body(aluno);
    }

}
