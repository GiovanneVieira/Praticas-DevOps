package com.example.gamificacao.grupo_7;

import com.example.gamificacao.grupo_7.aluno.dto.AlunoRequestDTO;
import com.example.gamificacao.grupo_7.aluno.dto.AlunoResponseDTO;
import com.example.gamificacao.grupo_7.eventos.OutboxService;
import com.example.gamificacao.grupo_7.matricula.dto.MatriculaRequestDTO;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.RabbitMQContainer;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Outbox transacional de ponta a ponta, com RabbitMQ real (Testcontainers):
 *
 *   Dado um aluno que se matricula em um curso
 *   Entao o evento externo fica gravado na outbox ANTES de chegar ao broker
 *   Quando a rodada de publicacao roda
 *   Entao a mensagem chega a fila curso.sinais e a linha e marcada como publicada
 *   E um aluno cuja matricula falhou (curso ja matriculado, 422) nao deixa evento algum
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class OutboxIntegrationTest extends AbstractIntegrationTest {

    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-alpine");

    static{
        RABBIT.start();
    }

    @DynamicPropertySource
    static void rabbitProperties(DynamicPropertyRegistry registry){
        registry.add("app.eventos.rabbit.enabled", () -> "true");
        registry.add("spring.rabbitmq.host", RABBIT::getHost);
        registry.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
        // As rodadas agendadas nao disputam com o teste: a publicacao e disparada aqui.
        registry.add("app.eventos.outbox.intervalo-ms", () -> "3600000");
        registry.add("app.eventos.outbox.limpeza-ms", () -> "3600000");
    }

    @LocalServerPort
    private int port;

    @Autowired
    OutboxService outboxService;

    @Autowired
    org.springframework.amqp.rabbit.core.RabbitTemplate eventosRabbitTemplate;

    private RestClient cliente(){
        return AutenticacaoDeTeste.cliente("http://localhost:" + this.port).build();
    }

    /**
     * Outros testes rodam com o broker desligado e deixam eventos pendentes na
     * outbox (comportamento correto: eles saem quando o broker aparece). A
     * medicao comeca do zero: publica o que ficou para tras e esvazia a fila.
     */
    private void esvaziarOutboxEFila(){
        while (this.outboxService.pendentes() > 0){
            this.outboxService.publicarPendentes();
        }
        long descartadas = java.util.stream.Stream.generate(this::drenarUma).takeWhile(java.util.Objects::nonNull).count();
        assertTrue(descartadas >= 0);
    }

    private Message drenarUma(){
        Message daFilaDeSinais = this.eventosRabbitTemplate.receive("curso.sinais", 200);
        return daFilaDeSinais != null ? daFilaDeSinais : this.eventosRabbitTemplate.receive("ml.treinamento", 200);
    }

    @Test
    void eventoDaMatriculaDeveFicarNaOutboxESerPublicado(){
        var client = this.cliente();
        var aluno = client.post().uri("/alunos")
                .body(new AlunoRequestDTO("Aluno Outbox", "outbox@" + System.nanoTime() + ".teste.com", "123456"))
                .retrieve().body(AlunoResponseDTO.class);
        AutenticacaoDeTeste.registra(aluno);
        this.esvaziarOutboxEFila();
        long antes = this.outboxService.pendentes();

        ResponseEntity<?> resposta = client.post().uri("/alunos/" + aluno.id() + "/matriculas")
                .body(new MatriculaRequestDTO(6500L))
                .retrieve().toBodilessEntity();
        assertEquals(HttpStatus.CREATED, resposta.getStatusCode());

        // 1) gravado na mesma transacao da matricula, ainda sem chegar ao broker
        assertEquals(antes + 1, this.outboxService.pendentes());
        Message antecipada = this.eventosRabbitTemplate.receive("curso.sinais", 500);
        assertNull(antecipada, "nada e publicado antes da rodada: "
                + (antecipada == null ? "" : new String(antecipada.getBody(), StandardCharsets.UTF_8)));

        // 2) rodada de publicacao
        assertTrue(this.outboxService.publicarPendentes() >= 1);

        // A rodada publica todos os pendentes (inclusive de outros testes): procura o deste aluno.
        String corpo = null;
        StringBuilder recebidas = new StringBuilder();
        for (int i = 0; i < 50 && corpo == null; i++){
            Message mensagem = this.eventosRabbitTemplate.receive("curso.sinais", 5000);
            assertNotNull(mensagem, "evento publicado chega a fila curso.sinais: " + recebidas);
            String candidato = new String(mensagem.getBody(), StandardCharsets.UTF_8);
            recebidas.append(candidato, 0, Math.min(160, candidato.length())).append(" | ");
            if (candidato.contains(aluno.id().toString())){
                corpo = candidato;
            }
        }
        assertNotNull(corpo, "o evento da matricula deste aluno chega a fila: " + recebidas);
        assertTrue(corpo.contains("\"eventType\":\"matricula.criada\""));
        assertTrue(corpo.contains("\"alunoId\":\"" + aluno.id() + "\""));
        assertTrue(corpo.contains("\"cursoId\":6500"));
        assertTrue(corpo.contains("\"eventId\""));
        assertEquals(0, this.outboxService.pendentes(), "toda a outbox e drenada e as linhas marcadas como publicadas");
    }

    @Test
    void operacaoDesfeitaNaoDeveDeixarEventoNaOutbox(){
        var client = this.cliente();
        var aluno = client.post().uri("/alunos")
                .body(new AlunoRequestDTO("Aluno Sem Evento", "sem-evento@" + System.nanoTime() + ".teste.com", "123456"))
                .retrieve().body(AlunoResponseDTO.class);
        AutenticacaoDeTeste.registra(aluno);
        client.post().uri("/alunos/" + aluno.id() + "/matriculas").body(new MatriculaRequestDTO(6501L))
                .retrieve().toBodilessEntity();
        this.esvaziarOutboxEFila();
        long antes = this.outboxService.pendentes();

        // curso inexistente: a transacao da matricula e desfeita
        var excecao = assertThrows(org.springframework.web.client.RestClientResponseException.class,
                () -> client.post().uri("/alunos/" + aluno.id() + "/matriculas").body(new MatriculaRequestDTO(999999L))
                        .retrieve().toBodilessEntity());
        assertEquals(422, excecao.getStatusCode().value());

        assertEquals(antes, this.outboxService.pendentes(), "operacao desfeita nao deixa evento na outbox");
    }
}
