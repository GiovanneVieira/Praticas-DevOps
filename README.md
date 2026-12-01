# 🎮 LevelUp — Plataforma de aprendizagem gamificada com recomendação de cursos

**Prática 5 DevOps — Grupo 7** · Avaliação Final (AF) — Estudo de Caso 1: *DevOps e QA*, 01/12/2026 · Extensão dos Desafios 1 e 2

> **Nome do projeto**: **LevelUp**. Spring Boot (monólito modular) + **Spring AI** (IA generativa) + **FastAPI**
> (Machine Learning e RAG) + **RabbitMQ** + **Spring Cloud Gateway** + **Consul**, com front em React. Sobe com um
> único comando: `docker compose up --build`.
> A apresentação segue o roteiro em [Roteiro da apresentação](#roteiro-da-apresentação-sequência-obrigatória-da-af).

Projeto desenvolvido como parte da disciplina de Prática 5 de DevOps. Trata-se de uma aplicação full stack com arquitetura monorepo composta por:
- **Backend (`api/`)**: API REST desenvolvida em **Java 21** com **Spring Boot 4**, **Spring Data JPA**, **Hibernate** e conexão com banco de dados relacional.
- **Frontend (`client/`)**: Aplicação web desenvolvida com **React 19**, **TypeScript** e **Vite**.
- **Banco de Dados (`postgres`)**: **PostgreSQL 16 (Alpine)** executado em container Docker.
- **Orquestração & DevOps**: Ambientes containerizados com **Docker** e **Docker Compose**, contando com suporte a multi-stage builds e **Docker Compose Watch** para sincronização em tempo real (hot-reload).
- **Serviço de ML (`services/course-ml/`)**: **Python 3.12** com **FastAPI** e **scikit-learn** (pandas, SQLAlchemy). Recomenda cursos do catálogo e treina o modelo de forma assíncrona.
- **API Gateway (`services/gateway/`)**: **Spring Cloud Gateway** dedicado, com validação de JWT e descoberta do core pelo **Consul**.
- **Serviço de IA (`services/ai/`)**: **Spring Boot + Spring AI** (Gemini) para a geração da orientação de estudo (RAG) e o agente com ferramentas autorizadas.
- **Mensageria**: **RabbitMQ** para os eventos que atravessam a fronteira entre o core e o serviço de ML.

## 👥 Integrantes do Grupo

| Nome | RA |
|---|---|
| Enzo Yamaoca Borlini | 236774 |
| Giovanne Vieira de Queiroz | 235969 |
| Lucas Marino Tomazeli | 235798 |

---

## 📋 Sumário

- [Integrantes do Grupo](#-integrantes-do-grupo)
- [Visão Geral e Arquitetura](#-visão-geral-e-arquitetura)
- [Registro Arquitetural — B1 Architecture Lab (Desafio 1)](#-registro-arquitetural--b1-architecture-lab-desafio-1)
- [Registro Arquitetural — Desafio 2 (ML, RabbitMQ e Gateway)](#-registro-arquitetural--desafio-2-ml-rabbitmq-e-gateway)
  - [Estudo de caso (AF) e requisitos](#estudo-de-caso-af--devops-e-qa-01122026)
  - [Roteiro da apresentação a–i](#roteiro-da-apresentação-sequência-obrigatória-da-af)
  - [C4 — níveis 1, 2 e 3](#b-c4--níveis-1-2-e-3)
  - [Serviços implementados](#serviços-implementados)
  - [Microsserviços e gateway](#microsserviços-e-gateway)
  - [Arquitetura hexagonal (portas e adaptadores)](#arquitetura-hexagonal--portas-e-adaptadores)
  - [Estratégias e lógica de tratamento dos dados](#estratégias-e-lógica-de-tratamento-dos-dados)
  - [Comunicação entre módulos e serviços](#comunicação-entre-módulos-e-serviços)
  - [Sessão e token](#sessão-e-token-como-o-jwt-atravessa-a-borda)
  - [Rastreabilidade dos requisitos](#rastreabilidade--requisito--onde-está-atendido)
  - [Conferência da questão (itens a–e)](#conferência-cada-item-da-questão-onde-está-respondido)
  - [Endpoints do serviço de ML](#endpoints-do-serviço-de-ml-course-ml)
  - [Divisão de requisitos por integrante](#divisão-de-requisitos-por-integrante--2-por-integrante)
  - [h) Limitações](#h-limitações)
  - [i) Considerações finais](#i-considerações-finais)
  - [Checklist de entregas da AF](#checklist-de-entregas-da-af)
- [📊 Evidências — índice rápido](#-evidências--índice-rápido)
- [🧪 Teste de Carga (k6) — Runbook](tools/loadtest/README.md)
- [Mapeamento de Portas e Serviços](#-mapeamento-de-portas-e-serviços)
- [Pré-requisitos](#-pré-requisitos)
- [Como Clonar o Repositório](#-como-clonar-o-repositório)
- [Configuração de Variáveis de Ambiente](#-configuração-de-variáveis-de-ambiente)
- [Como Executar e Compilar via Docker](#-como-executar-e-compilar-via-docker-recomendado)
  - [Subindo o Ambiente Completo](#subindo-o-ambiente-completo)
  - [Desenvolvimento com Docker Watch (Hot-Reload)](#desenvolvimento-com-docker-watch-hot-reload)
  - [Compilação Manual das Imagens Docker (Multi-Stage Builds)](#compilação-manual-das-imagens-docker-multi-stage-builds)
  - [Executando Testes dentro dos Containers Docker](#executando-testes-dentro-dos-containers-docker)
  - [Comandos Úteis do Docker Compose](#comandos-úteis-do-docker-compose)
- [Como Compilar e Executar Normalmente (Local / Sem Docker)](#-como-compilar-e-executar-normalmente-local--sem-docker)
  - [Passo 1: Subir Apenas o Banco PostgreSQL](#passo-1-subir-apenas-o-banco-postgresql)
  - [Passo 2: Backend (Spring Boot)](#passo-2-backend-spring-boot)
  - [Passo 3: Frontend (React + Vite)](#passo-3-frontend-react--vite)
- [Como Conectar ao PostgreSQL pelo IntelliJ IDEA](#-como-conectar-ao-postgresql-pelo-intellij-idea)
- [Endpoints da API e Exemplos de Uso](#-endpoints-da-api-e-exemplos-de-uso)
  - [Documentação interativa (Swagger UI / OpenAPI)](#8-documentação-interativa-swagger-ui--openapi)
- [Metodologia ATDD — Passo a Passo dos TDDs](#-metodologia-atdd--passo-a-passo-dos-tdds)
- [Estrutura de Pastas do Repositório](#-estrutura-de-pastas-do-repositório)
- [Resolução de Problemas (Troubleshooting)](#-resolução-de-problemas-troubleshooting)

---

## 🏛 Visão Geral e Arquitetura

```mermaid
flowchart LR
    subgraph Host["Máquina Host / Navegador"]
        ClientBrowser["Navegador Web<br/>(localhost:5173)"]
        IDE["IntelliJ IDEA / DBeaver<br/>(localhost:5433)"]
        Curl["Requisições HTTP / Postman<br/>(localhost:8080)"]
    end

    subgraph DockerEnv["Docker Compose Network"]
        ClientContainer["Container Frontend: devops_client<br/>(Node 24 Alpine / Vite)"]
        ApiContainer["Container Backend: devops_api<br/>(Java 21 Eclipse Temurin / Spring Boot)"]
        DbContainer[("Container Banco: devops_postgres<br/>PostgreSQL 16 Alpine")]
    end

    ClientBrowser -->|"Acessa interface"| ClientContainer
    Curl -->|"Chamadas REST"| ApiContainer
    ClientContainer -->|"Comunicação com API"| ApiContainer
    ApiContainer -->|"Persistência JPA - porta 5432"| DbContainer
    IDE -->|"Conexão Externa - porta mapeada 5433"| DbContainer
```

---

## 🏛 Registro Arquitetural — B1 Architecture Lab (Desafio 1)

> Plataforma de Gamificação para Educação Continuada — evolução do MVP da AC1.
> Registro cumulativo exigido pelo B1: RF/RNF → ASR → RPC → alternativas/trade-offs → ADR → C4 → evidência.
> Regra de ouro: a decisão deve poder ser lida de trás para frente — o C4 é explicado pelo ADR; o ADR é sustentado pelos ASRs/RPCs; os ASRs derivam de RF/RNF; e a evidência demonstra que o raciocínio é plausível.
> **Índice de evidências**: no [índice de evidências](#-evidências--índice-rápido).

---

### Desafio 1 — Drivers e Evolução do Core (Monólito em Camadas → **Monólito Modular**)

#### 1. RF — o que o sistema precisa fazer

| RF | Descrição | Estado |
|---|---|---|
| **RF01 Ranking** | Top-N de alunos por moedas (desempate por cursos concluídos), cresce mais que as demais funcionalidades | ✅ `GET /ranking?top=` |
| **RF02 Conquistas** | Catálogo de conquistas por marcos (cursos/moedas/plano) com listagem e "como obter" | ✅ `GET /alunos/{id}/conquistas` |
| Evolução AC1 | Cursos, matrículas, recompensas (moedas/vouchers/cursos bônus) seguem evoluindo | preservada |
| Correção derivada da evidência | `GET /alunos` sem paginação (custo O(n) medido) | ✅ paginado (`?pagina=&tamanho=`, máx 100) |

#### 2. RNF (FURPS+) — qualidades em jogo

- **Performance**: leitura do ranking desproporcional às demais; p95 < 500 ms como meta local.
- **Escalabilidade**: **100.000 usuários simultâneos** (premissa confirmada em aula; modelo em §7.0).
- **Manutenibilidade**: 6 devs evoluindo ranking/cursos/recompensas simultaneamente.
- Testabilidade e complexidade operacional — analisadas, **não selecionadas como ASR** (consequência, não driver).

#### 3. ASR — requisitos arquiteturalmente significativos (máx. 3)

| # | ASR | Como altera estrutura/comunicação/dados/implantação |
|---|---|---|
| ASR-1.1 | **Desempenho do ranking** | Read model dedicado (`ranking_entries`) alimentado por eventos + índice `(moedas DESC, cursos_concluidos DESC)` — leitura pesada não compete com as escritas do Core |
| ASR-1.2 | **Escalabilidade evolutiva** (100k simultâneos) | Fronteiras por capacidade + leitura servida de read model escalável por réplicas; seams para extração seletiva futura sem big-bang |
| ASR-1.3 | **Manutenibilidade (6 devs)** | Módulos + eventos: RF02 entrou como módulo novo + listener, zero mudança em código existente |

#### 4. RPC — restrições e premissas

| RPC | Implicação |
|---|---|
| Core em **Java/Spring Boot 4.1** (Java 21) | Evolução interna, não reescrita |
| Equipe de **6 desenvolvedores** | Coordenação de serviços distribuídos proibitiva agora |
| **PostgreSQL 16** + legado AC1 | Reaproveitar entidades/regras; contrato HTTP da AC1 preservado |
| **100k usuários simultâneos** (confirmado em aula) | Modelo de carga em §7.0; leitura escala por réplicas; escrita tem teto por design |
| Sem deploy independente comprovado | Evidência orienta; não há demanda real |

#### 5. Alternativas e trade-offs

| | (A) Monólito em Camadas | (B) Monólito Modular ← **decisão** | (C) Decomposição seletiva |
|---|---|---|---|
| Desempenho (ASR-1.1) | read model possível, sem fronteira que o proteja | read model + evento; leitura pesada isolada por módulo | o melhor para ranking isolado |
| Escalabilidade (ASR-1.2) | bloco único; extração futura arriscada | bloco hoje, seams para extração | escala por capacidade |
| Manutenibilidade (ASR-1.3) | camadas transversais | fronteiras verificadas em build (`verify()`) | fronteiras físicas, custo de coordenação |
| Complexidade operacional | 1 deployável | 1 deployável | N deployáveis — desproporcional |
| **Dados medidos** | A/B medido: **±4% vs (B)** em todos os endpoints (§7.2) | — | fora do escopo do mini-lab |

**Decisão**: (B) — neutralidade de performance camadas×módulos **medida** (±4%); (C) injustificável para 6 devs sem demanda; (A) não protege os ASRs 1.2/1.3.

#### 6. ADR-001 — Evoluir o Core para Monólito Modular (Spring Modulith)

- **Contexto**: MVP em camadas crescendo para 100k simultâneos; ranking cresce mais; 6 devs; Spring Boot + PostgreSQL; legado AC1.
- **Decisão**: Spring Modulith 2.1 — módulos por capacidade (`aluno`, `curso`→`matricula`, `voucher`, `progressao`, `ranking`, `conquistas`, `shared`), `@ApplicationModule(allowedDependencies)` verificado em build, comunicação híbrida: recompensas **síncronas** (contrato AC1 preservado) + efeitos de leitura via **`CursoConcluidoEvent`** consumido por `ranking` e `conquistas` (`AFTER_COMMIT` + `REQUIRES_NEW`).
- **Consequências**:
  - ✅ RF02 = módulo novo + listener, **zero mudança** em código existente (open/closed por módulo).
  - ✅ Fronteiras quebram o build se violadas (antes do code review).
  - ⚠️ Eventual consistency mínima no read model — aceitável (visões, nunca bloqueiam conclusão).
  - ✅ **Paginação de `/alunos` executada** (da evidência: 60 rps/p95 3-5s/resposta 1,4MB → pós-fix medido ~1.3k rps — detalhe em §7.1).
  - ✅ **Virtual threads + pool 50 adotados e declarados no `application.properties`** (a aplicação é dona da decisão; apenas **verifica** no runtime — §7.1).
  - ⚠️ Escrita sustentada em escala é trabalho de **evento/fila (Desafio 4)** — a seam (`CursoConcluidoEvent`) já existe.

#### 7. Evidência — carga (k6) e antes/depois de estrutura

##### 7.0 Modelo de carga — 100k simultâneos traduzidos em engenharia

Usuário simultâneo não dispara 1 req/s; a agregação depende do *think time*:

| Cenário de uso | Think time | Carga agregada | Ranking (~50%) |
|---|---|---|---|
| A. passivo | 60s | ~1.700 rps | ~850 rps |
| B. ativo | 30s | ~3.300 rps | ~1.700 rps |
| C. intenso/polling | 10s | **~10.000 rps** | **~5.000 rps** |
| D. burst (resultado) | — | picos ≫ 10k | concentra no ranking |

**Dimensionamento por endpoint** (teto por instância medido na campanha final — §7.1; réplica = instância stateless):

| Endpoint | Teto/instância (medido) | Mix C | Caminho p/ além |
|---|---|---|---|
| `GET /ranking` (read model) | **~5.000 rps** | ~5.000 rps | **1 instância cobre**; além: réplicas, réplica de leitura PG, cache do top-20 |
| `POST /login` (BCrypt) | **~118/s** (CPU-bound, degrada graciosa: 0% erro) | burst matinal ~333/s | ~3 réplicas p/ burst |
| Dashboard (4 GETs/lote) | **~1.450 lotes/s** (~5,8k req/s) | — | réplicas |
| `GET /alunos` paginado | **~1.260 rps** (fila de pool: 50 conns × ~35ms) | share minoritário | pool/query |
| Write-flow (conclusão) | **~53 it/s** (31,9% timeouts sob demanda 300) | ~100-160 rps | **assincronia (Desafio 4)** |

##### 7.1 Campanha FINAL — arquitetura declarada, medida e verificada

**Configuração**: Modulith + **VT + pool 50 declarados no `application.properties`** e **verificados no runtime** (jcmd na JVM da aplicação: executor clássico `http-nio-exec` ausente + `VirtualThread-unparker` presente — `docs/arquitetura/evidencias/desafio1/final/vt-verificacao.txt`). **Executor**: `ramping-arrival-rate` (demanda explícita em rps; iterações *dropadas* = taxa não sustentada), 5 cenários por taxa-alvo, 75s cada, seed 10k alunos.

**Hardware da medição** (também em `ambiente.txt`): **AMD Ryzen 5 5600X (6 núcleos físicos / 12 threads), 32 GB RAM, NVMe, Ubuntu 24.04** — API, Postgres e k6 **na mesma máquina** (medição conservadora: CPU compartilhada; build de dev via Maven). ⚠️ **Caveat**: os números **absolutos** são 1:1 com este ferro (~833 rps/núcleo físico no teto do ranking) — em outro hardware, dimensione proporcionalmente ou re-rodando a bateria de testes. As **descobertas relativas** — neutralidade camadas×módulos (±4%), invariância do teto a threads/pool, classes de gargalo por endpoint — são as lições transferíveis.

| Cenário | Alvo | **Entregue** | p95 | Falhas | Drops | Diagnóstico |
|---|---|---|---|---|---|---|
| `ranking` | 10.000/s | **~5.000/s** | 575ms | 0% | 524k | **Platô CPU do stack** — invariante a pool 10→50 e plataforma→VT (§7.2): threads/conexões não são o limite |
| `dashboard` | 5.000 lotes/s | **~1.450/s** (5,8k req/s) | 810ms | 0% | 191k | Mesmo teto agregado do stack |
| `alunos-page` | 10.000/s | **~1.260/s** | 413ms | 0,5% | 505k | **Fila de pool** (50 × ~35ms: COUNT+fetch) — classe de gargalo distinta |
| `login` | 333/s | **~118/s** | 7.167ms | **0%** | 11k | **BCrypt CPU-bound**; degradação graciosa (fila 3,4s média, zero erro) |
| `write-flow` | 300 it/s | **~53 it/s** | 30.002ms | **31,9%** | 16k | Custo transacional (recompensas + 2 listeners) — resposta arquitetural é evento (D4) |

**Pinning**: **0 eventos `jdk.VirtualThreadPinned` (≥20ms)** com JFR na JVM correta — pgjdbc+JDK 21.0.3 não pinaram neste workload (`pinning-eventos.txt`). *Nota metodológica*: a primeira geração de dumps/JFR mirava o PID 1 (launcher Maven — a app roja como filho)

**Conclusões** (detalhe no [índice de evidências](#-evidências--índice-rápido)):
1. **Gargalos têm classes distintas por endpoint** — CPU-computacional (login, ranking) × fila-de-conexão (alunos-page) × custo-transacional (write). Tuning cego erraria o alvo 3×.
2. **Teto do ranking invariante** em todas as configurações ⇒ escala por **réplica/cache**, não por threads/pool.
3. **VT: par, não silver bullet** — sozinha (pool 10) colapsava por admissão; com pool 50 sustenta filas profundas com 0% de erro e sem pinning.
4. **Contra o mix C**: ranking (endpoint mais quente) coberto por 1 instância; login burst → ~3 réplicas; write → Desafio 4.

##### 7.2 Histórico das fases de decisão (dataset curado; brutos purgados)

Fases intermediárias do mini-lab (mesmo protocolo de saturação por VUs, worktree do commit pré-modularização para o baseline):

| Comparativo | Resultado | Leitura |
|---|---|---|
| Camadas × Módulos (A/B) | ranking 5.365↔5.358 rps · alunos 62,7↔64,9 · escrita 6,0↔5,7 — **±4%** | **Neutralidade estrutural medida**: a hipótese foi confirmada com dados |
| Pool 10 → **50** + plataforma → **VT** | teto do ranking 5,3k → **5,6k** (≈ruído) | threads/conexões não são o gargalo do ranking |
| VT + pool 10 (saturação antiga) | write 99% falhas rápidas; ranking 14% erros | admissão desbocada sem recurso real → **o par VT+pool é a decisão** |

Evidências das fases históricas: **números consolidados nas tabelas deste registro** (abaixo e na campanha final) — os artefatos brutos não são versionados; cada fase é **regenerável** (`tools/loadtest/`, com worktree do commit pré-modularização para o baseline). Os `resultado.json` brutos (3–4 GB/rodada) são excluídos por padrão (`.gitignore`).

##### 7.3 Antes/depois das dependências (evidência do mini-lab de estrutura)

- **Antes** (`baseline-estrutura/antes-camadas.puml`): pacotes por camada transversais; qualquer classe alcança qualquer outra.
- **Depois** (`pos-modulith-estrutura/components.puml` + `module-*.puml`, **gerados pelo Spring Modulith Documenter**): grafo acíclico verificado — `ranking → matricula (listens to)`, `conquistas → matricula (listens to)`, `matricula → {shared, aluno, voucher, progressao}`, `progressao → shared` (pura).
- **O verificador expôs um ciclo semântico** `matricula ↔ progressao` escondido nas camadas; quebra: regras puras em `progressao`, orquestração em `matricula` (commit `890db22`).
- **Encapsulamento**: raiz do módulo = API pública; subpacotes internos — `ApplicationModules.verify()` falha o build para acesso indevido.

##### 7.4 Diagnóstico de pool (fases históricas)

Nas fases com pool 10: `hikaricp.connections.active` **10/10 com até ~199 pending** em todos os cenários (`metricas-actuator.txt`) — o gargalo transversal que motivou o pool 50 adotado. Na campanha final o sidecar de métricas falhou silenciosamente (flake do Docker 29.x); a leitura de fila está preservada nas latências do k6 (aritmética: 50 conns × ~35ms ≈ 1,4k rps explicam o teto do alunos-page).

#### 8. C4 — Container (decisão do Desafio 1)

```mermaid
flowchart TB
    aluno(["👤 Aluno"])
    subgraph plataforma["Plataforma LevelUp"]
        spa["🖥️ SPA React [client]<br/>React 19 + Vite<br/>matrículas · recompensas · ranking · conquistas"]
        core["☕ Core — Monólito Modular<br/>Java 21 · Spring Boot 4.1 · Modulith 2.1<br/>VT + pool 50 declarados<br/>módulos: aluno · matricula · voucher · progressao · ranking · conquistas · shared"]
        pg[("🗄️ PostgreSQL 16<br/>alunos · matriculas · cursos · vouchers<br/>read models: ranking_entries · conquistas_concedidas<br/>event_publication")]
    end
    aluno -->|"HTTPS"| spa
    spa -->|"REST /api — matriculas · conclusao · ranking · conquistas · vouchers · login"| core
    core -->|"JPA · HikariCP (pool 50)"| pg
```

**Leitura**: a decisão do Desafio 1 é **interna ao Core** (um único deployável; escala por réplicas do mesmo artefato) — o que mudou foi a organização interna (módulos por capacidade + `CursoConcluidoEvent` materializado em `event_publication`), detalhada no Component do Desafio 2. O diagrama usa flowchart (render universal no GitHub) com a semântica C4-Container.

---

### Matriz cumulativa de ASRs (evolui a cada desafio)

| Desafio | ASR | RNF de origem | Driver da decisão |
|---|---|---|---|
| 1 | ASR-1.1 Desempenho do ranking | Performance | read model via eventos (medido: ~5k rps/instância) |
| 1 | ASR-1.2 Escalabilidade (100k simultâneos) | Escalabilidade | módulos verificáveis + escala por réplica |
| 1 | ASR-1.3 Manutenibilidade (6 devs) | Manutenibilidade | eventos desacoplam novas capacidades |

#
---

#### 📊 Evidências — índice rápido

| Evidência | O que contém |
|---|---|
| [`final/suite/dashboard.html`](docs/arquitetura/evidencias/desafio1/final/suite/dashboard.html) | **Dashboard interativo** da suíte (abre no navegador; gráficos por cenário) |
| [`final/suite/metricas-por-cenario.json`](docs/arquitetura/evidencias/desafio1/final/suite/metricas-por-cenario.json) | Análise completa extraída dos brutos (reqs/p95/falhas/drops por cenário) |
| [`final/suite/resumo.json`](docs/arquitetura/evidencias/desafio1/final/suite/resumo.json) | Sumário exportado da suíte |
| [`final/vt-verificacao.txt`](docs/arquitetura/evidencias/desafio1/final/vt-verificacao.txt) · [`pinning-eventos.txt`](docs/arquitetura/evidencias/desafio1/final/pinning-eventos.txt) · [`ambiente.txt`](docs/arquitetura/evidencias/desafio1/final/ambiente.txt) | VT verificada no runtime · pinning JFR · ambiente da medição |
| [`antes-camadas.puml`](docs/arquitetura/evidencias/desafio1/baseline-estrutura/antes-camadas.puml) · [`pos-modulith-estrutura/*.puml`](docs/arquitetura/evidencias/desafio1/pos-modulith-estrutura/) | **Antes/depois das dependências** (o "depois" gerado pelo Modulith Documenter) |

> **Fases históricas** (A/B camadas×módulos, VT+pool10): os números estão nas tabelas do [registro (§7.2)](#-72-histórico-das-fases-de-decisão-dataset-curado-brutos-purgados); os artefatos brutos não são versionados — **qualquer fase é regenerável** (`tools/loadtest/run-loadtest.sh`, incluindo o worktree do baseline pré-modularização). **Runbook do Teste de Carga** — pré-requisitos, cuidados com tamanho de arquivos, como dropar o ambiente e peculiaridades do Docker 29.x: [`tools/loadtest/README.md`](tools/loadtest/README.md).

### 🎯 Conclusões do Desafio 1

> **Em uma frase**: a decisão (Monólito Modular) suporta a meta confirmada de 100k simultâneos com réplicas de um único artefato — e a medição provou que nenhum dos "upgrades óbvios" (threads, conexões) moveria os tetos: os gargalos são **por endpoint, de classes diferentes, cada um com sua alavanca**.

**1. A pergunta central tem resposta medida: NÃO precisa de microserviços.**
O caminho mais quente do case (ranking, ~5k rps no mix C) é servido por **uma única instância dev** com o read model que a modularização introduziu; 2–3 réplicas cobrem burst e resiliência. A alternativa (C) não tem demanda real justificando — conclusão evidenciada, não opinião.

**2. "Escalar a plataforma" é frase vazia sem medir por endpoint — os gargalos têm classes distintas:**

| Classe | Endpoints | O que NÃO adianta | O que funciona |
|---|---|---|---|
| **CPU-computacional** | login (BCrypt ~118/s), ranking (stack ~5k/s) | threads, pool, VT — **provado pela invariância** do teto (5,3→5,6k) | réplicas; cache no top-20 |
| **Fila de conexão** | alunos-page (~1,3k/s = 50 conns × ~35ms) | threads, VT | pool, query mais leve |
| **Custo transacional** | write-flow (~53 it/s, 32% timeouts sob demanda 300) | tudo acima | **assincronia/eventos** — a seam (`CursoConcluidoEvent`) já existe |

Tuning cego erraria o alvo três vezes; o teste por endpoint acerta.

**3. Virtual threads: veredito nuançado e honesto.**
Não movimentou tetos (correto — VT não cria CPU), mas sustentou **degradação graciosa**: login sob 3× a capacidade com fila de 3,4s e **0% de erros**, e **zero pinning ≥20ms** medido com JFR na JVM correta. A lição do percurso: VT *sozinha* (pool 10) colapsava por admissão; VT *pareada* com pool 50 comporta. **Nenhuma tecnologia sozinha — o par é a decisão.**

**4. A evidência dirigiu três correções reais** (o ciclo que o laboratório pede):
60 rps sem paginação → **paginação implementada** (teto pós-fix ~1,3k rps, 21×) · fila de ~200 no Hikari → **pool 50** · colapso de admissão VT+pool10 → **par adotado e declarado no `application.properties`**. A regra de ouro do documento — *evidência sustentando plausibilidade* — aconteceu três vezes.

**5. Fronteiras conscientes** (trade-offs registrados, não buracos):
write sustentado em escala é trabalho de **Desafio 4** (o evento já está no lugar); **soak** de longa duração fica como futuro; o sidecar de métricas falhou na rodada final (a leitura de fila está nas latências do k6 — nota honesta no §7.4).

### Síntese para a Avaliação Final (AF)

- **Levar**: Monólito Modular + eventos (base dos Desafios 2/4); read model do ranking (seam de extração se a escala exigir); **VT + pool 50** (par medido: filas profundas com 0% erro e zero pinning); k6 por taxa de chegada (reutilizável em qualquer decisão de capacidade).
- **Não levar (ainda)**: decomposição em serviços (sem ASR que exija); cache do top-20 (próxima alavanca de ranking, 10-100×); soak de longa duração; assincronia da escrita (Desafio 4).

## 🏛 Registro Arquitetural — Desafio 2 (ML, RabbitMQ e Gateway)

> **Situação-problema**: plataforma inteligente de formação profissional. O core precisa continuar cadastrando
> colaboradores e cursos, e passa a recomendar cursos com Machine Learning, trocar eventos por RabbitMQ e expor
> tudo por um API Gateway, sem aumentar a complexidade operacional para uma equipe reduzida.
> A resposta aos cinco itens da questão está nas seções **a** a **e** abaixo; o que precede é o que foi implementado.

### Estudo de caso (AF — DevOps e QA, 01/12/2026)

> **Situação-problema (resumo do enunciado)**: uma empresa de educação corporativa quer uma plataforma inteligente de
> formação — colaboradores avaliam competências, recebem recomendações personalizadas de cursos e acompanham a evolução.
> Stack proposta pela equipe: **Spring Boot** (negócio), **Python** (ML), **RabbitMQ** (mensageria), **REST** entre
> aplicações, mais **RAG** sobre documentos institucionais e **agentes de IA** para orientação e acompanhamento. A equipe
> é reduzida e quer pouca complexidade operacional, mas prevê crescimento e evolução independente dos componentes de IA.
> Decisão pedida: **Alternativa A** (monólito modular híbrido) ou **Alternativa B** (microsserviços).

**Projeto**: **LevelUp** — plataforma de aprendizagem gamificada com recomendação de cursos por Machine Learning
(repositório `Pratica5-DevOps`, Grupo 7). O Desafio 1 (monólito modular, eventos e virtual threads) é a base; o Desafio 2
é a extensão para a AF.

| ID | Requisito | Atendido? | Onde |
|---|---|---|---|
| RF01 | Cadastro e consulta de colaboradores e cursos | ✅ | módulos `aluno` e `catalogo` |
| RF02 | Classificar o nível de competência do colaborador com ML | ✅ (como recomendação personalizada) | módulo `recomendacao` + `services/course-ml` |
| RF03 | Recomendar cursos com informações de documentos institucionais (RAG) | ✅ | recuperação em `services/course-ml` (`domain/rag.py`); geração em `services/ai` (Spring AI) |
| RF04 | Agentes de IA coordenarem orientação e acompanhamento, com autorização do usuário | ✅ | `services/ai` (`AgenteService`): ferramentas só com autorização e com a sessão do usuário |
| RF05 | Acompanhar o andamento das solicitações de treinamento | ✅ | módulo `recomendacao` + RabbitMQ |
| RNF01 | 95% das consultas de classificação em ≤ 2 s, 300 usuários | ✅ medido | p95 254 ms (suíte) / 144 ms (cenário só) |
| RNF02 | Aceitar treinamentos com o ML indisponível | ✅ | outbox + filas duráveis |
| RNF03 | Proteger dados pessoais e controlar acesso | ✅ | JWT em cookie `HttpOnly`, RBAC, validação em duas camadas |
| RNF04 | Evolução independente dos componentes de IA | ✅ | fronteira core ↔ ML por contrato (ADR-002) |
| RNF05 | Custos compatíveis com equipe reduzida | ✅ | um deployável para o core; infraestrutura no mesmo Compose |

**Decisão tomada**: **Alternativa A — monólito modular híbrido** (justificativa no item [a](#a-organização-arquitetural-no-código);
registro formal no [ADR-002](#e-adr-002--manter-o-core-modular-e-isolar-apenas-o-ml)).

### Roteiro da apresentação (sequência obrigatória da AF)

Cada item da sequência pedida aponta para a seção deste README que o sustenta:

| Item | O que apresentar | Seção |
|---|---|---|
| **a)** Equipe: nome completo, RA, projeto, data | Tabela de integrantes no topo; projeto **LevelUp**; data da AF **01/12/2026** | [Integrantes](#-integrantes-do-grupo) |
| **b)** Problema e requisitos | Estudo de caso acima e tabela RF/RNF | [Estudo de caso](#estudo-de-caso-af--devops-e-qa-01122026) |
| **c)** Arquitetura C4 pelo README | Nível 1 (Contexto), 2 (Contêineres) e 3 (Componentes), com limites de implantação | [C4](#b-c4--nível-2-contêineres) |
| **d)** Serviços e módulos implementados | O que cada contêiner (inclusive `ai`) e cada módulo faz | [Serviços](#serviços-implementados) e [Módulos](#dentro-do-core-spring-modulith) |
| **e)** Microsserviços e gateway | O que é microsserviço, onde o nosso aparece, e o papel do gateway | [Microsserviços e gateway](#microsserviços-e-gateway) |
| **f)** Arquitetura hexagonal / limpa | Portas e adaptadores em `recomendacao`, `eventos`, no serviço de ML e a porta `Llm` do serviço de IA | [Arquitetura hexagonal](#arquitetura-hexagonal--portas-e-adaptadores) |
| **g)** Comunicação síncrona e assíncrona | REST × RabbitMQ com as justificativas | [Comunicação](#c-comunicação-arquitetural) |
| **h)** Limitações | O que não está pronto e os trade-offs | [Limitações](#h-limitações) |
| **i)** Considerações finais | Síntese da decisão e evidências | [Considerações finais](#i-considerações-finais) |

A divisão dos requisitos por integrante (2 cada) está em [Divisão de requisitos por integrante](#divisão-de-requisitos-por-integrante--2-por-integrante).

### O que mudou no repositório

| Área | Mudança | Onde |
|---|---|---|
| Catálogo | `Curso` deixou de ser uma cópia por matrícula e virou o **catálogo compartilhado** (8.092 cursos do dataset). `Matricula` passou a guardar o que é do aluno: `status`, `notaFinal`, `avaliacao` (1–5) e `dataConclusao`. | módulo `catalogo`, `V2__catalogo.sql` |
| Matrícula | O aluno se matricula por `cursoId`, numa listagem com filtros combináveis: **várias categorias** ao mesmo tempo (`GET /cursos?categorias=a&categorias=b`, mais `semCategoria=true`), **Recomendados** (os cursos que o recomendador escolheu para o aluno: até 100, na proporção do interesse por área, paginados de 12 em 12) e busca por título (no servidor, em todo o catálogo). Cursos em que o aluno já tem matrícula levam um marcador no cartão ("Já matriculado", "Concluído", "Reprovado"). O mesmo filtro de categorias existe em "Minhas matrículas". | `POST /alunos/{id}/matriculas`, `GET /cursos` |
| Recomendação | Módulo novo e **profundo**: `recomendarPara`, `solicitarTreinamento` e `listarTreinamentos`. Os 3 cursos bônus da regra "concluiu, ganhou 3" agora são cursos reais recomendados. | módulo `recomendacao` |
| Serviço de ML | FastAPI + scikit-learn: recomendação por **rating** (cold start) e por **conteúdo** (categorias dos cursos com que o aluno interagiu); treinamento assíncrono com status. | `services/course-ml/` |
| Eventos | Módulo `eventos`: único que fala com o RabbitMQ, por **outbox transacional** (`eventos_outbox`, migração V3): o evento é gravado na mesma transação da operação e publicado em segundo plano. | módulo `eventos` |
| Service discovery | Core e **course-ml** se registram no Consul; o gateway e o core resolvem os serviços por lá. | `ConsulCatalog`, `ConsulRegistration`, `app/infra/consul.py` |
| Borda | Gateway dedicado com JWT e **RBAC** (`ALUNO`/`ADMIN`); sessão do navegador por **cookie HttpOnly**; Consul para descoberta. | `services/gateway/`, `SecurityConfig` |
| **Dependências do ML** | `pyproject.toml` + `uv.lock` para desenvolvimento; `requirements.txt` gerado do lock (`uv export`) é o que a imagem instala com `pip`. | `services/course-ml/` |
| Schema | Flyway (`V1__baseline.sql`, `V2__catalogo.sql`) e `ddl-auto=validate`. | `db/migration/` |

### a) Organização arquitetural no código

**Decisão: Alternativa A — Monólito modular híbrido.** O core (alunos, catálogo, matrícula, progressão,
gamificação) continua num único deployável Spring Modulith; só o que varia por conta própria vira serviço —
o ML, em Python. Gateway e Consul são infraestrutura de borda, não decomposição funcional.

| Critério | Como a decisão responde |
|---|---|
| **Modularidade** | Fronteiras verificadas em build (`ModularityTests`): `catalogo`, `recomendacao` e `eventos` só são alcançados pelas interfaces nomeadas (`catalogo::cursos`, `recomendacao::recomendacoes`). Uma dependência não declarada falha o build. |
| **Acoplamento** | `matricula` não sabe que existe ML nem RabbitMQ: chama `RecomendacaoService` e publica `ApplicationEvent`s. O serviço de ML só conhece o contrato de mensagens (ids, nunca entidades). |
| **Escalabilidade** | O ML tem carga e linguagem próprias e escala isolado (RNF01/RNF04). O core escala por réplica registrada no Consul. |
| **Manutenção** | Um repositório, um pipeline de build para o core, testes de fronteira automatizados. O módulo `recomendacao` tem duas implementações no mesmo seam (ML e rating), o que o torna testável sem o serviço de ML no ar. |
| **Complexidade operacional** | Nenhuma transação distribuída, nenhum saga, um banco só no core. Em troca de quatro containers a mais (gateway, ML, RabbitMQ, Consul), ganha-se a fronteira que RNF04 exige. |

**Por que não a Alternativa B (microsserviços):** decompor cadastro, matrícula, progressão e gamificação em
serviços criaria consistência distribuída onde hoje há uma transação local (`concluir` atualiza matrícula, progresso,
voucher, ranking e conquistas atomicamente). Nenhum requisito pede escalas diferentes para essas capacidades.

### b) C4 — Níveis 1, 2 e 3

#### C4 — Nível 1 (Contexto)

```mermaid
flowchart TB
    aluno(["👤 Aluno (colaborador)"])
    admin(["🛡️ Administrador"])
    sistema["📄 LevelUp<br/>Plataforma de aprendizagem gamificada<br/>com recomendação por ML"]

    aluno -->|"cadstra-se, matricula-se, conclui cursos,<br/>avalia, pede treinamento"| sistema
    admin -->|"lista alunos, opera os serviços de ML e IA"| sistema
    sistema -->|"recomenda cursos, orienta estudos,<br/>concede recompensas, mostra ranking e treinamentos"| aluno

    llm["🧠 Gemini (Google GenAI)<br/>serviço externo de LLM"]
    sistema -->|"gera orientação e responde ao assistente<br/>(Spring AI, pela chave GEMINI_API_KEY)"| llm
```

**Leitura**: as pessoas usam o sistema pelo navegador. Há **um** sistema externo: o Gemini, provedor da LLM, chamado
só pelo serviço de IA — e só com o que o usuário autorizou compartilhar. O dataset de cursos e os documentos
institucionais são arquivos versionados, não serviços.

#### C4 — Nível 2 (Contêineres)


```mermaid
flowchart TB
    aluno(["👤 Aluno"])
    admin(["🛡️ Administrador"])

    subgraph borda["Limite de implantação: borda (Docker Compose)"]
        spa["🖥️ SPA React [client]<br/>React 19 + Vite"]
        gw["🚪 API Gateway [services/gateway]<br/>Spring Cloud Gateway · JWT · RBAC"]
        consul[("🗄️ Consul<br/>service discovery")]
    end

    subgraph core["Limite de implantação: core (Monólito Modular)"]
        app["☕ Core — Monólito Modular [api]<br/>Spring Boot 4.1 · Modulith<br/>aluno · catalogo · matricula · recomendacao<br/>progressao · voucher · ranking · conquistas · eventos"]
        pg[("🗄️ PostgreSQL 16<br/>alunos · cursos · matriculas · treinamentos<br/>read models · event_publication · eventos_outbox")]
    end

    subgraph ml["Limite de implantação: IA (evolui independente — RNF04)"]
        courseml["🧠 course-ml [services/course-ml]<br/>FastAPI · scikit-learn · pandas · SQLAlchemy<br/>RAG: recuperação nos documentos"]
        sqlite[("🗄️ SQLite<br/>sinais · treinamentos")]
        modelo[("📦 model.joblib")]
        docs[("📄 data/documentos/*.md<br/>documentos institucionais")]
        ia["🤖 ai [services/ai]<br/>Spring Boot + Spring AI<br/>orientação e agente autorizado"]
    end

    llm["🧠 Gemini (Google GenAI)<br/>LLM externa · modelo por AI_MODEL"]

    mq[("🐰 RabbitMQ<br/>curso.eventos · ml.eventos · dlx")]

    aluno --> spa
    admin --> spa
    spa -->|"REST /api — cookie HttpOnly de sessão"| gw
    gw -->|"consulta instâncias de gamificacao e course-ml"| consul
    app -. "registra + TTL heartbeat" .-> consul
    courseml -. "registra + TTL heartbeat" .-> consul
    gw -->|"REST lb://gamificacao (prefixo /api removido)"| app
    gw -->|"REST lb://course-ml · /api/ml/** (só ADMIN)"| courseml
    gw -->|"REST lb://ai · /api/ai/** (sessão obrigatória)"| ia
    ia -->|"REST com a credencial do usuário<br/>perfil, recomendações, matrículas, treinamentos"| app
    ia -->|"REST /rag/busca<br/>trechos dos documentos"| courseml
    ia -->|"HTTPS · Spring AI<br/>gera texto"| llm
    courseml --> docs
    app --> pg
    app -->|"consulta course-ml no Consul; REST síncrono · timeout 800 ms<br/>GET /recommendations/{alunoId}"| courseml
    app -->|"1) grava na mesma transação (outbox)<br/>2) publica em segundo plano: matricula.* · curso.* · avaliacao.* · treinamento.solicitado"| mq
    mq -->|"consome"| courseml
    courseml -->|"publica treinamento.status"| mq
    mq -->|"consome (atualiza status)"| app
    courseml --> sqlite
    courseml --> modelo
    ia -. "registra + TTL heartbeat" .-> consul
```

**Leitura do diagrama** (três limites de implantação independentes):
- **Borda** — o gateway é o único ponto público; o core não é alcançável pelo navegador. Ele descobre o core e o
  serviço de ML pelo Consul (todos os serviços se registram nele).
- **Core** — um único deployável com sete módulos de negócio e o módulo de eventos; PostgreSQL é banco dele.
- **IA** — dois serviços com dados próprios: `course-ml` (SQLite + artifacto; recomendação e a **recuperação** do
  RAG) e `ai` (Spring AI; a **geração** de texto e o agente). O limite cresceu sem tocar o core: é o RNF04 na prática.

#### C4 — Nível 3 (Componentes) — core

```mermaid
flowchart TB
    subgraph core["Core — Monólito Modular (api)"]
        direction TB
        subgraph borda["Adaptadores de entrada (driving)"]
            ctrlRest["Controllers REST<br/>aluno · catalogo · matricula · recomendacao · ranking · conquistas · voucher"]
            rabbitIn["TreinamentoStatusRabbitListener"]
            security["SecurityConfig + AlunoOwnershipInterceptor<br/>(JWT, RBAC, dono do recurso)"]
        end
        subgraph dominio["Módulos de negócio (núcleo)"]
            mAluno["aluno<br/>JwtIssuer · AdminInitializer"]
            mCatalogo["catalogo<br/>CursoService"]
            mMatricula["matricula<br/>Matrícula · Conclusão · Recompensas"]
            mRecomendacao["recomendacao<br/>RecomendacaoService · Treinamento"]
            mOutros["progressao · voucher · ranking · conquistas"]
            mEventos["eventos<br/>OutboxService · EventosDeNegocioListener"]
        end
        subgraph infra["Adaptadores de saída (driven)"]
            jpa["Repositórios JPA"]
            mlClient["MlFonteDeRecomendacao<br/>(HTTP + Consul)"]
            rabbitOut["EventosExternosPublisher<br/>(RabbitMQ)"]
        end
        ctrlRest --> dominio
        rabbitIn --> mRecomendacao
        mMatricula --> mCatalogo
        mMatricula --> mRecomendacao
        mMatricula --> mEventos
        mCatalogo --> mEventos
        mRecomendacao --> mEventos
        mRecomendacao --> mlClient
        dominio --> jpa
        mEventos --> rabbitOut
    end
    pg[("PostgreSQL")]
    ml["course-ml"]
    mq["RabbitMQ"]

    jpa --> pg
    mlClient --> ml
    rabbitOut --> mq
```

**Leitura**: a seta entre módulos segue as dependências declaradas (`ModularityTests` falha o build se uma aparecer
sem declaração): `matricula` → `catalogo` e `recomendacao`; `recomendacao` → `catalogo`; `eventos` observa os três.
Nenhum módulo de negócio fala com RabbitMQ ou com o serviço de ML — só `eventos` e `recomendacao` (pelo adaptador).

#### C4 — Nível 3 (Componentes) — serviço de ML

```mermaid
flowchart TB
    subgraph ml["course-ml (FastAPI)"]
        direction TB
        api["api/<br/>routes_recommendations · routes_training · routes_internal · deps (X-Internal-Key)"]
        rabbit["infra/rabbit.py<br/>consumo de curso.sinais e ml.treinamento · publicação de treinamento.status"]
        jobs["infra/jobs.py<br/>GerenciadorTreinamentos (treino em segundo plano)"]
        dom["domain/<br/>Recomendador · ModeloConteudo · treinar · sinais · dataset (puro, sem IO)"]
        store["infra/<br/>db (SQLAlchemy/SQLite) · model_store (joblib) · consul"]
    end
    core["Core (Spring Boot)"]
    mq["RabbitMQ"]
    sqlite[("SQLite + model.joblib")]

    core -->|"REST GET /recommendations"| api
    mq -->|"sinais · treinamento.solicitado"| rabbit
    rabbit --> dom
    rabbit --> jobs
    api --> dom
    api --> jobs
    jobs --> dom
    api --> store
    dom --> store
    rabbit -->|"treinamento.status"| mq
```

**Leitura**: `domain/` é o núcleo — funções puras testáveis sem FastAPI, rede ou banco; `api/` e `infra/rabbit.py` são
entradas; `infra/` (banco, modelo, Consul) são saídas. A mesma separação de portas e adaptadores do core.

#### C4 — Nível 3 (Componentes) — serviço de IA

```mermaid
flowchart TB
    subgraph ia["ai (Spring Boot + Spring AI)"]
        direction TB
        entrada["POST /orientacao · POST /agente (controllers)"]
        portaLlm["«interface» Llm<br/>gerar(sistema, usuario) · modelo()"]
        adaptSpring["SpringAiLlm<br/>(Spring AI ChatClient · Gemini)"]
        adaptAusencia["LlmIndisponivel<br/>(sem chave: resposta vazia)"]
        servicos["OrientacaoService · AgenteService<br/>(FerramentasDoAluno: @Tool)"]
        clientes["CoreClient (lb://gamificacao, credencial do usuário)<br/>MlClient (lb://course-ml, /rag/busca)"]
        consulCat["ConsulCatalog + DescobertaInterceptor"]
    end
    core["Core (Spring Boot)"]
    ml["course-ml"]
    llm["Gemini (Google GenAI)"]

    entrada --> servicos
    servicos --> clientes
    clientes --> consulCat
    servicos --> portaLlm
    portaLlm --> adaptSpring
    portaLlm --> adaptAusencia
    adaptSpring --> llm
    consulCat --> core
    consulCat --> ml
```

**Leitura**: a porta `Llm` tem dois adaptadores (Spring AI e "ausência"), e o código de orientação e do agente só a
ela fala — trocar Gemini por outro provedor é trocar o starter, sem tocar em `OrientacaoService` ou `AgenteService`.

#### C4 — fontes PlantUML

Os três níveis também estão em **C4-PlantUML** (padrão de documentação C4), em `docs/arquitetura/c4/`:
`1-contexto.puml`, `2-containers.puml`, `3a-componentes-core.puml`, `3b-componentes-ml.puml`, `3c-componentes-ai.puml`. Para gerar as imagens:
`docker run --rm -v docs/arquitetura/c4:/data plantuml/plantuml -tpng /data/*.puml` (ou o plugin PlantUML do IntelliJ).



### Serviços implementados

| Contêiner | Tecnologia | Responsabilidade | Estado |
|---|---|---|---|
| **`client`** | React 19 + Vite + TypeScript | Interface: dashboard, catálogo (filtros por categorias, "Sem categoria", "Recomendados", busca), "Para você", "Minhas matrículas" (filtro por categoria, avaliação por estrelas), "Treinamentos" | ✅ |
| **`gateway`** | Spring Cloud Gateway (WebMVC) + Spring Security | Única entrada pública (`/api/**`): autentica o JWT (header ou cookie), aplica RBAC na rota `/api/ml/**`, resolve os serviços no Consul, remove o prefixo `/api`, expõe o Swagger | ✅ |
| **`api`** (core) | Spring Boot 4.1 + Spring Modulith + JPA + AMQP + Flyway | Todo o negócio em módulos: aluno, catálogo, matrícula, recomendação, eventos (outbox), progressão, voucher, ranking, conquistas | ✅ |
| **`course-ml`** | FastAPI + scikit-learn + pandas + SQLAlchemy + aio-pika | Recomendação (rating bayesiano, conteúdo e **RAG**), treinamento do modelo em segundo plano, registro no Consul | ✅ |
| **`postgres`** | PostgreSQL 16 | Banco do core (alunos, catálogo, matrículas, treinamentos, read models, outbox) | ✅ |
| **`rabbitmq`** | RabbitMQ 4 | Eventos entre core e ML; filas duráveis com DLQ | ✅ |
| **`consul`** | HashiCorp Consul | Descoberta de serviço: `gamificacao`, `course-ml`, `gateway` | ✅ |
| **`ai`** | Spring Boot 4.1 + **Spring AI** (Gemini) | Geração da orientação de estudo (sobre o RAG) e agente com ferramentas autorizadas; chama o core com a credencial do usuário | ✅ |
| RAG (documentos institucionais) | `course-ml` (recuperação) + `ai` (geração) | Cursos citados nos documentos relevantes vêm primeiro na recomendação; orientação cita os trechos | ✅ |

### Microsserviços e gateway

**O que caracteriza um microsserviço**: um serviço com processo e banco próprios, implantado e escalado de forma
independente, que se comunica com os demais por contrato (API ou mensagem) e não compartilha código nem esquema.

**Onde isso existe aqui**: a solução é um **híbrido**. Um único microsserviço foi extraído — `course-ml` — porque
atende aos três critérios: linguagem própria (Python), banco próprio (SQLite + `model.joblib`) e ciclo de vida próprio
(modelo retreinado sem recompilar o core). Tudo o mais ficou num monólito modular por uma decisão consciente: separar
cadastro, matrícula e progressão em microsserviços criaria transações distribuídas onde hoje há uma transação local
(`concluir` atualiza matrícula, progresso, voucher, ranking e conquistas atomicamente) — custo que nenhum requisito
pagava.

**O papel do gateway nesta arquitetura**:

| Papel | Como está implementado |
|---|---|
| Ponto de entrada único | O core não é exposto ao navegador; só o gateway publica a porta `8000` |
| Autenticação | Valida assinatura e expiração do JWT (HS256, segredo compartilhado com o core); aceita `Authorization: Bearer` ou cookie `HttpOnly` |
| Autorização de borda | `/api/ml/**` só para `ROLE_ADMIN`; o restante é autorizado no core por dono do recurso |
| Descoberta e balanceamento | Rotas `lb://gamificacao` e `lb://course-ml` resolvidas no Consul — subir outra instância do core é só registrar |
| Tradução de endereço | `StripPrefix=1` remove `/api`; o core serve `/alunos`, o cliente chama `/api/alunos` |
| Erros como JSON | `401` sem sessão, `403` sem papel, `503` se o serviço estiver fora ou sem instâncias |
| Documentação | `/api/swagger` (Swagger UI do core) e `/api/ml/docs` (do ML, só `ADMIN`) |

**Por que não é uma arquitetura de microsserviços completa**: RNF05 (equipe reduzida). Cada serviço a mais é um
pipeline, um esquema, um monitoramento e uma falha possível. A fronteira foi aberta apenas onde RNF04 exige
(evolução independente da IA). O ADR-002 registra o trade-off.

### Arquitetura hexagonal (portas e adaptadores)

Na arquitetura hexagonal o **núcleo** (regras de negócio) não conhece REST, banco, broker nem HTTP; ele só conhece
**portas** (interfaces), e os **adaptadores** implementam essas portas para cada tecnologia. Adaptadores de entrada
(*driving*) chamam o núcleo; de saída (*driven*) são chamados por ele.

**Onde isso aparece no core — módulo `recomendacao`:**

```text
                 driving (entrada)                          núcleo                          driven (saída)
┌──────────────────────────────────┐   ┌──────────────────────────────┐   ┌─────────────────────────────────┐
│ RecomendacaoController (REST)    │   │ RecomendacaoService           │   │ FonteDeRecomendacao  (porta)     │
│ MatriculaController (REST)       │──▶│  recomendarPara()             │──▶│  ├─ MlFonteDeRecomendacao (HTTP) │
│ TreinamentoStatusListener        │   │  solicitarTreinamento()       │   │  └─ RatingFonteDeRecomendacao    │
│  (evento vindo do RabbitMQ)      │   │  registrarStatusTreinamento() │   │ CursoService (porta `cursos`)     │
└──────────────────────────────────┘   └──────────────────────────────┘   │ TreinamentoRepository (JPA)       │
                                                                         └─────────────────────────────────┘
```

- A **porta** `FonteDeRecomendacao` tem **dois adaptadores**: o serviço de ML e o ranking local por rating. O núcleo
  não sabe qual respondeu; é isso que torna o fallback transparente e permite testar `RecomendacaoService` sem o ML.
- Um seam com um único adaptador seria hipotético; com dois, é real — e é o que o código tem.

**No módulo `eventos`**: os módulos de negócio publicam eventos de domínio pelo `ApplicationEventPublisher` (porta
in-process). O adaptador de saída (`EventosExternosPublisher`) é o único que conhece RabbitMQ. Trocar o broker é trocar
um adaptador.

**Regras puras**: `Matricula.conclui()` (nota > 7), `PoliticaProgressao` e `ResultadoProgressao` são Java puro, sem
Spring nem JPA — testados em unidade. No serviço de ML, `app/domain/` (recomendador, treinamento, sinais, dataset) não
importa FastAPI nem SQLAlchemy.

**Onde não é estrito** (honestidade): as entidades são anotadas com JPA e os serviços falam direto com os repositórios
em vez de por portas de persistência — um atalho comum em monólitos modulares, aceito porque a modularidade é
garantida pelas fronteiras do Modulith e não pela inversão de toda dependência.

### c) Comunicação arquitetural

| Interação | Canal | Por quê |
|---|---|---|
| Login, cadastro, logout | **REST** | Resposta imediata; o token (ou o cookie) precisa voltar na hora. |
| Listar/consultar cursos, matricular, concluir | **REST** | Comando ou consulta do usuário com retorno síncrono. |
| **Recomendações** (`GET /recommendations/{alunoId}`) | **REST síncrono** | Está no caminho da recompensa e da tela; o ML responde em milissegundos com vetores pré-computados. O endereço vem do **Consul**. **Timeout de 800 ms** e, sem resposta, o core cai no ranking local por rating: o ML fora do ar nunca derruba matrícula ou conclusão. |
| Consultar status de um treinamento | **REST** (consulta) | O aluno acompanha o andamento (RF05) lendo o que o core já sabe — funciona até com o ML fora do ar. |
| **Sinais de interesse**: `matricula.criada`, `curso.detalhado`, `curso.concluido`, `avaliacao.registrada` | **RabbitMQ (via outbox)** | Ninguém espera resposta. São insumo para o modelo. Gravados na transação da operação e publicados em segundo plano. |
| **Solicitar treinamento** (`treinamento.solicitado`) | **RabbitMQ (via outbox)** | Treinar leva segundos; a resposta ao usuário é `202 Accepted`. Com o ML **ou o broker** fora do ar a solicitação é registrada e processada quando voltam — **RNF02**. |
| **Progresso do treinamento** (`treinamento.status`) | **RabbitMQ** | O ML publica `QUEUED → RUNNING → DONE/FAILED`; o core atualiza o status sem que o ML precise conhecer o core. |

**Os quatro critérios pedidos**, cada um com a decisão que ele determina:

| Critério | O que ele determina nesta arquitetura |
|---|---|
| **Tempo de processamento** | Operação longa (treinar o modelo: refaz TF-IDF + SVD sobre 8 mil cursos) nunca fica no caminho da requisição — vira comando assíncrono no RabbitMQ. Recomendação é curta (vetores pré-computados), então pode ser REST. |
| **Necessidade de resposta imediata** | Login, matrícula, conclusão e a própria recomendação precisam devolver algo ao usuário agora → REST. Sinal de interesse e progresso de treino não têm quem esteja esperando → RabbitMQ. |
| **Desacoplamento** | Sinais chegam ao ML sem o core conhecer o serviço (publica no exchange); o status do treino volta sem o ML conhecer o core. Quem produz não sabe quem consome, e o core compila sem o Python. |
| **Tratamento de falhas** | No REST, timeout curto + fallback local (ML fora não derruba o core). No RabbitMQ, outbox transacional (evento confirmado nunca se perde), filas duráveis, DLQ e consumidores idempotentes. |

**Tratamento de falhas (detalhe):**
- **Outbox transacional** (`eventos_outbox`): o evento externo é gravado **na mesma transação** da operação de
  negócio (`registrar` só funciona dentro dela). Um publicador em segundo plano envia ao RabbitMQ o que ainda não
  foi enviado e só então marca a linha; com o broker fora do ar a linha fica e é reenviada a cada segundo. A
  operação desfeita não deixa evento; a operação confirmada sempre deixa. Entrega é **pelo menos uma vez**, por isso
  os consumidores são idempotentes (sinal por aluno/curso/tipo; treinamento por `jobId`).
- Filas duráveis com dead-letter exchange (`dlx`): mensagem rejeitada vai para a DLQ em vez de voltar em loop; o
  consumidor do core não reenfileira mensagem inválida.
- O cliente HTTP do ML tem timeout curto e fallback local por rating.

### d) ASRs — requisitos arquiteturalmente significativos

| ASR | Requisito | Como influencia a arquitetura |
|---|---|---|
| **ASR-2.1** Classificação em ≤ 2 s para 95% das consultas, 300 usuários simultâneos | **RNF01** | **Escala e integração.** O ML é um serviço à parte com vetores pré-computados e carga isolada do core. A chamada é síncrona com timeout curto (800 ms) e fallback por rating: o tempo de resposta do core não depende da saúde do ML. O cenário `recomendacoes` do k6 (300 VUs, `p(95) < 2000 ms`) existe para medir isso. |
| **ASR-2.2** Aceitar solicitações de treinamento com o ML indisponível | **RNF02** | **Infraestrutura e falhas.** A solicitação é registrada no core (`QUEUED`) e segue para uma fila durável do RabbitMQ; o comando nunca é uma chamada síncrona ao ML. O status avança por evento quando o ML volta. |
| **ASR-2.3** Evolução independente dos componentes de IA | **RNF04** | **Organização.** A fronteira core ↔ ML é um contrato de mensagens e um endpoint de recomendação; nenhum dos dois lados compartilha esquema de banco, linguagem ou release. O ML pode ser reescrito (ou trocado por um modelo maior) sem recompilar o core. |

### e) ADR-002 — Manter o core modular e isolar apenas o ML

| | |
|---|---|
| **Contexto** | A plataforma passa a recomendar cursos com Machine Learning. A equipe é reduzida e quer evitar complexidade operacional (RNF05), mas o ML exige Python, tem carga própria (RNF01) e precisa evoluir sem parar cadastro e consulta (RNF04). Solicitações de treinamento têm de ser aceitas com o ML fora do ar (RNF02). |
| **Decisão** | Manter as funcionalidades de negócio num **Monólito Modular** (Spring Modulith) e extrair **apenas o serviço de ML** (FastAPI + scikit-learn), comunicado por **REST síncrono** (recomendação, com fallback local) e **RabbitMQ** (sinais, treinamento e seu progresso), com **outbox transacional** para os eventos que saem do core. Um **gateway dedicado** com JWT/RBAC e **Consul** (core, gateway e ML registrados) formam a borda. |
| **Justificativa** | Mantém as transações locais e um único pipeline para o core; dá ao ML linguagem, escala e release próprios; o fallback por rating e a fila durável garantem que a indisponibilidade do ML não afete as funcionalidades centrais. |
| **Consequência / trade-off** | Nenhum evento confirmado se perde: com o broker fora do ar a operação segue e o evento sai depois (medido: 3 eventos gravados com o RabbitMQ parado foram publicados em ~6 s quando ele voltou). O custo é uma tabela a mais (`eventos_outbox`), uma rodada de publicação a cada segundo e a entrega **pelo menos uma vez** — se o processo cair entre o envio e a marcação, a mensagem pode repetir, então todo consumidor tem de ser idempotente. Além disso, core e ML precisam concordar na declaração das filas (o broker recusa argumentos diferentes) e no contrato de mensagens. |

### Evidência de carga do Desafio 2 (RNF01)

`DESAFIO=2 ./tools/loadtest/run-loadtest.sh` roda a suíte inteira no projeto Compose `pratica5-loadtest` e grava em
`docs/arquitetura/evidencias/desafio2/final/`. Para rodar só este cenário (cerca de 7 minutos no total), acrescente
`CENARIO=recomendacoes`: as evidências vão para `desafio2/recomendacoes/`. O wrapper sobe **postgres + api + course-ml** (e, por dependência,
RabbitMQ e Consul) e **confere que a recomendação vem do ML** antes de medir — sem o serviço, o core cairia no
fallback por rating e o cenário mediria a reserva, não o ML.

**RNF01 — 95% das consultas de classificação em até 2 s, com 300 usuários simultâneos:**

| Cenário | Executor | Requisições (75 s) | p95 | Máx | Falhas | Veredito |
|---|---|---|---|---|---|---|
| `recomendacoes` (`GET /alunos/{id}/recomendacoes?limit=6`) | constant-vus, **300 VUs** | **20.520** (~274 req/s) | **254 ms** | 693 ms | **0%** | ✅ p95 < 2 s |

O caminho medido é o do usuário: k6 → core (JWT, RBAC) → Consul → `course-ml` → resposta. Em 75 s o core registrou
apenas 3 quedas para o fallback. Rodando o cenário sozinho (`CENARIO=recomendacoes`), sem a concorrência dos outros
cenários pela máquina: **21.265 req, p95 144 ms, 0% de falhas**. Isolado (k6 direto no serviço, 300 VUs sem pausa), o `course-ml` sustenta ~1.430 req/s
com p95 de 328 ms.

**Cenários herdados do Desafio 1** (mesma suíte, mesma máquina; servem para comparar, não como meta deste desafio):

| Cenário | p95 Desafio 1 | p95 agora | Observação |
|---|---|---|---|
| `ranking` | 575 ms | 969 ms | ~3,6k req/s entregues (antes ~5k) |
| `dashboard` | 810 ms | 1.139 ms | ~4,3k req/s entregues (antes ~5,8k) |
| `alunos-page` | 413 ms | 5.032 ms | **regressão a investigar** — ver nota |
| `login` | 7.167 ms | 8.275 ms | BCrypt; mesmo comportamento de antes |
| `write-flow` | 30,0 s | 30,0 s | limitado pelo timeout do k6, como antes |

> **Nota sobre `alunos-page`**: com o RBAC, `GET /alunos` passou a ser exclusivo de `ADMIN`, e o cenário foi ajustado
> para entrar como um administrador criado pelo seed. Ficou claramente mais lento que no Desafio 1 (290 req/s contra
> ~1.260) e a causa **não foi isolada**: as hipóteses são a CPU dividida com os contêineres novos (RabbitMQ, Consul,
> course-ml) rodando na mesma máquina durante a suíte, ou a validação do JWT por requisição. O `dashboard` e o
> `ranking` também perderam ~25–40%, o que favorece a primeira hipótese, mas não a prova.

Comandos: `DESAFIO=2 ./run-loadtest.sh` (a porta 5433 do Postgres do harness pode estar ocupada —
`LOADTEST_EXTRA_COMPOSE_FILES="/tmp/portes.yaml"`, com um override de `ports`, desvia sem tocar no Compose do projeto).
A pasta de evidências só é substituída com `LOADTEST_SUBSTITUIR=1`.

### Estratégias e lógica de tratamento dos dados

#### Catálogo (core)

| Decisão | Regra | Motivo |
|---|---|---|
| **Fonte única** | `services/course-ml/data/Online_Courses.csv` (8.824 linhas) alimenta os dois lados: o core pela migração `V2__catalogo.sql` e o serviço de ML direto. | Uma fonte só para os dois lados falarem do mesmo curso. |
| **O que é curso** | Só linhas cuja coluna de índice é um inteiro: 8.092 cursos. As demais são resíduos do arquivo. | Descarta linhas quebradas sem heurística. |
| **Identificador** | `id` = posição da linha entre as válidas (0 a 8.091), **igual nos dois lados** (`tools/build-catalog.py` e `ML_ID_POLICY=posicao`). | A coluna de índice do CSV não é única: o arquivo tem blocos por site com índice recomeçando em 0 (só 4.843 valores distintos). |
| **Campos importados** | `titulo`, `categoria`, `sub_categoria`, `rating` (0–5), `visualizacoes`, `skills`, `nivel`, `duracao`, `url`. | São os que o catálogo mostra e o recomendador usa. |
| **Limpeza** | `rating` vem como `"4.9stars"` → 4.9; `visualizacoes` como `"10,438 "` → 10438; vazios viram `NULL`. | Feita no gerador da migração e no loader do ML com as mesmas regras. |
| **Cursos sem categoria** | 5.273 dos 8.092 não têm categoria no dataset (bloco FutureLearn). Entram com `NULL` e aparecem no filtro **"Sem categoria"**. | Sem essa opção, 65% do catálogo não aparece em nenhum filtro. |
| **Cursos bônus** | A regra "concluiu com nota > 7, ganha 3 cursos" continua na `PoliticaProgressao`; os cursos passaram a ser **reais**, escolhidos pelo recomendador, excluindo os que o aluno já tem. | Antes eram placeholders ("Curso Liberado N"). |

`rating` e `visualizacoes` são usados no core só para ordenar e exibir o catálogo; o cálculo da recomendação é do ML.

**Regenerar o catálogo:** `python3 tools/build-catalog.py` regrava `V2__catalogo.sql`. Rode sempre que o dataset mudar — a migração já aplicada não é reexecutada, então em ambiente com a V2 aplicada é preciso recriar a base (`docker compose down -v`) ou versionar uma migração nova.

#### Recomendação (serviço de ML)

A pergunta é *"quais cursos ainda não cursados pelo aluno fazem mais sentido para ele?"*. Há duas estratégias, escolhidas pela quantidade de histórico, e uma terceira para o meio-termo:

| Estratégia | Quando | Como |
|---|---|---|
| **`RATING`** (cold start) | Aluno sem sinais | Ranking global por **média bayesiana** do rating: `(peso·rating + 10·3,0) / (peso + 10)` com `peso = ln(1 + visualizações)`. Um 4,9 com 50 visualizações não ganha de um 4,7 com 10 mil. Desempate: visualizações, `id`. |
| **`CONTEUDO`** | Aluno com sinais | TF-IDF de `categoria + subcategoria + skills` reduzido a 100 dimensões por `TruncatedSVD`. **Um perfil por área de interesse** (média ponderada dos vetores dos cursos com que o aluno interagiu naquela categoria); cada curso pontua pelo perfil a que mais se parece (cosseno). |
| **`MISTO`** | Histórico insuficiente para preencher a lista | Completa com o ranking por rating. |

**Ordenação dentro de `CONTEUDO`:** `0,7 × similaridade + 0,3 × (rating bayesiano / 5)`. Um curso parecido, mas mal avaliado, fica atrás de um parecido e bem avaliado.

**Diversidade por área:** as vagas são repartidas entre as áreas na proporção do interesse do aluno (repartição por maior resto: a cada vaga escolhe a área que mais a merece) e a lista é intercalada. Quem tem 60% do interesse em Matemática e 40% em Negócios vê ~60/40. Áreas com menos de 5% do interesse não recebem cota própria. Sem isso, os vizinhos mais próximos de um perfil único eram todos da área dominante — e a área minoritária podia ter cosseno ≤ 0 e sumir.

**Sinais e pesos** (o que o aluno fez, recebido pelo RabbitMQ):

| Evento | Peso | Observação |
|---|---|---|
| `curso.detalhado` | 1 | Abriu os detalhes |
| `matricula.criada` | 2 | Matriculou-se (inclui cursos bônus) |
| `curso.concluido` | 3 | Concluiu com nota > 7 |
| `avaliacao.registrada` | 3 × (0,5 + nota/5) | Avaliação 1–5 dada ao concluir: nota 1 pesa 0,8; nota 5 pesa 3 |

Os sinais são **idempotentes** por `(aluno, curso, tipo)`: um evento repetido atualiza, não duplica.

**Treinamento do modelo** (`POST /trainings`, assíncrono): refaz o TF-IDF + SVD e grava `model.joblib`; devolve variância explicada, nº de componentes, de itens e de sinais. O modelo da baseline é treinado na subida, se não houver artefato.

#### RAG — recuperação nos documentos institucionais (RF03)

O RAG foi dividido em **recuperação** (Python, no `course-ml`) e **geração** (Spring AI, no serviço `ai`). Assim cada
parte fica na linguagem e no serviço que já têm o dado, sem um contêiner só para isso.

| Etapa | Onde | Como |
|---|---|---|
| **R** — documentos | `services/course-ml/data/documentos/` | 8 Markdown: sete trilhas de formação (Dados, Segurança, Liderança, Projetos/Ágeis, Cloud/DevOps, Marketing, Finanças) e a política de treinamento. Cada trilha cita cursos pelo título exato do catálogo e tem uma seção "Para quem" com os perfis a que se destina. |
| **R** — indexar | `course-ml/domain/rag.py` | Cada parágrafo vira um trecho (lembrando a seção) e é indexado por **TF-IDF direto** (cosseno), sem redução por SVD. Por trecho, os cursos do catálogo citados literalmente (títulos com 2+ palavras). |
| **R** — expandir a consulta | `rag.py` | O aluno escreve em português ("Desenvolvedor") e o catálogo fala, em grande parte, em inglês. A consulta perde palavras vazias, vai a radicais (junta flexões) e passa por um **léxico de termos de carreira** (desenvolvedor → developer, software, programming, devops…; dados → data, analytics, SQL…). |
| **R** — consultar | `course-ml` | A consulta é o interesse digitado ou, sem ele, a descrição dos cursos com que o aluno interagiu. Devolve os trechos mais parecidos. |
| **AG** — recomendar | `course-ml` | **Só com interesse explícito** os cursos citados vêm primeiro (`estrategia = RAG`, `origem = documento`, motivo "Citado no documento «…» (seção)"). Regras: o documento melhor colocado decide a trilha; dele entram as citações na ordem do documento (fundamentos antes de avançados); só cursos relacionados à consulta; recuperação fraca (cosseno < 0,30, ex.: "idiomas") não reordena. |
| **AG** — gerar | `services/ai` | `POST /api/ai/orientacao` reúne perfil, recomendações (com `origem`) e trechos, e pede ao Gemini uma orientação de 80–160 palavras com a instrução de citar só o que recebeu. |

Por que essas regras: foram calibradas no catálogo real, a partir de resultados errados.

- *Sem SVD*: com 6 documentos, a redução misturava os assuntos ("marketing digital" recuperava a trilha de Dados).
- *Léxico*: "Desenvolvedor" sozinho não casava com nada (a palavra não está nos documentos nem no vocabulário).
- *Só o documento do topo cita cursos*: um trecho bem colocado de outra trilha emprestava cursos de outra área.
- *Só com interesse explícito*: a consulta por perfil junta o texto de vários cursos e casa com trechos por palavras
  genéricas ("analysis", "management"), o que tornava a trilha "topo" arbitrária — o perfil continua atendido pela
  estratégia de conteúdo, e os trechos seguem como contexto para a orientação.

Por que TF-IDF e não embeddings: o corpus é pequeno, os trechos citam cursos pelo nome e a consulta é o próprio
vocabulário do catálogo — casar termos é o que importa aqui, e evita um modelo de embedding no contêiner. Se os
documentos crescerem, o `IndiceRag` é o único lugar a trocar.

**Sem LLM configurada** (`GEMINI_API_KEY` em branco ou falha do fornecedor): a orientação vira um resumo fixo dos
mesmos dados ("…próximos passos sugeridos: curso X (motivo)…") e a resposta marca `geradoPorLlm = false`.

#### O que o core faz com a resposta do ML

O módulo `recomendacao` tem duas fontes no mesmo seam (`FonteDeRecomendacao`), consultadas nesta ordem:

1. **`MlFonteDeRecomendacao`**: chama `GET /recommendations/{alunoId}` no `course-ml`, com timeout de **800 ms**. O endereço vem do **Consul** (`course-ml`), com a URL fixa `app.ml.url` como reserva.
2. **`RatingFonteDeRecomendacao`** (fallback): ranking por rating direto no PostgreSQL, com os critérios do cold start.

A primeira resposta não vazia vence. Em qualquer falha do ML (fora do ar, lento, resposta inválida) a recomendação sai do fallback — o ML nunca derruba matrícula, conclusão ou cadastro. Os `id`s devolvidos são sempre **hidratados no catálogo do core** (título, categoria e rating vêm do PostgreSQL, não do ML): o core continua sendo a fonte da verdade dos cursos.

### Comunicação entre módulos e serviços

#### Dentro do core (Spring Modulith)

Módulos de negócio e o que expõem (verificado por `ModularityTests` no build — dependência não declarada falha o CI):

| Módulo | Responsabilidade | Expõe | Depende de |
|---|---|---|---|
| `aluno` | Cadastro, login, logout, papel (RBAC) | `Aluno`, `AlunoRepository`, `AlunoService`, DTOs | `shared` |
| `catalogo` | Catálogo de cursos | `Curso`; interface nomeada `catalogo::cursos` (`CursoService`) | `shared` |
| `matricula` | Matrícula, conclusão, recompensas | `Matricula`, eventos `MatriculaCriadaEvent`, `CursoConcluidoEvent`, `AvaliacaoRegistradaEvent` | `aluno`, `catalogo`, `recomendacao::recomendacoes`, `voucher`, `progressao` |
| `recomendacao` | Recomendações e treinamentos | `CursoRecomendadoDTO`, `TreinamentoSolicitadoEvent`; interface `recomendacao::recomendacoes` (`RecomendacaoService`) | `catalogo::cursos` |
| `eventos` | **Único que fala com o RabbitMQ** (outbox inclusa) | — (só consome eventos dos outros) | `matricula`, `catalogo`, `recomendacao` |
| `progressao`, `voucher`, `ranking`, `conquistas` | Regras e read models do Desafio 1 | como antes | como antes |
| `shared` | Tipos comuns e infraestrutura de chamada (`JwtIssuer`, `SessaoCookie`, `ConsulCatalog`, `EventoExterno`) | — | — |

**Eventos de domínio (in-process):** quem produz não conhece quem consome. `ApplicationEventPublisher` entrega aos listeners:

| Evento | Consumidores internos | Vai para o RabbitMQ? |
|---|---|---|
| `CursoConcluidoEvent` | `ranking`, `conquistas` (`AFTER_COMMIT`, transação própria) | Sim, como `curso.concluido` |
| `MatriculaCriadaEvent` | — (apenas outbox) | Sim, `matricula.criada` |
| `CursoDetalhadoEvent` | — (apenas outbox) | Sim, `curso.detalhado` |
| `AvaliacaoRegistradaEvent` | — (apenas outbox) | Sim, `avaliacao.registrada` |
| `TreinamentoSolicitadoEvent` | — (apenas outbox) | Sim, `treinamento.solicitado` |

**Regra de fronteira:** só o que interessa ao serviço de ML atravessa a borda. Ranking e conquistas continuam ouvindo os mesmos eventos in-process — nenhum deles sabe que existe broker.

#### Outbox transacional (`eventos_outbox`, migração V3)

1. O listener do módulo `eventos` ouve o evento de domínio **dentro** da transação do negócio e grava a linha na outbox (`registrar` é `MANDATORY`: falha se não houver transação). Operação desfeita → nenhuma linha.
2. `OutboxService.publicarPendentes()` roda a cada segundo: envia ao RabbitMQ as linhas ainda não publicadas e **só então** marca `publicado_em`. Falha de envio deixa a linha para a rodada seguinte (a cada segundo, sem limite de tentativas).
3. Linhas publicadas ficam 24 h como comprovante e são removidas.

Entrega **pelo menos uma vez**: se o processo cair entre o envio e a marcação, a mensagem pode repetir, e por isso os consumidores são idempotentes (sinal por `(aluno, curso, tipo)`; treinamento por `jobId`).

#### Entre core e serviço de ML

| Interação | Canal | Formato |
|---|---|---|
| Recomendação | REST síncrono, via Consul | `GET /recommendations/{alunoId}?limit=6&exclude=…&interesse=…` → `{estrategia, itens[{curso_id, titulo, categoria, rating, motivo, origem}]}` |
| Sinais | RabbitMQ, exchange `curso.eventos` (topic) → fila `curso.sinais` | Envelope `{eventId, eventType, timestamp, payload{alunoId, cursoId, avaliacao}}` |
| Solicitação de treino | RabbitMQ, exchange `curso.eventos` → fila `ml.treinamento` | Envelope com `payload{jobId, alunoId}` |
| Progresso do treino | RabbitMQ, exchange `ml.eventos` (topic) → fila `ml.treinamento.status` | `{jobId, status, detalhe, timestamp}` |

- Filas duráveis com dead-letter exchange `dlx` (fanout) e DLQs; o consumidor do core não reenfileira mensagem inválida.
- Core e ML declaram as mesmas filas com **os mesmos argumentos** (o broker recusa declaração divergente com erro 406).
- O ML só é alcançável pela rede interna: `/internal/*` e `/trainings*` pedem o header `X-Internal-Key` (`ML_INTERNAL_KEY`).

#### Entre cliente, gateway e serviço de IA

| Interação | Canal | Observação |
|---|---|---|
| Cliente → `POST /api/ai/orientacao`, `POST /api/ai/agente` | REST síncrono pelo gateway | O aluno pede e espera a resposta; a LLM leva segundos — por isso é uma ação explícita, nunca no caminho de matrícula ou conclusão |
| `ai` → core (perfil, recomendações, matrículas, treinamentos) | REST síncrono, **com a credencial do usuário** | *token relay*: o cabeçalho `Authorization`/`Cookie` recebido é reenviado sem alteração; o core aplica dono do recurso e papel |
| `ai` → `course-ml` (`/rag/busca`) | REST síncrono | Só a recuperação; as recomendações vêm do core, que já as combina com o ML |
| `ai` → Gemini | HTTPS (Spring AI) | Único ponto por onde dado sai da plataforma; só o estritamente necessário (sem nome, e-mail ou nota) |

Por que REST e não RabbitMQ entre `ai` e core: são leituras curtas no caminho de uma resposta ao usuário, e a
autorização depende de **qual** usuário pediu — a credencial vive na requisição, não numa mensagem.

#### Descoberta de serviço (Consul)

- `api` se registra como `gamificacao`, `course-ml` como `course-ml` e `ai` como `ai`, todos com check TTL (heartbeat a cada 5 s); o gateway se registra como `gateway`.
- O gateway resolve `lb://gamificacao`, `lb://course-ml` e `lb://ai` pelo Consul; o core resolve `course-ml` pelo Consul na chamada de recomendação, com cache de 10 s; o `ai` resolve core e ML pela HTTP API do Consul (`HttpClientConfig.ConsulCatalog`), com endereço de reserva na rede do Compose.
- Consul fora do ar: o core e o ML seguem atendendo (o gateway perde as rotas até o Consul voltar, porque depende dele para achar os serviços).

#### Treinamento — fluxo completo (RF05, RNF02)

```
aluno → POST /api/alunos/{id}/treinamentos → core grava status QUEUED + outbox (mesma transação) → 202
     → publicador envia treinamento.solicitado → fila ml.treinamento → course-ml cria o job (jobId da mensagem)
     → a cada mudança publica treinamento.status → fila ml.treinamento.status → core atualiza o status
aluno → GET /api/alunos/{id}/treinamentos (lê o que o core já sabe: funciona com o ML fora)
```

### Sessão e token: como o JWT atravessa a borda

```
navegador ── POST /api/login {email, senha} ──▶ gateway (rota pública)
         ◀── 200 {aluno…, token} + Set-Cookie: gamificacao_token=<JWT>; HttpOnly; SameSite=Lax; Path=/ ──
                                          core: valida BCrypt, JwtIssuer assina (HS256, segredo JWT_SECRET)

navegador ── GET /api/alunos/{id}/matriculas (cookie vai sozinho) ──▶ gateway
   1. CookieTokenResolver: header Authorization: Bearer (bots, k6) ou cookie; o header tem precedência
   2. valida assinatura e expiração com o MESMO segredo → authorities do claim "roles" (ROLE_ALUNO / ROLE_ADMIN)
   3. rota: /api/ml/** exige ROLE_ADMIN; /api/** genérica segue ao core com o prefixo /api removido
                                          core:
   4. TokenResolver (header ou cookie) + JwtDecoder: valida DE NOVO (quem chega pela rede interna precisa de token)
   5. SecurityConfig: GET /alunos exige ROLE_ADMIN; /login, /logout, /health e cadastro são públicos
   6. AlunoOwnershipInterceptor: em /alunos/{alunoId}/... o alunoId do caminho tem de ser o do token (senão 403);
      ADMIN passa. Id desconhecido responde 403, não 404, para não revelar existência.
```

| Campo do token | Valor | Validade |
|---|---|---|
| `sub` | `alunoId` | `exp` = 8 h (configurável, `JWT_TTL_MINUTES`); o cookie expira junto |
| `roles` | `["ROLE_ALUNO"]` ou `["ROLE_ADMIN"]` | |
| `iss` | `gamificacao` | |
| — | **nunca** nome, e-mail, senha ou RA | Dado pessoal não sai da aplicação |

**Token relay para o agente (RF04):** quando o pedido vai ao serviço de IA, o gateway repassa o cabeçalho
`Authorization` ou `Cookie` recebido, e o serviço de IA reenvia **o mesmo** cabeçalho ao core em cada ferramenta. O
agente não tem credencial própria: a permissão é a do usuário, a cada chamada.

`POST /api/logout` apaga o cookie (público: funciona com a sessão já expirada). O JavaScript nunca lê o token (cookie `HttpOnly`): o cliente guarda só um marcador de "há sessão" e o perfil do aluno, e trata `401` como sessão expirada.

O administrador inicial nasce na primeira subida (`ADMIN_EMAIL`/`ADMIN_PASSWORD`, senha de 12+ caracteres), e o seed do harness cria o seu próprio (`admin.carga@gamificacao.local`).

### Rastreabilidade — requisito → onde está atendido

| Requisito | Como é atendido | Onde |
|---|---|---|
| **RF01** Cadastro e consulta de colaboradores e cursos | `POST/GET /alunos`; catálogo `GET /cursos` (categorias múltiplas, "Sem categoria", busca por título no servidor, paginação) | `aluno`, `catalogo` |
| **RF02** Classificar o nível de competência com ML | Recomendação por conteúdo sobre o histórico do aluno; avaliação 1–5 ao concluir; treinamento do modelo | `recomendacao`, `services/course-ml` |
| **RF03** Recomendar cursos a partir de RAG | Documentos institucionais indexados no `course-ml` (recuperação); cursos citados vêm primeiro; orientação gerada no `ai` (Spring AI) | `services/course-ml/app/domain/rag.py`, `services/ai/.../orientacao` |
| **RF04** Agentes de IA com autorização do usuário | Agente com ferramentas no `ai`; só com `autorizado: true` e com a sessão do usuário (token relay) | `services/ai/.../agente` |
| **RF05** Acompanhar solicitações de treinamento | `POST/GET /alunos/{id}/treinamentos`; status por evento (`QUEUED → RUNNING → DONE/FAILED`) | `recomendacao`, painel "Treinamentos" |
| **RNF01** 95% em ≤ 2 s, 300 usuários | Serviço de ML isolado, vetores pré-computados, timeout + fallback | medido: p95 254 ms (suíte) / 144 ms (cenário só) |
| **RNF02** Aceitar treinos com o ML fora | Solicitação registrada no core + fila durável (via outbox) | `OutboxService`, filas do RabbitMQ |
| **RNF03** Proteger dados e controlar acesso | JWT em cookie `HttpOnly`, RBAC, autorização por dono, validação em duas camadas, só identificadores nas mensagens | `SecurityConfig`, `AlunoOwnershipInterceptor`, gateway |
| **RNF04** Evolução independente da IA | Fronteira core ↔ ML é um contrato (endpoint + mensagens); nada compartilhado além disso | ADR-002 |
| **RNF05** Custo compatível com equipe reduzida | Um único deployável para o core; quatro contêineres de infraestrutura a mais, todos no mesmo Compose | ADR-002 |

### Segurança (RNF03)

- **RBAC**: o JWT carrega o papel (`roles: ["ROLE_ALUNO"]` ou `["ROLE_ADMIN"]`). `ALUNO` só alcança recursos sob
  `/alunos/{alunoId}/...` quando o `alunoId` é o dele (`AlunoOwnershipInterceptor`, 403 caso contrário);
  `ADMIN` lista e consulta qualquer aluno. Um id desconhecido responde 403 para outro aluno, não 404, para não
  revelar se existe.
- **Cookie HttpOnly**: no login e no cadastro o core grava o JWT num cookie `gamificacao_token` (`HttpOnly`,
  `SameSite=Lax`); o JavaScript nunca enxerga o token. `POST /logout` apaga o cookie. Bots e o k6 continuam
  usando `Authorization: Bearer` — o gateway e o core aceitam os dois, com o header tendo precedência.
- **Validação em duas camadas**: o gateway valida a assinatura e a expiração; o core valida de novo, então quem
  alcança a aplicação pela rede interna ainda precisa de um token válido. O segredo (`JWT_SECRET`, 32+ bytes)
  é compartilhado só entre os dois; ausente ou curto, a aplicação não sobe.
- **Serviço de ML**: não é exposto ao navegador. A única rota é `/api/ml/**` (operação, ex.: `/api/ml/health`), restrita a `ADMIN` no gateway; o core o alcança pela rede interna, com endereço resolvido no Consul.
- **Dados nas mensagens**: eventos levam apenas identificadores (`alunoId`, `cursoId`, `avaliacao`); nunca nome,
  e-mail ou senha. A chave interna (`ML_INTERNAL_KEY`) protege os endpoints administrativos do ML, que não é
  exposto pelo gateway.
- **Administrador inicial**: criado na primeira subida a partir de `ADMIN_EMAIL`/`ADMIN_PASSWORD` (12+ caracteres).

### Conferência: cada item da questão, onde está respondido

| Item (pontuação) | O que a questão pede | Onde está | Atendido? |
|---|---|---|---|
| **a)** Organização arquitetural no código (6) | Escolher A, B ou híbrida e justificar por **modularidade, acoplamento, escalabilidade, manutenção e complexidade operacional** | [a)](#a-organização-arquitetural-no-código) — decisão, uma linha na tabela para cada um dos cinco critérios e por que não a Alternativa B | ✅ |
| **b)** C4 nível 2, Contêineres (1) | Aplicações, serviços, bancos, mecanismos de comunicação, integração com **ML, RAG e agentes**, **limites de implantação** | [b)](#b-c4--níveis-1-2-e-3) — três limites de implantação (borda, core, IA); ML, RAG e agentes implementados e desenhados nos seus contêineres | ✅ |
| **c)** Comunicação arquitetural (2) | Quais interações usam REST e quais RabbitMQ, justificando por **tempo de processamento, resposta imediata, desacoplamento e tratamento de falhas** | [c)](#c-comunicação-arquitetural) — tabela por interação + os quatro critérios explícitos | ✅ |
| **d)** Três ASRs (0,5) | Três requisitos da tabela e como cada um influencia **organização, integração, infraestrutura ou segurança** | [d)](#d-asrs--requisitos-arquiteturalmente-significativos) — RNF01 (escala/integração), RNF02 (infraestrutura/falhas), RNF04 (organização) | ✅ |
| **e)** ADR (0,5) | Contexto, decisão, justificativa e **uma** consequência ou trade-off | [e)](#e-adr-002--manter-o-core-modular-e-isolar-apenas-o-ml) | ✅ |

**Cobertura entre proposta e código:** os cinco requisitos funcionais e os cinco RNFs têm implementação e evidência
(ver [Rastreabilidade](#rastreabilidade--requisito--onde-está-atendido)). O que a proposta desenha e o código ainda
não entrega no formato ideal está em [Limitações](#h-limitações).

### Observabilidade: log de requisições

O core registra cada requisição HTTP em `INFO` (`RequestLogFilter`), na frente da cadeia de seguranca — por isso
entram também as respostas `401`/`403` geradas antes de qualquer controller:

```text
INFO  c.e.g.grupo_7.RequestLogFilter : GET /alunos/64ab59a6-…/recomendacoes?limit=6 -> 200 (41 ms)
INFO  c.e.g.grupo_7.RequestLogFilter : POST /login -> 401 (62 ms)
```

Formato: `MÉTODO caminho[?query] -> status (duração)`. Health checks (`/health`, `/actuator/health/**`) ficam fora para
não poluir o log. Ver: `docker compose logs -f api | grep RequestLogFilter`.

### Endpoints do serviço de ML (`course-ml`)

O serviço não é exposto ao navegador: o core o chama pela rede interna (endereço resolvido no Consul) e o gateway só
publica `/api/ml/**` para `ADMIN`. Rotas marcadas com 🔑 exigem o header `X-Internal-Key: <ML_INTERNAL_KEY>` (o core
não precisa dele para recomendar — a rota é aberta; os demais callers são internos). Swagger próprio:
`http://localhost:8000/api/ml/docs` (administrador) ou `http://course-ml:8000/docs` na rede do Compose.

| Método | Rota | Auth | Descrição |
|---|---|---|---|
| GET | `/health` | — | `{"status":"ok","modelo":"baseline"\|"pronto"}` |
| GET | `/recommendations/{aluno_id}?limit=6&exclude=1,2&interesse=texto` | — | Recomendações do aluno (`limit` 1–100; `exclude` = cursos já matriculados; `interesse` = texto livre para o RAG). Cada item traz `origem`: `documento`, `conteudo` ou `rating` |
| GET | `/rag/busca?q=texto&k=4` | — | **RAG**: trechos dos documentos institucionais mais parecidos, com os cursos citados |
| POST | `/internal/signals` | 🔑 | Registra um sinal de interesse (idempotente por aluno/curso/tipo) |
| POST | `/trainings` | 🔑 | Agenda um treinamento → `202` + `Location: /trainings/{job_id}` |
| GET | `/trainings/{job_id}` | 🔑 | Status de um treinamento (`404` se desconhecido) |
| GET | `/trainings?aluno_id=` | 🔑 | Treinamentos (todos, ou de um aluno) |

```jsonc
// GET /recommendations/7f3c…?limit=2
{"estrategia":"CONTEUDO","itens":[
  {"curso_id":416,"titulo":"IBM Data Science Professional Certificate","categoria":"Data Science","rating":4.6,
   "motivo":"Parecido com cursos que você cursou"},
  …]}

// POST /internal/signals            -> 204
{"aluno_id":"…","curso_id":416,"tipo":"MATRICULA","avaliacao":null}
//   tipo: DETALHE | MATRICULA | CONCLUIDO | AVALIACAO (este exige avaliacao 1–5)

// POST /trainings                   -> 202
{"job_id":"…","status":"QUEUED","solicitado_em":"2026-12-01T13:02:18+00:00"}
// GET  /trainings/{job_id}
{"job_id":"…","status":"DONE","solicitado_em":"…","concluido_em":"…",
 "detalhe":"var_explicada=0.678; n_componentes=100; n_itens=8092; n_sinais=3","aluno_id":null}
```

Endpoints do serviço de IA (Spring AI) estão em [visão geral](#visão-geral) e na seção [RAG](#rag--recuperação-nos-documentos-institucionais-rf03).

**Filas que o serviço usa** (contrato com o core, detalhe em [Comunicação](#entre-core-e-serviço-de-ml)): consome
`curso.sinais` e `ml.treinamento`; publica em `ml.treinamento.status`.

### Divisão de requisitos por integrante (2 por integrante)

A AF pede que cada integrante desenvolva **2 requisitos**. A divisão abaixo segue a coesão com o código: cada
requisito aponta para os arquivos que o implementam e para a decisão de arquitetura que o sustenta, para que cada um
apresente o que fez e o porquê.

| Integrante | Requisito | Situação |
|---|---|---|
| **Enzo Yamaoka Borlini** (236774) | RF01 — Cadastro e consulta de colaboradores e cursos | ✅ implementado |
| | RNF03 — Proteção de dados e controle de acesso | ✅ implementado |
| **Giovanne Vieira de Queiroz** (235969) | RF02 — Classificação/recomendação com ML | ✅ implementado |
| | RF05 — Andamento das solicitações de treinamento (+ RNF02) | ✅ implementado |
| **Lucas Marino Tomazeli** (235798) | RF03 — Recomendação com RAG | ✅ implementado (recuperação no `course-ml`, geração no `ai`) |
| | RF04 — Agentes de IA com autorização do usuário | ✅ implementado (`services/ai`, Spring AI) |

#### Enzo — RF01: cadastro e consulta de colaboradores e cursos

**O que foi feito**
- Catálogo de 8.092 cursos importado do dataset pela migração `V2__catalogo.sql`, com id compartilhado com o ML.
- `Curso` deixou de ser uma cópia por matrícula e virou catálogo; `Matricula` passou a guardar status, nota, avaliação e data.
- Endpoints `GET /cursos` (paginação, filtro "ou" por várias categorias, "Sem categoria", busca por título no
  servidor), `GET /cursos/categorias`, `GET /cursos/{id}`, `POST /cursos/{id}/acessos`, matrícula por `cursoId`.
- Front: catálogo com filtros combináveis, "Recomendados", paginação numerada, marcadores "Já matriculado/Concluído",
  filtro por categoria em "Minhas matrículas", seletor de avaliação por estrelas.
- `POST /alunos`, `GET /alunos/{id}`, `GET /alunos/ra/{ra}`, `GET /alunos` (paginado, só `ADMIN`).

**Por quê**
- *Catálogo compartilhado*: antes cada matrícula criava um "curso" próprio (um nome livre), o que impedia recomendar e
  filtrar. Um catálogo único dá identidade ao curso e permite que o ML e o core falem do mesmo id.
- *Id por posição do dataset*: a coluna de índice do CSV não é única (blocos por site); a posição da linha é a mesma
  regra nos dois lados (`tools/build-catalog.py` e `ML_ID_POLICY=posicao`).
- *"Sem categoria"*: 65% dos cursos não têm categoria no dataset — sem essa opção eles sumiriam de qualquer filtro.
- *Busca no servidor*: filtrar só a página carregada não encontrava um curso específico em 8 mil.

**Onde olhar**: `catalogo/` (`CursoService`, `CursoController`, `CursoRepository`), `matricula/model/Matricula.java`,
`client/src/components/features/Catalog.tsx`, `CoursesPanel.tsx`, `hooks/useCursos.ts`.

#### Enzo — RNF03: proteção de dados e controle de acesso

**O que foi feito**
- JWT HS256 emitido no cadastro/login, guardado em cookie `HttpOnly` + `SameSite=Lax`; `POST /logout` apaga o cookie.
- RBAC: `Papel` (`ALUNO`/`ADMIN`) no claim `roles`; `GET /alunos` e `/api/ml/**` só para `ADMIN`.
- Autorização por dono: `AlunoOwnershipInterceptor` — um aluno só alcança `/alunos/{id}/...` se o `id` é o dele (403).
- Validação em duas camadas: o gateway valida o token e o core valida de novo (quem chega pela rede interna também precisa de token).
- O JavaScript nunca lê o token; eventos carregam só identificadores (sem nome, e-mail ou senha).

**Por quê**
- *Cookie `HttpOnly`* em vez de `localStorage`: um XSS no cliente não rouba a sessão.
- *Duas camadas*: o gateway é a borda, mas não é a única porta — o core também é alcançável na rede interna.
- *403 em vez de 404* para recurso de outro aluno: não revela se o aluno existe.
- *Token mínimo*: só `sub`, `roles`, `iss` e `exp`; dado pessoal não sai da aplicação.

**Onde olhar**: `SecurityConfig`, `TokenResolver`, `AlunoOwnershipInterceptor`, `shared/JwtIssuer.java`,
`shared/SessaoCookie.java`, `services/gateway/…/security/`, testes `MatriculaFlowIntegrationTest` (401/403/cookie).

#### Giovanne — RF02: classificação/recomendação com ML

**O que foi feito**
- Serviço `course-ml` (FastAPI + scikit-learn + pandas + SQLAlchemy): cold start por rating bayesiano; com histórico,
  um perfil por área de interesse (TF-IDF + SVD) e lista proporcional ao interesse; mistura 70% similaridade / 30% rating.
- No core, módulo `recomendacao` com a porta `FonteDeRecomendacao` e dois adaptadores (ML e rating), timeout de 800 ms.
- Sinais de interesse emitidos pelo core (detalhe, matrícula, conclusão, avaliação 1–5) e enviados pelo RabbitMQ.
- "Para você" no dashboard e "Recomendados" no catálogo (até 100, paginados).
- Cursos bônus da gamificação ("concluiu, ganhou 3") passaram a ser cursos reais recomendados.

**Por quê**
- *Python à parte*: ML vive em Python; manter no core amarraria o ciclo de vida da IA ao do negócio (RNF04).
- *Fallback por rating*: a recomendação está no caminho da recompensa; o ML fora não pode derrubar matrícula nem conclusão.
- *Perfil por área*: um perfil único fazia a área dominante ocupar a lista inteira e a área minoritária sumir.
- *Rating bayesiano* no cold start: um 4,9 com 50 visualizações não deve ganhar de um 4,7 com 10 mil.

**Onde olhar**: `services/course-ml/app/domain/recommender.py`, `recomendacao/service/*`, `RecomendacaoServiceTest`,
`FontesDeRecomendacaoTest`, `client/.../RecomendacoesPanel.tsx`, carga `tools/loadtest/recomendacoes.ts`.

#### Giovanne — RF05: andamento das treinamentos (com RNF02)

**O que foi feito**
- `POST /alunos/{id}/treinamentos` → `202 QUEUED`; `GET /alunos/{id}/treinamentos` mostra `QUEUED → RUNNING → DONE/FAILED`.
- Comando `treinamento.solicitado` pelo RabbitMQ; o ML publica `treinamento.status`; o core atualiza o status por evento.
- **Outbox transacional** (`eventos_outbox`): o evento é gravado na mesma transação da operação e publicado em segundo plano.
- Consul para descoberta do ML; gateway dedicado com as rotas `/api/**` e `/api/ml/**`; wrapper do harness sobe o ML e
  confere que a recomendação vem dele.

**Por quê**
- *Assíncrono*: treinar leva segundos; o usuário não espera — responde `202` e acompanha.
- *Outbox*: o commit da operação e o evento têm de acontecer juntos ou nenhum; sem outbox, um commit seguido de queda do
  broker perderia o evento (entrega "pelo menos uma vez", consumidores idempotentes).
- *Status por evento*: o ML não precisa conhecer o core para avisar que terminou.
- *Status lido do core*: o aluno consulta o que o core já sabe — funciona até com o ML fora (RNF02).

**Onde olhar**: `recomendacao/` (`Treinamento`, `TreinamentoStatusListener`), `eventos/` (`OutboxService`,
`EventosRabbitConfig`), `OutboxIntegrationTest`, `TreinamentosPanel.tsx`, `tools/loadtest/run-loadtest.sh`.

#### Lucas — RF03: recomendação com RAG

**O que foi feito**
- `services/course-ml/app/domain/rag.py`: carrega os documentos institucionais (`data/documentos/*.md`: sete trilhas de
  formação — Dados, Segurança, Liderança, Projetos/Ágeis, Cloud/DevOps, Marketing, Finanças — e a política de
  treinamento), divide em trechos com a seção, indexa por TF-IDF direto, expande a consulta por radicais e por um
  léxico de termos de carreira, e identifica os cursos do catálogo citados em cada trecho.
- Recomendação: com um interesse explícito, os cursos citados no documento mais aderente vêm primeiro
  (`estrategia = RAG`, `origem = documento`), na ordem do documento. O core repassa o parâmetro `interesse` e expõe `origem`.
- `GET /rag/busca?q=` no ML para demonstrar a recuperação; Swagger em `/api/ml/docs`.
- Índice refeito a cada treinamento; artefato de versão anterior é descartado (formato versionado).
- Checar na demonstração: "Desenvolvedor" → Trilha de Cloud e DevOps; "quero liderar equipes" → Liderança;
  "marketing digital" → Marketing; sem interesse → cursos pelo histórico.

**Por quê**
- *RAG no serviço de ML*: a recuperação é busca vetorial sobre o mesmo vocabulário do catálogo — reaproveita
  TF-IDF/SVD, não cria contêiner nem contrato novo, e mantém a recomendação em um lugar só (RNF04: o core não muda).
- *TF-IDF em vez de embeddings*: corpus pequeno, trechos que citam cursos pelo nome, consulta no vocabulário do
  catálogo; casar termos é o que importa e evita um modelo de embedding no contêiner.
- *Regras calibradas em resultados errados*: o SVD misturava assuntos, "Desenvolvedor" não casava com nada e a
  consulta por perfil escolhia a trilha errada — cada regra (léxico, documento do topo, só com interesse) veio de um
  desses casos.
- *Geração separada*: a parte de LLM fica no serviço `ai` (Spring AI), onde ela pertence.

**Onde olhar**: `services/course-ml/app/domain/rag.py`, `recommender.py` (`recuperar_documentos`, `_cursos_dos_documentos`),
`api/routes_recommendations.py`, `data/documentos/`, testes `tests/test_rag.py`; no core, `MlFonteDeRecomendacao`
(`interesse`, `origem`) e `MatriculaController` (`interesse`).

#### Lucas — RF04: agente de IA com autorização do usuário (e geração da orientação)

**O que foi feito**
- Serviço `services/ai` (Spring Boot + **Spring AI**), registrado no Consul como `ai`, exposto pelo gateway em
  `/api/ai/**` com sessão obrigatória.
- **LLM segregada**: a interface `Llm` é a única porta para a IA generativa; o adaptador `SpringAiLlm` chama o Spring AI
  `ChatClient`; provedor Gemini pelo starter `spring-ai-starter-model-google-genai`; modelo por `AI_MODEL`. Sem chave,
  entra `LlmIndisponivel` e o serviço responde com fallback (sobe em clone limpo).
- `POST /api/ai/orientacao` (RF03, geração): perfil + recomendações (com `origem`) + trechos dos documentos → orientação.
- `POST /api/ai/agente` (RF04): agente com ferramentas `listar_recomendacoes`, `listar_matriculas` e
  `solicitar_treinamento`. **Autorização explícita** (`autorizado: true`); sem ela nada é lido nem executado.
  **Token relay**: cada ferramenta chama o core com a credencial do próprio usuário, então o agente só faz o que o
  usuário faria (dono do recurso e papel são decididos pelo core — RNF03).
- Painel "Orientação de estudo" no dashboard: campo de interesse, orientação gerada, pedido ao assistente e a caixa de
  autorização.

**Por quê**
- *Spring AI só para chamar a LLM*: a recuperação (dado) fica no Python; o Spring AI entra onde é a ferramenta certa
  (tool calling e `ChatClient`).
- *Autorização por credencial repassada*: o agente não tem credencial própria nem acesso a banco; a permissão é a do
  usuário, a cada chamada.
- *Ação que muda estado só com autorização*: `solicitar_treinamento` não existe para o agente sem o "autorizo".
- *Sem LLM o serviço responde*: orientação e agente têm fallback determinístico com os mesmos dados — a aplicação
  nunca depende da disponibilidade do fornecedor para funcionar.

**Onde olhar**: `services/ai/src/main/java/com/example/ai/` (`llm/`, `orientacao/`, `agente/`, `core/`, `AiSemChaveEnvironmentPostProcessor`),
`client/src/components/features/AssistentePanel.tsx`, testes `OrientacaoServiceTest`, `AgenteServiceTest`, `AiApplicationTests`.

### h) Limitações

| Limitação | Impacto | O que faria para resolver |
|---|---|---|
| **Agente**: a escolha de ferramentas é determinística (o serviço decide pelo texto do pedido e já consulta as de leitura), e a LLM escreve a resposta com esse resultado | Não é o agente planejando chamadas em vários passos; o efeito prático é o mesmo nos pedidos cobertos, mas um pedido fora dos padrões não dispara ferramenta | Deixar a LLM escolher as ferramentas (`ChatClient.tools`) com limite de passos e auditoria por chamada |
| **Dados vão a um fornecedor externo (Gemini)**: a orientação envia plano, nº de cursos concluídos, títulos e motivos; o agente, com autorização, envia recomendações e matrículas (títulos e status) | RNF03: dado de aprendizagem sai da empresa; nome, e-mail e notas **não** são enviados | Registrar a política de uso no consentimento; para dados sensíveis, provedor local (Ollama) trocando só o starter |
| **Modelo do Gemini depende da conta**: `gemini-2.5-*` é recusado para contas novas (404) | Padrão adotado: `gemini-3.8-flash` (nome indicado pela própria API em 12/2026) | `AI_MODEL` no `.env`; confira os nomes aceitos em ai.google.dev/gemini-api/docs/models |
| **Latência e custo por pedido**: cada orientação/agente é uma chamada à LLM (segundos) | Não entra no caminho de matrícula nem conclusão; é chamado só quando o aluno pede | Cache por perfil e limite de pedidos por aluno |
| Entrega é **pelo menos uma vez** (outbox) | Uma mensagem pode repetir se o processo cair entre o envio e a marcação | Consumidores já são idempotentes; se precisar de exatamente uma vez, deduplicar por `eventId` no consumidor |
| `alunos-page` no teste de carga ficou mais lento que no Desafio 1 (p95 5 s contra 413 ms), **sem causa isolada** | Não afeta a recomendação (RNF01), mas é uma regressão a entender | Rodar o cenário isolado com o ML/Rabbit/Consul parados para separar "CPU dividida" de "custo por requisição" |
| `springdoc.cache.disabled=true` | O OpenAPI é regerado a cada consulta (só importa para quem abre o Swagger) | Deixar ligado só em perfil de desenvolvimento |
| Consul em modo `dev` (um nó, sem persistência) | Suficiente para a prática; não é produção | Cluster de 3 nós em produção |
| SQLite no serviço de ML | Limite de escrita concorrente; adequado a sinais e status de treino | Trocar o URL (`ML_DATABASE_URL`) por Postgres — as consultas são SQLAlchemy e não mudam |
| Segredos de desenvolvimento como padrão no Compose | `docker compose up --build` funciona num clone limpo, mas com valores conhecidos | Em outro ambiente, definir as variáveis do `.env.example` |
| Busca por título é `LIKE` sem índice de texto | Rápida para 8 mil cursos; não escala para milhões | `tsvector`/trigram se o catálogo crescer |
| Sem revogação de sessão | O JWT vale até expirar (8 h); logout só apaga o cookie no navegador | Lista de revogação ou tokens de vida curta com refresh |
| Recomendação por conteúdo depende de `skills`/`categoria` do dataset | Cursos sem esses campos (grande parte do bloco FutureLearn) só aparecem por rating | Enriquecer o catálogo (resumos, ementas) — inclui o que o RAG traria |
| `docker compose up --build` falha se a porta 5433 (ou 5672/8500/8000) estiver ocupada no host | Na máquina de um dos integrantes outra instância usa a 5433 | Parar o outro serviço ou trocar o mapeamento de porta |

### i) Considerações finais

- **A decisão central se sustenta nos requisitos, não na moda**: o monólito modular híbrido mantém a atomicidade do
  negócio (uma transação local) e abre fronteira só onde RNF04 exige — e o ML provou merecer a fronteira: linguagem,
  banco e ciclo de vida próprios, com fallback que o torna não-crítico para o core.
- **A evidência confirma a plausibilidade**: RNF01 medido com p95 de 254 ms (suíte) e 144 ms (cenário isolado) a 300 VUs;
  RNF02 demonstrado com o RabbitMQ parado (operações seguem, eventos saem depois).
- **O que aprendemos**: (1) medir pela posição na tela, não pelo DOM — o seletor de estrelas passou em teste e estava
  invertido para o usuário; (2) uma validação de carga que não confere o caminho mede outra coisa — o harness subia sem o
  ML e teria medido o fallback; (3) declarações de fila têm de concordar entre serviços (erro 406 do RabbitMQ).
- **A IA entrou sem desfazer a decisão**: RAG e agente chegaram como um serviço a mais no limite "IA", com contrato
  próprio (REST com credencial do usuário) — o core não mudou de forma, só ganhou um parâmetro (`interesse`) e um campo
  (`origem`) na recomendação. É o RNF04 acontecendo.
- **O que fica para a próxima etapa**: o agente escolher as ferramentas pela própria LLM, a regressão de `alunos-page`,
  e a troca do SQLite do ML por Postgres se o volume de sinais crescer.

### Checklist de entregas da AF

| Entrega | Situação |
|---|---|
| Vídeo de 20 min, "não listado" no YouTube, câmera aberta, todos apresentam arquitetura + o próprio código | a gravar — roteiro em [Roteiro da apresentação](#roteiro-da-apresentação-sequência-obrigatória-da-af) |
| Commits via branch, pull request e merge aprovado pelo tech lead | **pendente**: o trabalho desta etapa ainda não foi commitado; cada integrante deve abrir a própria branch com os commits dos seus requisitos |
| README com a arquitetura completa no padrão C4 | este README (níveis 1, 2 e 3; fontes PlantUML em `docs/arquitetura/c4/`) |
| Implementação em Spring Boot, **Spring AI** e FastAPI | Spring Boot (core, gateway, `ai`), Spring AI (`services/ai`), FastAPI (`course-ml`) |
| Aplicação com front e back-end rodando com um único comando | `docker compose up --build` — validado em cópia limpa do repositório, sem o `.env` da raiz (ver abaixo) |
| Cada integrante com 2 requisitos implementados | 6 de 6 implementados (ver [Divisão de requisitos](#divisão-de-requisitos-por-integrante--2-por-integrante)) |

### Como executar e validar

> [!WARNING]
> O schema mudou (Flyway). Uma vez, antes de subir o Desafio 2: `docker compose down -v` — a base anterior não é
> convertida.

```bash
docker compose up --build
```

É o único comando necessário (exigência da AF): sobre **todos** os serviços — postgres, rabbitmq, consul, api,
course-ml, ai, gateway e client — na ordem de dependência (o gateway só sobe com api e course-ml saudáveis). Funciona em
clone limpo, sem criar nenhum arquivo antes: os `.env` são opcionais e os valores de desenvolvimento são o padrão.

| Onde | Endereço | Observação |
|---|---|---|
| Aplicação | http://localhost:5173 | Cadastre-se e use |
| Gateway | http://localhost:8000/api | Entrada pública da API |
| Swagger (core) | http://localhost:8000/api/swagger | com sessão ativa |
| Swagger (ML) | http://localhost:8000/api/ml/docs | só administrador |
| RabbitMQ | http://localhost:15672 | usuário/senha `gamificacao` (ou os do `.env`) |
| Consul | http://localhost:8500/ui | |

**IA generativa (Gemini):** coloque a chave do AI Studio em `GEMINI_API_KEY` (no `.env` da raiz, que fica fora do git).
Sem a chave, o serviço `ai` sobe e a orientação/assistente respondem com o resumo fixo (`geradoPorLlm = false`). O modelo
vem de `AI_MODEL` (padrão `gemini-3.8-flash`; os `gemini-2.5-*` são recusados para contas novas).

**Administrador (RBAC):** defina `ADMIN_EMAIL` e `ADMIN_PASSWORD` (12+ caracteres) no `.env` da raiz para que ele seja
criado na primeira subida; sem isso, nenhum administrador existe e `GET /alunos` e `/api/ml/**` ficam inacessíveis.
Para outro ambiente, copie `.env.example` para `.env` e troque os segredos — em branco, valem os de desenvolvimento.

> [!WARNING]
> O schema mudou (Flyway) em relação ao Desafio 1. Se a base é antiga, rode uma vez `docker compose down -v` antes.

| Verificação | Comando | Resultado obtido |
|---|---|---|
| Core: testes, PMD, CPD, JaCoCo (≥ 60%) | `cd api && mvn verify` | 137 testes, build com sucesso (inclui `OutboxIntegrationTest`, com RabbitMQ real via Testcontainers) |
| Gateway | `cd services/gateway && mvn test` | 31 testes (inclui RBAC da rota do ML, Swagger pela borda e a rota do serviço de IA) |
| AI | `cd services/ai && mvn test` | 21 testes (o serviço sobe sem chave de LLM) |
| Course-ML | `cd services/course-ml && uv run pytest && uv run ruff check app tests` | 102 testes (inclui RAG), lint limpo |
| Dependências do ML | `cd services/course-ml && uv export --format requirements.txt --no-dev --no-emit-project --no-hashes > requirements.txt` | rode após qualquer mudança no `pyproject.toml` |
| Client | `cd client && npm run build` | build sem erros de tipo |
| Carga | `DESAFIO=2 ./tools/loadtest/run-loadtest.sh` | cenário `recomendacoes` (300 VUs, 75 s): **20.520 req, p95 254 ms, 0% de falhas** — detalhe abaixo |

**Ponta a ponta conferida pela borda** (`http://localhost:8000/api`, com cookie): sem sessão → `401`; cadastro →
`201` + `Set-Cookie HttpOnly`; catálogo, categorias, detalhe e sinal de acesso; matrícula por `cursoId` (`201`,
repetida → `422`); recomendação devolvida pelo ML ("Parecido com cursos que você cursou"); conclusão com
avaliação → 3 cursos bônus reais do catálogo; aluno comum em `GET /alunos` → `403`, administrador → `200`;
solicitação de treinamento → `202 QUEUED` e, pelo RabbitMQ, `DONE` com as métricas do modelo em ~2 s; logout →
cookie expirado.

**Service discovery e outbox conferidos na pilha:** `consul catalog services` lista `course-ml`, `gamificacao` e
`gateway`; `GET /api/ml/health` responde `200` para o administrador e `403` para o aluno. Com o container do
RabbitMQ **parado**, matrícula (`201`), treinamento (`202`) e acesso a curso (`204`) seguiram normalmente e os três
eventos ficaram na `eventos_outbox` como pendentes; com o broker de volta, `Outbox: 3 eventos publicados` apareceu
em ~6 s e o treinamento chegou a `DONE`.

## 🔌 Mapeamento de Portas e Serviços

| Serviço | Nome do Container | Porta no Container | Porta no Host (Localhost) | Descrição |
| :--- | :--- | :---: | :---: | :--- |
| **API Gateway** | `devops_gateway` | `8080` | `8000` | Ponto de entrada público (`/api/**`), JWT |
| **API** | `devops_api` | `8080` | `8080` | Core — Monólito Modular (Spring Boot) |
| **Course-ML** | `devops_course_ml` | `8000` | — | Serviço de ML (FastAPI); só a rede interna do Compose o alcança |
| **RabbitMQ** | `devops_rabbitmq` | `5672` / `15672` | `5672` / `15672` | Broker AMQP / UI de administração |
| **Consul** | `devops_consul` | `8500` | `8500` | Service discovery (UI em `/ui`) |
| **API (Debug)** | `devops_api` | `5005` | `5005` | Porta para Remote Debugging JVM |
| **Client** | `devops_client` | `5173` | `5173` | Servidor de desenvolvimento Vite |
| **PostgreSQL** | `devops_postgres` | `5432` | **`5433`** | Banco de dados (*Atenção à porta 5433 no host*) |

> [!WARNING]
> **Atenção à porta do PostgreSQL**: No host, o PostgreSQL está exposto na porta **`5433`** (para não conflitar com possíveis instâncias locais do Postgres rodando na 5432). Dentro da rede Docker dos containers, a porta interna usada pela API é a **`5432`**.

---

## 🧰 Pré-requisitos

### Para rodar via Docker:
- [Docker](https://www.docker.com/) (versão 24 ou superior)
- [Docker Compose](https://docs.docker.com/compose/) (versão 2.20 ou superior com suporte a `develop.watch`)

### Para compilar e rodar localmente (sem Docker nos apps):
- [Java JDK 21](https://adoptium.net/) configurado no sistema (`JAVA_HOME`)
- [Node.js](https://nodejs.org/) versão 20 LTS ou 24 LTS e gerenciador `npm`
- [Maven](https://maven.apache.org/) (opcional, pois o projeto já inclui o Maven Wrapper `mvnw` e `mvnw.cmd`)
- Uma instância do PostgreSQL ativa (pode ser executada via container)
- [Git](https://git-scm.com/) instalado no sistema

---

## 📥 Como Clonar o Repositório

Para obter o código-fonte na sua máquina local:

```bash
# 1. Clonar o repositório via HTTPS:
git clone https://github.com/GiovanneVieira/Pratica5-DevOps.git

# Ou clonar via SSH (caso possua chaves SSH cadastradas no GitHub):
git clone git@github.com:GiovanneVieira/Pratica5-DevOps.git

# 2. Acessar o diretório do projeto:
cd Pratica5-DevOps

# 3. (Obrigatório) Criar uma branch para desenvolver:
git checkout -b nome-da-branch
```

---

## ⚙ Configuração de Variáveis de Ambiente

Os arquivos de ambiente são **opcionais**: `docker compose up --build` funciona sem eles (os padrões são os valores de
desenvolvimento). Crie-os a partir dos exemplos quando quiser trocar algum valor.

> [!IMPORTANT]
> O **`.env` na raiz** (modelo: `.env.example`) é lido pelo Docker Compose para `JWT_SECRET`,
> `RABBITMQ_USER`/`RABBITMQ_PASSWORD`, `ML_INTERNAL_KEY` e `ADMIN_EMAIL`/`ADMIN_PASSWORD`. O `JWT_SECRET` tem de ser o
> mesmo para o gateway e o core — o Compose injeta a mesma variável nos dois. Os valores padrão são de
> **desenvolvimento**; em outro ambiente, substitua.

### Linux / macOS / Git Bash:
```bash
cp .env.api.example .env.api          # opcional
cp .env.client.example .env.client    # opcional
```

### Windows (PowerShell):
```powershell
Copy-Item .env.api.example .env.api          # opcional
Copy-Item .env.client.example .env.client    # opcional
```

### Conteúdo padrão dos arquivos:

- **`.env.api`**:
  ```env
  POSTGRES_DB=devops
  POSTGRES_USER=postgres
  POSTGRES_PASSWORD=admin
  DATABASE_URL=jdbc:postgresql://postgres:5432/devops
  ```

- **`.env.client`**:
  ```env
  VITE_API_URL=http://localhost:8080
  ```

- **`.env`** (raiz — Desafio 2):
  ```env
  JWT_SECRET=<aleatório com 32+ bytes: openssl rand -base64 48>
  RABBITMQ_USER=gamificacao
  RABBITMQ_PASSWORD=<senha>
  ML_INTERNAL_KEY=<chave compartilhada entre core e course-ml>
  ADMIN_EMAIL=admin@gamificacao.local
  ADMIN_PASSWORD=<12+ caracteres>
  ```

---

## 🐳 Como Executar e Compilar via Docker (Recomendado)

### Subindo o Ambiente Completo

Para construir as imagens e iniciar **todos** os serviços (Postgres, RabbitMQ, Consul, API, course-ML, Gateway e
Client) em segundo plano — é o único comando de que a aplicação precisa:

```bash
docker compose up -d --build
```

Após a inicialização:
- **Frontend**: [http://localhost:5173](http://localhost:5173)
- **Gateway (API pública)**: [http://localhost:8000/api](http://localhost:8000/api) — Swagger em [/api/swagger](http://localhost:8000/api/swagger)
- **API Health Check** (rede interna): [http://localhost:8080/health](http://localhost:8080/health)
- **RabbitMQ**: [http://localhost:15672](http://localhost:15672) · **Consul**: [http://localhost:8500/ui](http://localhost:8500/ui)
- **PostgreSQL**: `localhost:5433`

---

### Desenvolvimento com Docker Watch (Hot-Reload)

O arquivo `docker-compose.yaml` está configurado com `develop.watch`, permitindo sincronização automática de arquivos e recarregamento sem precisar reconstruir manualmente os containers:

```bash
docker compose watch
```
*(ou `docker compose up --watch`)*

- **API (`api/`)**:
  - Alterações em `pom.xml` disparam rebuild automático.
  - Alterações no código-fonte (`api/src`) são sincronizadas e reiniciam a aplicação (`sync+restart`).
- **Client (`client/`)**:
  - Alterações em `client/src` são sincronizadas instantaneamente (`sync`).
  - Alterações em `package.json` ou `package-lock.json` acionam o rebuild do container.

---

### Compilação Manual das Imagens Docker (Multi-Stage Builds)

Tanto o backend quanto o frontend utilizam arquivos Docker multi-estágio (`dockerfile`), permitindo compilar tanto imagens focadas em desenvolvimento quanto imagens otimizadas para produção:

#### 1. Backend (`api/dockerfile`)
- **Estágio de Desenvolvimento (`dev`)**:
  ```bash
  docker build -t devops-api:dev --target dev ./api
  ```
- **Estágio de Produção (`prod`)** *(gera o `.jar`, cria usuário não-root `spring` e utiliza a JRE mínima `eclipse-temurin:21-jre-alpine`)*:
  ```bash
  docker build -t devops-api:prod --target prod ./api
  ```

#### 2. Frontend (`client/dockerfile`)
- **Estágio de Desenvolvimento (`dev`)**:
  ```bash
  docker build -t devops-client:dev --target dev ./client
  ```
- **Estágio de Produção (`production`)** *(roda compilação TypeScript, `vite build`, cria usuário não-root `nodejs` e empacota os arquivos na pasta `dist/`)*:
  ```bash
  docker build -t devops-client:prod --target production ./client
  ```

---

### Executando Testes dentro dos Containers Docker

Você pode executar toda a suíte de testes (testes unitários JUnit e testes de integração com Testcontainers) diretamente dentro dos containers Docker, sem precisar de Java ou Node instalados na máquina host:

#### 1. Com os containers em execução (`docker compose exec`)

Se o ambiente já estiver rodando (`docker compose up -d`):

- **Executar todos os testes do Backend (API)**:
  ```bash
  docker compose exec api mvn test
  ```

- **Executar uma classe de testes específica**:
  ```bash
  docker compose exec api mvn test -Dtest=ApplicationTests
  docker compose exec api mvn test -Dtest=AlunoTest
  ```

- **Executar linter e checagem de tipos do Frontend**:
  ```bash
  docker compose exec client npm run lint
  docker compose exec client npm run build
  ```

#### 2. Em container temporário sob demanda (`docker compose run`)

Caso o ambiente não esteja rodando, você pode disparar um container efêmero apenas para a execução dos testes:

- **Testes do Backend**:
  ```bash
  docker compose run --rm api mvn test
  ```

- **Linter do Frontend**:
  ```bash
  docker compose run --rm client npm run lint
  ```

#### 3. Testes durante o Build da Imagem (CI / CD)

O estágio `builder` do arquivo `api/dockerfile` executa `mvn package`, o que roda todos os testes automaticamente. Se qualquer teste falhar, o processo de build é interrompido garantindo a integridade da imagem:

```bash
docker build -t devops-api:builder --target builder ./api
```

---

### Comandos Úteis do Docker Compose

```bash
# Visualizar logs de todos os containers em tempo real
docker compose logs -f

# Visualizar logs apenas da API
docker compose logs -f api

# Visualizar logs apenas do banco de dados
docker compose logs -f postgres

# Parar todos os containers mantendo os dados do banco
docker compose down

# Parar todos os containers e REMOVER o volume com os dados do banco
docker compose down -v
```

---

## 💻 Como Compilar e Executar Normalmente (Local / Sem Docker)

Se preferir rodar e debugar as aplicações diretamente no seu sistema operacional:

### Passo 1: Subir Apenas o Banco PostgreSQL

Você pode subir apenas o container do banco de dados via Docker sem subir a API e o Client:

```bash
docker compose up postgres -d
```
O PostgreSQL estará disponível em `localhost:5433` (usuário: `postgres`, senha: `admin`, database: `devops`).

---

### Passo 2: Backend (Spring Boot)

> [!TIP]
> **Dificuldades com o IntelliSense / Autocomplete no IntelliJ IDEA?**
> Por se tratar de um monorepo com o backend em uma subpasta (`api/`), o IntelliJ IDEA pode não indexar o Maven de imediato, fazendo com que classes, imports ou anotações do Spring fiquem vermelhas ou sem autocompletar.
> 
> **Como resolver**:
> 1. No painel lateral esquerdo (**Project**), localize e expanda a pasta `api`.
> 2. Clique com o **botão direito** sobre o arquivo `pom.xml`.
> 3. Clique em **"Add as Maven Project"** (ou se já foi adicionado, selecione **Maven ➔ Reload Project**).
> 
> <p align="center">
>   <img src="docs/images/add_as_maven_project.png" alt="Adicionar como Projeto Maven no IntelliJ" width="400"/>
> </p>

1. Acesse o diretório `api`:
   ```bash
   cd api
   ```

2. **Configuração de conexão com o banco**:
   *(Nota: O arquivo `application.properties` já vem configurado por padrão para conectar em `localhost:5433`. Caso queira sobrescrever ou customizar portas/credenciais, defina as variáveis de ambiente abaixo)*:
   - **Linux / macOS**:
     ```bash
     export DATABASE_URL="jdbc:postgresql://localhost:5433/devops"
     export POSTGRES_USER="postgres"
     export POSTGRES_PASSWORD="admin"
     ```
   - **Windows (PowerShell)**:
     ```powershell
     $env:DATABASE_URL="jdbc:postgresql://localhost:5433/devops"
     $env:POSTGRES_USER="postgres"
     $env:POSTGRES_PASSWORD="admin"
     ```

3. **Compilar o projeto**:
   - Linux/macOS:
     ```bash
     ./mvnw clean compile
     ```
   - Windows:
     ```powershell
     .\mvnw.cmd clean compile
     ```

4. **Executar os testes automatizados (JUnit)**:
   - Linux/macOS:
     ```bash
     ./mvnw test
     ```
   - Windows:
     ```powershell
     .\mvnw.cmd test
     ```
   *Executa os testes de unidade JUnit e os testes de integração (que sobem um PostgreSQL efêmero via Testcontainers), cobrindo os cenários BDD especificados na planilha `Template_ATDD_Gamificacao.xlsx`.*


5. **Gerar o pacote de produção (JAR)**:
   - Linux/macOS:
     ```bash
     ./mvnw clean package
     ```
   - Windows:
     ```powershell
     .\mvnw.cmd clean package
     ```
   *O arquivo executável será gerado em: `api/target/gamificacao.grupo-7-0.0.1-SNAPSHOT.jar`.*

6. **Executar a API**:
   - Via plugin do Spring Boot:
     ```bash
     # Linux / macOS
     ./mvnw spring-boot:run

     # Windows
     .\mvnw.cmd spring-boot:run
     ```
   - Ou executando o arquivo JAR diretamente:
     ```bash
     java -jar target/gamificacao.grupo-7-0.0.1-SNAPSHOT.jar
     ```

---

### Passo 3: Frontend (React + Vite)

1. Acesse o diretório `client`:
   ```bash
   cd client
   ```

2. Instale as dependências:
   ```bash
   npm install
   ```

3. Inicie o servidor de desenvolvimento:
   ```bash
   npm run dev
   ```
   Acesse a aplicação no navegador em: `http://localhost:5173`.

4. **Compilar para produção**:
   ```bash
   npm run build
   ```
   *A compilação verifica a tipagem TypeScript (`tsc -b`) e cria a pasta `dist/` com o bundle final otimizado.*

5. **Executar a verificação de linter**:
   ```bash
   npm run lint
   ```

---

## 🐘 Como Conectar ao PostgreSQL pelo IntelliJ IDEA

Siga o passo a passo detalhado para gerenciar e visualizar as tabelas do banco de dados diretamente pelo IntelliJ IDEA:

### 1. Certifique-se de que o container do banco está ativo
Antes de tentar a conexão, verifique se o PostgreSQL está em execução:
```bash
docker compose up postgres -d
```

### 2. Abra a janela de Database no IntelliJ
- No canto direito da tela do IntelliJ IDEA, clique na aba vertical **Database**.
- *(Se não estiver visível, acesse o menu superior: **View** ➔ **Tool Windows** ➔ **Database**)*.

> [!NOTE]
> A ferramenta nativa de **Database** faz parte do **IntelliJ IDEA Ultimate**. Caso utilize o **IntelliJ IDEA Community**, você pode instalar o plugin gratuito **Database Navigator** pelo Marketplace ou utilizar um cliente externo como o [DBeaver](https://dbeaver.io/) ou [pgAdmin](https://www.pgadmin.org/) usando exatamente as mesmas configurações descritas abaixo.

### 3. Criar uma nova conexão (Data Source)
1. Na janela **Database**, clique no botão **`+`** (New) no topo.
2. Navegue até **Data Source** ➔ selecione **PostgreSQL**.

### 4. Preencher as configurações de conexão
Na janela de propriedades da fonte de dados (**Data Sources and Drivers**), preencha os campos com os valores a seguir:

| Campo | Valor a Preencher | Observações |
| :--- | :--- | :--- |
| **Name** | `devops_postgres` | Nome de identificação no IntelliJ |
| **Host** | `localhost` | Máquina local |
| **Port** | **`5433`** | ⚠️ **Importante**: Utilize `5433` (conforme mapeado no `docker-compose.yaml`) |
| **Authentication** | `User & Password` | |
| **User** | `postgres` | Usuário configurado |
| **Password** | `admin` | Senha configurada |
| **Database** | `devops` | Nome da base de dados |
| **URL (gerada)** | `jdbc:postgresql://localhost:5433/devops` | Confirme se a URL coincide |

### 5. Download dos drivers (caso necessário)
Se for a primeira vez configurando o PostgreSQL no IntelliJ, haverá uma mensagem de aviso no rodapé da janela: *"Driver files are missing"*. Basta clicar no link azul **Download** para que a IDE baixe o driver JDBC oficial automaticamente.

### 6. Testar a conexão
1. Clique no botão **Test Connection** (localizado no canto inferior esquerdo da janela).
2. Se os dados estiverem corretos e o container ativo, uma mensagem com ícone verde aparecerá:
   ```text
   Succeeded: PostgreSQL 16.x ...
   ```
3. Clique em **Apply** e em seguida em **OK**.

### 7. Explorando as tabelas geradas pelo Hibernate/JPA
1. Na aba **Database**, expanda a árvore:
   ```text
   devops_postgres
   └── @localhost
       └── devops (database)
           └── schemas
               └── public
                   └── tables
   ```
2. Você verá as entidades mapeadas:
   - `table_aluno`: Tabela contendo os registros de alunos (`aluno_id` [UUID], `name` [VARCHAR]).
   - `curso_table`: Tabela contendo os cursos vinculados (`id` [UUID], `status` [VARCHAR], `aluno_id` [UUID]).
3. **Para ver os dados**: Dê um duplo clique sobre o nome da tabela.
4. **Para executar consultas SQL**: Clique com o botão direito sobre a fonte de dados e escolha **New** ➔ **Query Console**.

---

## 📡 Endpoints da API e Exemplos de Uso

A API é alcançada pelo **gateway** (`http://localhost:8000/api`), que remove o prefixo `/api` e repassa ao core (porta `8080`, rede interna). Toda chamada, exceto cadastro, login e logout, exige sessão: cookie `gamificacao_token` (navegador) ou header `Authorization: Bearer <token>` (cURL, k6). Veja [Sessão e token](#sessão-e-token-como-o-jwt-atravessa-a-borda).

### Visão geral

| Método | Rota (via gateway) | Acesso | Descrição |
|---|---|---|---|
| POST | `/api/alunos` | público | Cadastro; devolve o aluno + token e grava o cookie |
| POST | `/api/login` | público | Login; idem |
| POST | `/api/logout` | público | Apaga o cookie de sessão |
| GET | `/api/alunos?pagina=&tamanho=` | **ADMIN** | Listagem paginada de alunos |
| GET | `/api/alunos/{id}` · `/api/alunos/ra/{ra}` | autenticado | Consulta de aluno |
| GET | `/api/cursos?pagina=&tamanho=&categorias=a&categorias=b&semCategoria=true&titulo=texto` | autenticado | Catálogo (filtro "ou" entre categorias; sem categoria; busca por título no servidor) |
| GET | `/api/cursos/categorias` | autenticado | Todas as categorias do catálogo |
| GET | `/api/cursos/{id}` | autenticado | Detalhe do curso |
| POST | `/api/cursos/{id}/acessos` | autenticado | Sinal "abriu os detalhes" para o recomendador (204) |
| POST | `/api/alunos/{id}/matriculas` | dono ou ADMIN | Matrícula por `cursoId` (201; repetida → 422) |
| GET | `/api/alunos/{id}/matriculas` | dono ou ADMIN | Matrículas do aluno |
| PATCH | `/api/alunos/{id}/matriculas/{mid}/conclusao` | dono ou ADMIN | Conclusão com nota final e avaliação opcional (1–5) |
| DELETE | `/api/alunos/{id}/matriculas/{mid}` | dono ou ADMIN | Desistência / remoção do histórico |
| GET | `/api/alunos/{id}/recomendacoes?limit=6` | dono ou ADMIN | Recomendações (limite máx. 100) |
| POST | `/api/alunos/{id}/treinamentos` | dono ou ADMIN | Solicita treinamento do modelo (202) |
| GET | `/api/alunos/{id}/treinamentos` | dono ou ADMIN | Andamento das solicitações |
| GET | `/api/alunos/{id}/vouchers` · `/conquistas` | dono ou ADMIN | Vouchers e conquistas |
| GET | `/api/ranking?top=20` | autenticado | Ranking |
| GET | `/api/ml/health` | **ADMIN** | Saúde do serviço de ML (via Consul) |
| POST | `/api/ai/orientacao` | autenticado | Orientação de estudo gerada por IA a partir de RAG + recomendações; corpo `{alunoId, interesse?}` |
| POST | `/api/ai/agente` | autenticado | Assistente com ferramentas; corpo `{alunoId, pedido, autorizado}` — sem `autorizado: true` nada é lido nem executado |
| GET | `/health` · `/actuator/health` | público (core) | Health check |

Serviço de ML, na rede interna (`X-Internal-Key` nos que marcados): `GET /health`, `GET /recommendations/{alunoId}?limit=&exclude=&interesse=`, `GET /rag/busca?q=`, `POST /internal/signals`, `POST /trainings`, `GET /trainings/{jobId}` — detalhes em [Endpoints do serviço de ML](#endpoints-do-serviço-de-ml-course-ml) e no [README do course-ml](services/course-ml/README.md).

### Exemplos (cURL, pelo gateway)

Cookie salvo em `cookies.txt` e reenviado a cada chamada:

```bash
GW=http://localhost:8000/api

# 1) Cadastro (201) — devolve {id, name, ra, plano, moedas, cursosConcluidos, token, papel} e o cookie de sessão
curl -s -c cookies.txt -H "Content-Type: application/json" \
  -d '{"name":"João da Silva","email":"joao.silva@email.com","password":"123456"}' \
  $GW/alunos
ALUNO_ID=$(curl -s -b cookies.txt $GW/alunos/ra/000001 | sed -n 's/.*"id":"\([^"]*\)".*/\1/p')   # ou o id devolvido acima

# 2) Login (200), com o mesmo cookie
curl -s -c cookies.txt -H "Content-Type: application/json" \
  -d '{"email":"joao.silva@email.com","password":"123456"}' $GW/login

# 3) Catálogo: Business OU Data Science, 12 por página (200)
curl -s -b cookies.txt "$GW/cursos?pagina=0&tamanho=12&categorias=Business&categorias=Data%20Science"
#    cursos que o dataset não classifica
curl -s -b cookies.txt "$GW/cursos?pagina=0&tamanho=12&semCategoria=true"
#    busca por título em todo o catálogo
curl -s -b cookies.txt "$GW/cursos?pagina=0&tamanho=12&titulo=deep%20learning"

# 4) Detalhe + sinal de interesse (200 / 204)
curl -s -b cookies.txt $GW/cursos/5
curl -s -b cookies.txt -X POST $GW/cursos/5/acessos

# 5) Matrícula (201) — {id, cursoId, titulo, categoria, status, notaFinal, avaliacao}
curl -s -b cookies.txt -H "Content-Type: application/json" -d '{"cursoId":5}' $GW/alunos/$ALUNO_ID/matriculas
curl -s -b cookies.txt $GW/alunos/$ALUNO_ID/matriculas          # listar

# 6) Conclusão (200) — nota > 7 libera 3 cursos bônus recomendados; avaliação opcional
curl -s -b cookies.txt -X PATCH -H "Content-Type: application/json" \
  -d '{"notaFinal":9,"avaliacao":4}' $GW/alunos/$ALUNO_ID/matriculas/$MATRICULA_ID/conclusao

# 7) Recomendações (200) e treinamento (202) — status avança por evento: QUEUED → RUNNING → DONE
curl -s -b cookies.txt "$GW/alunos/$ALUNO_ID/recomendacoes?limit=6"
curl -s -b cookies.txt -X POST $GW/alunos/$ALUNO_ID/treinamentos
curl -s -b cookies.txt $GW/alunos/$ALUNO_ID/treinamentos

# 8) IA (serviço Spring AI, pela borda): orientação com RAG e assistente autorizado
curl -s -b cookies.txt -X POST -H "Content-Type: application/json"   -d '{"alunoId":"'$ALUNO_ID'","interesse":"liderar minha primeira equipe"}' $GW/ai/orientacao
curl -s -b cookies.txt -X POST -H "Content-Type: application/json"   -d '{"alunoId":"'$ALUNO_ID'","pedido":"quais cursos você recomenda?","autorizado":true}' $GW/ai/agente
#    sem "autorizado": true a resposta pede a autorização e nada é consultado

# 9) Logout (204) — expira o cookie; a próxima chamada protegida responde 401
curl -s -b cookies.txt -c cookies.txt -X POST $GW/logout
```

**Sem sessão** → `401`. **Recurso de outro aluno** (sem ser `ADMIN`) → `403`. **Administrador**: entre com `ADMIN_EMAIL`/`ADMIN_PASSWORD` do `.env`; `GET /api/alunos` e `GET /api/ml/health` só respondem a ele.

> Para chamar o core direto (porta `8080`, sem o gateway), retire o prefixo `/api` e envie `Authorization: Bearer <token>` — é o que o harness de carga faz.

A documentação interativa (Swagger UI / OpenAPI) segue no item [8. Documentação interativa](#8-documentação-interativa-swagger-ui--openapi).

---

### 8. Documentação interativa (Swagger UI / OpenAPI)

A API gera a documentação com **SpringDoc OpenAPI**. **Exige sessão**: abra estando logado na aplicação (o cookie de sessão vale para `localhost` em qualquer porta).

| O quê | Endereço | Observação |
|---|---|---|
| **Swagger UI (recomendado, pelo gateway)** | [http://localhost:8000/api/swagger](http://localhost:8000/api/swagger) | "Try it out" funciona: o documento publica o servidor `/api`, e as chamadas saem pela borda com o cookie. |
| OpenAPI 3.1 (JSON), pelo gateway | [http://localhost:8000/api/docs](http://localhost:8000/api/docs) | |
| Swagger UI direto no core | [http://localhost:8080/swagger](http://localhost:8080/swagger) | Só leitura: publicado com servidor `/`, funciona para "Try it out" com a sessão do core. |
| OpenAPI 3.1 (JSON), direto no core | [http://localhost:8080/docs](http://localhost:8080/docs) | |

Como funciona pela borda: `/api/swagger` redireciona para `/api/swagger-ui/index.html` (`SwaggerRedirectFilter` do gateway, depois da segurança — sem sessão a resposta é `401`); os arquivos da interface vão pela rota `core`; a referência absoluta da página (`/docs/swagger-config`) vai pela rota `docs`. As duas rotas enviam o `Host` original e o cabeçalho `X-Gateway-Prefix: /api`, com os quais o core monta a lista de servidores (`OpenApiServersCustomizer`); com `springdoc.cache.disabled=true` o documento reflete a origem de cada acesso (pelo gateway → `/api`; direto → `http://localhost:8080`).

Os caminhos no core são configurados em `api/src/main/resources/application.properties` (`springdoc.swagger-ui.path=/swagger`, `springdoc.api-docs.path=/docs`).

---

## 🧪 Metodologia ATDD — Passo a Passo dos TDDs

A aplicação foi desenvolvida com **ATDD (Acceptance Test-Driven Development)**: os cenários de aceitação da planilha `Template_ATDD_Gamificacao.xlsx` (aba `pb`) foram transformados em testes **antes** da implementação, e cada funcionalidade evoluiu no ciclo **RED → GREEN → BLUE**:

- **RED** — escreve-se o teste de aceitacao do cenario e ele falha (a regra ainda nao existe);
- **GREEN** — implementa-se o minimo para o teste passar;
- **BLUE (REFACTOR)** — refatora-se o codigo mantendo os testes verdes (extracao de camadas, SOLID, divisao de responsabilidades).

Cada teste carrega em javadoc o cenário Given/When/Then correspondente, e cada ponto do código onde a regra vive está marcado com comentários `TDD1 - GREEN`, `TDD2 - BLUE`, etc.

### TDD1 — Liberação de 3 novos cursos (nota > 7,0, aluno básico com menos de 11 concluídos)

**Cenário (planilha):** *Dado* um aluno com assinatura básica ativa *E* com menos de 11 cursos concluídos *Quando* o aluno conclui um curso *E* obtém nota final superior a 7,0 *Então* o sistema deve liberar o acesso a 3 novos cursos *E* manter a assinatura no plano básico.

1. **RED**: teste de aceitação criado para "concluir curso com nota 8,0 deve liberar 3 cursos e manter plano básico" — falhou porque não existia regra de progressão (nada era liberado na conclusão).
2. **GREEN**: implementada a decisão `concluidosAntes < 11 && nota > 7,0 → liberar 3 cursos com status INICIADO` e a transição `Curso.conclui()` (nota > 7,0 → `CONCLUIDO`).
3. **BLUE**: a regra saiu do orquestrador e virou a política `PoliticaProgressaoPadrao.avaliar()` (retorno `CURSO_BONUS_BASICO`), e a concessão dos 3 cursos ficou em `RecompensasService.liberarCursosBonus()` — o orquestrador `ConclusaoCursoService` apenas coordena.

**Onde está hoje:** `service/progressao/PoliticaProgressaoPadrao.java` (bloco `TDD1 - GREEN`), `service/RecompensasService.java` (`liberarCursosBonus`).
**Testes:** `PoliticaProgressaoPadraoTest.bdd1_...`, `RecompensasServiceTest.liberarCursosBonus...`, `MatriculaFlowIntegrationTest.bdd1_...` (HTTP de ponta a ponta).

### TDD2 — Upgrade para Premium no 12º curso (3 cursos + 3 moedas + voucher)

**Cenário (planilha):** *Dado* um aluno com plano básico e 11 cursos concluídos *E* com todas as avaliações validadas *Quando* o aluno conclui o seu 12º curso *E* obtém nota final superior a 7,0 *Então* a assinatura deve ser alterada para "Premium" *E* conceder 3 cursos, 3 moedas e voucher para projetos reais.

1. **RED**: teste de aceitação criado para "12º curso concluído com nota > 7,0 deve virar Premium com 3 cursos, 3 moedas e voucher" — falhou porque o upgrade não existia (plano permanecia básico, sem moedas e sem voucher).
2. **GREEN**: implementada a decisão `concluidosAntes >= 11 && nota > 7,0 → UPGRADE_PREMIUM` e o pacote de recompensas (plano `PREMIUM`, `moedas += 3`, voucher `VALIDO` com validade de 7 dias, 3 cursos `INICIADO`).
3. **BLUE**: decisões de limite isoladas em `PoliticaProgressaoPadrao` (constantes `CursosParametros.LIMITE_CURSOS_UPGRADE_PREMIUM`/`CURSOS_NECESSARIOS_PREMIUM`), montagem do pacote em `RecompensasService.concederRecompensasPremium()` reaproveitando o value object `RecompensasPremiumDTO` (voucher + cursos + moedas).

**Onde está hoje:** `service/progressao/PoliticaProgressaoPadrao.java` (bloco `TDD2 - GREEN`), `service/RecompensasService.java` (`concederRecompensasPremium`).
**Testes:** `PoliticaProgressaoPadraoTest.bdd2_...`, `RecompensasServiceTest.concederRecompensasPremium...`, `MatriculaFlowIntegrationTest.bdd2_...`.

### TDD3 — Nota ≤ 7,0 não libera nada nem progride o plano

**Cenário (planilha):** *Dado* um aluno com assinatura básica ativa *E* matriculado em um curso da grade *Quando* o aluno conclui o curso *E* obtém nota final igual ou inferior a 7,0 *Então* nenhum curso adicional deve ser liberado *E* o progresso para o plano Premium não deve ser incrementado.

1. **RED**: teste de aceitação criado para "nota 7,0 não libera curso adicional nem incrementa progresso" — falhou porque a primeira versão da conclusão marcava qualquer curso como concluído, contabilizando progresso indevidamente.
2. **GREEN**: a transição `Curso.conclui()` passou a reprovar com nota ≤ 7,0 (`REPROVADO`), o que naturalmente bloqueia bônus e progresso (a nota exatamente 7,0 reprova porque os cenários TDD1/TDD2 exigem nota "superior a 7,0").
3. **BLUE**: a reprovação flui como `ResultadoProgressao.REPROVADO_SEM_PROGRESSO` na política, e o orquestrador responde com recompensa vazia (`Recompensa.vazia()`) — sem cursos, sem moedas, sem voucher, sem tocar no plano.

**Onde está hoje:** `model/Curso.java` (`conclui()`), `service/progressao/PoliticaProgressaoPadrao.java` (bloco `TDD3 - GREEN`).
**Testes:** `CursoTest` (nota 7,0 e 6,5 → `REPROVADO`; 7,1 → `CONCLUIDO`), `PoliticaProgressaoPadraoTest.bdd3_...`, `MatriculaFlowIntegrationTest.bdd3_...` (notas 7,0 e 6,5).

### TDD4 — Apagar curso do histórico não apaga o progresso do aluno (ciclo de correção)

**Cenário (bug reportado, não presente na planilha):** *Dado* um aluno com cursos concluídos no progresso *Quando* ele apaga um curso concluído do histórico (desistência/remoção) *Então* o progresso acumulado para o plano Premium deve permanecer intacto.

1. **RED**: o progresso era **derivado** da contagem de matrículas `CONCLUIDO` no banco (`countByAlunoIdAndCursoStatus`) e do filtro da lista no front — apagar um curso concluído retrocedia o progresso. Testes criados para o comportamento esperado falharam: a política era consultada com o total errado e o contador do aluno não era incrementado na conclusão (`ConclusaoCursoServiceTest.deveIncrementarProgressoPersistido...`).
2. **GREEN**: o progresso virou **estado persistido do aluno** (`Aluno.cursosConcluidos`), incrementado a cada conclusão com nota > 7,0 em `ConclusaoCursoService.atualizaProgresso()`; a `PoliticaProgressao` passou a ser consultada com esse valor. O método de contagem derivada foi removido do repositório.
3. **BLUE**: `AlunoResponseDTO` expõe `cursosConcluidos` para a UI exibir o progresso oficial (o stat "CURSOS CONCLUÍDOS" do dashboard deixou de derivar do histórico); desistência/apagamento não tocam no contador, e a coluna nova é nullable-safe para linhas criadas antes da migração (backfill aplicado no banco de desenvolvimento).

**Onde está hoje:** `model/Aluno.java` (`cursosConcluidos`), `service/ConclusaoCursoService.java` (`atualizaProgresso`, bloco `TDD4 - GREEN`), `dto/aluno/AlunoResponseDTO.java`.
**Testes:** `ConclusaoCursoServiceTest` (incrementa na conclusão; não incrementa na reprovação), `MatriculaServiceTest.naoDeveReduzirProgressoPersistido...` (desistência mantém progresso), `AlunoMapperTest.deveExporProgressoPersistido...`, `MatriculaFlowIntegrationTest.tdd4_...` (aluno com 11 concluídos apaga um do histórico e vira Premium no 12º progresso).

### TDD5 — Recompensas recorrentes a cada 12 cursos concluídos (evolução do BDD2)

**Cenário (interpretação recorrente do BDD2):** *Dado* um aluno Premium que já recebeu o pacote do 12º curso *Quando* ele fecha cada novo ciclo de 12 concluídos com nota > 7,0 (24º, 36º...) *Então* recebe novamente **3 moedas e voucher** para projetos reais — o upgrade de plano e os cursos bônus continuam exclusivos do primeiro 12º (BDD2 original).

1. **RED**: a política devolvia `SEM_RECOMPENSA` para qualquer aluno Premium — moedas e voucher eram concedidos uma única vez na vida. Testes criados para a recorrência falharam (`PoliticaProgressaoPadraoTest.tdd5_...`).
2. **GREEN**: novo resultado `RECOMPENSA_RECURRENTE` na política (progresso `+1` múltiplo de 12 e plano Premium) e `RecompensasService.concederRecompensasRecorrentes()`: credita 3 moedas e emite novo voucher (VÁLIDO, 7 dias), sem tocar no plano nem matricular cursos bônus.
3. **BLUE**: `ConcluirCursoResponseDTO` passou a explicitar `upgradePremium` e `moedasRecebidas` (o que foi concedido *nesta* operação, distinguindo saldo de crédito) para a UI exibir o modal correto em cada caso.

**Onde está hoje:** `service/progressao/PoliticaProgressaoPadrao.java` (bloco `TDD5 - GREEN`), `service/RecompensasService.java` (`concederRecompensasRecorrentes`), `service/ConclusaoCursoService.java` (mapeamento do resultado).
**Testes:** `PoliticaProgressaoPadraoTest.tdd5_...` (12º/24º/36º de Premium), `RecompensasServiceTest.concederRecompensasRecorrentes...`, `ConclusaoCursoServiceTest.deveConcederRecompensasRecorrentes...`, `MatriculaFlowIntegrationTest.tdd5_...` (aluno vira Premium no 12º e recebe novamente no 24º: saldo 6, segundo voucher, sem upgrade).

### TDD6 — Consulta dos vouchers persistidos (ciclo de correção)

**Cenário:** *Dado* um aluno com vouchers conquistados *Quando* a página é recarregada *Então* o painel "Seus vouchers" deve exibi-los novamente — os vouchers sempre foram persistidos no banco, mas não existia endpoint de listagem e a UI só guardava o voucher do response de conclusão em estado de sessão (somia no refresh).

1. **RED**: teste de integração criado para `GET /alunos/{id}/vouchers` falhou com **404** — a rota não existia.
2. **GREEN**: `VoucherRepository.findAllByAlunoId` + `VoucherService.listarVouchers` (valida aluno → 404) + `VoucherController` com `GET /alunos/{alunoId}/vouchers`; o mapeamento `toResponseDTO` migrou do `MatriculaMapper` para o `VoucherMapper` (lugar da responsabilidade) e o `VoucherResponseDTO` para o pacote `dto/voucher/`.
3. **BLUE**: a UI passou a buscar os vouchers no carregamento do dashboard (`getVouchers` no `carregarDados` e no mount), e a adição manual do voucher pós-conclusão foi removida (o recarregamento já traz a lista completa, sem duplicatas).

**Onde está hoje:** `controller/VoucherController.java`, `service/VoucherService.java`, `repository/VoucherRepository.java`, `mapper/VoucherMapper.java` (`toResponseDTO`).
**Testes:** `VoucherServiceTest` (lista vouchers persistidos; aluno inexistente lança 404), `MatriculaFlowIntegrationTest.tdd6_...` (aluno com 2 vouchers conquistados → GET retorna os 2; aluno inexistente → 404).

### Mapa de cobertura dos cenários

| Camada | TDD1 | TDD2 | TDD3 | TDD4 | TDD5 | TDD6 |
|---|---|---|---|---|---|---|
| Domínio (`CursoTest`) | — | — | nota ≤ 7,0 reprova | — | — | — |
| Regra (`PoliticaProgressaoPadraoTest`) | `bdd1_...` | `bdd2_...` | `bdd3_...` | — | `tdd5_...` | — |
| Recompensas (`RecompensasServiceTest`) | 3 cursos INICIADO | Premium + moedas + voucher | — | — | recorrência: +3 moedas + voucher | — |
| Orquestração (`ConclusaoCursoServiceTest`) | chama `liberarCursosBonus` | chama `concederRecompensasPremium` | nenhuma recompensa | progresso persistido incrementa/retém | chama `concederRecompensasRecorrentes` | — |
| Desistência (`MatriculaServiceTest`) | — | — | — | progresso intacto ao apagar | — | — |
| Vouchers (`VoucherServiceTest`) | — | — | — | — | — | lista persistidos; 404 |
| Integração HTTP (`MatriculaFlowIntegrationTest`) | fluxo completo | fluxo completo | fluxo completo | apagar concluído mantém progresso | 24º curso re-premia | GET vouchers retorna os 2 |

> **Trajetória histórica:** os três ciclos nasceram na primeira entrega como testes de unidade diretos sobre a entidade `Aluno` (que acumulava as regras de propósito, documentado no próprio código da época). Na refatoração para camadas MVC a lógica migrou para os services, e na refatoração SOLID final foi dividida em `PoliticaProgressao` (decisão), `RecompensasService` (concessão) e `ConclusaoCursoService` (orquestração) — com os testes de aceitação mantidos verdes em cada etapa, como manda o ATDD.

---

## 📂 Estrutura de Pastas do Repositório

```text
Pratica5-DevOps/
├── .env.example / .env          # Variáveis compartilhadas (JWT, RabbitMQ, ML, admin) — lidas pelo Compose
├── .env.api(.example) / .env.client(.example)
├── docker-compose.yaml          # api, gateway, course-ml, ai, client, postgres, rabbitmq, consul + perfil `loadtest`
├── README.md                    # Documentação + registro arquitetural (Desafios 1 e 2)
│
├── api/                         # Core — Monólito Modular (Spring Boot 4.1, Spring Modulith)
│   ├── dockerfile               # Multi-stage (dev, builder, prod)
│   ├── pom.xml                  # web, JPA, security + resource-server (JWT), AMQP (RabbitMQ), Flyway
│   └── src/
│       ├── main/java/com/example/gamificacao/grupo_7/
│       │   ├── Application, SecurityConfig, AlunoOwnershipInterceptor, ConsulCatalog, TokenResolver
│       │   ├── aluno/           # Módulo: cadastro, login/logout, admin inicial
│       │   ├── catalogo/        # Módulo: catálogo de cursos (interface nomeada `cursos`)
│       │   ├── matricula/       # Módulo: matrícula/conclusão/recompensas + eventos de domínio
│       │   ├── recomendacao/    # Módulo: fontes de recomendação (ML, rating) e treinamentos
│       │   ├── eventos/         # Módulo: outbox + ponte com o RabbitMQ (único que fala com o broker)
│       │   ├── voucher/ progressao/ ranking/ conquistas/   # do Desafio 1
│       │   └── shared/          # Plano, CursoStatus, Papel, JwtIssuer, SessaoCookie, ConsulCatalog, EventoExterno
│       ├── main/resources/
│       │   ├── application.properties
│       │   └── db/migration/    # Flyway: V1 baseline, V2 catálogo, V3 outbox
│       └── test/                # Unit (Mockito) + integração (Testcontainers: PostgreSQL e RabbitMQ) + ModularityTests
│
├── services/
│   ├── gateway/                 # API Gateway — Spring Cloud Gateway, JWT + RBAC, Consul
│   │   └── src/… + dockerfile + README.md
│   └── course-ml/               # Serviço de ML — FastAPI + scikit-learn, pandas, SQLAlchemy, aio-pika
│       ├── pyproject.toml + uv.lock + requirements.txt
│       ├── app/{api,domain,infra}/   # rotas, recomendação/treino (puro), RabbitMQ, banco, modelo, Consul
│       ├── data/Online_Courses.csv   # dataset (fonte única do catálogo)
│       ├── data/documentos/*.md      # documentos institucionais (RAG): trilhas e política de treinamento
│       ├── tests/ + dockerfile + README.md
│
│   ├── ai/                      # Serviço de IA — Spring Boot + Spring AI (Gemini)
│   │   └── src/main/java/com/example/ai/{llm,orientacao,agente,core,ml}/   # porta Llm, orientação, agente, clientes
│
├── client/                      # Frontend — React 19 + Vite + TypeScript
│   └── src/
│       ├── components/ui/       # Modal, ConfirmModal, RewardModal, StarRating, Pagination, Icon
│       ├── components/features/ # Home, Register, Login, Dashboard, Catalog (+CourseCard/Modal), painéis
│       ├── hooks/               # useMatriculas, useCursos, useRecomendacoes, useTreinamentos, …
│       ├── context/AuthContext.tsx  # Sessão (cookie HttpOnly; aqui só o marcador e o perfil)
│       └── services/api.ts      # Camada de API tipada (todas as chamadas em /api)
│
├── tools/
│   ├── build-catalog.py         # Gera V2__catalogo.sql a partir do dataset
│   └── loadtest/                # Harness de carga k6 — ver README próprio
│       ├── suite.ts + config.ts # Suíte (5 cenários por taxa-alvo + recomendacoes) ou CENARIO=<nome>
│       ├── seed.sql             # 10k alunos + admin de carga; NÃO toca no catálogo
│       └── run-loadtest.sh      # Wrapper: ambiente, seed, verificação VT, evidências
│
└── docs/arquitetura/evidencias/ # desafio1/ e desafio2/ (final/ e recomendacoes/)
```

---

## 🔧 Resolução de Problemas (Troubleshooting)

| Problema | Causa Provável | Solução |
| :--- | :--- | :--- |
| **Erro ao conectar no Postgres pelo IntelliJ na porta 5432** | O container expõe a porta `5433` no host, e não `5432`. | Mude a porta na tela de conexão do IntelliJ para **`5433`**. |
| **A API local não conecta ao banco de dados** | A variável `DATABASE_URL` não está configurada e tenta conectar em `postgres:5432`. | Configure a variável de ambiente: `DATABASE_URL=jdbc:postgresql://localhost:5433/devops`. |
| **`docker compose up --build` falha com "port is already allocated"** | Outro serviço do host usa uma porta publicada (5433 do Postgres, 5672/15672 do RabbitMQ, 8500 do Consul, 8000 do gateway, 8080 da API, 5173 do client) | Pare o outro serviço ou troque o mapeamento no `docker-compose.yaml`. Os `.env` são opcionais: sem eles valem os valores de desenvolvimento. |
| **Porta 8080 ou 5173 já em uso** | Outro serviço ou aplicação local está rodando nestas portas. | Finalize o processo conflitante ou altere a porta mapeada no `docker-compose.yaml`. |
| **IntelliSense/imports em vermelho no IntelliJ** | O arquivo `api/pom.xml` não foi importado como projeto Maven. | Clique com o botão direito em `api/pom.xml` e selecione **Add as Maven Project** (ou **Maven ➔ Reload Project**). |
| **Resetar completamente o banco de dados** | Deseja apagar todas as tabelas e dados armazenados no volume Docker. | Execute `docker compose down -v` e em seguida `docker compose up -d`. |
