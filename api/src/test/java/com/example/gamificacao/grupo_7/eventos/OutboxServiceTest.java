package com.example.gamificacao.grupo_7.eventos;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Limit;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class OutboxServiceTest {

    @Mock
    EventoOutboxRepository outbox;
    @Mock
    EventosExternosPublisher publisher;
    @Mock
    ObjectProvider<EventosExternosPublisher> provedor;

    private EventoOutbox pendente(UUID id){
        return EventoOutbox.builder()
                .id(id).exchange(EventosRabbitConfig.EXCHANGE_CURSOS).routingKey("curso.detalhado")
                .payload("{\"eventId\":\"" + id + "\"}").criadoEm(LocalDateTime.now()).build();
    }

    @Test
    void publicarDeveEnviarMarcarEDevolverAQuantidade(){
        var a = this.pendente(UUID.randomUUID());
        var b = this.pendente(UUID.randomUUID());
        when(this.outbox.pendentes(Limit.of(100))).thenReturn(List.of(a, b));
        when(this.outbox.findById(any())).thenAnswer(inv -> List.of(a, b).stream()
                .filter(e -> e.getId().equals(inv.getArgument(0))).findFirst());
        when(this.provedor.getIfAvailable()).thenReturn(this.publisher);
        var servico = new OutboxService(this.outbox, JsonMapper.builder().build(), this.provedor);

        assertEquals(2, servico.publicarPendentes());

        var chave = ArgumentCaptor.forClass(String.class);
        var corpo = ArgumentCaptor.forClass(String.class);
        verify(this.publisher, times(2)).publicar(eq(EventosRabbitConfig.EXCHANGE_CURSOS), chave.capture(), corpo.capture());
        assertEquals("curso.detalhado", chave.getValue());
        assertTrue(corpo.getValue().contains("\"eventId\""));
        assertFalse(a.pendente());
        assertFalse(b.pendente());
    }

    @Test
    void falhaDePublicacaoDeixaOEventoPendenteENaoSeguraOsDemais(){
        var falha = this.pendente(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        var ok = this.pendente(UUID.fromString("00000000-0000-0000-0000-000000000002"));
        when(this.outbox.pendentes(Limit.of(100))).thenReturn(List.of(falha, ok));
        when(this.outbox.findById(ok.getId())).thenReturn(java.util.Optional.of(ok));
        when(this.provedor.getIfAvailable()).thenReturn(this.publisher);
        doThrow(new org.springframework.amqp.AmqpIOException(new java.io.IOException("broker fora")))
                .when(this.publisher).publicar(anyString(), anyString(), contains("000000000001"));
        var servico = new OutboxService(this.outbox, JsonMapper.builder().build(), this.provedor);

        assertEquals(1, servico.publicarPendentes());

        assertTrue(falha.pendente(), "evento que falhou fica para a proxima rodada");
        assertFalse(ok.pendente());
    }

    @Test
    void semBrokerConfiguradoNadaEPublicadoEOEventoContinuaPendente(){
        var evento = this.pendente(UUID.randomUUID());
        when(this.outbox.pendentes(Limit.of(100))).thenReturn(List.of(evento));
        when(this.provedor.getIfAvailable()).thenReturn(null);
        var servico = new OutboxService(this.outbox, JsonMapper.builder().build(), this.provedor);

        assertEquals(0, servico.publicarPendentes());
        assertTrue(evento.pendente());
    }

    @Test
    void limpezaRemoveSoOQueFoiPublicadoAntesDoLimite(){
        var servico = new OutboxService(this.outbox, JsonMapper.builder().build(), this.provedor);
        when(this.outbox.deleteByPublicadoEmBefore(any())).thenReturn(3L);

        servico.limpar();

        verify(this.outbox).deleteByPublicadoEmBefore(any(LocalDateTime.class));
        verifyNoInteractions(this.publisher);
    }

    @Test
    void registrarDeveGravarOEnvelopeComExchangeERoutingKey(){
        var salvo = ArgumentCaptor.forClass(EventoOutbox.class);
        when(this.outbox.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var servico = new OutboxService(this.outbox, JsonMapper.builder().build(), this.provedor);

        servico.registrar("avaliacao.registrada", Map.of("alunoId", "a", "cursoId", 7, "avaliacao", 5));

        verify(this.outbox).save(salvo.capture());
        var evento = salvo.getValue();
        assertEquals("curso.eventos", evento.getExchange());
        assertEquals("avaliacao.registrada", evento.getRoutingKey());
        assertTrue(evento.pendente());
        assertTrue(evento.getPayload().contains("\"eventType\":\"avaliacao.registrada\""));
        for (var parte : List.of("\"payload\":{", "\"alunoId\":\"a\"", "\"avaliacao\":5", "\"cursoId\":7")){
            assertTrue(evento.getPayload().contains(parte), parte);
        }
        assertTrue(evento.getPayload().contains("\"eventId\":\"" + evento.getId() + "\""));
    }
}
