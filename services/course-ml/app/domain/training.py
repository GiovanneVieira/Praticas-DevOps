"""Treinamento do modelo: reajusta TF-IDF/SVD e as tabelas de cold start."""

from __future__ import annotations

from collections.abc import Iterable

from app.domain.dataset import Course
from app.domain.rag import Trecho
from app.domain.recommender import Recomendador, ajustar_modelo_conteudo
from app.domain.signals import Sinal, agora_iso

# Versao do formato do artifacto. Mudou quando o recomendador passou a carregar o
# indice de RAG (2), quando o indice trocou de SVD para TF-IDF direto (3) e quando
# passou a haver lexico e regras de citacao (4): um
# model.joblib anterior seria recarregado com o comportamento antigo.
FORMATO_DO_ARTEFATO = 4


class Treinado:
    """Modelo em memoria + metricas. E o que fica persistido no artifacto joblib."""

    def __init__(
        self, recomendador: Recomendador, metricas: dict[str, float | int | None], treinado_em: str, baseline: bool
    ) -> None:
        self.formato = FORMATO_DO_ARTEFATO
        self.recomendador = recomendador
        self.metricas = metricas
        self.treinado_em = treinado_em
        self.baseline = baseline

    @property
    def cursos(self) -> list[Course]:
        return self.recomendador.cursos

    def detalhe(self) -> str:
        var_explicada = self.metricas["var_explicada"]
        var_texto = "n/a" if var_explicada is None else f"{var_explicada:.3f}"
        return (
            f"var_explicada={var_texto}; "
            f"n_componentes={self.metricas['n_componentes']}; "
            f"n_itens={self.metricas['n_itens']}; n_sinais={self.metricas['n_sinais']}; "
            f"n_trechos={self.metricas.get('n_trechos', 0)}"
        )


def treinar(
    cursos: list[Course],
    sinais: Iterable[Sinal] = (),
    n_componentes: int = 100,
    baseline: bool = False,
    documentos: Iterable[Trecho] = (),
) -> Treinado:
    """Funcao pura: recebe o catalogo, os sinais e os documentos, devolve o modelo treinado."""
    sinais = list(sinais)
    documentos = list(documentos)
    modelo = ajustar_modelo_conteudo(cursos, n_componentes=n_componentes)
    recomendador = Recomendador(cursos, modelo, documentos)
    metricas: dict[str, float | int | None] = {
        "var_explicada": modelo.var_explicada if modelo else None,
        "n_componentes": modelo.n_componentes if modelo else 0,
        "n_recursos": modelo.n_recursos if modelo else 0,
        "n_itens": len(cursos),
        "n_sinais": len(sinais),
        "n_sinais_usados": sum(1 for s in sinais if s.curso_id in recomendador.por_id),
        "n_alunos": len({s.aluno_id for s in sinais}),
        "n_trechos": len(documentos),
        "n_cursos_citados": recomendador.indice_rag.n_cursos_citados,
        "baseline": baseline,
    }
    return Treinado(recomendador, metricas, agora_iso(), baseline)
