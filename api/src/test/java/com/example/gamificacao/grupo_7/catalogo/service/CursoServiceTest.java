package com.example.gamificacao.grupo_7.catalogo.service;

import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.CursoDetalhadoEvent;
import com.example.gamificacao.grupo_7.catalogo.CursoNotFoundException;
import com.example.gamificacao.grupo_7.catalogo.repository.CursoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class CursoServiceTest {

    @Mock
    CursoRepository cursoRepository;
    @Mock
    ApplicationEventPublisher eventPublisher;

    @InjectMocks
    CursoService cursoService;

    private Curso curso(long id){
        return Curso.builder().id(id).titulo("Curso " + id).categoria("Data Science").rating(4.5).visualizacoes(100L)
                .skills("Python, SQL").nivel("Beginner").duracao("2 months").url("http://x").subCategoria("ML").build();
    }

    @Test
    void listarSemCategoriaDeveUsarFindAllPaginado(){
        when(this.cursoRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(this.curso(1))));

        var pagina = this.cursoService.listar(0, 12, List.of("  "), false, "");

        assertEquals(1, pagina.content().size());
        assertEquals("Curso 1", pagina.content().getFirst().titulo());
        assertEquals(1, pagina.totalElements());
        verify(this.cursoRepository, never()).filtrar(any(), anyBoolean(), anyBoolean(), any(), anyBoolean(), any());
    }

    @Test
    void listarComCategoriaDeveFiltrar(){
        when(this.cursoRepository.filtrar(eq(List.of("business")), eq(true), eq(false), eq(""), eq(false), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        assertEquals(0, this.cursoService.listar(0, 12, List.of("Business"), false, null).content().size());
    }

    @Test
    void variasCategoriasFiltramPorOu(){
        when(this.cursoRepository.filtrar(eq(List.of("business", "data science")), eq(true), eq(false), eq(""), eq(false), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(this.curso(1), this.curso(2))));

        var pagina = this.cursoService.listar(0, 12, List.of(" Business", "Data Science", "business"), false, "  ");

        assertEquals(2, pagina.content().size());
        assertEquals(2, pagina.totalElements());
        verify(this.cursoRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void semCategoriaTrazOsCursosQueODatasetNaoClassificou(){
        when(this.cursoRepository.filtrar(eq(List.of()), eq(false), eq(true), eq(""), eq(false), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(this.curso(9))));

        var pagina = this.cursoService.listar(0, 12, List.of(), true, null);

        assertEquals(1, pagina.content().size());
        verify(this.cursoRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void tituloBuscaNoServidorEmTodoOCatalogo(){
        when(this.cursoRepository.filtrar(eq(List.of()), eq(false), eq(false), eq("Deep Learning"), eq(true), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(this.curso(1))));

        var pagina = this.cursoService.listar(3, 12, List.of(), false, "  Deep Learning ");

        assertEquals(1, pagina.content().size());
        assertEquals(CursoService.normalizarTitulo("abc"), Optional.of("abc"));
        assertEquals(CursoService.normalizarTitulo("   "), Optional.empty());
        verify(this.cursoRepository, never()).findAll(any(Pageable.class));
    }

    @Test
    void categoriasVaziasRepetidasOuEmExcessoDevemSerNormalizadas(){
        assertEquals(List.of(), CursoService.normalizarCategorias(null));
        assertEquals(List.of("A", "b"), CursoService.normalizarCategorias(List.of(" A ", "", "b", "A")));
        var muitas = java.util.stream.IntStream.rangeClosed(1, 30).mapToObj(i -> "Cat" + i).toList();
        assertEquals(CursoService.MAX_CATEGORIAS, CursoService.normalizarCategorias(muitas).size());
    }

    @Test
    void acessarCursoInexistenteDeveLancarExcecao(){
        when(this.cursoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(CursoNotFoundException.class, () -> this.cursoService.registrarAcesso(99L, UUID.randomUUID()));
    }

    @Test
    void acessarCursoDevePublicarSinalDeInteresse(){
        when(this.cursoRepository.findById(1L)).thenReturn(Optional.of(this.curso(1)));
        var aluno = UUID.randomUUID();

        var dto = this.cursoService.registrarAcesso(1L, aluno);

        assertEquals(1L, dto.id());
        verify(this.eventPublisher).publishEvent(new CursoDetalhadoEvent(aluno, 1L));
    }

    @Test
    void melhoresAvaliadosComESemExclusao(){
        when(this.cursoRepository.melhoresAvaliados(any(Limit.class))).thenReturn(List.of(this.curso(1)));
        when(this.cursoRepository.melhoresForaDe(eq(Set.of(1L)), any(Limit.class))).thenReturn(List.of(this.curso(2)));

        assertEquals(1L, this.cursoService.melhoresAvaliados(Set.of(), 3).getFirst().getId());
        assertEquals(2L, this.cursoService.melhoresAvaliados(Set.of(1L), 3).getFirst().getId());
        assertEquals(1L, this.cursoService.melhoresAvaliados(null, 3).getFirst().getId(), "sem exclusao usa o topo");
    }

    @Test
    void buscarPorIdsIgnoraListaVaziaEMapeiaPorId(){
        assertTrue(this.cursoService.buscarPorIds(List.of()).isEmpty());

        when(this.cursoRepository.findAllById(List.of(1L, 2L))).thenReturn(List.of(this.curso(1)));
        assertEquals(Map.of(1L, this.curso(1)).keySet(), this.cursoService.buscarPorIds(List.of(1L, 2L)).keySet());
    }
}
