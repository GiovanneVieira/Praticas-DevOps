# ai — serviço de IA (Spring Boot + Spring AI)

Gera a **orientação de estudo** (RF03, a parte de geração do RAG) e coordena o **assistente com ferramentas**
(RF04), sempre com a autorização e a sessão do próprio usuário. Faz parte do limite de implantação "IA", ao lado do
`course-ml`. É o único lugar do projeto que chama uma LLM.

## Como está organizado (portas e adaptadores)

| Papel | Onde | O que |
|---|---|---|
| Entrada | `AiController` | `POST /orientacao` e `POST /agente`; extrai a credencial do usuário (header `Authorization` ou `Cookie`) |
| Núcleo | `orientacao/OrientacaoService` | Monta o contexto (perfil, recomendações com `origem`, trechos dos documentos) e o fallback |
| Núcleo | `agente/AgenteService` | Agente com ferramentas por pedido (`FerramentasDoAluno`); autorização explícita |
| **Porta da LLM** | `llm/Llm` | `gerar(sistema, usuario)`, `modelo()`, `disponivel()` — única dependência de IA generativa |
| Adaptador | `llm/SpringAiLlm` | Chama o Spring AI `ChatClient` (provedor = starter no `pom.xml`; hoje Gemini) |
| Adaptador de ausência | `llm/LlmIndisponivel` | Sem chave configurada: devolve vazio e os casos de uso respondem com fallback |
| Saída | `core/CoreClient` | Chama o core em `lb://gamificacao` **com a credencial do usuário** (token relay) |
| Saída | `ml/MlClient` | Chama o `course-ml` em `lb://course-ml` (`/rag/busca`) para os trechos |
| Infra | `core/HttpClientConfig` | Resolve `lb://<nome>` na HTTP API do Consul (`/v1/health/service/<nome>?passing=true`), cache de 10 s |

## Provedor e modelo

- Provedor: **Gemini** pelo starter `spring-ai-starter-model-google-genai` (Spring AI 2.0.1, compatível com Spring Boot 4.1.x).
- Credencial: `GEMINI_API_KEY` (AI Studio). Modelo: `AI_MODEL` (padrão `gemini-3.8-flash` — os `gemini-2.5-*` são
  recusados para contas novas; confira em ai.google.dev/gemini-api/docs/models).
- Trocar de modelo: mudar `AI_MODEL` no `.env`. Trocar de provedor: trocar o starter no `pom.xml` e a credencial; o
  código não muda porque só conhece `Llm`/`ChatClient`.
- **Sem chave o serviço sobe**: `AiSemChaveEnvironmentPostProcessor` desliga o modelo de chat
  (`spring.ai.model.chat=none`) quando a chave está em branco, e `LlmConfig` instala `LlmIndisponivel`.

## Endpoints (pelo gateway, com sessão)

| Método | Rota | Descrição |
|---|---|---|
| POST | `/api/ai/orientacao` | Corpo `{alunoId, interesse?}` → `{orientacao, modelo, geradoPorLlm, documentos[], recomendacoes[]}` |
| POST | `/api/ai/agente` | Corpo `{alunoId, pedido, autorizado}` → `{resposta, modelo, geradoPorLlm, autorizado, ferramentasUsadas[]}` |
| GET | `/actuator/health` | interno |

Sem `autorizado: true`, o agente responde pedindo a autorização e não lê nada.

## Autorização (RNF03)

O serviço não autentica nem guarda credencial: o gateway exige sessão e repassa a credencial; cada ferramenta chama o
core **com a credencial do usuário**, então o agente só faz o que o usuário faria. A ferramenta que muda estado
(`solicitar_treinamento`) só existe com a autorização explícita.

## Rodar e testar

```bash
cd services/ai && mvn test                                   # 21 testes (o contexto sobe sem chave)
docker compose up --build                                    # sobe como "ai", registrado no Consul
```

Depois, logado na aplicação: dashboard → "Orientação de estudo" (campo de interesse + assistente).
