# Ledger: API de carteira digital

[![CI](https://github.com/paiva15dev/ledger-SpringBoot/actions/workflows/ci.yml/badge.svg)](https://github.com/paiva15dev/ledger-SpringBoot/actions/workflows/ci.yml)

API REST para criar contas e transferir valores entre elas com consistência garantida. Cada transferência gera dois lançamentos, um débito e um crédito, o que mantém um histórico rastreável de toda movimentação.

O projeto trata problemas comuns em sistemas financeiros:

- **Requisições repetidas:** o header `Idempotency-Key` impede que a mesma transferência seja aplicada duas vezes.
- **Concorrência:** locks pessimistas em ordem fixa evitam atualizações perdidas e deadlocks.
- **Integridade:** transações ACID e constraints no banco impedem saldo negativo e operações pela metade.
- **Auditoria:** o extrato é montado a partir dos lançamentos, com paginação por cursor.

**Stack:** Java 21, Spring Boot 4, Spring Data JPA, PostgreSQL 17, Flyway, Testcontainers, springdoc-openapi e Docker.

## Como rodar

Pré-requisitos: JDK 21 e Docker.

```bash
# 1. Sobe o PostgreSQL (porta 5433)
docker compose up -d

# 2. Sobe a API (porta 8081). No Windows: .\mvnw.cmd spring-boot:run
./mvnw spring-boot:run
```

- API: http://localhost:8081
- Swagger UI: http://localhost:8081/swagger-ui.html
- OpenAPI (JSON): http://localhost:8081/v3/api-docs
- Health check: http://localhost:8081/actuator/health

Para subir tudo em containers, banco e API juntos:

```bash
docker compose --profile app up --build
```

### Testes

```bash
./mvnw test
```

Os testes usam um PostgreSQL real, criado pelo Testcontainers, então o Docker precisa estar rodando. Não há banco em memória: o comportamento testado é o mesmo de produção (constraints, locks, `ON CONFLICT`).

## Exemplo de uso

Valores são sempre em **centavos** (`1050` = R$ 10,50).

```bash
# Cria uma conta
curl -X POST localhost:8081/accounts \
  -H 'Content-Type: application/json' \
  -d '{"owner": "Ana"}'
# 201 {"id": "<ID_DA_ANA>", "owner": "Ana", "balance": 0}

# Deposita R$ 100,00: um depósito é uma transferência que sai da conta externa
curl -X POST localhost:8081/transfers \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 3f2a8c1e-5b7d-4e90-a1c2-9d8e7f6a5b4c' \
  -d '{"fromAccountId": "00000000-0000-0000-0000-000000000001",
       "toAccountId": "<ID_DA_ANA>", "amount": 10000}'

# Consulta o saldo
curl localhost:8081/accounts/<ID_DA_ANA>

# Extrato, do lançamento mais novo para o mais antigo
curl 'localhost:8081/accounts/<ID_DA_ANA>/entries?limit=20'
```

### Endpoints

| Método | Rota | Descrição |
|---|---|---|
| `POST` | `/accounts` | Cria uma conta com saldo zero |
| `GET` | `/accounts/{id}` | Consulta a conta e o saldo |
| `POST` | `/transfers` | Transfere entre contas (exige `Idempotency-Key`) |
| `GET` | `/accounts/{id}/entries` | Extrato paginado por cursor (`limit`, `before`) |

### Erros

Todo erro segue o formato [ProblemDetail (RFC 9457)](https://www.rfc-editor.org/rfc/rfc9457), com `Content-Type: application/problem+json`:

```json
{
  "title": "Conflito",
  "status": 409,
  "detail": "Idempotency-Key já foi usada em uma requisição diferente"
}
```

O campo `type` é omitido: pela RFC, `type` ausente equivale a `about:blank`.

| Status | Quando |
|---|---|
| `400` | Corpo, parâmetro ou header inválido. Traz a lista `errors` com `field` e `message`. |
| `404` | Conta ou rota inexistente |
| `409` | `Idempotency-Key` reutilizada com outro corpo, ou constraint do banco violada |
| `422` | Regra de negócio: saldo insuficiente, origem igual ao destino |
| `500` | Erro inesperado. A mensagem é genérica e os detalhes ficam só no log. |

## Arquitetura

```mermaid
flowchart LR
    client([Cliente]) -->|HTTP / JSON| controllers

    subgraph app [Aplicação Spring Boot]
        controllers[Controllers<br/>validação e HTTP]
        services[Services<br/>regras e transações]
        repositories[Repositories<br/>Spring Data JPA]
        handler[ApiExceptionHandler<br/>ProblemDetail]
        controllers --> services --> repositories
        controllers -.exceções.-> handler
    end

    repositories -->|JDBC| db[(PostgreSQL)]
    flyway[Flyway<br/>migrations] -->|na inicialização| db
```

O código é organizado por funcionalidade (`account`, `transfer`, `statement`, `shared`), não por camada técnica. Cada pacote tem o próprio controller, service e repository.

### Modelo de dados

```mermaid
erDiagram
    ACCOUNTS ||--o{ ENTRIES : "tem"
    TRANSACTIONS ||--|{ ENTRIES : "gera 2"

    ACCOUNTS {
        uuid id PK
        varchar owner
        bigint balance "centavos"
        boolean allow_negative
    }
    TRANSACTIONS {
        uuid id PK
        varchar idempotency_key UK
        varchar request_hash "SHA-256 do corpo"
        timestamptz created_at
    }
    ENTRIES {
        bigint id PK "identity: cursor do extrato"
        uuid transaction_id FK
        uuid account_id FK
        bigint amount "negativo = débito"
    }
```

### Fluxo de uma transferência

```mermaid
sequenceDiagram
    autonumber
    participant C as Cliente
    participant API as TransferService
    participant DB as PostgreSQL

    C->>API: POST /transfers + Idempotency-Key
    API->>DB: BEGIN
    API->>DB: INSERT transactions ... ON CONFLICT DO NOTHING
    alt chave já existia
        DB-->>API: 0 linhas
        API->>DB: SELECT transação pela chave
        alt mesmo request_hash
            API-->>C: 200 com o resultado original
        else hash diferente
            API-->>C: 409 Conflict
        end
    else chave nova
        DB-->>API: 1 linha
        API->>DB: SELECT contas FOR UPDATE ORDER BY id
        Note over API: valida saldo (422 se faltar)
        API->>DB: INSERT 2 entries (-valor, +valor)
        API->>DB: UPDATE saldos das 2 contas
        API->>DB: COMMIT
        API-->>C: 201 Created
    end
```

Qualquer erro no meio do caminho (conta inexistente, saldo insuficiente) faz rollback de tudo, inclusive da reserva da chave.

## Decisões de projeto

**Dinheiro em centavos, como `long`/`bigint`.** Ponto flutuante não representa valores decimais com exatidão (`0.1 + 0.2 != 0.3`). Inteiros em centavos eliminam o problema, e o cliente formata a exibição.

**Partidas dobradas.** Toda transferência gera dois lançamentos que somam zero. O saldo da conta é um cache da soma dos seus lançamentos, e a tabela `entries` é a fonte da verdade para auditoria. Lançamentos nunca são editados nem apagados.

**Conta externa.** Dinheiro não surge do nada: um depósito é uma transferência que sai da conta externa (`00000000-0000-0000-0000-000000000001`, criada pela migration `V2`), a única com `allow_negative = true`. Com isso, **a soma de todos os saldos do sistema é sempre zero**, e essa invariante é verificada nos testes.

**Saldo validado duas vezes.** O Java valida (`Account.apply`) e devolve um erro claro. O `CHECK (allow_negative or balance >= 0)` no banco é a última barreira, caso algum caminho ignore o Java.

**Lock pessimista em ordem fixa.** Uma transferência trava as duas contas com `SELECT ... FOR UPDATE`, sempre em ordem de `id`. O lock impede que duas transações leiam o mesmo saldo e uma atualização se perca. A ordem fixa impede deadlock: sem ela, A→B e B→A simultâneas poderiam esperar uma pela outra para sempre. O lock otimista (`@Version`) foi descartado porque, com muita disputa pelas mesmas contas, geraria muitas falhas e novas tentativas.

**Idempotência pelo banco.** A chave é reservada com `INSERT ... ON CONFLICT DO NOTHING` na mesma transação da transferência. "Consultar e depois inserir" teria uma condição de corrida, enquanto aqui o próprio PostgreSQL serializa requisições simultâneas com a mesma chave. O `request_hash` detecta a reutilização da chave com outro corpo (409). Uma transferência que falha não consome a chave, e o cliente pode tentar de novo.

**Paginação por cursor.** O extrato usa `WHERE id < :before ORDER BY id DESC`, atendido pelo índice `(account_id, id)`. Diferente de `OFFSET`, o custo não cresce com o número da página e lançamentos novos não duplicam nem pulam itens entre páginas. Para buscar uma linha a mais do que o pedido (`limit + 1`), não há `COUNT(*)`.

**Entidades ligadas por ID.** `Entry` guarda `accountId` e `transactionId`, sem `@ManyToOne`. Isso evita carregamentos escondidos, e as chaves estrangeiras continuam garantidas no banco.

**Schema versionado com Flyway.** O Hibernate só valida (`ddl-auto: validate`) e nunca altera o banco. Migrations aplicadas nunca são editadas: toda mudança é uma migration nova.

**Testes contra PostgreSQL real.** O Testcontainers sobe o mesmo banco de produção. Um banco em memória não reproduziria `FOR UPDATE`, `ON CONFLICT` nem os `CHECK`s. O teste de concorrência dispara centenas de transferências em paralelo e verifica as invariantes: nenhum saldo negativo, saldo igual à soma dos lançamentos e soma global zero.

## Limitações conhecidas e próximos passos

- **Chaves de idempotência não expiram.** Em produção, as com mais de 24 a 48 horas deveriam ser removidas.
- **O cursor expõe o `id` interno.** Um cursor opaco (codificado) permitiria mudar a ordenação sem quebrar clientes.
- **Sem autenticação.** Qualquer cliente movimenta qualquer conta. Próximo passo: JWT.
- **Sem eventos.** Um *outbox* transacional permitiria publicar "transferência realizada" para outros sistemas sem perder mensagens.
- **Deploy.** A imagem Docker está pronta, mas não há deploy automatizado (por exemplo, AWS).
