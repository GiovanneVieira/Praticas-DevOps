package com.example.gamificacao.grupo_7.eventos;

import com.example.gamificacao.grupo_7.catalogo.CursoDetalhadoEvent;
import com.example.gamificacao.grupo_7.matricula.AvaliacaoRegistradaEvent;
import com.example.gamificacao.grupo_7.matricula.CursoConcluidoEvent;
import com.example.gamificacao.grupo_7.matricula.MatriculaCriadaEvent;
import com.example.gamificacao.grupo_7.recomendacao.TreinamentoSolicitadoEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Ponte entre os eventos de dominio (in-process, Spring Modulith) e a outbox.
 * Cada evento de negocio vira uma linha na outbox com routing key propria.
 *
 * Ouve DENTRO da transacao que publicou o evento (EventListener sincrono), e
 * nao apos o commit: e isso que faz o registro ser atomico com a operacao.
 * O envio ao RabbitMQ e sempre feito depois, pelo OutboxService. Os
 * consumidores internos (ranking, conquistas) continuam ouvindo os mesmos
 * eventos in-process: so o que interessa ao servico de ML atravessa a borda.
 */
@Component
@RequiredArgsConstructor
public class EventosDeNegocioListener {

    private final OutboxService outbox;

    @EventListener
    public void aoMatricular(MatriculaCriadaEvent evento){
        this.outbox.registrar(EventosRabbitConfig.TIPO_MATRICULA_CRIADA, payload(evento.alunoId(), evento.cursoId(), null));
    }

    @EventListener
    public void aoDetalharCurso(CursoDetalhadoEvent evento){
        this.outbox.registrar(EventosRabbitConfig.TIPO_CURSO_DETALHADO, payload(evento.alunoId(), evento.cursoId(), null));
    }

    @EventListener
    public void aoConcluirCurso(CursoConcluidoEvent evento){
        this.outbox.registrar(EventosRabbitConfig.TIPO_CURSO_CONCLUIDO, payload(evento.alunoId(), evento.cursoId(), null));
    }

    @EventListener
    public void aoRegistrarAvaliacao(AvaliacaoRegistradaEvent evento){
        this.outbox.registrar(
                EventosRabbitConfig.TIPO_AVALIACAO_REGISTRADA,
                payload(evento.alunoId(), evento.cursoId(), evento.avaliacao()));
    }

    @EventListener
    public void aoSolicitarTreinamento(TreinamentoSolicitadoEvent evento){
        this.outbox.registrar(EventosRabbitConfig.TIPO_TREINAMENTO_SOLICITADO, Map.of(
                "jobId", evento.jobId().toString(),
                "alunoId", evento.alunoId().toString()
        ));
    }

    private static Map<String, Object> payload(UUID alunoId, Long cursoId, Integer avaliacao){
        var payload = new LinkedHashMap<String, Object>();
        payload.put("alunoId", alunoId.toString());
        payload.put("cursoId", cursoId);
        payload.put("avaliacao", avaliacao);
        return payload;
    }
}
