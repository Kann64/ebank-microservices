# E-Bank

A small bank built from Spring Boot microservices, with an Angular front end. Clients request a
credit on the web or by chatting with a Telegram bot. Advisers decide on the requests and follow
the bank's activity live.

- **Credit requests** from two channels, handled by one service, each with a reference, a status
  and a decision with its reason
- **Telegram chatbot** that calls the bank through MCP tools, and submits a request only after the
  client presses Confirm
- **Real-time statistics** on account operations with Kafka Streams
- **Keycloak** login, with rights checked by the services themselves
- **Extension: request tracking in Telegram.** Clients ask the bot for the status of their own requests

## Architecture

### The two ways to submit a credit request

Blue is the web path, orange the Telegram path. Both end in `credit-service`, which applies the
same rules and stores the request under the verified identity of the client.

```mermaid
flowchart TB
    client(["Client"])
    angular["Angular :4200"]
    keycloak["Keycloak :8080"]
    telegram["Telegram"]
    gateway["gateway-service :9999"]
    bot["ebank-bot :8058"]
    llm["Language model<br/>(OpenAI or Ollama)"]
    credit["credit-service :8059"]
    db[("Credit database")]

    client -->|"1. form"| angular
    angular -->|"2. REST with the<br/>client's token"| gateway
    gateway -->|"3. REST with the<br/>same token"| credit

    client -->|"1. chat, then Confirm"| telegram
    telegram -->|"2. messages<br/>and buttons"| bot
    bot -->|"3. MCP tool<br/>submitCreditRequest<br/>with the bot's token"| credit

    credit --> db
    angular <-.->|"login<br/>(OpenID Connect)"| keycloak
    keycloak -.->|"public keys"| gateway
    keycloak -.->|"public keys"| credit
    keycloak -.->|"token of the<br/>service account"| bot
    bot <-->|"understands the text,<br/>cannot submit"| llm

    linkStyle 0,1,2 stroke:#257de0,stroke-width:3px
    linkStyle 3,4,5 stroke:#e0622a,stroke-width:3px
```

Keycloak signs a token at login, and the services check it with its public keys. On the web path,
`credit-service` reads the client's identity and role from that token. Telegram knows nothing about
Keycloak, so the client first links the two accounts from a logged-in Angular session. The bot then
only passes on the Telegram user id, which comes from Telegram and never from the conversation:

```mermaid
sequenceDiagram
    actor C as Client
    participant A as Angular
    participant T as Telegram
    participant B as ebank-bot
    participant S as credit-service

    rect rgba(37, 125, 224, 0.12)
        Note over C,S: Linking, once
        C->>A: Link my Telegram account (logged in)
        A->>S: Create a code (client's token)
        S-->>A: Single-use code, valid 10 minutes
        C->>T: /start code
        T->>B: Code + Telegram user id
        B->>S: MCP linkTelegramAccount
        S-->>B: Linked to this client
    end

    rect rgba(224, 98, 42, 0.12)
        Note over C,S: Request
        C->>T: 50000 over 4 years
        T->>B: Message + Telegram user id
        B->>S: MCP checkCreditRequest
        S-->>B: Valid
        B-->>C: Summary with Confirm and Cancel
        Note over B,S: Nothing is stored in credit-service yet
        C->>T: Confirm
        T->>B: Button + Telegram user id
        B->>S: MCP submitCreditRequest
        S-->>B: Reference
        B-->>C: Reference of the request
    end
```

### All services

```mermaid
flowchart TB
    angular["Angular :4200"]
    gateway["gateway-service :9999"]
    bot["ebank-bot :8058"]
    credit["credit-service :8059"]
    customer["customer-service :8056"]
    ebank["ebank-service :8057"]
    analytics["analytics-service :8060"]
    kafka[["Kafka :9092<br/>topic bank-operations"]]
    creditdb[("Credit database")]
    customerdb[("Customer database<br/>(in memory)")]
    accountsdb[("Accounts database")]

    angular -->|REST| gateway
    gateway --> bot & credit & customer & ebank & analytics
    bot -->|MCP| credit & customer & ebank
    ebank -->|"customer of an account"| customer
    ebank -->|"one event per operation"| kafka
    kafka -->|"Kafka Streams"| analytics
    credit --> creditdb
    customer --> customerdb
    ebank --> accountsdb
```

Every service registers with `discovery-service` (Eureka, `:8761`), where the gateway finds it.
Every service except Eureka checks the Keycloak token of each request.

| Folder | Role |
|---|---|
| `discovery-service` | Eureka registry |
| `gateway-service` | Single entry point for Angular; refuses requests without a valid token |
| `customer-service` | Customers of the bank |
| `ebank-service` | Accounts and their debits and credits; publishes each operation to Kafka |
| `credit-service` | Credit requests, decisions, statistics, link with Telegram |
| `analytics-service` | Number and amounts of operations per account and hour, with Kafka Streams |
| `ebank-bot` | Telegram bot for clients, assistant for advisers (web, optionally Discord and Slack) |
| `angular-front` | Web application |
| `keycloak` | Realm imported at startup: roles, clients, demo accounts |

## Launch

You need:

- JDK 21 or later (tested with 23)
- Node.js 24, 22.12 or later, or 20.19 or later
- Docker
- for `ebank-bot`, a language model: an [OpenAI API key](https://platform.openai.com/api-keys) with
  credit, or [Ollama](https://ollama.com) on your computer, which is free
- a Telegram bot token: write to [@BotFather](https://t.me/BotFather) in Telegram, send `/newbot`
  and copy the token

The commands are for PowerShell, from the project folder. On macOS and Linux, replace
`.\mvnw.cmd` with `sh mvnw`. Each service is its own Maven project, so in IntelliJ you can also
add their `pom.xml` files as Maven projects and start the application classes.

**1. Keycloak and Kafka**

```powershell
docker compose up -d
```

Keycloak is ready when <http://localhost:8080/realms/ebank> answers.

**2. The services**, each in its own window. The first start downloads the dependencies.

```powershell
foreach ($s in 'discovery-service', 'gateway-service', 'customer-service', 'ebank-service', 'credit-service', 'analytics-service') { Start-Process powershell -WorkingDirectory "$PWD\$s" -ArgumentList '-NoExit', '-Command', '.\mvnw.cmd spring-boot:run' }
```

Wait until all of them except `discovery-service` are listed on <http://localhost:8761>.

**3. The bot**, last: it connects to the MCP servers of the other services when it starts.

```powershell
$env:OPENAI_API_KEY = 'your key'
$env:TELEGRAM_BOT_TOKEN = 'your token'
cd ebank-bot
.\mvnw.cmd spring-boot:run
```

Without `TELEGRAM_BOT_TOKEN`, everything else works and the Telegram bot stays off. Without
`OPENAI_API_KEY`, `ebank-bot` does not start, but the other services do.

**Free alternative: Ollama.** Instead of OpenAI, the bot can use a model that runs on your
computer. It needs a model that can call tools: `gemma4:12b` has been tested and answers in a
few seconds with a recent graphics card. Install [Ollama](https://ollama.com), then download the
model once:

```powershell
ollama pull gemma4:12b
```

Start the bot with these variables in place of the OpenAI key. Ollama ignores the key, but the bot
needs one that is not empty.

```powershell
$env:OPENAI_API_KEY = 'ollama'
$env:SPRING_AI_OPENAI_BASE_URL = 'http://localhost:11434/v1'
$env:SPRING_AI_OPENAI_CHAT_MODEL = 'gemma4:12b'
$env:TELEGRAM_BOT_TOKEN = 'your token'
cd ebank-bot
.\mvnw.cmd spring-boot:run
```

In IntelliJ, put the same variables in the bot's run configuration. Ollama must be running while
you use the bot: if the bot answers "I could not process your message", check that first. The
first answer can take about 10 seconds, while the model loads.

**4. The web application**, in a new window:

```powershell
cd angular-front
npm ci
npm start
```

Open <http://localhost:4200>. If a page says that a service is unavailable just after the start,
wait half a minute: the gateway learns about new services with a delay.

### Demo accounts

| User | Password | Role |
|---|---|---|
| `imane` | `imane` | Client |
| `yassine` | `yassine` | Client |
| `conseiller` | `conseiller` | Adviser |

The Keycloak console is at <http://localhost:8080> (`admin` / `admin`). These accounts and the
secrets in the repository are for local demonstration only.

To stay logged in with two accounts at once, use a private window for the second one.

### Settings

All are environment variables, and optional except the first.

| Variable | Used by | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | `ebank-bot` | Language model; `ollama` with Ollama |
| `SPRING_AI_OPENAI_BASE_URL`, `SPRING_AI_OPENAI_CHAT_MODEL` | `ebank-bot` | Another model with the same API as OpenAI, such as Ollama; `gpt-4o` by default |
| `TELEGRAM_BOT_TOKEN` | `ebank-bot` | Turns the Telegram bot on |
| `DISCORD_TOKEN`, `DISCORD_ALLOWED_USER_IDS` | `ebank-bot` | Adviser assistant on Discord, for these user ids only |
| `SLACK_APP_TOKEN`, `SLACK_BOT_TOKEN`, `SLACK_ALLOWED_USER_IDS` | `ebank-bot` | Same on Slack |
| `CREDIT_DB_URL`, `EBANK_DB_URL` | `credit-service`, `ebank-service` | Databases, by default files in `ebank-data` in your home folder |
| `KEYCLOAK_ISSUER_URI`, `KAFKA_BOOTSTRAP_SERVERS` | services | Other addresses for Keycloak and Kafka |

### Stop and start over

`docker compose down` stops Keycloak and Kafka and keeps the operations in Kafka. To erase all data,
stop the services, run `docker compose down -v` and delete the folder `ebank-data` in your home
folder. Erase both together: they describe the same accounts.

## Scenarios to test

Follow them in this order.

### 1. A request from the web

1. Log in as `imane` and open **My requests**, then create a new request: 20000 over 24 months.
2. Check the summary and submit. The page shows the reference.
3. **My requests** lists it as pending.

### 2. A request from Telegram, by the same client

1. Still as `imane`, open **Telegram**, link the account and press Start in Telegram.
2. Write `50000 over 4 years` to the bot. It answers with a summary and two buttons.
3. **Interrupted request:** do not press anything and look at **My requests**: nothing was added.
   Press Cancel: still nothing.
4. Write `50000 over 4 years` again and press **Confirm**. The bot answers with the reference.
5. **My requests** now lists both requests, one from the web and one from Telegram.

### 3. The adviser's decision

1. In a private window, log in as `conseiller`. **Dashboard** counts 2 pending requests.
2. **Credit requests** lists both. Review the one from Telegram, give a reason and accept or refuse it.
3. **Dashboard** now counts 1 pending request and 1 accepted or refused, with the average time to a decision.
   Try the filter on the submission period.
4. As `imane`, reload **My requests**: the new status and the reason are there.

### 4. Access rights, checked by the services

Log in as `yassine`, another client. **My requests** is empty and the menu has no adviser pages. To
show that the API refuses too, use this client's token directly:

1. On **My requests**, open the browser's developer tools (F12), **Network** tab, and reload.
2. Click the request `mine` and copy the value of its `Authorization` header, `Bearer` included.
   It is valid for 5 minutes.
3. Replace the token and the reference of the Telegram request:

```powershell
$token = 'Bearer ...'
$ref = 'CR-...'
```

```powershell
curl.exe -s -o NUL -w "read the request of imane: %{http_code}\n" -H "Authorization: $token" "http://localhost:9999/CREDIT-SERVICE/credits/$ref"
curl.exe -s -o NUL -w "take a decision: %{http_code}\n" -H "Authorization: $token" -H "Content-Type: application/json" -d "{}" "http://localhost:9999/CREDIT-SERVICE/credits/$ref/decision"
curl.exe -s -o NUL -w "credit dashboard: %{http_code}\n" -H "Authorization: $token" "http://localhost:9999/CREDIT-SERVICE/credits/stats"
curl.exe -s -o NUL -w "operations dashboard: %{http_code}\n" -H "Authorization: $token" "http://localhost:9999/ANALYTICS-SERVICE/operation-stats"
curl.exe -s -o NUL -w "own requests: %{http_code}\n" -H "Authorization: $token" "http://localhost:9999/CREDIT-SERVICE/credits/mine"
curl.exe -s -o NUL -w "without a token: %{http_code}\n" "http://localhost:9999/CREDIT-SERVICE/credits/mine"
```

The first four answer 403, the list of own requests 200, and the request without a token 401.

### 5. Real-time operation statistics

1. As `conseiller`, open **Operations** in one window and an account from **Accounts** in another.
2. Record a credit and a debit on the account.
3. **Operations** shows them within a few seconds, without a reload: totals, chart and accounts.
   Change the period, or select the account.

The page starts empty, because opening balances are not operations. It keeps 30 days of history.

### 6. Extension: tracking requests in Telegram

1. As `imane`, send `/status` to the bot. It lists the requests from both channels, with their
   status and the reason of the decision.
2. Ask in your own words, for example `where is my last request?`.
3. Stop `credit-service` and send `/status`: the bot says that the service is unavailable. Start it
   again, and `/status` works.
4. As `imane`, unlink the account on the **Telegram** page. The bot no longer answers about the requests.

## Tests

```powershell
foreach ($s in 'ebank-service', 'credit-service', 'analytics-service') { Push-Location $s; .\mvnw.cmd -q test; Pop-Location }
```

```powershell
cd ebank-bot
.\mvnw.cmd test "-Dtest=!EbankBotApplicationTests"
```

```powershell
cd angular-front
npm test -- --watch=false
```

They need neither Docker nor any key. The test left out in `ebank-bot` needs the key and the other
services.
