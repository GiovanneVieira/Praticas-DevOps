"""Configuracao por variaveis de ambiente (prefixo ML_ / RABBITMQ_)."""

from __future__ import annotations

from pathlib import Path

from pydantic import field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

from app.domain.dataset import ID_POLICIES, ID_POSICAO

RAIZ = Path(__file__).resolve().parents[1]  # services/course-ml
DATASET_PADRAO = RAIZ / "data" / "Online_Courses.csv"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    # Diretorio gravavel para o artifacto do modelo e o SQLite (volume no container).
    ml_data_dir: Path = Path("/data")
    ml_dataset_path: Path = DATASET_PADRAO
    # Documentos institucionais (Markdown) usados pelo RAG; pasta vazia = sem RAG.
    ml_documents_dir: Path = RAIZ / "data" / "documentos"
    # 'posicao' = id unico por linha valida; 'indice' = valor literal da coluna 0.
    ml_id_policy: str = ID_POSICAO
    ml_internal_key: str = ""
    # Prefixo sob o qual o gateway expõe este serviço (ex.: "/api/ml"), para o
    # Swagger/OpenAPI publicarem caminhos corretos quando acessados pela borda.
    ml_root_path: str = ""
    ml_svd_components: int = 100
    ml_training_workers: int = 1

    # Vazio desabilita o RabbitMQ por completo.
    rabbitmq_url: str = ""
    rabbitmq_reconnect_interval: float = 5.0
    rabbitmq_consume_backoff_max: float = 30.0
    rabbitmq_publish_timeout: float = 10.0

    @field_validator("ml_id_policy")
    @classmethod
    def _politica_valida(cls, valor: str) -> str:
        if valor not in ID_POLICIES:
            raise ValueError(f"ML_ID_POLICY invalida: {valor!r} (esperado uma de {ID_POLICIES})")
        return valor

    @field_validator("ml_svd_components", "ml_training_workers")
    @classmethod
    def _positivo(cls, valor: int) -> int:
        if valor < 1:
            raise ValueError("deve ser >= 1")
        return valor
