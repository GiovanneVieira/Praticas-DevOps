# Gateway (API Gateway)

Ponto de entrada publico unico da plataforma, na frente do core (`api/`).
Spring Boot 4.1.1 + Spring Cloud 2025.1.5 (Gateway Server WebMVC, Consul Discovery, LoadBalancer).

## Rotas

| Id | Predicado | Destino | Filtros | Token |
|----|-----------|---------|---------|-------|
| `core` | `Path=/api/**` | `lb://gamificacao` (Consul) | `StripPrefix=1` | obrigatorio, exceto `POST /api/login` e `POST /api/alunos` |
| — | `/actuator/health/**` | proprio gateway | — | nao |

`GET /api/alunos` chega ao core como `/alunos`, com o header `Authorization` intacto.

Respostas de erro do gateway (JSON): `401 {"status":401,"erro":"Nao autenticado",...}`,
`403` sem escopo, `503 {"status":503,"erro":"Servico indisponivel",...}` quando o core esta
fora do ar, demora mais que `GATEWAY_RESPONSE_TIMEOUT` (10 s) ou nao tem instancias no Consul.

## Variaveis de ambiente

| Variavel | Default | Observacao |
|----------|---------|------------|
| `JWT_SECRET` | — (obrigatoria) | Segredo **simetrico** HS256, minimo 32 bytes. **Deve ser o MESMO valor configurado no core (`api/`)**, que assina os tokens; o gateway so valida. Sem ela o gateway nao inicia. |
| `CONSUL_HOST` | `localhost` | |
| `CONSUL_PORT` | `8500` | |
| `GATEWAY_PORT` | `8080` | |
| `GATEWAY_RESPONSE_TIMEOUT` | `10s` | Timeout de resposta do core |

Gerar: `openssl rand -base64 48`.

## Comandos

```bash
mvn test                      # 21 testes, sem Consul/Docker (stub do core via HttpServer)
mvn -DskipTests package       # target/gamificacao.gateway-0.0.1-SNAPSHOT.jar
JWT_SECRET=... mvn spring-boot:run
```

## Sessão do navegador (cookie HttpOnly)

O token vem do header `Authorization: Bearer` (bots, k6) ou do cookie `gamificacao_token` que o core define no
login/cadastro (`CookieTokenResolver`); o header tem precedência. A validação é a mesma nos dois caminhos.
A autorização por papel (`ALUNO`/`ADMIN`) e por dono do recurso fica no core — o gateway só autentica.

## Rota do serviço de ML (RBAC)

`/api/ml/**` → `lb://course-ml` (descoberto no Consul), com `StripPrefix=2`: `GET /api/ml/health` vira `/health` no
serviço. Restrita a `ROLE_ADMIN` — o claim `roles` do JWT vira authority no gateway. Ela é declarada **antes** da
rota genérica `/api/**`, senão esta a captura. O core também resolve o `course-ml` pelo Consul na chamada de
recomendação; o serviço de ML se registra nele sozinho.

## Swagger UI pela borda

`/api/swagger` → `302` para `/api/swagger-ui/index.html` (`SwaggerRedirectFilter`, registrado logo após a cadeia de
segurança; sem sessão a resposta é o `401` padrão). Os arquivos da interface seguem pela rota `core` (prefixo `/api`
removido) e a referência absoluta `/docs/swagger-config` pela rota `docs`. As duas rotas enviam `Host` preservado
(`PreserveHostHeader`) e `X-Gateway-Prefix: /api` (`SetRequestHeader`), para o core publicar `/api` como servidor do
OpenAPI e o "Try it out" chamar `http://<gateway>/api/...`.

## Rota do serviço de IA

`/api/ai/**` → `lb://ai` (descoberto no Consul), com `StripPrefix=2`: `POST /api/ai/orientacao` vira `/orientacao` no
serviço. Autenticada como qualquer `/api/**`; a credencial recebida (`Authorization` ou `Cookie`) segue ao serviço de
IA, que a reenvia ao core em cada ferramenta do agente (token relay).

