"""Fabrica da aplicacao FastAPI."""

from __future__ import annotations

import asyncio
import logging
import os
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI

from app.api import routes_internal, routes_recommendations, routes_training
from app.domain.dataset import Course, load_courses
from app.domain.rag import carregar_documentos
from app.domain.training import Treinado, treinar
from app.infra import consul
from app.infra.db import Database, criar_engine_url
from app.infra.jobs import GerenciadorTreinamentos
from app.infra.model_store import EstadoModelo, carregar_modelo, salvar_modelo
from app.infra.rabbit import RabbitService
from app.settings import Settings

logger = logging.getLogger(__name__)

NOME_MODELO = "model.joblib"
NOME_BANCO = "course_ml.db"
URL_BANCO = os.environ.get("ML_DATABASE_URL", "")  # ex.: postgresql+psycopg://... (opcional)


def diretorio_gravavel(caminho: Path) -> Path | None:
    """Cria (se possivel) o diretorio de dados; None quando nao da para escrever."""
    try:
        caminho.mkdir(parents=True, exist_ok=True)
        if not os.access(caminho, os.W_OK):
            raise PermissionError(f"{caminho} sem permissao de escrita")
    except OSError as erro:
        logger.warning("ML_DATA_DIR (%s) nao e gravavel (%s): modelo e sinais ficam so em memoria", caminho, erro)
        return None
    return caminho


def carregar_baseline(
    settings: Settings, cursos: list[Course], documentos: list, caminho_modelo: Path | None
) -> Treinado:
    """Carrega o artifacto existente ou treina a baseline de forma sincrona."""
    if caminho_modelo is not None:
        treinado = carregar_modelo(caminho_modelo)
        if treinado is not None:
            if [c.id for c in treinado.cursos] != [c.id for c in cursos]:
                logger.warning("Artifacto com catalogo diferente do CSV atual; retreinando baseline")
            else:
                logger.info("Artifacto carregado de %s (baseline=%s)", caminho_modelo, treinado.baseline)
                return treinado
    logger.info("Treinando baseline com %d cursos (%d componentes)...", len(cursos), settings.ml_svd_components)
    treinado = treinar(cursos, n_componentes=settings.ml_svd_components, baseline=True, documentos=documentos)
    if caminho_modelo is not None:
        salvar_modelo(treinado, caminho_modelo)
    return treinado


def create_app(settings: Settings | None = None) -> FastAPI:
    settings = settings or Settings()
    if not logging.getLogger().handlers:
        logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    if not settings.ml_internal_key:
        logger.warning("ML_INTERNAL_KEY nao definida: /internal/* e /trainings* responderao 401")

    data_dir = diretorio_gravavel(settings.ml_data_dir)
    caminho_modelo = data_dir / NOME_MODELO if data_dir is not None else None
    cursos = load_courses(settings.ml_dataset_path, settings.ml_id_policy)
    documentos = carregar_documentos(settings.ml_documents_dir)
    if not documentos:
        logger.warning("RAG desativado: nenhum documento em %s", settings.ml_documents_dir)
    estado = EstadoModelo(carregar_baseline(settings, cursos, documentos, caminho_modelo))
    if URL_BANCO:
        db = Database(":memory:", engine=criar_engine_url(URL_BANCO))
    else:
        db = Database(data_dir / NOME_BANCO if data_dir is not None else ":memory:")

    def _treinar_com_sinais() -> Treinado:
        sinais = db.listar_sinais()
        logger.info("Treinando com %d cursos e %d sinais", len(cursos), len(sinais))
        return treinar(cursos, sinais, n_componentes=settings.ml_svd_components, documentos=documentos)

    rabbit = RabbitService(settings.rabbitmq_url, db=db, backoff_max=settings.rabbitmq_consume_backoff_max)
    jobs = GerenciadorTreinamentos(
        db=db,
        estado=estado,
        caminho_modelo=caminho_modelo,
        treinar_fn=_treinar_com_sinais,
        ao_mudar_status=rabbit.ao_mudar_status,
        workers=settings.ml_training_workers,
    )
    rabbit.jobs = jobs
    config_consul = consul.settings_de_ambiente()
    registro_consul = consul.RegistroConsul(config_consul) if config_consul is not None else None

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        await rabbit.iniciar()
        if registro_consul is not None:
            await registro_consul.registrar()
            registro_consul.iniciar_em_segundo_plano(asyncio.get_running_loop())
        try:
            yield
        finally:
            jobs.fechar()
            await rabbit.parar()
            if registro_consul is not None:
                await registro_consul.remover()

    app = FastAPI(
        title="course-ml — recomendação de cursos",
        description=(
            "Serviço de Machine Learning da plataforma LevelUp (Desafio 2): recomenda cursos do catálogo e treina "
            "o modelo em segundo plano. Faz parte do limite de implantação **IA**, isolado do core (Spring Boot)."
            "\n\n- `GET /recommendations/{aluno_id}` é a chamada síncrona feita pelo core (com timeout de 800 ms e "
            "fallback por rating no core).\n- `/internal/*` e `/trainings*` exigem o header `X-Internal-Key`.\n"
            "- Sinais de interesse e solicitações de treino chegam pelo RabbitMQ (filas `curso.sinais` e "
            "`ml.treinamento`); o progresso sai em `ml.treinamento.status`.\n"
            "- **RAG** (RF03): documentos institucionais em `data/documentos/` são indexados (TF-IDF + SVD) e os "
            "cursos citados nos trechos relevantes para o aluno vêm primeiro (`estrategia = RAG`, "
            "`origem = documento`)."
        ),
        version="0.1.0",
        lifespan=lifespan,
    )
    app.state.settings = settings
    app.state.db = db
    app.state.estado = estado
    app.state.jobs = jobs
    app.state.rabbit = rabbit
    app.state.consul = registro_consul
    app.include_router(routes_recommendations.router)
    app.include_router(routes_internal.router)
    app.include_router(routes_training.router)
    return app


app = create_app()
