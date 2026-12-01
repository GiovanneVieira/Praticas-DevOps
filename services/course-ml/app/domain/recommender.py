"""Estrategias de recomendacao: cold start por rating bayesiano e conteudo (TF-IDF + SVD)."""

from __future__ import annotations

import math
from collections.abc import Iterable, Mapping
from dataclasses import dataclass

import numpy as np
from sklearn.decomposition import TruncatedSVD
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.preprocessing import normalize

from app.domain.dataset import Course, chave_titulo
from app.domain.rag import (
    ESTRATEGIA_RAG,
    IndiceRag,
    PassagemRecuperada,
    Trecho,
    expandir_consulta,
    termos_expandidos,
    tokens,
)

ESTRATEGIA_RATING = "RATING"
ESTRATEGIA_CONTEUDO = "CONTEUDO"
ESTRATEGIA_MISTO = "MISTO"

MOTIVO_RATING = "Bem avaliado por quem cursou"
MOTIVO_SEM_AVALIACAO = "Opção do catálogo ainda sem avaliações"
MOTIVO_CONTEUDO = "Parecido com cursos que você cursou"
ORIGEM_DOCUMENTO = "documento"
ORIGEM_CONTEUDO = "conteudo"
ORIGEM_RATING = "rating"
# Cosseno minimo do melhor trecho para que os cursos citados venham primeiro.
# Calibrado no catalogo real: consultas de area ficam em 0,33-0,60; casamentos
# por um termo generico, abaixo de 0,27.
SCORE_MINIMO_CITACAO = 0.30
# So um interesse explicito reordena a recomendacao (ver _recuperacao_forte).
# Quantos trechos de documentos sao recuperados por pedido.
TRECHOS_POR_CONSULTA = 4

# Ranking com historico: a ordenacao mistura
# similaridade de conteudo com a qualidade (rating bayesiano) — um curso
# parecido mas mal avaliado nao fica a frente de um parecido e bem avaliado.
PESO_CONTEUDO = 0.7
PESO_RATING = 0.3
# Categorias com menos de 5% do interesse do aluno nao recebem cota propria.
# Sem isso, a lista fica toda de uma unica categoria: os vizinhos mais proximos
# do perfil medio pertencem a area dominante do historico.
COTA_MINIMA = 0.05
SEM_CATEGORIA = "Sem categoria"

# Priori da media bayesiano: nota neutra da escala (1-5) com peso equivalente
# a ln(1 + ~22 mil visualizacoes). Com priori = media do catalogo (~4.6) a
# contracao e fraca e um 4.9 com poucas visualizacoes ainda vence um 4.7 com milhares.
PRIOR_RATING = 3.0
PRIOR_WEIGHT = 10.0


def peso_bayesiano(visualizacoes: int | None) -> float:
    return math.log1p(max(visualizacoes or 0, 0))


def score_bayesiano(rating: float | None, visualizacoes: int | None) -> float:
    """Media bayesiana do rating ponderada por ln(1 + visualizacoes)."""
    if rating is None:
        return PRIOR_RATING
    peso = peso_bayesiano(visualizacoes)
    return (peso * rating + PRIOR_WEIGHT * PRIOR_RATING) / (peso + PRIOR_WEIGHT)


@dataclass(frozen=True)
class ItemRecomendado:
    curso: Course
    score: float
    motivo: str
    # Criterio de ordenacao: no conteudo, mistura similaridade e rating; nos
    # demais rankings coincide com `score`.
    ordem: float | None = None
    # De onde veio a recomendacao: "documento" (RAG), "conteudo" ou "rating".
    origem: str = ""

    def __post_init__(self) -> None:
        if self.ordem is None:
            object.__setattr__(self, "ordem", self.score)
        if not self.origem:
            object.__setattr__(self, "origem", ORIGEM_RATING)


@dataclass(frozen=True)
class Recomendacao:
    estrategia: str
    itens: list[ItemRecomendado]


def categoria_do(curso: Course) -> str:
    return curso.categoria.strip() or SEM_CATEGORIA


def interesse_por_categoria(pesos: Mapping[int, float], por_id: Mapping[int, Course]) -> dict[str, float]:
    """Parcela do interesse do aluno por categoria (soma dos pesos, normalizada).

    Categorias abaixo de COTA_MINIMA sao descartadas e o restante renormalizado.
    """
    brutos: dict[str, float] = {}
    for id_curso, peso in pesos.items():
        curso = por_id.get(id_curso)
        if curso is not None:
            brutos[categoria_do(curso)] = brutos.get(categoria_do(curso), 0.0) + float(peso)
    total = sum(brutos.values())
    if total <= 0:
        return {}
    interesses = {c: p / total for c, p in brutos.items()}
    filtrado = {c: p for c, p in interesses.items() if p >= COTA_MINIMA}
    soma = sum(filtrado.values()) or 1.0
    return {c: p / soma for c, p in filtrado.items()}


def sequencia_de_cotas(interesse: Mapping[str, float], limite: int) -> list[str]:
    """Sequencia de categorias proporcional ao interesse (reparticao por maior resto).

    A cada vaga escolhe a categoria que mais "merece" o proximo item:
    parcela * (vagas ja distribuidas + 1) - itens ja recebidos. Com 60/40 e 3
    vagas saida A, B, A; com 100 vagas a proporcao se mantem.
    """
    if not interesse or limite <= 0:
        return []
    saida: list[str] = []
    recebidos: dict[str, int] = {c: 0 for c in interesse}
    for distribuidas in range(limite):
        escolhida = max(interesse, key=lambda c: (interesse[c] * (distribuidas + 1) - recebidos[c], c))
        saida.append(escolhida)
        recebidos[escolhida] += 1
    return saida


def diversificar(itens: list[ItemRecomendado], interesse: Mapping[str, float], limite: int) -> list[ItemRecomendado]:
    """Reordena a lista intercalando categorias conforme o interesse do aluno.

    Os primeiros `limite` lugares seguem a sequencia de cotas (dentro de cada
    categoria preserva a ordem por score); o que sobra entra depois, na ordem
    original — inclusive categorias fora do interesse.
    """
    if len(interesse) <= 1:
        return itens
    filas: dict[str, list[ItemRecomendado]] = {}
    for item in itens:
        filas.setdefault(categoria_do(item.curso), []).append(item)
    saida: list[ItemRecomendado] = []
    usados: set[int] = set()
    for categoria in sequencia_de_cotas(interesse, limite):
        fila = filas.get(categoria)
        if fila:
            item = fila.pop(0)
            saida.append(item)
            usados.add(item.curso.id)
    saida.extend(item for item in itens if item.curso.id not in usados)
    return saida


def _chave_ordenacao_rating(curso: Course) -> tuple[float, float, int]:
    # Ordem deterministica: score, depois visualizacoes, depois id.
    return (-score_bayesiano(curso.rating, curso.visualizacoes), -(curso.visualizacoes or 0), curso.id)


def _sem_duplicatas(itens: Iterable[ItemRecomendado]) -> list[ItemRecomendado]:
    vistos: set[str] = set()
    saida: list[ItemRecomendado] = []
    for item in itens:
        chave = chave_titulo(item.curso.titulo)
        if not chave or chave in vistos:
            continue
        vistos.add(chave)
        saida.append(item)
    return saida


class ModeloConteudo:
    """TF-IDF de Category + Sub-Category + Skills reduzido por TruncatedSVD."""

    def __init__(self, ids: list[int], vetores: np.ndarray, var_explicada: float, n_recursos: int) -> None:
        self.ids = ids
        self._posicao = {id_curso: i for i, id_curso in enumerate(ids)}
        # Cada linha ja normalizada => similaridade por cosseno com o perfil.
        self.vetores = vetores
        self.var_explicada = var_explicada
        self.n_recursos = n_recursos

    @property
    def n_componentes(self) -> int:
        return int(self.vetores.shape[1])

    def vetor_do_usuario(self, pesos: Mapping[int, float]) -> np.ndarray | None:
        """Media ponderada dos vetores dos cursos com que o aluno interagiu."""
        linhas = [(self._posicao[id_curso], peso) for id_curso, peso in pesos.items() if id_curso in self._posicao]
        if not linhas:
            return None
        indices = [i for i, _ in linhas]
        pesos_arr = np.array([p for _, p in linhas], dtype=float)
        perfil = self.vetores[indices].T @ pesos_arr / pesos_arr.sum()
        return perfil

    def similares(self, perfil: np.ndarray) -> np.ndarray:
        """Cosseno entre o perfil e cada item (0 para itens sem texto ou perfil nulo)."""
        norma = float(np.linalg.norm(perfil))
        if norma == 0.0 or not math.isfinite(norma):
            return np.zeros(len(self.ids))
        return self.vetores @ (perfil / norma)


def ajustar_modelo_conteudo(
    cursos: list[Course], n_componentes: int = 100, random_state: int = 42
) -> ModeloConteudo | None:
    """Ajusta TF-IDF + SVD. Devolve None quando o catalogo nao permite reduzir."""
    if not cursos:
        return None
    textos = [curso.texto_conteudo for curso in cursos]
    vectorizer = TfidfVectorizer(lowercase=True)
    try:
        matriz = vectorizer.fit_transform(textos)
    except ValueError:  # vocabulario vazio (catalogo sem texto)
        return None
    n_recursos = matriz.shape[1]
    k = min(n_componentes, n_recursos - 1, len(cursos) - 1)
    if k < 1:
        return None
    svd = TruncatedSVD(n_components=k, random_state=random_state)
    vetores = normalize(svd.fit_transform(matriz))
    return ModeloConteudo(
        [curso.id for curso in cursos], vetores, float(svd.explained_variance_ratio_.sum()), n_recursos
    )


class Recomendador:
    def __init__(
        self,
        cursos: list[Course],
        modelo_conteudo: ModeloConteudo | None = None,
        documentos: Iterable[Trecho] = (),
    ) -> None:
        self.cursos = cursos
        self.por_id = {curso.id: curso for curso in cursos}
        self.modelo_conteudo = modelo_conteudo
        # RAG: indice dos documentos institucionais (vazio = sem RAG, comportamento antigo)
        self.indice_rag = IndiceRag(list(documentos), cursos)
        self._por_rating = _sem_duplicatas(
            ItemRecomendado(
                curso,
                score_bayesiano(curso.rating, curso.visualizacoes),
                _motivo_rating(curso),
                origem=ORIGEM_RATING,
            )
            for curso in sorted(cursos, key=_chave_ordenacao_rating)
        )

    def rank_por_rating(self, exclude: Iterable[int] = (), limit: int | None = None) -> list[ItemRecomendado]:
        """Cold start: ranking global por rating bayesiano."""
        excluidos = set(exclude)
        itens = [item for item in self._por_rating if item.curso.id not in excluidos]
        return itens[:limit] if limit is not None else itens

    def rank_por_conteudo(self, pesos: Mapping[int, float], exclude: Iterable[int] = ()) -> list[ItemRecomendado]:
        """Aluno com historico: similaridade por cosseno entre os perfis de interesse e os itens.

        Um perfil por area de interesse (media ponderada dos vetores dos cursos
        com que o aluno interagiu naquela categoria), e cada item pontuado pelo
        perfil a que mais se parece. Medir contra um UNICO perfil medio fazia
        os cursos da area minoritaria do historico ficarem com similaridade
        baixa ou negativa e sumirem da lista — so aparecia a area dominante.
        """
        if self.modelo_conteudo is None:
            return []
        perfis: list[np.ndarray] = []
        for grupo in self._grupos_por_categoria(pesos).values():
            perfil = self.modelo_conteudo.vetor_do_usuario(grupo)
            if perfil is not None:
                perfis.append(perfil)
        if not perfis:
            return []
        parecido = np.max(np.vstack([self.modelo_conteudo.similares(perfil) for perfil in perfis]), axis=0)
        excluidos = set(exclude)
        itens = []
        for i, id_curso in enumerate(self.modelo_conteudo.ids):
            score = float(parecido[i])
            if id_curso in excluidos or not math.isfinite(score) or score <= 0.0:
                continue
            curso = self.por_id[id_curso]
            qualidade = score_bayesiano(curso.rating, curso.visualizacoes) / 5.0
            itens.append(
                ItemRecomendado(
                    curso,
                    score,
                    MOTIVO_CONTEUDO,
                    PESO_CONTEUDO * score + PESO_RATING * qualidade,
                    origem=ORIGEM_CONTEUDO,
                )
            )
        itens.sort(key=lambda item: (-item.ordem, item.curso.id))
        return _sem_duplicatas(itens)

    def _grupos_por_categoria(self, pesos: Mapping[int, float]) -> dict[str, dict[int, float]]:
        grupos: dict[str, dict[int, float]] = {}
        for id_curso, peso in pesos.items():
            curso = self.por_id.get(id_curso)
            if curso is not None:
                grupos.setdefault(categoria_do(curso), {})[id_curso] = float(peso)
        return grupos

    def consulta_do_aluno(self, pesos: Mapping[int, float] | None, interesse: str | None = None) -> str:
        """Texto que representa o aluno para a busca nos documentos.

        Um interesse livre (digitado pelo aluno) tem precedencia; sem ele, o
        perfil e a descricao dos cursos com que o aluno interagiu, repetida
        conforme o peso de cada sinal.
        """
        if interesse and interesse.strip():
            return expandir_consulta(interesse)
        partes: list[str] = []
        for id_curso, peso in sorted((pesos or {}).items(), key=lambda item: -item[1]):
            curso = self.por_id.get(id_curso)
            if curso is not None:
                partes.extend([curso.texto_conteudo] * max(1, min(5, round(float(peso)))))
        return " ".join(partes)

    def recuperar_documentos(
        self, pesos: Mapping[int, float] | None, interesse: str | None = None, k: int = TRECHOS_POR_CONSULTA
    ) -> list[PassagemRecuperada]:
        """RAG (recuperacao): trechos dos documentos institucionais mais ligados ao aluno."""
        return self.indice_rag.buscar(self.consulta_do_aluno(pesos, interesse), k)

    def pesos_do_interesse(self, interesse: str | None) -> dict[int, float]:
        """Sinais sinteticos a partir de um texto livre: os cursos do catalogo cujo
        texto (area, subarea, habilidades) mais casam com o interesse expandido.
        Permitem que o ranking por conteudo responda a "quero ser desenvolvedor"
        mesmo para quem ainda nao tem historico."""
        termos = set(tokens(expandir_consulta(interesse or "")))
        if not termos:
            return {}
        pontuados: list[tuple[int, int]] = []
        for curso in self.cursos:
            palavras = set(tokens(curso.texto_conteudo)) | set(tokens(curso.titulo))
            casamentos = sum(1 for t in termos if any(len(p) >= 5 and p.startswith(t[:5]) for p in palavras))
            if casamentos:
                pontuados.append((casamentos, curso.id))
        pontuados.sort(reverse=True)
        # os 5 mais aderentes viram sinais decrescentes (5, 4, 3, 2, 1)
        return {curso_id: float(5 - i) for i, (_, curso_id) in enumerate(pontuados[:5])}

    def recomendar(
        self,
        pesos: Mapping[int, float] | None,
        limit: int = 3,
        exclude: Iterable[int] = (),
        interesse: str | None = None,
    ) -> Recomendacao:
        exclude = set(exclude)
        # Sinais de cursos fora do catalogo nao formam historico.
        pesos = {id_curso: peso for id_curso, peso in (pesos or {}).items() if id_curso in self.por_id}
        # Interesse livre vira sinal: o ranking por conteudo passa a responde-lo.
        if interesse and interesse.strip():
            pesos = {**self.pesos_do_interesse(interesse), **pesos}
        conteudo = self.rank_por_conteudo(pesos, exclude)
        if pesos:
            # Lista proporcional ao interesse por categoria em vez de "tudo da
            # area dominante": quem cursou matematica e negocios ve uma mistura.
            conteudo = diversificar(conteudo, interesse_por_categoria(pesos, self.por_id), limit)
        if len(conteudo) >= limit:
            base = Recomendacao(ESTRATEGIA_CONTEUDO, conteudo[:limit])
        elif not pesos:
            base = Recomendacao(ESTRATEGIA_RATING, self.rank_por_rating(exclude, limit))
        else:
            # Aluno com historico, mas menos que `limit` itens pela estrategia de
            # conteudo: completa com o cold start.
            ja_incluidos = {item.curso.id for item in conteudo}
            completar = [item for item in self.rank_por_rating(exclude) if item.curso.id not in ja_incluidos]
            base = Recomendacao(ESTRATEGIA_MISTO, (conteudo + completar)[:limit])

        # RAG: cursos citados nos documentos institucionais relevantes para o
        # aluno vem primeiro; o restante da lista e o da estrategia de base.
        citados = self._cursos_dos_documentos(pesos, exclude, interesse, limit)
        if not citados:
            return base
        ids_citados = {item.curso.id for item in citados}
        restante = [item for item in base.itens if item.curso.id not in ids_citados]
        return Recomendacao(ESTRATEGIA_RAG, (citados + restante)[:limit])

    @staticmethod
    def _recuperacao_forte(passagens: list[PassagemRecuperada], interesse: str | None) -> bool:
        """Diz se a recuperacao e forte o bastante para reordenar a recomendacao."""
        if not passagens:
            return False
        # So um interesse explicito reordena: a consulta por perfil junta texto de
        # varios cursos e casa com trechos por palavras genericas ("analysis",
        # "management"), o que torna a trilha "topo" arbitraria. Sem interesse, o
        # perfil e atendido pela estrategia de conteudo e os trechos servem so
        # de contexto para a orientacao.
        if not (interesse and interesse.strip()):
            return False
        return passagens[0].score >= SCORE_MINIMO_CITACAO

    @staticmethod
    def _aderente(curso: Course, termos: set[str]) -> bool:
        """O curso e a consulta compartilham um radical, depois de ambos expandidos
        pelo lexico. Um trecho pode citar cursos de areas varias (a trilha de
        Financias cita um curso de dados com Python); so os relacionados a
        consulta do aluno entram como "citados no documento"."""
        if not termos:
            return True
        return bool(termos_expandidos(curso.texto_conteudo) & termos)

    def _cursos_dos_documentos(
        self,
        pesos: Mapping[int, float] | None,
        exclude: set[int],
        interesse: str | None,
        limit: int,
    ) -> list[ItemRecomendado]:
        """Cursos citados nos trechos recuperados do documento mais aderente.

        Regras: (0) so com interesse explicito do aluno; (1) o documento melhor
        colocado na recuperacao decide a trilha —
        evita que um trecho de outra trilha, bem colocado por um termo generico,
        empreste seus cursos; (2) dele entram as citacoes em ordem do documento
        (a sequencia institucional: fundamentos antes de avancados); (3) sem
        titulos repetidos; (4) os cursos que o aluno ja tem ficam fora; (5) se
        nada sobrar, caem os demais trechos recuperados.
        """
        passagens = self.recuperar_documentos(pesos, interesse)
        if not self._recuperacao_forte(passagens, interesse):
            # recuperacao fraca (um termo generico, p.ex. "idiomas" casando com a
            # politica): os trechos servem de contexto, mas nao reordenam cursos
            return []
        achados: list[ItemRecomendado] = []
        vistos: set[int] = set(exclude)
        titulos: set[str] = set()
        documento_topo = passagens[0].trecho.documento
        termos = termos_expandidos(self.consulta_do_aluno(pesos, interesse))
        # Todas as citacoes do documento topo entram, em ordem do documento (a
        # recuperacao decide QUAL documento; o documento inteiro contribui).
        do_topo = [
            PassagemRecuperada(trecho, 0.0, tuple(self.indice_rag.citados_por_trecho[i]))
            for i, trecho in enumerate(self.indice_rag.trechos)
            if trecho.documento == documento_topo
        ]
        outros = [p for p in passagens if p.trecho.documento != documento_topo]
        for passagem in (do_topo, outros):
            for trecho_passagem in passagem:
                secao = trecho_passagem.trecho.secao or "conteudo"
                motivo = f"Citado no documento «{trecho_passagem.trecho.documento}» ({secao.lower()})"
                for curso_id in trecho_passagem.cursos:
                    curso = self.por_id.get(curso_id)
                    if curso is None or curso_id in vistos or not self._aderente(curso, termos):
                        continue
                    titulo = chave_titulo(curso.titulo)
                    if not titulo or titulo in titulos:
                        continue
                    vistos.add(curso_id)
                    titulos.add(titulo)
                    achados.append(ItemRecomendado(curso, trecho_passagem.score, motivo, origem=ORIGEM_DOCUMENTO))
                    if len(achados) >= limit:
                        return achados
            if achados:
                break  # o documento topo ja contribuiu: os demais nao emprestam cursos
        return achados
        return achados


def _motivo_rating(curso: Course) -> str:
    return MOTIVO_RATING if curso.rating is not None else MOTIVO_SEM_AVALIACAO
