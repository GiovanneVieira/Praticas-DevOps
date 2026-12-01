package com.example.gamificacao.grupo_7.matricula.service;

import com.example.gamificacao.grupo_7.matricula.MatriculaCriadaEvent;
import com.example.gamificacao.grupo_7.matricula.repository.MatriculaRepository;
import com.example.gamificacao.grupo_7.matricula.mapper.MatriculaMapper;
import com.example.gamificacao.grupo_7.matricula.model.Matricula;
import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import com.example.gamificacao.grupo_7.recomendacao.service.RecomendacaoService;
import com.example.gamificacao.grupo_7.shared.CursoStatus;
import com.example.gamificacao.grupo_7.shared.Plano;
import com.example.gamificacao.grupo_7.voucher.VoucherStatus;
import com.example.gamificacao.grupo_7.voucher.VoucherMapper;
import com.example.gamificacao.grupo_7.aluno.Aluno;
import com.example.gamificacao.grupo_7.voucher.Voucher;
import com.example.gamificacao.grupo_7.aluno.model.RA;
import com.example.gamificacao.grupo_7.voucher.model.VoucherValue;
import com.example.gamificacao.grupo_7.aluno.AlunoRepository;
import com.example.gamificacao.grupo_7.voucher.VoucherRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class RecompensasServiceTest {

    @Mock
    MatriculaRepository matriculaRepository;
    @Mock
    VoucherRepository voucherRepository;
    @Mock
    AlunoRepository alunoRepository;
    @Mock
    CursoService cursoService;
    @Mock
    RecomendacaoService recomendacaoService;
    @Mock
    VoucherMapper voucherMapper;
    @Mock
    MatriculaMapper matriculaMapper;
    @Mock
    ApplicationEventPublisher eventPublisher;

    @InjectMocks
    RecompensasService recompensasService;

    private Aluno buildAlunoBasico(){
        return Aluno.builder()
                .id(UUID.randomUUID())
                .name("Aluno Teste")
                .email("aluno@teste.com")
                .password("123456")
                .ra(new RA("2026123"))
                .plano(Plano.BASICO)
                .moedas(0)
                .build();
    }

    /** Catalogo com tres cursos; o recomendador devolve os tres primeiros ids. */
    private void stubRecomendacao(Aluno aluno){
        when(this.matriculaRepository.findCursoIdsByAlunoId(aluno.getId())).thenReturn(List.of(100L));
        when(this.recomendacaoService.recomendarPara(eq(aluno.getId()), eq(3), eq(Set.of(100L)), isNull()))
                .thenReturn(List.of(
                        new CursoRecomendadoDTO(1L, "Curso 1", "Data Science", 4.9, "motivo", "rating"),
                        new CursoRecomendadoDTO(2L, "Curso 2", "Business", 4.8, "motivo", "rating"),
                        new CursoRecomendadoDTO(3L, "Curso 3", "Tech", 4.7, "motivo", "rating")));
        when(this.cursoService.buscarPorIds(List.of(1L, 2L, 3L))).thenReturn(Map.of(
                1L, Curso.builder().id(1L).titulo("Curso 1").build(),
                2L, Curso.builder().id(2L).titulo("Curso 2").build(),
                3L, Curso.builder().id(3L).titulo("Curso 3").build()));
        when(this.matriculaMapper.toEntity(eq(aluno), any(Curso.class)))
                .thenAnswer(inv -> Matricula.builder()
                        .id(UUID.randomUUID())
                        .aluno(inv.getArgument(0, Aluno.class))
                        .curso(inv.getArgument(1, Curso.class))
                        .build());
        when(this.matriculaRepository.save(any(Matricula.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    /**
     * TDD1 - GREEN (passo "Entao" do cenario):
     *
     * Entao o sistema deve liberar o acesso a 3 novos cursos
     * E manter a assinatura no plano basico
     *
     * Verifica: 3 matriculas criadas com status INICIADO em cursos REAIS do
     * catalogo (recomendados, sem repetir os que o aluno ja cursa), nenhum
     * voucher emitido e nenhuma alteracao de plano/moedas no aluno.
     */
    @Test
    void liberarCursosBonusDeveCriarTresMatriculasIniciadasSemVoucher(){
        var aluno = this.buildAlunoBasico();
        this.stubRecomendacao(aluno);

        var recompensa = this.recompensasService.liberarCursosBonus(aluno);

        assertEquals(3, recompensa.cursosLiberados().size());
        recompensa.cursosLiberados().forEach(matricula -> {
            assertEquals(CursoStatus.INICIADO, matricula.getStatus());
            assertNotNull(matricula.getCurso().getTitulo());
        });
        assertEquals(List.of(1L, 2L, 3L),
                recompensa.cursosLiberados().stream().map(m -> m.getCurso().getId()).toList());
        verify(this.eventPublisher, times(3)).publishEvent(any(MatriculaCriadaEvent.class));
        assertNull(recompensa.voucher());
        verify(this.voucherRepository, never()).save(any());
        verify(this.alunoRepository, never()).save(any());
    }

    /** Menos recomendacoes que o esperado (catalogo esgotado): libera o que veio, sem erro. */
    @Test
    void liberarCursosBonusComUmaRecomendacaoDeveCriarUmaMatricula(){
        var aluno = this.buildAlunoBasico();
        when(this.matriculaRepository.findCursoIdsByAlunoId(aluno.getId())).thenReturn(List.of());
        when(this.recomendacaoService.recomendarPara(any(), eq(3), anySet(), isNull()))
                .thenReturn(List.of(new CursoRecomendadoDTO(5L, "Unico", "Tech", 4.0, "motivo", "rating")));
        when(this.cursoService.buscarPorIds(List.of(5L)))
                .thenReturn(Map.of(5L, Curso.builder().id(5L).titulo("Unico").build()));
        when(this.matriculaMapper.toEntity(eq(aluno), any(Curso.class)))
                .thenAnswer(inv -> Matricula.builder().aluno(aluno).curso(inv.getArgument(1, Curso.class)).build());
        when(this.matriculaRepository.save(any(Matricula.class))).thenAnswer(inv -> inv.getArgument(0));

        var recompensa = this.recompensasService.liberarCursosBonus(aluno);

        assertEquals(1, recompensa.cursosLiberados().size());
    }

    /**
     * TDD2 - GREEN (passo "Entao" do cenario):
     *
     * Entao a assinatura deve ser alterada para "Premium"
     * E conceder 3 cursos, 3 moedas e voucher para projetos reais
     *
     * Verifica: plano PREMIUM aplicado e persistido, 3 moedas creditadas,
     * voucher VALIDO emitido e 3 matriculas de cursos bonus criadas.
     */
    @Test
    void concederRecompensasPremiumDeveAplicarPlanoMoedasVoucherECursos(){
        var aluno = this.buildAlunoBasico();
        this.stubRecomendacao(aluno);
        var voucher = Voucher.builder()
                .id(UUID.randomUUID())
                .nome("Voucher Projetos Reais")
                .valor(new VoucherValue(100.0))
                .descricao("Voucher para projetos reais")
                .aluno(aluno)
                .status(VoucherStatus.VALIDO)
                .build();
        when(this.voucherMapper.buildEntity(anyString(), anyDouble(), anyString(), eq(aluno))).thenReturn(voucher);
        when(this.voucherRepository.save(voucher)).thenReturn(voucher);

        var recompensa = this.recompensasService.concederRecompensasPremium(aluno);

        assertEquals(Plano.PREMIUM, aluno.getPlano());
        assertEquals(3, aluno.getMoedas());
        assertEquals(3, recompensa.cursosLiberados().size());
        assertSame(voucher, recompensa.voucher());
        verify(this.alunoRepository).save(aluno);
        verify(this.voucherRepository).save(voucher);
        // exclusao = o que o aluno ja cursava ANTES do upgrade (a consulta e feita uma vez, antes de matricular)
        verify(this.matriculaRepository, times(1)).findCursoIdsByAlunoId(aluno.getId());
    }

    /**
     * TDD5 - GREEN (recorrencia do BDD2, "a cada 12 cursos concluidos"):
     *
     *   Dado um aluno Premium que fechou um novo ciclo de 12 concluidos
     *   Quando a recompensa recorrente e concedida
     *   Entao 3 novas moedas sao creditadas
     *   E um novo voucher para projetos reais e emitido
     *   E nem o plano nem os cursos bonus sao alterados
     */
    @Test
    void concederRecompensasRecorrentesDeveCreditarMoedasEEmitirVoucherSemCursosBonus(){
        var aluno = this.buildAlunoBasico();
        aluno.setPlano(Plano.PREMIUM);
        aluno.setMoedas(3);
        var voucher = Voucher.builder()
                .id(UUID.randomUUID())
                .nome("Voucher Projetos Reais")
                .valor(new VoucherValue(100.0))
                .descricao("Voucher para participacao em projetos reais, concedido a cada 12 cursos concluidos")
                .aluno(aluno)
                .status(VoucherStatus.VALIDO)
                .build();
        when(this.voucherMapper.buildEntity(anyString(), anyDouble(), anyString(), eq(aluno))).thenReturn(voucher);
        when(this.voucherRepository.save(voucher)).thenReturn(voucher);

        var recompensa = this.recompensasService.concederRecompensasRecorrentes(aluno);

        assertEquals(6, aluno.getMoedas(), "Recompensa recorrente credita mais 3 moedas");
        assertEquals(Plano.PREMIUM, aluno.getPlano(), "Plano permanece Premium (sem novo upgrade)");
        assertEquals(List.of(), recompensa.cursosLiberados(), "Recorrencia nao libera cursos bonus");
        assertSame(voucher, recompensa.voucher());
        assertEquals(3, recompensa.moedasConcedidas());
        verify(this.alunoRepository).save(aluno);
        verify(this.voucherRepository).save(voucher);
        verify(this.matriculaRepository, never()).save(any());
        verifyNoInteractions(this.recomendacaoService);
    }

}
