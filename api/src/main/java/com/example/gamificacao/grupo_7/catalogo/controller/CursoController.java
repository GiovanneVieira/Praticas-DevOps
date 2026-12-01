package com.example.gamificacao.grupo_7.catalogo.controller;

import com.example.gamificacao.grupo_7.catalogo.dto.CursoDTO;
import com.example.gamificacao.grupo_7.catalogo.dto.CursoPaginadoResponseDTO;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/cursos")
@RequiredArgsConstructor
@Validated
public class CursoController {

    private final CursoService cursoService;

    @GetMapping
    public ResponseEntity<CursoPaginadoResponseDTO> getCursos(
            @RequestParam(defaultValue = "0") @Min(0) Integer pagina,
            @RequestParam(defaultValue = "12") @Min(1) @Max(100) Integer tamanho,
            @RequestParam(required = false) List<String> categorias,
            @RequestParam(defaultValue = "false") boolean semCategoria,
            @RequestParam(required = false) String titulo
    ){
        // categorias=a&categorias=b: filtro "ou" entre categorias; semCategoria=true
        // acrescenta os cursos cujo dataset nao traz categoria (a maioria deles).
        // titulo=texto: busca no servidor em todo o catalogo (nao so na pagina corrente).
        return ResponseEntity.ok(this.cursoService.listar(pagina, tamanho, categorias, semCategoria, titulo));
    }

    @GetMapping("/categorias")
    public ResponseEntity<List<String>> getCategorias(){
        return ResponseEntity.ok(this.cursoService.listarCategorias());
    }

    @GetMapping("/{id}")
    public ResponseEntity<CursoDTO> getCurso(@PathVariable Long id){
        return ResponseEntity.ok(this.cursoService.buscarDTOPorId(id));
    }

    /**
     * Sinal de interesse: chamado quando o aluno abre os detalhes do curso.
     * O aluno vem do token, nunca do corpo da requisicao.
     */
    @PostMapping("/{id}/acessos")
    public ResponseEntity<Void> postAcesso(@PathVariable Long id, Authentication authentication){
        this.cursoService.registrarAcesso(id, UUID.fromString(authentication.getName()));
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
