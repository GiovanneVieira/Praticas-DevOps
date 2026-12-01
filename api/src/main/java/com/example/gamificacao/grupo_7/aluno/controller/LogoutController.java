package com.example.gamificacao.grupo_7.aluno.controller;

import com.example.gamificacao.grupo_7.shared.SessaoCookie;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Encerra a sessao do navegador apagando o cookie de sessao. */
@RestController
@RequiredArgsConstructor
public class LogoutController {

    private final SessaoCookie sessaoCookie;

    @PostMapping("/logout")
    public ResponseEntity<Void> postLogout(HttpServletResponse response){
        SessaoCookie.escrever(response, this.sessaoCookie.limpar());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
