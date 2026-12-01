package com.example.gamificacao.grupo_7.catalogo.service;

import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.CursoDetalhadoEvent;
import com.example.gamificacao.grupo_7.catalogo.CursoNotFoundException;
import com.example.gamificacao.grupo_7.catalogo.dto.CursoDTO;
import com.example.gamificacao.grupo_7.catalogo.dto.CursoPaginadoResponseDTO;
import com.example.gamificacao.grupo_7.catalogo.repository.CursoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Interface do catalogo para os demais modulos: consulta paginada e por id,
 * acesso aos detalhes e o ranking por rating usado pelo recomendador de
 * cold start. Quem consoma nao conhece o repositorio nem o dataset.
 */
@Service
@RequiredArgsConstructor
public class CursoService {

    static final int MAX_CATEGORIAS = 20;
    static final int MAX_TITULO = 120;

    private final CursoRepository cursoRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Janela do catalogo. Com categorias, traz so cursos de qualquer uma delas
     * (filtro "ou"); sem categorias, o catalogo inteiro na ordem de rating.
     */
    public CursoPaginadoResponseDTO listar(
            int pagina, int tamanho, Collection<String> categorias, boolean semCategoria, String titulo){
        var pageable = PageRequest.of(pagina, tamanho, Sort.by(Sort.Order.desc("rating").nullsLast(), Sort.Order.asc("id")));
        var alvo = normalizarCategorias(categorias).stream().map(String::toLowerCase).toList();
        var busca = normalizarTitulo(titulo);
        var resultado = alvo.isEmpty() && !semCategoria && busca.isEmpty()
                ? this.cursoRepository.findAll(pageable)
                : this.cursoRepository.filtrar(alvo, !alvo.isEmpty(), semCategoria, busca.orElse(""), busca.isPresent(), pageable);
        return new CursoPaginadoResponseDTO(
                resultado.getContent().stream().map(CursoService::toDTO).toList(),
                resultado.getNumber(),
                resultado.getSize(),
                resultado.getTotalElements(),
                resultado.getTotalPages()
        );
    }

    /** Remove vazias, duplicatas (ignorando caixa) e limita a quantidade de categorias por consulta. */
    static List<String> normalizarCategorias(Collection<String> categorias){
        if (categorias == null){
            return List.of();
        }
        var alvo = new ArrayList<String>();
        categorias.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .filter(c -> alvo.stream().noneMatch(v -> v.equalsIgnoreCase(c)))
                .limit(MAX_CATEGORIAS)
                .forEach(alvo::add);
        return alvo.size() > MAX_CATEGORIAS ? List.copyOf(alvo.subList(0, MAX_CATEGORIAS)) : alvo;
    }

    /** Texto de busca: sem espacos das pontas e com tamanho limitado; vazio = sem filtro. */
    static Optional<String> normalizarTitulo(String titulo){
        if (!StringUtils.hasText(titulo)){
            return Optional.empty();
        }
        String limpo = titulo.trim();
        return Optional.of(limpo.length() > MAX_TITULO ? limpo.substring(0, MAX_TITULO) : limpo);
    }

    public List<String> listarCategorias(){
        return this.cursoRepository.listarCategorias();
    }

    public Optional<Curso> buscarPorId(Long id){
        return id == null ? Optional.empty() : this.cursoRepository.findById(id);
    }

    public Curso exigePorId(Long id){
        return this.buscarPorId(id)
                .orElseThrow(() -> new CursoNotFoundException("Curso " + id + " nao encontrado"));
    }

    public CursoDTO buscarDTOPorId(Long id){
        return toDTO(this.exigePorId(id));
    }

    /**
     * Top-N por rating, excluindo os cursos informados (os que o aluno ja
     * matriculou). Com exclusao vazia usa a consulta sem filtro.
     */
    public List<Curso> melhoresAvaliados(Collection<Long> exceto, int limite){
        var limit = Limit.of(Math.max(1, limite));
        if (exceto == null || exceto.isEmpty()){
            return this.cursoRepository.melhoresAvaliados(limit);
        }
        return this.cursoRepository.melhoresForaDe(exceto, limit);
    }

    /**
     * Abertura dos detalhes de um curso: devolve o curso e publica o sinal de
     * interesse para o recomendador (apos o commit).
     */
    @Transactional
    public CursoDTO registrarAcesso(Long cursoId, UUID alunoId){
        var curso = this.exigePorId(cursoId);
        this.eventPublisher.publishEvent(new CursoDetalhadoEvent(alunoId, cursoId));
        return toDTO(curso);
    }

    /** Hidrata recomendacoes por id, preservando a ordem recebida; ids desconhecidos sao ignorados. */
    public Map<Long, Curso> buscarPorIds(Collection<Long> ids){
        if (ids == null || ids.isEmpty()){
            return Map.of();
        }
        return this.cursoRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Curso::getId, Function.identity()));
    }

    public static CursoDTO toDTO(Curso curso){
        return new CursoDTO(
                curso.getId(),
                curso.getTitulo(),
                curso.getCategoria(),
                curso.getSubCategoria(),
                curso.getRating(),
                curso.getVisualizacoes(),
                curso.getSkills(),
                curso.getNivel(),
                curso.getDuracao(),
                curso.getUrl()
        );
    }
}
