package com.example.gamificacao.grupo_7.matricula.service;

import com.example.gamificacao.grupo_7.matricula.MatriculaCriadaEvent;
import com.example.gamificacao.grupo_7.matricula.model.Recompensa;
import com.example.gamificacao.grupo_7.matricula.repository.MatriculaRepository;
import com.example.gamificacao.grupo_7.matricula.mapper.MatriculaMapper;
import com.example.gamificacao.grupo_7.matricula.model.Matricula;
import com.example.gamificacao.grupo_7.catalogo.Curso;
import com.example.gamificacao.grupo_7.catalogo.service.CursoService;
import com.example.gamificacao.grupo_7.progressao.CursosParametros;
import com.example.gamificacao.grupo_7.recomendacao.CursoRecomendadoDTO;
import com.example.gamificacao.grupo_7.recomendacao.service.RecomendacaoService;
import com.example.gamificacao.grupo_7.shared.Plano;
import com.example.gamificacao.grupo_7.voucher.VoucherMapper;
import com.example.gamificacao.grupo_7.aluno.Aluno;
import com.example.gamificacao.grupo_7.aluno.AlunoRepository;
import com.example.gamificacao.grupo_7.voucher.Voucher;
import com.example.gamificacao.grupo_7.voucher.VoucherRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;

/**
 * Responsavel por conceder as recompensas de progressao definidas na planilha
 * Template_ATDD_Gamificacao.xlsx (aba pb):
 *
 * TDD1 / BDD1 - liberacao de 3 cursos bonus ao concluir curso com nota > 7.0
 *               por aluno basico com menos de 11 cursos concluidos;
 * TDD2 / BDD2 - pacote de upgrade para Premium no 12o curso concluido com
 *               nota > 7.0: 3 cursos, 3 moedas e voucher para projetos reais.
 *
 * Cada metodo publico corresponde ao passo GREEN de um dos ciclos ATDD:
 * a PoliticaProgressao decide qual recompensa conceder e este servico a aplica.
 *
 * Desafio 2: os cursos bonus deixaram de ser placeholders ("Curso Liberado N")
 * e passam a ser cursos reais do catalogo, escolhidos pelo modulo de
 * recomendacao (rating para quem ainda nao tem historico; categorias dos
 * cursos que o aluno cursou quando ja tem). A regra "concluiu, ganhou 3"
 * continua na PoliticaProgressao - so a escolha dos cursos mudou.
 */
@Service
@RequiredArgsConstructor
public class RecompensasService {

    private static final int QUANTIDADE_MOEDAS_PREMIUM = 3;
    private static final String NOME_VOUCHER_PREMIUM = "Voucher Projetos Reais";
    private static final double VALOR_VOUCHER_PREMIUM = 100.0;
    private static final String DESCRICAO_VOUCHER_PREMIUM =
            "Voucher para participacao em projetos reais, concedido no upgrade para o plano Premium";
    private static final String DESCRICAO_VOUCHER_RECURRENTE =
            "Voucher para participacao em projetos reais, concedido a cada 12 cursos concluidos";

    private final MatriculaRepository matriculaRepository;
    private final VoucherRepository voucherRepository;
    private final AlunoRepository alunoRepository;
    private final CursoService cursoService;
    private final RecomendacaoService recomendacaoService;
    private final VoucherMapper voucherMapper;
    private final MatriculaMapper matriculaMapper;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * TDD1 - GREEN / BLUE:
     * "Entao o sistema deve liberar o acesso a 3 novos cursos E manter a
     * assinatura no plano basico" - cria 3 matriculas com status INICIADO,
     * sem tocar em plano, moedas ou voucher.
     */
    public Recompensa liberarCursosBonus(Aluno aluno){
        return new Recompensa(this.matricularCursosRecomendados(aluno), null, 0);
    }

    /**
     * TDD2 - GREEN / BLUE:
     * "Entao a assinatura deve ser alterada para Premium E conceder 3 cursos,
     * 3 moedas e voucher para projetos reais" - aplica o upgrade, credita as
     * moedas, emite o voucher (VALIDO, expira em 7 dias) e matricula os 3
     * cursos bonus.
     */
    public Recompensa concederRecompensasPremium(Aluno aluno){
        var voucher = this.voucherMapper.buildEntity(
                NOME_VOUCHER_PREMIUM, VALOR_VOUCHER_PREMIUM, DESCRICAO_VOUCHER_PREMIUM, aluno);
        this.aplicarUpgradePremium(aluno, QUANTIDADE_MOEDAS_PREMIUM);
        Voucher voucherSalvo = this.voucherRepository.save(voucher);
        var cursosLiberados = this.matricularCursosRecomendados(aluno);
        return new Recompensa(cursosLiberados, voucherSalvo, QUANTIDADE_MOEDAS_PREMIUM);
    }

    /**
     * TDD5 - GREEN (recorrencia do BDD2, "a cada 12 cursos concluidos"):
     * credita 3 novas moedas e emite um novo voucher para projetos reais
     * (VALIDO, expira em 7 dias), sem alterar o plano e sem matricular
     * cursos bonus.
     */
    public Recompensa concederRecompensasRecorrentes(Aluno aluno){
        aluno.setMoedas(aluno.getMoedas() + QUANTIDADE_MOEDAS_PREMIUM);
        this.alunoRepository.save(aluno);
        Voucher voucher = this.voucherMapper.buildEntity(
                NOME_VOUCHER_PREMIUM,
                VALOR_VOUCHER_PREMIUM,
                DESCRICAO_VOUCHER_RECURRENTE,
                aluno
        );
        return new Recompensa(List.of(), this.voucherRepository.save(voucher), QUANTIDADE_MOEDAS_PREMIUM);
    }

    /**
     * Pede ao modulo de recomendacao os cursos bonus, excluindo os que o aluno
     * ja cursa, e matricula cada um. Se o recomendador devolver menos que o
     * esperado (catalogo esgotado para o perfil), libera o que veio.
     */
    private List<Matricula> matricularCursosRecomendados(Aluno aluno){
        var jaMatriculados = new HashSet<>(this.matriculaRepository.findCursoIdsByAlunoId(aluno.getId()));
        var ids = this.recomendacaoService
                .recomendarPara(aluno.getId(), CursosParametros.QUANTIDADE_CURSOS_BONUS.getValor(), jaMatriculados, null)
                .stream().map(CursoRecomendadoDTO::cursoId).toList();
        var cursos = this.cursoService.buscarPorIds(ids);
        return ids.stream()
                .map(cursos::get)
                .map(curso -> this.matricular(aluno, curso))
                .toList();
    }

    private Matricula matricular(Aluno aluno, Curso curso){
        var matricula = this.matriculaRepository.save(this.matriculaMapper.toEntity(aluno, curso));
        this.eventPublisher.publishEvent(new MatriculaCriadaEvent(aluno.getId(), curso.getId()));
        return matricula;
    }

    private void aplicarUpgradePremium(Aluno aluno, Integer moedas){
        aluno.setPlano(Plano.PREMIUM);
        aluno.setMoedas(aluno.getMoedas() + moedas);
        this.alunoRepository.save(aluno);
    }

}
