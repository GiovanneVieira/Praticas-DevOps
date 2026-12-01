#!/usr/bin/env python3
"""
Gera a migracao Flyway do catalogo de cursos a partir do dataset compartilhado
com o servico de ML (services/course-ml/data/Online_Courses.csv).

O dataset tem tres blocos concatenados, cada um com indice reiniciando em 0,
entao o indice do CSV nao e unico. O id de cada curso e a posicao ordinal
(0-based) da linha entre as linhas validas; a mesma regra (indice numerico) — a mesma regra
que o course-ml usa — para que os dois lados falem do mesmo curso pelo id.

Uso: python3 tools/build-catalog.py [saida]
  saida padrao: api/src/main/resources/db/migration/V2__catalogo.sql
"""
import csv
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DATASET = os.path.join(ROOT, "services", "course-ml", "data", "Online_Courses.csv")
SAIDA_PADRAO = os.path.join(ROOT, "api", "src", "main", "resources", "db", "migration", "V2__catalogo.sql")
LOTE = 500

RATING = re.compile(r"([0-9]+(?:\.[0-9]+)?)\s*stars?", re.IGNORECASE)
NUMERO = re.compile(r"[0-9]")


def rating(valor: str):
    achado = RATING.search(valor or "")
    return achado.group(1) if achado else None


def visualizacoes(valor: str):
    digitos = NUMERO.findall(valor or "")
    return "".join(digitos) if digitos else "0"


def sql(valor):
    if valor is None:
        return "NULL"
    texto = str(valor).replace("\\", "\\\\").replace("'", "''").strip()
    return f"'{texto}'" if texto else "NULL"


def cabecalho(linha: list[str]) -> dict[str, int]:
    return {nome.strip(): i for i, nome in enumerate(linha)}


def ler_linhas(escritor, linha: list[str], colunas: dict[str, int], id: int):
    valores = {
        "id": str(id),
        "titulo": linha[colunas["Title"]],
        "categoria": linha[colunas["Category"]],
        "sub_categoria": linha[colunas["Sub-Category"]],
        "rating": rating(linha[colunas["Rating"]]),
        "visualizacoes": visualizacoes(linha[colunas["Number of viewers"]]),
        "skills": linha[colunas["Skills"]],
        "nivel": linha[colunas["Level"]],
        "duracao": linha[colunas["Duration"]],
        "url": linha[colunas["URL"]],
    }
    escritor.append(
        "(%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)"
        % (
            valores["id"],
            sql(valores["titulo"]),
            sql(valores["categoria"]),
            sql(valores["sub_categoria"]),
            valores["rating"] or "NULL",
            valores["visualizacoes"],
            sql(valores["skills"]),
            sql(valores["nivel"]),
            sql(valores["duracao"]),
            sql(valores["url"]),
        )
    )
    return valores


def gerar(saida: str) -> int:
    os.makedirs(os.path.dirname(saida), exist_ok=True)
    total = 0
    with open(DATASET, newline="", encoding="utf-8") as origem, open(saida, "w", encoding="utf-8") as destino:
        leitor = csv.reader(origem)
        colunas = cabecalho(next(leitor))
        destino.write(
            "-- Gerado por tools/build-catalog.py a partir de "
            "services/course-ml/data/Online_Courses.csv. Nao editar a mao.\n"
            "-- Catalogo compartilhado com o servico de ML: id = posicao ordinal (0-based) da linha valida.\n"
        )
        lote = []
        for linha in leitor:
            if not linha[colunas[""]].strip().isdigit():
                continue
            ler_linhas(lote, linha, colunas, total)
            total += 1
            if len(lote) >= LOTE:
                escrever_lote(destino, lote)
        escrever_lote(destino, lote)
        destino.write("\nANALYZE cursos;\n")
    return total


def escrever_lote(destino, lote):
    if not lote:
        return
    destino.write(
        "\nINSERT INTO cursos (id, titulo, categoria, sub_categoria, rating, visualizacoes, skills, nivel, duracao, url) VALUES\n"
    )
    destino.write(",\n".join(lote))
    destino.write(";\n")
    lote.clear()


if __name__ == "__main__":
    caminho = sys.argv[1] if len(sys.argv) > 1 else SAIDA_PADRAO
    print(f"{gerar(caminho)} cursos -> {caminho} ({os.path.getsize(caminho) // 1024} KB)")
