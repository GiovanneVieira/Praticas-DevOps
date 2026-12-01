"""Retrieval-Augmented Generation — a parte da RECUPERACAO (o "R" de RAG).

Documentos institucionais (Markdown em `data/documentos/`) sao divididos em
trechos e indexados com TF-IDF (cosseno direto), depois de a consulta ser
expandida por radicais e por um lexico de termos de carreira.
Dado o perfil do aluno (areas de interesse, cursos com que interagiu) ou um
texto livre, o indice devolve os trechos mais parecidos e quais cursos do
catalogo cada trecho cita. O recomendador usa isso para subir os cursos citados
nos documentos relevantes. A GERACAO (orientacao em linguagem natural) e feita
por outro servico, com Spring AI.
"""

from __future__ import annotations

import math
import re
import unicodedata
from dataclasses import dataclass
from pathlib import Path

import numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.preprocessing import normalize

from app.domain.dataset import Course

ESTRATEGIA_RAG = "RAG"
TAMANHO_MINIMO_TRECHO = 60
# Titulos de uma palavra so ("Excel") casam com qualquer mencao em texto corrido.
MINIMO_PALAVRAS_TITULO = 2
SCORE_MINIMO = 0.05


def normalizar(texto: str) -> str:
    """Minusculas, sem acentos e com espacos unicos — para comparar titulos e trechos."""
    sem_acentos = unicodedata.normalize("NFKD", texto).encode("ascii", "ignore").decode()
    return " ".join(sem_acentos.lower().split())


@dataclass(frozen=True)
class Trecho:
    documento: str
    secao: str
    texto: str


@dataclass(frozen=True)
class PassagemRecuperada:
    trecho: Trecho
    score: float
    cursos: tuple[int, ...]


def dividir_documento(nome: str, markdown: str) -> list[Trecho]:
    """Um trecho por paragrafo, lembrando a secao (`##`) em que aparece."""
    trechos: list[Trecho] = []
    secao = ""
    for bloco in re.split(r"\n\s*\n", markdown):
        bloco = bloco.strip()
        if bloco.startswith("#"):
            secao = bloco.lstrip("#").strip()
            continue
        texto = " ".join(bloco.split())
        if len(texto) >= TAMANHO_MINIMO_TRECHO:
            trechos.append(Trecho(nome, secao, texto))
    return trechos


def carregar_documentos(pasta: Path | str) -> list[Trecho]:
    """Le todos os .md da pasta; o titulo `#` de cada arquivo e o nome do documento."""
    trechos: list[Trecho] = []
    for caminho in sorted(Path(pasta).glob("*.md")):
        markdown = caminho.read_text(encoding="utf-8")
        titulo = re.search(r"^#\s+(.+)$", markdown, re.MULTILINE)
        nome = titulo.group(1).strip() if titulo else caminho.stem
        trechos.extend(dividir_documento(nome, markdown))
    return trechos


def cursos_citados(texto: str, cursos: list[Course]) -> list[int]:
    """Ids dos cursos cujo titulo aparece literalmente no texto, na ordem em que aparecem."""
    alvo = normalizar(texto)
    posicoes: list[tuple[int, int]] = []  # (posicao no texto, id do curso)
    for curso in cursos:
        titulo = normalizar(curso.titulo)
        if len(titulo.split()) >= MINIMO_PALAVRAS_TITULO and titulo in alvo:
            posicoes.append((alvo.index(titulo), curso.id))
    return [curso_id for _, curso_id in sorted(posicoes)]


# Palavras que nao dizem area: aparecem em quase toda consulta e em todo texto.
STOPWORDS = frozenset(
    "a ao aos aquela aquele aquilo as ate com como da das de dela dele delas deles depois do dos e ela elas ele eles "
    "em entre era essa esse essa essas este esses eu ja lhe mais mas me mesma mesmo meu minha minhas meus na nas nao "
    "no nos nos o os ou para por qual quando quero quanta que quem se seria seu sua suas sao so sobre sua suas tal "
    "tambem tem tudo tu um uma umas uns voce voces want work working with and the for of to in i my want become "
    "trabalhar trabalhar querendo querendo seria gostaria pretendo pretendo area carreira futuro emprego profissao "
    "profissional profissionalmente".split()
)

# Lexico de termos de carreira: o aluno escreve em portugues ("desenvolvedor",
# "cientista de dados") e o catalogo e as trilhas falam, em grande parte, em
# ingles. Cada chave normalizada acrescenta os termos relacionados a consulta.
LEXICO: dict[str, tuple[str, ...]] = {
    "desenvolv": (
        "developer",
        "software",
        "development",
        "engineering",
        "programming",
        "programador",
        "devops",
        "cloud",
    ),
    "programador": ("programming", "developer", "software"),
    "programacao": ("programming", "developer", "software"),
    "engenhar": ("engineering", "engineer", "software"),
    "software": ("developer", "development", "engineering", "programming"),
    "devops": (
        "cloud",
        "kubernetes",
        "ci cd",
        "aws",
        "azure",
        "infrastructure",
        "sre",
        "software",
        "developer",
        "development",
        "engineering",
        "programming",
    ),
    "nuvem": ("cloud", "aws", "azure", "google cloud"),
    "cloud": ("aws", "azure", "google cloud", "devops", "kubernetes"),
    "dados": ("data", "analytics", "data science", "sql", "excel", "statistics"),
    "cientista": ("data science", "scientist", "data", "analytics"),
    "analista": ("analyst", "analytics", "analysis"),
    "dado": ("data", "analytics"),
    "seguranca": ("security", "cybersecurity", "infosec", "network"),
    "cyber": ("security", "cybersecurity", "infosec", "network"),
    "rede": ("network", "networking", "security"),
    "lider": ("leadership", "leader", "management", "manager", "gestao"),
    "gestao": ("management", "manager", "leadership"),
    "gestor": ("management", "manager", "leadership"),
    "gestora": ("management", "manager", "leadership"),
    "equipe": ("team", "leadership", "management"),
    "time": ("team", "agile", "scrum"),
    "projeto": ("project", "project management", "pmo"),
    "projetos": ("project", "project management", "pmo"),
    "agil": ("agile", "scrum", "kanban"),
    "scrum": ("agile", "scrum master", "kanban", "product owner"),
    "produto": ("product", "product owner", "agile"),
    "marketing": ("marketing", "digital marketing", "seo", "social media"),
    "digit": ("digital", "marketing", "ecommerce"),
    "financ": ("finance", "financial", "accounting", "investment"),
    "financa": ("finance", "financial", "accounting"),
    "contab": ("accounting", "finance"),
    "idioma": ("language", "spanish", "english", "mandarin", "chinese"),
    "ingles": ("english", "language"),
    "espanhol": ("spanish", "language"),
    "mandarim": ("mandarin", "chinese", "language"),
    "chine": ("chinese", "mandarin", "language"),
    "comunicacao": ("communication", "presentation", "writing"),
    "negociacao": ("negotiation", "communication"),
    "rh": ("human resources", "hr", "people"),
    "pessoa": ("people", "human resources", "leadership"),
    "supr": ("supply chain", "logistics"),
    "blockchain": ("blockchain", "fintech", "crypto"),
    "fintech": ("fintech", "finance", "blockchain"),
    "ia": ("artificial intelligence", "machine learning", "ai"),
    "machine": ("machine learning", "ai", "artificial intelligence"),
    "inteligencia": ("artificial intelligence", "ai", "machine learning"),
    "startup": ("entrepreneurship", "business", "innovation"),
    "empreend": ("entrepreneurship", "business", "innovation"),
}


def tokens(texto: str) -> list[str]:
    """Palavras normalizadas sem stopwords; radicais de 4 letras juntam flexoes (desenvolvedor/desenvolvimento)."""
    saida: list[str] = []
    for palavra in normalizar(texto).split():
        if len(palavra) < 3 or palavra in STOPWORDS:
            continue
        saida.append(palavra)
    return saida


def termos_expandidos(texto: str) -> set[str]:
    """Conjunto de radicais da consulta expandida (para comparar consultas e cursos)."""
    return {t[:5] for t in tokens(expandir_consulta(texto)) if len(t) >= 4}


def expandir_consulta(texto: str) -> str:
    """Consulta expandida: termos do aluno + termos do lexico que casam por radical."""
    palavras = tokens(texto)
    extras: list[str] = []
    for chave, termos in LEXICO.items():
        raiz = chave[:5]
        if any(len(p) >= 4 and p.startswith(raiz) for p in palavras):
            extras.extend(termos)
    return " ".join(palavras + extras)


class IndiceRag:
    """Indice TF-IDF dos trechos (cosseno direto, sem reducao) com os cursos que cada trecho cita.

    O corpus e pequeno (algumas dezenas de trechos), entao nao ha reducao por
    SVD: ela misturava os assuntos. A consulta passa por `expandir_consulta`
    (radicais + lexico de carreiras) antes do cosseno.
    """

    def __init__(self, trechos: list[Trecho], cursos: list[Course], n_componentes: int = 64) -> None:
        self.trechos = trechos
        self.citados_por_trecho = [cursos_citados(t.texto, cursos) for t in trechos]
        self._titulos = {c.id: c.titulo for c in cursos}
        self._vectorizer: TfidfVectorizer | None = None
        self.vetores = np.zeros((len(trechos), 0))
        self.n_componentes = 0
        if not trechos:
            return
        try:
            vectorizer = TfidfVectorizer(analyzer=preprocessar, sublinear_tf=True)
            matriz = vectorizer.fit_transform([t.texto for t in trechos])
        except ValueError:  # vocabulario vazio
            return
        self.vetores = normalize(matriz)
        self._vectorizer = vectorizer
        self.n_componentes = matriz.shape[1]

    @property
    def pronto(self) -> bool:
        return self._vectorizer is not None and self.vetores.size > 0

    def titulo_do(self, curso_id: int) -> str | None:
        return self._titulos.get(curso_id)

    def cursos_do(self, indice: int) -> list[int]:
        return list(self.citados_por_trecho[indice])

    @property
    def n_cursos_citados(self) -> int:
        return len({c for citados in self.citados_por_trecho for c in citados})

    def buscar(self, consulta: str, k: int = 4) -> list[PassagemRecuperada]:
        """Top-k trechos por similaridade de cosseno com a consulta (acima de SCORE_MINIMO)."""
        consulta = consulta.strip()
        if not consulta or not self.pronto or k <= 0:
            return []
        consulta_vetor = normalize(self._vectorizer.transform([consulta]))
        pontuacao = self.vetores @ consulta_vetor.T
        ordem = sorted(range(len(self.trechos)), key=lambda i: (-float(pontuacao[i, 0]), i))
        achados = []
        for i in ordem[:k]:
            score = float(pontuacao[i, 0])
            if not math.isfinite(score) or score < SCORE_MINIMO:
                break
            achados.append(PassagemRecuperada(self.trechos[i], score, tuple(self.citados_por_trecho[i])))
        return achados


def preprocessar(texto: str) -> list[str]:
    """Analise do TfidfVectorizer: tokens sem stopwords e com radicais (junta flexoes)."""
    return [p[: max(5, min(len(p), 7))] for p in tokens(texto)]
