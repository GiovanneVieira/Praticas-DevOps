package com.example.gamificacao.grupo_7.catalogo;

import com.example.gamificacao.grupo_7.shared.BusinessException;

public class CursoNotFoundException extends BusinessException {
    public CursoNotFoundException(String message) {
        super(message);
    }
}
