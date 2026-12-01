import pytest

from app.domain.dataset import load_courses
from app.domain.recommender import (
    ESTRATEGIA_CONTEUDO,
    ESTRATEGIA_MISTO,
    ESTRATEGIA_RATING,
    MOTIVO_CONTEUDO,
    MOTIVO_RATING,
    MOTIVO_SEM_AVALIACAO,
    Recomendador,
    ajustar_modelo_conteudo,
    score_bayesiano,
)
from app.domain.signals import Sinal, TipoSinal, agrupar_pesos, peso_sinal
from tests.conftest import CATALOGO, escrever_csv


def recomendador(tmp_path, linhas=None, com_modelo=True):
    cursos = load_courses(escrever_csv(tmp_path / "c.csv", linhas or CATALOGO))
    modelo = ajustar_modelo_conteudo(cursos) if com_modelo else None
    return Recomendador(cursos, modelo)


def test_cold_start_supera_o_top_rating_ingenuo(tmp_path):
    # 4.9 com poucas visualizacoes vs 4.7 com milhares.
    linhas = [
        (0, "Curso A", "X", "x", "a", "4.9stars", "3"),
        (1, "Curso B", "Y", "y", "b", "4.7stars", "5,000"),
        (2, "Curso C", "Z", "z", "c", "4.8stars", "30"),
    ]
    cursos = load_courses(escrever_csv(tmp_path / "c.csv", linhas))
    ingenuo = sorted(cursos, key=lambda c: -c.rating)
    assert [c.id for c in ingenuo] == [0, 2, 1]

    ranking = Recomendador(cursos).rank_por_rating()
    assert [i.curso.id for i in ranking] == [1, 2, 0]
    assert score_bayesiano(4.9, 3) < score_bayesiano(4.7, 5000)


def test_desempate_deterministico_por_visualizacoes_e_id():
    from app.domain.dataset import Course

    def curso(id_, viewers):
        return Course(id_, f"T{id_}", "X", "x", "s", 4.5, viewers, "", "", "", "S", id_)

    # Mesma nota: mais visualizacoes primeiro; empate total: menor id primeiro.
    rec = Recomendador([curso(2, 100), curso(1, 100), curso(3, 500)])
    assert [i.curso.id for i in rec.rank_por_rating()] == [3, 1, 2]
    assert [i.curso.id for i in rec.rank_por_rating()] == [
        i.curso.id for i in Recomendador([curso(2, 100), curso(1, 100), curso(3, 500)]).rank_por_rating()
    ]


def test_curso_sem_rating_fica_no_fim(tmp_path):
    linhas = [(0, "Sem nota", "X", "x", "a", "", ""), (1, "Com nota", "Y", "y", "b", "3.5stars", "50")]
    rec = recomendador(tmp_path, linhas)
    ranking = rec.rank_por_rating()
    assert [i.curso.id for i in ranking] == [1, 0]
    assert ranking[1].motivo == MOTIVO_SEM_AVALIACAO and ranking[0].motivo == MOTIVO_RATING


def test_exclusao(tmp_path):
    rec = recomendador(tmp_path)
    ids = [i.curso.id for i in rec.rank_por_rating(exclude=[4, 6, 999])]
    assert len(ids) == 6 and not {4, 6} & set(ids)
    assert rec.rank_por_rating(exclude=[c.id for c in rec.cursos]) == []


def test_titulos_duplicados_sao_removidos(tmp_path):
    # ids 8 e 9 (posicoes) repetem titulos de cursos ja catalogados, com nota/visualizacoes maiores.
    linhas = CATALOGO + [
        (20, "python PARA iniciantes", "Outro", "o", "duplicado", "5.0stars", "9,999"),
        (21, "Java OO", "Outro", "o", "duplicado", "5.0stars", "9,999"),
    ]
    rec = recomendador(tmp_path, linhas)
    ranking = rec.rank_por_rating()
    ids = [i.curso.id for i in ranking]
    titulos = [i.curso.titulo.casefold() for i in ranking]
    assert len(ids) == 8
    assert len(titulos) == len(set(titulos))
    # A copia melhor avaliada entra; o original de mesmo titulo sai.
    assert 8 in ids and 0 not in ids and 9 in ids and 2 not in ids


def test_exclusao_vale_tambem_com_historico_e_limite(tmp_path):
    # Cursos ja cursados entram pelo `exclude` (quem chama passa a lista de matriculas).
    rec = recomendador(tmp_path)
    resultado = rec.recomendar({0: 2.0, 1: 3.0}, limit=5, exclude=[0, 1, 2])
    ids = [i.curso.id for i in resultado.itens]
    assert len(ids) == 5 == len(set(ids))
    assert not {0, 1, 2} & set(ids)


def test_com_historico_prefere_a_categoria_do_aluno(tmp_path):
    rec = recomendador(tmp_path)
    pesos = agrupar_pesos([Sinal("a", 0, TipoSinal.MATRICULA), Sinal("a", 1, TipoSinal.CONCLUIDO)], rec.por_id)
    resultado = rec.recomendar(pesos, limit=2, exclude=[0, 1])
    assert resultado.estrategia == ESTRATEGIA_CONTEUDO
    assert [i.curso.id for i in resultado.itens] == [2, 3]
    assert {i.curso.categoria for i in resultado.itens} == {"Programação"}
    # As demais areas aparecem depois das de Programação.
    tudo = rec.recomendar(pesos, limit=6, exclude=[0, 1])
    assert [i.curso.categoria for i in tudo.itens][:2] == ["Programação", "Programação"]
    assert all(i.motivo == MOTIVO_CONTEUDO for i in resultado.itens)


def test_estrategia_misto_completa_com_cold_start(tmp_path):
    rec = recomendador(tmp_path)
    resultado = rec.recomendar({0: 2.0, 1: 3.0}, limit=6, exclude=[0, 1])
    assert resultado.estrategia == ESTRATEGIA_MISTO
    assert len(resultado.itens) == 6
    motivos = [i.motivo for i in resultado.itens]
    assert motivos[0] == MOTIVO_CONTEUDO
    assert MOTIVO_RATING in motivos
    assert len({i.curso.id for i in resultado.itens}) == 6


def test_sem_historico_e_rating(tmp_path):
    rec = recomendador(tmp_path)
    assert rec.recomendar({}, limit=3).estrategia == ESTRATEGIA_RATING
    assert rec.recomendar(None, limit=3).estrategia == ESTRATEGIA_RATING


def test_sinal_de_curso_desconhecido_nao_cria_historico(tmp_path):
    rec = recomendador(tmp_path)
    resultado = rec.recomendar({999: 5.0}, limit=2)
    assert resultado.estrategia == ESTRATEGIA_RATING


def test_pesos_dos_sinais():
    assert peso_sinal(TipoSinal.DETALHE) == 1
    assert peso_sinal(TipoSinal.MATRICULA) == 2
    assert peso_sinal(TipoSinal.CONCLUIDO) == 3
    assert peso_sinal(TipoSinal.CONCLUIDO, 5) == pytest.approx(3 * 1.5)
    assert peso_sinal(TipoSinal.MATRICULA, 1) == pytest.approx(2 * 0.7)
    pesos = agrupar_pesos([Sinal("a", 1, TipoSinal.MATRICULA), Sinal("a", 1, TipoSinal.AVALIACAO, 4)])
    assert pesos == {1: pytest.approx(2 + 3 * 1.3)}


def _cursos_de_area(base, n, categoria, sub, habilidades):
    return [
        (base + i, f"{sub} curso {i}", categoria, sub, f"{habilidades} topico{i}", "4.5stars", "100") for i in range(n)
    ]


def test_historico_em_duas_areas_gera_lista_mista_e_proporcional(tmp_path):
    # Aluno com 60% do interesse em Matematica e 40% em Negocios: a lista tem
    # de refletir a mistura, nao so a area dominante.
    linhas = _cursos_de_area(0, 60, "Matemática", "Mat", "calculo algebra funcoes") + _cursos_de_area(
        100, 40, "Negócios", "Neg", "gestao estrategia vendas"
    )
    rec = recomendador(tmp_path, linhas)
    # ids sao posicionais: Matematica em 0..59, Negocios em 60..99 (pesos 9 vs 4 -> ~69/31)
    interesse = {i: 3.0 for i in range(0, 3)} | {i: 2.0 for i in range(60, 62)}
    resultado = rec.recomendar(interesse, limit=40)

    categorias = [i.curso.categoria for i in resultado.itens]
    assert set(categorias) == {"Matemática", "Negócios"}, "as duas areas aparecem"
    # as primeiras posicoes intercalam em vez de agrupar uma area inteira
    assert categorias[0] != categorias[1]
    negocio = sum(1 for c in categorias if c == "Negócios")
    assert 8 <= negocio <= 20, negocio  # ~31% de 40, com folga


def test_proporcionalidade_melhora_com_listas_maiores(tmp_path):
    linhas = _cursos_de_area(0, 80, "Matemática", "Mat", "calculo algebra funcoes") + _cursos_de_area(
        100, 80, "Negócios", "Neg", "gestao estrategia vendas"
    )
    rec = recomendador(tmp_path, linhas)
    interesse = {0: 3.0, 80: 1.0}  # 75 / 25 (id 80 = Negocios)
    categorias = [i.curso.categoria for i in rec.recomendar(interesse, limit=100).itens]
    negocio = sum(1 for c in categorias if c == "Negócios") / len(categorias)
    assert 0.15 <= negocio <= 0.35, negocio


def test_qualidade_desempata_dentro_da_area(tmp_path):
    # Dois cursos igualmente parecidos: o de melhor rating bayesiano vem primeiro.
    linhas = [
        (0, "Base", "Mat", "m", "calculo algebra", "4.5stars", "100"),
        (1, "Parecido fraco", "Mat", "m", "calculo algebra", "3.0stars", "5"),
        (2, "Parecido forte", "Mat", "m", "calculo algebra", "4.9stars", "20,000"),
    ]
    rec = recomendador(tmp_path, linhas)
    itens = rec.recomendar({0: 3.0}, limit=2, exclude={0}).itens  # o proprio curso de origem sai
    assert [i.curso.id for i in itens] == [2, 1]


def test_sequencia_de_cotas_segue_o_interesse():
    from app.domain.recommender import sequencia_de_cotas

    assert sequencia_de_cotas({"A": 0.6, "B": 0.4}, 3) == ["A", "B", "A"]
    assert sequencia_de_cotas({"A": 0.6, "B": 0.4}, 5) == ["A", "B", "A", "B", "A"]
    assert sequencia_de_cotas({"A": 1.0}, 3) == ["A", "A", "A"]
    assert sequencia_de_cotas({}, 3) == []


def test_categoria_muito_pequena_nao_recebe_cota(tmp_path):
    from app.domain.recommender import interesse_por_categoria

    cursos = load_courses(
        escrever_csv(
            tmp_path / "c.csv",
            _cursos_de_area(0, 5, "Matemática", "Mat", "calculo") + _cursos_de_area(10, 5, "Negócios", "Neg", "gestao"),
        )
    )
    por_id = {c.id: c for c in cursos}
    assert interesse_por_categoria({0: 39.0, 5: 1.0}, por_id) == {"Matemática": 1.0}  # 2,5%: ignora
    assert interesse_por_categoria({0: 5.0, 5: 5.0}, por_id) == {"Matemática": 0.5, "Negócios": 0.5}
    assert interesse_por_categoria({}, por_id) == {}
