package com.example.gamificacao.grupo_7;

import com.example.gamificacao.grupo_7.aluno.dto.AlunoResponseDTO;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Suporte dos testes de integracao com a API autenticada (Desafio 2). Guarda
 * o token devolvido por cadastro/login e o anexa as chamadas: para caminhos
 * /alunos/{id}/... usa o token daquele aluno; para os demais, o ultimo token
 * obtido. Assim os testes continuam legendo como "cria aluno, chama recurso".
 */
public final class AutenticacaoDeTeste {

    private static final Pattern ALUNO_NO_CAMINHO = Pattern.compile("^/alunos/([^/]+)/.*");
    private static final Map<String, String> TOKENS = new ConcurrentHashMap<>();
    private static final AtomicReference<String> ULTIMO = new AtomicReference<>();

    private AutenticacaoDeTeste(){}

    public static void registra(AlunoResponseDTO aluno){
        if (aluno != null && aluno.token() != null){
            TOKENS.put(aluno.id().toString(), aluno.token());
            ULTIMO.set(aluno.token());
        }
    }

    public static void limpa(){
        TOKENS.clear();
        ULTIMO.set(null);
    }

    public static RestClient.Builder cliente(String baseUrl){
        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestInterceptor(interceptor());
    }

    public static ClientHttpRequestInterceptor interceptor(){
        return (request, body, execution) -> {
            Matcher matcher = ALUNO_NO_CAMINHO.matcher(request.getURI().getPath());
            String token = matcher.matches() ? TOKENS.get(matcher.group(1)) : null;
            token = token != null ? token : ULTIMO.get();
            if (token != null && request.getHeaders().getFirst("Authorization") == null){
                request.getHeaders().setBearerAuth(token);
            }
            return execution.execute(request, body);
        };
    }

    private static final java.util.concurrent.atomic.AtomicLong CURSO = new java.util.concurrent.atomic.AtomicLong(1);

    /**
     * Matricula o aluno no proximo curso do catalogo (ids 1..8091 existem na
     * V2). Um curso ja matriculado responde 422 - pode acontecer quando ele
     * proprio foi dado como bonus - e a tentativa segue para o proximo id.
     */
    public static org.springframework.http.ResponseEntity<com.example.gamificacao.grupo_7.matricula.dto.MatriculaResponseDTO> matricular(
            RestClient client, UUID alunoId){
        for (int tentativa = 0; tentativa < 50; tentativa++){
            long cursoId = 1 + CURSO.getAndIncrement() % 7000;
            try{
                return client.post()
                        .uri("/alunos/" + alunoId + "/matriculas")
                        .body(new com.example.gamificacao.grupo_7.matricula.dto.MatriculaRequestDTO(cursoId))
                        .retrieve()
                        .toEntity(com.example.gamificacao.grupo_7.matricula.dto.MatriculaResponseDTO.class);
            } catch (org.springframework.web.client.RestClientResponseException ex){
                if (ex.getStatusCode().value() != 422){
                    throw ex;
                }
            }
        }
        throw new IllegalStateException("nenhum curso livre para matricular");
    }

    public static Optional<String> tokenDe(UUID alunoId){
        return Optional.ofNullable(TOKENS.get(alunoId.toString()));
    }
}
