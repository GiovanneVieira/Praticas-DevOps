package com.example.gamificacao.grupo_7.eventos;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologia do broker. Tudo e declarado pela aplicacao (idempotente), entao
 * subir os servicos em qualquer ordem nao depende de um script manual:
 *
 *   curso.eventos (topic)  <- core publica
 *     matricula.*  , curso.*, avaliacao.*   -> curso.sinais        (ML consome)
 *     treinamento.solicitado               -> ml.treinamento       (ML consome)
 *   ml.eventos (topic)     <- ML publica
 *     treinamento.status                   -> ml.treinamento.status (core consome)
 *
 * Cada fila tem uma DLQ ligada ao exchange dlx: mensagem rejeitada sai da
 * fila principal em vez de voltar em loop.
 */
@Slf4j
@org.springframework.scheduling.annotation.EnableScheduling
@Configuration
@ConditionalOnProperty(name = "app.eventos.rabbit.enabled", havingValue = "true")
public class EventosRabbitConfig {

    public static final String EXCHANGE_CURSOS = "curso.eventos";
    public static final String EXCHANGE_ML = "ml.eventos";
    public static final String EXCHANGE_DLTR = "dlx";

    public static final String FILA_SINAIS = "curso.sinais";
    public static final String FILA_TREINAMENTO = "ml.treinamento";
    public static final String FILA_STATUS = "ml.treinamento.status";

    public static final String TIPO_MATRICULA_CRIADA = "matricula.criada";
    public static final String TIPO_CURSO_DETALHADO = "curso.detalhado";
    public static final String TIPO_CURSO_CONCLUIDO = "curso.concluido";
    public static final String TIPO_AVALIACAO_REGISTRADA = "avaliacao.registrada";
    public static final String TIPO_TREINAMENTO_SOLICITADO = "treinamento.solicitado";
    public static final String TIPO_TREINAMENTO_STATUS = "treinamento.status";

    @Bean
    public MessageConverter eventosMessageConverter(){
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public Declarables eventosTopology(){
        var cursos = new TopicExchange(EXCHANGE_CURSOS, true, false);
        var ml = new TopicExchange(EXCHANGE_ML, true, false);
        var dlx = new FanoutExchange(EXCHANGE_DLTR, true, false);

        var sinais = filaComDlq(FILA_SINAIS);
        var treinamento = filaComDlq(FILA_TREINAMENTO);
        var status = filaComDlq(FILA_STATUS);

        return new Declarables(
                cursos, ml, dlx,
                sinais, new Queue(FILA_SINAIS + ".dlq", true), BindingBuilder.bind(sinais).to(dlx),
                treinamento, new Queue(FILA_TREINAMENTO + ".dlq", true), BindingBuilder.bind(treinamento).to(dlx),
                status, new Queue(FILA_STATUS + ".dlq", true), BindingBuilder.bind(status).to(dlx),

                BindingBuilder.bind(sinais).to(cursos).with("matricula.*"),
                BindingBuilder.bind(sinais).to(cursos).with("curso.*"),
                BindingBuilder.bind(sinais).to(cursos).with("avaliacao.*"),
                BindingBuilder.bind(treinamento).to(cursos).with(TIPO_TREINAMENTO_SOLICITADO),
                BindingBuilder.bind(status).to(ml).with(TIPO_TREINAMENTO_STATUS)
        );
    }

    /**
     * Mesmos argumentos com que o course-ml declara as filas que ele tambem
     * consome (durable + dead-letter-exchange): o RabbitMQ recusa (406) uma
     * redeclaracao com argumentos diferentes, entao os dois lados tem de
     * concordar. O dlx e fanout, logo nao ha routing key de dead-letter.
     */
    private static Queue filaComDlq(String nome){
        return QueueBuilder.durable(nome)
                .deadLetterExchange(EXCHANGE_DLTR)
                .build();
    }

    @Bean
    public RabbitAdmin eventosRabbitAdmin(ConnectionFactory connectionFactory){
        return new RabbitAdmin(connectionFactory);
    }

    @Bean
    public RabbitTemplate eventosRabbitTemplate(
            ConnectionFactory connectionFactory, MessageConverter eventosMessageConverter){
        var template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(eventosMessageConverter);
        template.setMandatory(true);
        template.setReturnsCallback(retornado -> log.warn(
                "Mensagem sem fila vinculada descartada: " + retornado.getRoutingKey()));
        return template;
    }
}
