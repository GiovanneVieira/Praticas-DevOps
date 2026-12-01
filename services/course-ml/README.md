# course-ml

Microsserviço de **recomendação de cursos** e **treinamento de modelo**, para o catálogo em
`data/Online_Courses.csv` (8.092 cursos).

| Papel | Biblioteca |
|---|---|
| API | FastAPI + Uvicorn |
| Machine learning | scikit-learn (TF-IDF, TruncatedSVD, cosseno), joblib (artifacto) |
| Dados | pandas + numpy (leitura e limpeza do catálogo) |
| Persistência | SQLAlchemy Core sobre SQLite (sinais e treinamentos) |
| Mensageria | aio-pika (RabbitMQ) |
| Service discovery | HTTP API do Consul (via httpx) |
| Qualidade | pytest, pytest-cov, ruff |

## Como roda

```bash
uv sync                                   # dependências
ML_DATA_DIR=/tmp/course-ml ML_INTERNAL_KEY=segredo uv run uvicorn app.main:app --port 8000
```

Na inicialização carrega o artifacto `model.joblib` ou treina a *baseline* de forma síncrona (~3 s);
por isso `/health` já nasce respondendo `modelo: baseline`.

| Variável | Padrão | Descrição |
|---|---|---|
| `ML_DATA_DIR` | `/data` | Diretório gravável (artifacto + SQLite). Use como volume. |
| `ML_INTERNAL_KEY` | vazio | Chave de `X-Internal-Key`. Vazio = `/internal/*` e `/trainings*` sempre 401. |
| `RABBITMQ_URL` | vazio | Ex.: `amqp://guest:guest@rabbitmq:5672//`. Vazio = RabbitMQ desabilitado. |
| `ML_ID_POLICY` | `posicao` | Ver "Ids dos cursos". |
| `ML_DATASET_PATH` | `data/Online_Courses.csv` | Caminho do CSV. |
| `ML_SVD_COMPONENTS` | `100` | Dimensões do TruncatedSVD. |
| `CONSUL_HOST` | vazio | Service discovery: registra como `course-ml` com check TTL. Vazio = não registra. `CONSUL_PORT`, `CONSUL_ADDRESS`, `ML_PORT` completam o registro. |
| `ML_DATABASE_URL` | vazio | URL SQLAlchemy completo (ex.: `postgresql+psycopg://...`). Vazio = SQLite em `ML_DATA_DIR`. |

## Endpoints

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| GET | `/health` | — | `{"status":"ok","modelo":"baseline"\|"pronto"}` |
| GET | `/recommendations/{aluno_id}?limit=3&exclude=1,2,3` | — | Recomendações do aluno |
| POST | `/internal/signals` | chave | Registra um sinal → 204 |
| POST | `/trainings` | chave | Agenda treinamento → 202 |
| GET | `/trainings/{job_id}` | chave | Status do job (404 se desconhecido) |
| GET | `/trainings?aluno_id=` | chave | Jobs do aluno |

```json
GET /recommendations/7f3c...?limit=2
{"estrategia":"CONTEUDO","itens":[
  {"curso_id":416,"titulo":"IBM Data Science Professional Certificate","categoria":"Data Science","rating":4.6,"motivo":"Parecido com cursos que você cursou"},
  {"curso_id":747,"titulo":"Python Project for Data Science","categoria":"Data Science","rating":4.6,"motivo":"Parecido com cursos que você cursou"}]}

POST /internal/signals
{"aluno_id":"...","curso_id":416,"tipo":"MATRICULA","avaliacao":null}      -> 204

POST /trainings     -> 202 {"job_id":"...","status":"QUEUED","solicitado_em":"2026-11-30T13:02:18+00:00"}
GET  /trainings/{job_id}
{"job_id":"...","status":"DONE","solicitado_em":"...","concluido_em":"...","detalhe":"var_explicada=0.678; n_componentes=100; n_itens=8092; n_sinais=3","aluno_id":null}
```

`avaliacao` é obrigatória (1–5) quando `tipo = AVALIACAO`. `exclude` recebe os cursos em que o aluno já se
matriculou/concluiu (quem chama passa a lista).

## Estratégias

- **Sem sinais → `RATING`**: média bayesiana do rating, peso `ln(1 + visualizacoes)`, priori 3,0 com peso 10.
  Um 4,9 com poucas visualizações não supera um 4,7 com milhares. Desempate por visualizações e id.
- **Com sinais → `CONTEUDO`**: TF-IDF de `Category + Sub-Category + Skills` reduzido por TruncatedSVD. Um **perfil por
  área de interesse** (média ponderada dos vetores dos cursos com que interagiu naquela categoria); cada curso pontua pelo
  perfil a que mais se parece. Dentro de cada área, a ordem mistura similaridade (70%) com rating bayesiano (30%).
  Pesos: DETALHE 1, MATRICULA 2, CONCLUIDO 3, × (0,5 + avaliação/5) quando há nota.
- **Lista proporcional ao interesse**: as vagas são repartidos entre as áreas na proporção do interesse do aluno
  (quem tem 60% em Matemática e 40% em Negócios vê ~60/40, intercalado). Medir contra um único perfil médio fazia a
  área dominante ocupar a lista inteira — e a área minoritária podia ficar com similaridade ≤ 0 e sumir. Áreas com
  menos de 5% do interesse não recebem cota própria.
- **`MISTO`**: quando o conteúdo não preenche `limit`, o restante vem do ranking por rating.
- Titles duplicados nunca aparecem duas vezes; cursos sem texto e sem nota ficam no fim.

Cursos FutureLearn (metade do arquivo) não têm rating nem visualizações: só aparecem via conteúdo ou no fim do cold start.

## Ids dos cursos

Só é curso a linha cuja coluna de índice é um inteiro (8.092 linhas). **A coluna de índice não é única no CSV**:
ela recomeça em cada site (Coursera 0–2818, Udacity 0–281, Simplilearn 0–147, FutureLearn 0–4842), então há
apenas 4.843 ids distintos e um `id BIGINT PRIMARY KEY` não aceitaria as 8.092 linhas. Por isso o padrão é
`ML_ID_POLICY=posicao`: `id` = posição da linha entre as válidas (0–8091). Os ids 0–2818 (Coursera) coincidem
com a coluna de índice. Com `ML_ID_POLICY=indice` o id passa a ser o valor literal da coluna e as linhas
repetidas são descartadas (4.843 cursos).

## RabbitMQ (opcional)

- Consome `curso.sinais` (exchange `curso.eventos`, chaves `matricula.*`, `curso.*`, `avaliacao.*`):
  `matricula.criada`→MATRICULA, `curso.detalhado`→DETALHE, `curso.concluido`→CONCLUIDO,
  `avaliacao.registrada`→AVALIACAO (sem nota vira CONCLUIDO).
- Consome `ml.treinamento` (chave `treinamento.solicitado`): cria o job com o `jobId` e `alunoId` da mensagem.
- Publica em `ml.eventos` / `treinamento.status` a cada mudança: `{"jobId","status","detalhe","timestamp"}`.
- Filas com `x-dead-letter-exchange: dlx` (fanout) e DLQs `curso.sinais.dlq`, `ml.treinamento.dlq`. Como o `dlx`
  é fanout, **as duas DLQs recebem as mensagens rejeitadas de ambas as filas**.
- Broker fora: reconecta com backoff (1 s → 30 s) e a API continua servindo.

## Testes

```bash
uv run pytest --cov=app --cov-report=term-missing   # testes + cobertura
uv run ruff check app tests                         # lint
```

## Catálogo do core

O core (Java) importa o mesmo CSV pela migração `V2__catalogo.sql`, gerada por
`tools/build-catalog.py` na raiz do repositório com a mesma regra de ids (`posicao`):
regenere a migração sempre que o dataset mudar, para os dois lados falarem do mesmo curso.

## requirements.txt

`pyproject.toml` + `uv.lock` são a fonte no desenvolvimento (`uv sync`). `requirements.txt` é **gerado** do lock e é
o que a imagem Docker instala com `pip` — mesmas versões fixadas. Depois de alterar o `pyproject.toml`:

```bash
uv lock && uv export --format requirements.txt --no-dev --no-emit-project --no-hashes > requirements.txt
```

## Swagger / OpenAPI

O FastAPI publica a documentação automaticamente: `/docs` (Swagger UI) e `/openapi.json`. Pelo gateway, só para
**ADMIN**: `http://localhost:8000/api/ml/docs` — o container sobe com `ML_ROOT_PATH=/api/ml`, e o uvicorn recebe
`--root-path`, para o documento publicar os caminhos sob `/api/ml`. Tabela de endpoints e exemplos no README raiz
(seção "Endpoints do serviço de ML").

## RAG — recuperação nos documentos institucionais (RF03)

- **Documentos**: Markdown em `data/documentos/` (sete trilhas de formação e a política de treinamento). O título `#` é o
  nome do documento; cada parágrafo vira um trecho, lembrando a seção `##`. As trilhas citam cursos pelo título exato do
  catálogo e têm uma seção "Para quem" com os perfis a que se destinam.
- **Índice** (`app/domain/rag.py`): TF-IDF direto (cosseno, sem SVD) dos trechos e, por trecho, os cursos do catálogo
  citados literalmente (títulos com 2+ palavras, na ordem em que aparecem).
- **Consulta**: o `interesse` (texto livre do aluno), expandido por radicais e pelo léxico de termos de carreira
  (`LEXICO`: português → termos do catálogo), ou, sem ele, a descrição dos cursos com que o aluno interagiu.
- **Efeito na recomendação**: só com `interesse` explícito, os cursos citados no documento mais aderente vêm primeiro
  (`estrategia = RAG`, `origem = documento`, motivo "Citado no documento «…» (seção)"), na ordem do documento e só os
  relacionados à consulta. Recuperação fraca (cosseno do melhor trecho < 0,30) não reordena.
- **Geração** (o "G" do RAG) fica fora daqui: no serviço `services/ai` (Spring AI).
- O índice é refeito a cada treinamento; um `model.joblib` de versão anterior é descartado (`FORMATO_DO_ARTEFATO`).

| Rota | Descrição |
|---|---|
| `GET /recommendations/{aluno_id}?limit=&exclude=&interesse=` | recomendações; cada item traz `origem` |
| `GET /rag/busca?q=texto&k=4` | trechos mais parecidos, com os cursos citados |

Para acrescentar documentos: salve um `.md` na pasta citando cursos pelo título exato do catálogo, com uma seção
"Para quem", e treine (`POST /trainings`) ou reinicie o serviço. Calibração e regras: README raiz, seção "RAG".
