"""Rotas protegidas: /trainings."""

from __future__ import annotations

from dataclasses import asdict

from fastapi import APIRouter, Depends, HTTPException, Request, Response

from app.api.deps import exigir_chave_interna

router = APIRouter(prefix="/trainings", tags=["treinamento"], dependencies=[Depends(exigir_chave_interna)])


@router.post("", status_code=202, summary="Solicita o treinamento do modelo")
def solicitar_treinamento(request: Request, response: Response) -> dict[str, str]:
    """Agenda um reajuste do modelo (TF-IDF + SVD) em segundo plano; responde 202 com o `job_id`. O progresso é
    publicado no RabbitMQ (`treinamento.status`) e pode ser consultado em `GET /trainings/{job_id}`."""
    job = request.app.state.jobs.criar()
    response.headers["Location"] = f"/trainings/{job.job_id}"
    return {"job_id": job.job_id, "status": job.status, "solicitado_em": job.solicitado_em}


@router.get("", summary="Lista treinamentos", description="Todos, ou só os de um aluno (`?aluno_id=`).")
def listar_treinamentos(request: Request, aluno_id: str | None = None) -> list[dict[str, str | None]]:
    return [asdict(job) for job in request.app.state.db.listar_treinamentos(aluno_id)]


@router.get("/{job_id}", summary="Status de um treinamento", description="404 se o `job_id` for desconhecido.")
def obter_treinamento(request: Request, job_id: str) -> dict[str, str | None]:
    job = request.app.state.jobs.obter(job_id)
    if job is None:
        raise HTTPException(status_code=404, detail="treinamento nao encontrado")
    return asdict(job)
