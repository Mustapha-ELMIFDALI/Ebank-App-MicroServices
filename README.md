# E-Bank : microservices, agent IA et MCP

Application bancaire basée sur des microservices **Spring Boot / Spring Cloud**, un **agent IA** (Spring AI, Google Gemini)
connecté aux services avec **MCP**, une application web **Angular 21** et un bot **Telegram**.
La suite du projet ajoute les **demandes de crédit**, **Apache Kafka** et la connexion avec **Keycloak**.

**Auteur :** Mustapha El Mifdali ([Mustapha-ELMIFDALI](https://github.com/Mustapha-ELMIFDALI))

![Page d'accueil](docs/screens/07-home-light.jpg)

## Sommaire

1. [Architecture](#1-architecture)
2. [Structure du projet](#2-structure-du-projet)
3. [Installation et démarrage](#3-installation-et-démarrage)
4. [Microservices (partie 1)](#4-microservices-partie-1)
5. [Agent IA, MCP et bots (partie 2)](#5-agent-ia-mcp-et-bots-partie-2)
6. [Frontend Angular (partie 3)](#6-frontend-angular-partie-3)
7. [Sécurité](#7-sécurité)
8. [Tests et résultats](#8-tests-et-résultats)
9. [Dépannage](#9-dépannage)
10. [Limites connues](#10-limites-connues)
11. [Demandes de crédit, Kafka et Keycloak](#11-demandes-de-crédit-kafka-et-keycloak-suite-du-projet)
12. [Améliorations de l'interface](#12-améliorations-de-linterface)
13. [Partie 3 : Telegram, MCP et suivi des demandes](#13-partie-3--telegram-mcp-et-suivi-des-demandes)

## Fonctionnalités ajoutées au projet

| Fonctionnalité | Détails |
|---|---|
| Application web Angular avec chat en streaming, mode clair et mode sombre | [Partie 6](#6-frontend-angular-partie-3) |
| Connexion Keycloak (OpenID Connect, PKCE) avec les rôles client et conseiller | [Partie 11.4](#114-sécurité-avec-keycloak) |
| Demandes de crédit, décision du conseiller et tableau de bord | [Partie 11](#11-demandes-de-crédit-kafka-et-keycloak-suite-du-projet) |
| Événements Kafka publiés après l'enregistrement, notifications sans doublon | [Partie 11.3](#113-configuration-de-kafka) |
| Tests reproductibles de l'API et de la sécurité | [Partie 8](#8-tests-et-résultats) |

---

## 1. Architecture

```mermaid
flowchart LR
    U([Navigateur]) --> WEB[angular-front :4200]
    U -->|connexion OIDC| KC[Keycloak :8080]
    WEB -->|REST + token Keycloak| GW[gateway-service :9999]
    GW --> CR[credit-service :8061]
    GW --> NS[notification-service :8062]
    CR -->|événements| K[(Kafka :9092)]
    K -->|décisions| NS
    GW --> CS[customer-service :8085]
    GW --> ES[ebank-service :8057]
    GW --> BOT[ebank-bot :8058]
    ES -->|OpenFeign + Resilience4j| CS
    BOT -->|MCP streamable HTTP| CS
    BOT -->|MCP streamable HTTP| ES
    BOT -->|LLM| AI[Google Gemini]
    TG([Telegram]) <-->|long polling| BOT
    DC([Discord]) <-->|WebSocket| BOT
    CR & NS & CS & ES & BOT & GW -.enregistrement.-> EU[discovery-service :8761]
```

| Service | Port | Rôle | Données |
|---|---|---|---|
| `discovery-service` | 8761 | Annuaire Eureka | aucune |
| `gateway-service` | 9999 | Point d'entrée unique : routage dynamique, CORS, vérification du token et des rôles | aucune |
| Keycloak | 8080 | Connexion OpenID Connect, comptes et rôles (Docker) | volume Docker |
| Kafka | 9092 | Événements des demandes de crédit (Docker) | dans le conteneur |
| `credit-service` | 8061 | Demandes de crédit, décisions, tableau de bord | fichier H2, conservé après un redémarrage |
| `notification-service` | 8062 | Notifications des clients, construites à partir de Kafka | fichier H2, conservé après un redémarrage |
| `customer-service` | 8085 | Gestion des clients via REST et MCP | H2 en mémoire, 3 clients insérés au démarrage |
| `ebank-service` | 8057 | Gestion des comptes bancaires via REST et MCP | H2 en mémoire, 15 comptes insérés au démarrage |
| `ebank-bot` | 8058 | Agent IA pour le web, Telegram et Discord | mémoire des conversations |
| `angular-front` | 4200 | Application web | aucune |

### Traitement d'une question

```mermaid
sequenceDiagram
    actor U as Utilisateur
    participant B as ebank-bot
    participant G as Gemini
    participant C as customer-service
    participant E as ebank-service
    U->>B: Donne-moi les comptes bancaires de Imane
    B->>G: question + mémoire + description des tools MCP
    G-->>B: appeler getAllCustomers
    B->>C: MCP tools/call
    C-->>B: Imane a l'id 2
    B->>G: résultat du tool
    G-->>B: appeler getAccountsByCustomer(2)
    B->>E: MCP tools/call
    E-->>B: les comptes du client 2
    B->>G: résultat du tool
    G-->>B: réponse en Markdown
    B-->>U: les comptes d'Imane
```

### Technologies utilisées

| Couche | Technologies |
|---|---|
| Langages | Java 21, TypeScript |
| Backend | Spring Boot 4.1.1, Spring Data JPA, H2, Lombok, springdoc |
| Microservices | Spring Cloud 2025.1.3 : Gateway, Eureka, OpenFeign, Resilience4j |
| Intelligence artificielle | Spring AI 2.0.1, Google Gemini, MCP (streamable HTTP) |
| Sécurité | Keycloak 26, OpenID Connect, Spring Security OAuth2 Resource Server, keycloak-js |
| Messagerie | Apache Kafka 3.9 (KRaft), Spring for Apache Kafka |
| Bots | TelegramBots 10.3, JDA 6.4 (Discord) |
| Frontend | Angular 21 (signals, signal forms), Bootstrap 5, ngx-markdown |

---

## 2. Structure du projet

```text
ebank-ms-app/
├── discovery-service/      serveur Eureka
├── gateway-service/        gateway et règles de sécurité
├── credit-service/         demandes de crédit, outbox et producteur Kafka
├── notification-service/   consommateur Kafka et notifications
├── keycloak/               realm ebank importé au démarrage
├── customer-service/
│   └── .../customerservice
│       ├── entities/       Customer
│       ├── repository/     Spring Data
│       ├── service/        couche métier
│       ├── controllers/    API REST
│       └── mcp/            tools MCP
├── ebank-service/
│   └── .../ebankservice
│       ├── entities/       BankAccount, AccountType
│       ├── model/          Customer (non enregistré dans ce service)
│       ├── feign/          client OpenFeign et méthode de secours
│       ├── dtos/           requête validée
│       ├── repository/ service/ controllers/
│       └── mcp/            tools MCP
├── ebank-bot/
│   └── .../ebankbot
│       ├── agents/         agent IA
│       ├── controllers/    /chat et /chatStream
│       ├── telegram/       connecteur Telegram
│       └── discord/        connecteur Discord
├── angular-front/          application web
├── tests/                  tests de bout en bout et de sécurité
├── scripts/                start-all et stop-all
├── docs/                   captures, collection Postman, guide des bots
├── docker-compose.yml      Kafka et Keycloak
└── .env.example            modèle de configuration
```

---

## 3. Installation et démarrage

**Prérequis :** Windows, Java 21, Node 22 ou plus récent, Docker Desktop et une [clé API Gemini](https://aistudio.google.com/apikey).

**1. Créer la configuration**

```powershell
Copy-Item .env.example .env
```

| Variable | Obligatoire | Utilité |
|---|---|---|
| `GEMINI_API_KEY` | oui | Accès à Gemini |
| `GEMINI_MODEL` | non | Valeur par défaut : `gemini-3.5-flash-lite` |
| `TELEGRAM_BOT_TOKEN` | non | Active le bot Telegram |
| `TELEGRAM_ALLOWED_USERS` | avec Telegram | Identifiants autorisés à utiliser le bot |
| `DISCORD_BOT_TOKEN` | non | Active le bot Discord |
| `DISCORD_ALLOWED_USERS` | avec Discord | Identifiants autorisés à utiliser le bot |

Le fichier `.env` est ignoré par Git. Il ne doit jamais être commité.

**2. Démarrer l'application**

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -Build
```

Le script démarre d'abord Kafka et Keycloak avec Docker Compose, puis les services.
L'option `-Build` n'est nécessaire que la première fois et après une modification du code Java.

**3. Ouvrir <http://localhost:4200>** et cliquer sur **Sign in with Keycloak**. Les comptes de démonstration sont
dans la [partie 11.5](#115-comptes-de-démonstration). **Create a client account** crée un nouveau compte client.

**4. Arrêter l'application**

```powershell
powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1
```

L'option `-Infra` arrête aussi les conteneurs Kafka et Keycloak.

Depuis un IDE, lancer d'abord `docker compose up -d --wait`, puis respecter cet ordre : discovery, customer, ebank,
credit, notification, gateway, bot, puis `npm start` dans `angular-front`.
Le bot démarre après les deux services métier, car il récupère leurs tools MCP au démarrage.

---

## 4. Microservices (partie 1)

### 4.1 customer-service

| Méthode | Chemin | Résultat |
|---|---|---|
| GET | `/customers` | Tous les clients |
| GET | `/customers/{id}` | Un client, 404 s'il n'existe pas |
| POST | `/customers` | Création : `{"name":"Hajar","email":"hajar@example.com"}` |

![Test Swagger de customer-service](docs/screens/34-swagger-test-customers.jpg)

### 4.2 ebank-service

| Méthode | Chemin | Résultat |
|---|---|---|
| GET | `/accounts` | Tous les comptes |
| GET | `/accounts?customerId=2` | Les comptes d'un client |
| GET | `/accounts/{id}` | Un compte avec son propriétaire |
| POST | `/accounts` | Création : `{"balance":4000,"type":"SAVING_ACCOUNT","customerId":2}` |

Types de comptes : `CURRENT_ACCOUNT` (compte courant) et `SAVING_ACCOUNT` (compte épargne).
L'identifiant et la date de création sont générés par le service.

![Interface Swagger d'ebank-service](docs/screens/30-swagger-ebank.jpg)

### 4.3 Communication avec OpenFeign

Un compte n'enregistre que `customerId`. Lors de la consultation d'un compte, ebank-service demande le propriétaire
à customer-service, par son nom, grâce à Eureka :

```java
@FeignClient(name = "CUSTOMER-SERVICE")
public interface CustomerRestClient {

    @GetMapping("/customers/{id}")
    @CircuitBreaker(name = "customerService", fallbackMethod = "getDefaultCustomer")
    Customer getCustomerById(@PathVariable("id") Long id);
}
```

La réponse ci-dessous contient l'objet `customer` récupéré avec Feign. Il est impossible de créer un compte pour
un client qui n'existe pas (erreur 422).

![Test d'OpenFeign](docs/screens/35-swagger-test-openfeign.jpg)

### 4.4 Tolérance aux pannes avec Resilience4j

Test réalisé : arrêter customer-service, puis consulter plusieurs fois un compte.

**Le compte est toujours retourné, avec un client par défaut :**

![Réponse de secours](docs/screens/40-circuit-breaker-fallback.jpg)

**Après les échecs, le circuit passe à l'état OPEN et les appels ne sont plus envoyés :**

![Circuit ouvert](docs/screens/41-circuit-breaker-open.jpg)

**L'application web informe l'utilisateur :**

![Mode dégradé dans l'application](docs/screens/32-circuit-breaker.jpg)

Pendant la panne, la création d'un compte est refusée (erreur 503), car la réponse de secours ne prouve pas que
le client existe. Quand customer-service redevient disponible, le circuit se referme automatiquement.

### 4.5 Gateway

Les routes sont créées dynamiquement à partir de l'annuaire Eureka :

```java
@Bean
DiscoveryClientRouteDefinitionLocator dynamicRoutes(ReactiveDiscoveryClient rdc, DiscoveryLocatorProperties dlp) {
    return new DiscoveryClientRouteDefinitionLocator(rdc, dlp);
}
```

| Adresse via la gateway | Service |
|---|---|
| `http://localhost:9999/CREDIT-SERVICE/credits` | credit-service |
| `http://localhost:9999/NOTIFICATION-SERVICE/notifications/mine` | notification-service |
| `http://localhost:9999/CUSTOMER-SERVICE/customers` | customer-service |
| `http://localhost:9999/EBANK-SERVICE/accounts` | ebank-service |
| `http://localhost:9999/EBANK-BOT/chatStream?query=...` | ebank-bot |

Les routes métier exigent l'en-tête `Authorization: Bearer <token>`, avec un token émis par Keycloak. Un navigateur
qui les ouvre directement reçoit une erreur 401, et un rôle insuffisant reçoit une erreur 403.

### 4.6 Discovery service

Tous les services s'enregistrent auprès d'Eureka : <http://localhost:8761>.

![Tableau de bord Eureka](docs/screens/28-eureka.jpg)

### 4.7 Tests avec Swagger UI et Postman

| Swagger UI | Adresse |
|---|---|
| customer-service | <http://localhost:8085/swagger-ui/index.html> |
| ebank-service | <http://localhost:8057/swagger-ui/index.html> |
| ebank-bot | <http://localhost:8058/swagger-ui/index.html> |
| credit-service | <http://localhost:8061/swagger-ui/index.html> |
| notification-service | <http://localhost:8062/swagger-ui/index.html> |

![Interface Swagger de customer-service](docs/screens/29-swagger-customer.jpg)

**Postman :** importer [docs/ebank.postman_collection.json](docs/ebank.postman_collection.json) et exécuter la collection
depuis le début. Les deux premières requêtes demandent à Keycloak un token client et un token conseiller, utilisés
par les suivantes. La collection, exécutée avec Newman, l'outil en ligne de commande de Postman, donne 29 assertions
réussies et 0 échec le 11 décembre 2026. La capture ci-dessous date de la version précédente (15 assertions) :

![Résultats Postman](docs/screens/37-postman-report.jpg)

---

## 5. Agent IA, MCP et bots (partie 2)

### 5.1 Agent IA

```java
this.chatClient = builder
        .defaultSystem(systemPrompt, StandardCharsets.UTF_8)
        .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
        .defaultToolCallbacks(tools)
        .build();
```

- **Prompt système** ([system.md](ebank-bot/src/main/resources/prompts/system.md)) : l'agent répond uniquement aux
  questions sur la banque, sinon il répond *Je ne sais pas*.
- **Mémoire :** les LLM sont sans état (stateless), l'agent garde donc une mémoire par utilisateur et par conversation.
- **Tools :** ils sont découverts au démarrage sur les deux serveurs MCP.
- **Streaming :** `/chat` retourne la réponse complète, `/chatStream` l'envoie au fur et à mesure de sa génération.

### 5.2 Serveurs MCP

| Serveur | Tool | Utilité |
|---|---|---|
| `http://localhost:8085/mcp` | `getAllCustomers` | Lister les clients |
| | `findCustomerById` | Chercher un client |
| | `saveCustomer` | Créer un client |
| `http://localhost:8057/mcp` | `getAllBankAccounts` | Lister les comptes |
| | `getAccountsByCustomer` | Lister les comptes d'un client |
| | `getBankAccountById` | Consulter un compte avec son propriétaire |
| | `saveBankAccount` | Créer un compte |

```java
@McpTool(name = "findCustomerById", description = "Find one customer by id")
public Customer findCustomerById(@McpToolParam(description = "The numeric customer id") Long id) {
    return customerService.findCustomerById(id);
}
```

### 5.3 Test avec un client MCP

```powershell
npx @modelcontextprotocol/inspector@0.20.0
```

Choisir **Streamable HTTP**, saisir l'adresse d'un serveur, puis cliquer sur **Connect**, **Tools**, **List Tools**
et **Run Tool**.

**customer-service : 3 tools, exécution de `getAllCustomers`**

![MCP Inspector sur customer-service](docs/screens/38-mcp-inspector-customers.jpg)

**ebank-service : 4 tools, exécution de `getAllBankAccounts`**

![MCP Inspector sur ebank-service](docs/screens/39-mcp-inspector-accounts.jpg)

### 5.4 Test du chatbot avec un client REST

La question *Liste des clients* est envoyée à `/chat`. L'agent appelle customer-service via MCP :

![Test REST du chatbot](docs/screens/36-swagger-test-agent.jpg)

![Interface Swagger d'ebank-bot](docs/screens/31-swagger-bot.jpg)

### 5.5 Test du chatbot avec Telegram

<img src="docs/screens/33-telegram-bot.png" alt="Test du bot E-Bank avec Telegram" width="540">

| Étape | Message | Résultat | Vérification |
|---|---|---|---|
| 1 | `/start` avant autorisation | Accès refusé, le bot affiche l'identifiant (masqué sur l'image) | bot fermé par défaut |
| 2 | `Liste des clients` | 3 clients | identiques à la base de customer-service |
| 3 | `Donne-moi les comptes bancaires de Imane` | 5 comptes | mêmes identifiants, soldes et dates que dans ebank-service |
| 4 | `Ajoute un compte épargne de 4000 MAD pour le client 2` | Compte créé | retrouvé dans ebank-service avec le même identifiant |

Telegram n'affiche pas les tableaux : le connecteur présente donc chaque ligne avec des valeurs séparées par des points.
Configuration : [guide Telegram et Discord](docs/TELEGRAM_DISCORD.md).

### 5.6 Discord

Le connecteur est développé et couvert par des tests unitaires (mentions, messages des autres bots ignorés, liste des
utilisateurs autorisés). Il **n'a pas encore été testé avec un vrai bot Discord**. Il s'active lorsque
`DISCORD_BOT_TOKEN` est renseigné.
Configuration : [guide Telegram et Discord](docs/TELEGRAM_DISCORD.md).

---

## 6. Frontend Angular (partie 3)

- Barre de navigation avec recherche, tableaux avec filtres et tri, formulaires avec validation (signal forms).
- Intercepteurs HTTP pour le token et l'indicateur de chargement, guards sur les pages, routes chargées à la demande.
- Réponses en streaming affichées en Markdown.
- Mode clair et mode sombre, interface responsive à partir de 320 px.
- Les photos sont des illustrations générées par intelligence artificielle.

### Connexion

La connexion et l'inscription se font sur Keycloak. Les captures de la version précédente, avec auth-service,
restent dans `docs/screens` (01 à 06).

![Connexion avec Keycloak](docs/screens/50-keycloak-sign-in.jpg)

### Accueil

| Mode clair | Mode sombre |
|---|---|
| ![](docs/screens/08-home-light-full.jpg) | ![](docs/screens/10-home-dark-full.jpg) |
| ![](docs/screens/07-home-light.jpg) | ![](docs/screens/09-home-dark.jpg) |

### Comptes bancaires

| Mode clair | Mode sombre |
|---|---|
| ![](docs/screens/11-accounts-light.jpg) | ![](docs/screens/12-accounts-dark.jpg) |
| Nouveau compte ![](docs/screens/14-new-account-light.jpg) | Détails avec le propriétaire ![](docs/screens/13-account-details-dark.jpg) |
| Aucun résultat ![](docs/screens/15-empty-light.jpg) | |

### Clients

| Mode clair | Mode sombre |
|---|---|
| ![](docs/screens/16-customers-light.jpg) | ![](docs/screens/17-customers-dark.jpg) |

### Chatbot

| Mode clair | Mode sombre |
|---|---|
| ![](docs/screens/19-bot-answer-light.jpg) | ![](docs/screens/20-bot-answer-dark.jpg) |
| ![](docs/screens/18-bot-light.jpg) | |

### État des services

| Mode clair | Mode sombre |
|---|---|
| ![](docs/screens/21-network-light.jpg) | ![](docs/screens/22-network-dark.jpg) |

### Version mobile

| Accueil | Menu |
|---|---|
| ![](docs/screens/23-mobile-home-light.jpg) | ![](docs/screens/24-mobile-menu-light.jpg) |

| Comptes | Clients | Chatbot |
|---|---|---|
| ![](docs/screens/25-mobile-accounts-dark.jpg) | ![](docs/screens/27-mobile-customers-dark.jpg) | ![](docs/screens/26-mobile-bot-light.jpg) |

---

## 7. Sécurité

| Protection | Détails |
|---|---|
| Connexion | Keycloak, OpenID Connect avec PKCE : les mots de passe ne passent jamais par l'application |
| Attaque par force brute | Keycloak bloque le compte après cinq mots de passe faux |
| Tokens | Signés RS256 par Keycloak, valides 5 minutes, renouvelés par Angular et gardés en mémoire |
| Rôles | `CLIENT` et `CONSEILLER`, vérifiés par la gateway puis par chaque service de crédit |
| Gateway fermée | Toute route non déclarée est refusée : `/mcp`, console H2, endpoints Actuator internes |
| Réseau | Tous les services écoutent uniquement sur `127.0.0.1` |
| Console H2 | Désactivée, sauf si `H2_CONSOLE=true` |
| Agent | Une mémoire par utilisateur authentifié, appels au chat depuis un autre site refusés |
| Bots | Fermés par défaut, seuls les identifiants listés dans `.env` sont autorisés |
| Secrets | Uniquement dans `.env`, qui est ignoré par Git |

---

## 8. Tests et résultats

Résultats du 11 décembre 2026 :

| Test | Réussis | Échoués | Exécution |
|---|---|---|---|
| credit-service et notification-service (unitaires et contexte) | 9 | 0 | `.\mvnw.cmd test` dans chaque service |
| Tests unitaires Angular | 5 | 0 | `npm test` dans `angular-front` |
| Demandes de crédit, droits et Kafka, de bout en bout | 35 | 0 | `node tests/credit.test.mjs` |
| API, MCP et agent, de bout en bout | 32 | 0 | `node tests/api.test.mjs` |
| Attaques de sécurité | 50 | 0 | `node tests/security.test.mjs` |
| Collection Postman | 29 | 0 | Postman ou Newman |
| Telegram par MCP : liaison, dépôt, suivi, droits (16 décembre) | 31 | 0 | `node tests/telegram.test.mjs` |
| credit-service et bot, unitaires (16 décembre) | 43 | 0 | `.\mvnw.cmd test` dans `credit-service` et `ebank-bot` |

Les scripts Node nécessitent que l'application soit démarrée. Ils se connectent avec les comptes de démonstration de
Keycloak et créent des demandes de crédit, un client et un compte de test.

Les captures ci-dessous datent du 22 novembre 2026, avant Keycloak.

### Tests unitaires

![Tests unitaires](docs/screens/42-unit-tests.jpg)

### Tests de l'API, de MCP et de l'agent

![Tests de l'API](docs/screens/43-api-tests.jpg)

### Tests de sécurité

![Tests de sécurité](docs/screens/44-security-tests.jpg)

---

## 9. Dépannage

| Problème | Solution |
|---|---|
| `Ports already in use` | L'application tourne déjà, sinon exécuter d'abord `scripts\stop-all.ps1` |
| Un service ne démarre pas | Consulter `.run\<service>.log` |
| Erreur 503 de la gateway juste après le démarrage | Attendre 15 secondes, le temps de l'enregistrement dans Eureka |
| `127.0.0.1:4200` ne répond pas | Utiliser `http://localhost:4200` |
| Erreur 401 sur une adresse de la gateway | Se connecter et envoyer le token Bearer émis par Keycloak |
| Erreur 403 | Le compte n'a pas le rôle demandé : client pour déposer, conseiller pour décider |
| *Keycloak cannot be reached* sur la page de connexion | Démarrer Docker Desktop, puis `docker compose up -d --wait` |
| Les événements ne partent pas | Kafka est arrêté : ils attendent dans la table outbox de credit-service et partent à son retour |
| Le bot indique qu'il est indisponible | Gemini est surchargé ou le quota est dépassé : patienter ou changer `GEMINI_MODEL` |
| Telegram répond *Accès non autorisé* | Ajouter l'identifiant à `TELEGRAM_ALLOWED_USERS` et redémarrer |
| `409 Conflict` avec Telegram | Un autre programme utilise le même token |

## 10. Limites connues

- Les clients et les comptes sont stockés en mémoire : un redémarrage restaure les données de démonstration.
- Les ports directs (8085, 8057, 8058) ne demandent pas de token, afin de permettre l'utilisation de Swagger et des
  clients MCP sur cette machine. Ils ne doivent pas être exposés.
- Les rôles s'appliquent aux demandes de crédit. Les pages clients et comptes restent ouvertes à tout utilisateur connecté.
- Le realm Keycloak de démonstration contient des mots de passe connus et le client `ebank-tests`, qui accepte un mot de passe :
  à retirer en dehors d'un poste de développement. Keycloak tourne en mode `start-dev`, sans HTTPS.
- Kafka n'a qu'un nœud, sans réplication.
- Le service de configuration et le déploiement Docker des microservices ne font pas partie de cette version.
- Discord reste à tester avec un vrai bot.

---

## 11. Demandes de crédit, Kafka et Keycloak (suite du projet)

Un client dépose une demande de crédit, un conseiller l'accepte ou la refuse avec un motif, et le client est notifié.
Cette partie ajoute deux microservices, Apache Kafka et Keycloak.

### 11.1 Architecture

```mermaid
flowchart LR
    C([Client]) -->|connexion OIDC + PKCE| KC[Keycloak :8080<br/>realm ebank]
    A([Conseiller]) -->|connexion OIDC + PKCE| KC
    C --> WEB[angular-front :4200]
    A --> WEB
    WEB -->|Bearer token| GW[gateway-service :9999<br/>rôles CLIENT / CONSEILLER]
    GW --> CR[credit-service :8061<br/>H2 credit-db]
    GW --> NS[notification-service :8062<br/>H2 notification-db]
    CR -.->|clés publiques| KC
    NS -.->|clés publiques| KC
    GW -.->|clés publiques| KC
    CR -->|outbox puis credit.created<br/>clé = référence| K[(Kafka :9092)]
    CR -->|outbox puis credit.decided<br/>clé = référence| K
    K -->|credit.decided| NS
    T([Client sur Telegram]) -->|/link, /credit, /mesdemandes| BOT[ebank-bot :8058]
    BOT -->|token du compte de service ebank-bot| KC
    BOT -->|outils MCP sur /mcp| CR
```

| Service | Port | Rôle | Données |
|---|---|---|---|
| `credit-service` | 8061 | Dépôt, consultation et décision des demandes, indicateurs du tableau de bord | fichier H2 `data/credit-db` |
| `notification-service` | 8062 | Consomme les décisions dans Kafka et enregistre les notifications des clients | fichier H2 `data/notification-db` |
| Keycloak | 8080 | Connexion OpenID Connect, rôles `CLIENT` et `CONSEILLER` | volume Docker `keycloak-data` |
| Kafka | 9092 | Topics `credit.created` et `credit.decided`, 3 partitions | dans le conteneur |

Le même `credit-service` enregistre les demandes des deux canaux et garde le canal (`ANGULAR` ou `TELEGRAM`).
Le parcours Telegram est décrit dans la [partie 13](#13-partie-3--telegram-mcp-et-suivi-des-demandes).

### 11.2 Lancement

Docker Desktop doit être démarré. Le script lance Kafka et Keycloak, puis les sept services et Angular :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -Build
```

Pour lancer seulement l'infrastructure :

```powershell
docker compose up -d --wait
```

Pour tout arrêter, conteneurs compris (les données restent) :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1 -Infra
```

### 11.3 Configuration de Kafka

Kafka tourne en mode KRaft (sans ZooKeeper) dans [docker-compose.yml](docker-compose.yml), sur un seul nœud.

| Élément | Valeur | Pourquoi |
|---|---|---|
| Adresse | `localhost:9092`, variable `KAFKA_BOOTSTRAP` | écoute seulement sur cette machine |
| Topics | `credit.created`, `credit.decided` | créés au démarrage par `credit-service`, 3 partitions |
| Clé des messages | référence de la demande | les événements d'une demande restent dans l'ordre, sur la même partition |
| Producteur | `acks=all`, idempotence activée | un message confirmé est écrit |
| Consommateur | groupe `notification-service`, `auto-offset-reset=earliest`, acquittement après chaque message | un consommateur arrêté reprend là où il s'était arrêté |

Les événements sont publiés **après l'enregistrement en base** grâce à une table outbox :
la demande et son événement sont écrits dans la même transaction, puis `OutboxRelay` envoie les événements
à Kafka dans l'ordre et ne les marque envoyés qu'après la confirmation de Kafka. Si Kafka est arrêté,
les événements attendent dans la table et partent dès son retour.

Chaque événement a un `eventId` unique :

```json
{
  "eventId": "6f1c…", "type": "CREDIT_DECIDED", "occurredAt": "2026-12-11T11:02:41Z",
  "reference": "CR-20261211-K7Q2MX", "clientId": "623d4330-…", "clientName": "Amina Alaoui",
  "amount": 50000.00, "durationMonths": 24, "status": "REFUSED", "channel": "TELEGRAM",
  "reason": "Revenus insuffisants", "createdAt": "2026-12-11T10:58:12Z", "decidedAt": "2026-12-11T11:02:41Z"
}
```

`notification-service` stocke `eventId` avec une contrainte d'unicité : le même événement reçu deux fois ne crée qu'une notification.

### 11.4 Sécurité avec Keycloak

Le realm `ebank` est importé au premier démarrage depuis [keycloak/ebank-realm.json](keycloak/ebank-realm.json).

| Élément | Configuration |
|---|---|
| Client Angular | `ebank-angular`, public, flux authorization code avec PKCE S256, pas de mot de passe accepté |
| Rôles | `CLIENT` (rôle par défaut des nouveaux comptes), `CONSEILLER` |
| Tokens | access token de 5 minutes, renouvelé par Angular, gardé en mémoire et jamais dans `localStorage` |
| Vérification | la gateway, `credit-service` et `notification-service` vérifient chacun la signature, l'émetteur et l'expiration |
| Protection | blocage temporaire après 5 mots de passe faux |

Les droits sont appliqués côté serveur :

| Action | CLIENT | CONSEILLER |
|---|---|---|
| Déposer une demande `POST /credits` | oui | non |
| Lister ses demandes `GET /credits/mine` | oui | non |
| Lire une demande `GET /credits/{reference}` | seulement la sienne (sinon 403) | oui |
| Lister toutes les demandes `GET /credits` | non (403) | oui |
| Décider `POST /credits/{reference}/decision` | non (403) | oui |
| Tableau de bord `GET /credits/stats` | non (403) | oui |
| Ses notifications `GET /notifications/mine` | oui | non |
| Créer un code de liaison Telegram `POST /telegram/link-code` | oui | non |
| Outils MCP `/mcp` | non (403) | non (403) : réservés au compte de service `ebank-bot` |

`credit-service` lit l'identité du client dans le token (`sub`, `name`, `email`) : le corps de la requête ne contient
que le montant et la durée, un client ne peut pas déposer au nom d'un autre.

### 11.5 Comptes de démonstration

| Utilisateur | Mot de passe | Rôle |
|---|---|---|
| `client1` (Amina Alaoui) | `client1-demo` | CLIENT |
| `client2` (Youssef Bennani) | `client2-demo` | CLIENT |
| `mustapha` (Mustapha El Mifdali) | `mustapha-demo` | CLIENT |
| `conseiller1` (Karim Tazi) | `conseiller1-demo` | CONSEILLER |

Console d'administration Keycloak : <http://localhost:8080/admin>, `admin` / `admin` par défaut (variable `KEYCLOAK_ADMIN_PASSWORD`).
Ces comptes et le client `ebank-tests`, qui sert aux tests automatiques, n'existent que pour la démonstration.

### 11.6 API de credit-service

Via la gateway : `http://localhost:9999/CREDIT-SERVICE/...`

| Méthode | Chemin | Résultat |
|---|---|---|
| POST | `/credits` | Dépôt : `{"amount":50000,"durationMonths":24}`, réponse 201 avec la référence et le statut `PENDING` |
| GET | `/credits/mine` | Les demandes du client connecté |
| GET | `/credits?status=PENDING&from=2026-12-01&to=2026-12-31` | Toutes les demandes, filtrées par statut et période de dépôt |
| GET | `/credits/{reference}` | Une demande |
| POST | `/credits/{reference}/decision` | `{"decision":"REFUSED","reason":"Revenus insuffisants"}`, 409 si déjà traitée |
| GET | `/credits/stats?from=…&to=…` | En attente, acceptées, refusées, délai moyen de décision en secondes |
| POST | `/credits/{reference}/events/replay` | Démonstration : renvoie le même événement de décision à Kafka |

Montant de 1 000 à 2 000 000 MAD, durée de 3 à 360 mois. Les dates de la période sont lues à l'heure de Casablanca, jour de fin inclus.

### 11.7 Scénarios à tester

| # | Scénario | Résultat attendu |
|---|---|---|
| 1 | `client1` dépose 50 000 MAD sur 24 mois depuis la page Credit, vérifie le récapitulatif puis confirme | référence `CR-AAAAMMJJ-XXXXXX`, statut Pending |
| 2 | `conseiller1` ouvre Advisor | la demande apparaît, compteur En attente +1 |
| 3 | `conseiller1` refuse avec un motif | compteurs et délai moyen mis à jour, statut et motif visibles dans l'espace de `client1` |
| 4 | `client1` ouvre Notifications | une notification « refused » avec le motif |
| 5 | `client2` appelle `GET /credits/{référence de client1}` | 403 |
| 6 | `client1` appelle `GET /credits/stats` ou `POST /credits/{référence}/decision` | 403 |
| 7 | Arrêter `notification-service`, décider une demande, redémarrer le service | la notification arrive après le redémarrage |
| 8 | Bouton Replay event (ou `POST /credits/{référence}/events/replay`) | même `eventId` renvoyé, toujours une seule notification |
| 9 | Décider deux fois la même demande | 409, la première décision est conservée |

Les scénarios 5 à 9 sont automatisés :

```powershell
node tests\credit.test.mjs
```

### 11.8 Captures d'écran

| Espace client | Tableau de bord conseiller |
|---|---|
| ![Demandes du client](docs/screens/51-credit-client.jpg) | ![Tableau de bord conseiller](docs/screens/52-advisor-dashboard.jpg) |
| Notifications ![Notifications](docs/screens/53-notifications.jpg) | Connexion ![Connexion Keycloak](docs/screens/50-keycloak-sign-in.jpg) |

---

## 12. Améliorations de l'interface

### 12.1 Nouvelle interface : tableau de bord bancaire

L'application Angular adopte une mise en page de tableau de bord bancaire, vert profond et blanc.

| Élément | Détails |
|---|---|
| Barre latérale | Menu principal (tableau de bord, comptes, clients, crédit, notifications ou espace conseiller selon le rôle) et menu « Others » (assistant, services, déconnexion). Sur téléphone, elle devient un menu qui glisse depuis la gauche. |
| En-tête | Message de bienvenue avec le prénom lu dans le token Keycloak, recherche des comptes, mode clair ou sombre, avatar. |
| Cloche de notifications | Pastille rouge s'il y a des décisions non lues. Elle ouvre un panneau avec les six dernières décisions de crédit, chacune ouvre la page Crédit et passe en lu. Fermeture par Échap ou clic à l'extérieur. Réservée au rôle client. |
| Tableau de bord | Solde total, carte bancaire verte (le plus gros compte, numéro masqué), totaux des comptes courants et épargne, nombre de clients, anneau de répartition du solde, comptes récents, actions rapides et graphique « Balance by customer ». Toutes les valeurs viennent d'ebank-service et de customer-service. |
| Thème | Couleurs définies par variables CSS sur celles de Bootstrap : vert `#0E4436`, sauge `#A8C6BE`, menthe `#E4EFEB`, fond `#EEF1F0`. Police Manrope avec chiffres tabulaires. Mode sombre complet. |
| Accessibilité | Lien d'évitement, focus visible, libellés ARIA sur les boutons d'icône et les graphiques, animation de la barre latérale coupée si le système demande moins d'animations. |

Le style est dans [angular-front/src/styles.css](angular-front/src/styles.css), la mise en page dans
[app.html](angular-front/src/app/app.html) et le tableau de bord dans [pages/home](angular-front/src/app/pages/home).
Les captures de la partie 11.8 montrent encore l'ancienne interface.

### 12.2 Visuels numériques

Les photos des bannières et des cartes sont remplacées par des illustrations 3D sur fond transparent, dans la palette
de l'application : vert, sauge, touches dorées et un rappel discret du zellige. Les anciennes photos restent dans
`angular-front/public/images` (fichiers `.jpg`).

| Visuel | Page |
|---|---|
| `login.png` | Connexion : arche marocaine qui s'ouvre sur un téléphone avec empreinte |
| `current-account.png` | Bannière des comptes et carte « Current accounts » |
| `savings-account.png` | Carte « Savings accounts » : pièces et jeune plante |
| `security.png` | Carte sécurité : bouclier à empreinte et porte de coffre |
| `home.png` | Carte « Your bank on your phone » |
| `customers.png` | Bannière des clients |
| `assistant.png` | Bannière de l'assistant |
| `network.png` | Bannière des services |
| `credits.png` | Bannière des demandes de crédit |

Chaque image est recadrée autour de son sujet. Dans les bannières, le visuel se place à droite sur la carte, avec un
halo menthe, et le titre reste lisible à gauche ; sur téléphone, le visuel passe au-dessus du texte. Les visuels ont été
générés par intelligence artificielle.

---

## 13. Partie 3 : Telegram, MCP et suivi des demandes

Le client dépose une demande de crédit depuis le bot Telegram, avec la même règle et la même identité que sur le web,
et suit ensuite ses demandes depuis le bot. Extension choisie : **suivi des demandes via Telegram**.

### 13.1 Parcours

```mermaid
sequenceDiagram
    actor C as Client
    participant W as Angular
    participant T as Telegram
    participant B as ebank-bot
    participant K as Keycloak
    participant S as credit-service
    C->>W: page Credit, « Link Telegram » (session Keycloak)
    W->>S: POST /telegram/link-code (token client)
    S-->>W: code à usage unique, valable 10 minutes
    C->>T: /link CODE
    T->>B: message (identifiant Telegram de l'expéditeur)
    B->>K: token du compte de service ebank-bot
    B->>S: MCP linkTelegramAccount(code, identifiant Telegram)
    S-->>B: compte lié au client du code
    C->>T: /credit, montant, durée
    B-->>C: récapitulatif, « Répondez oui »
    C->>T: oui
    B->>S: MCP submitCreditRequest(identifiant Telegram, montant, durée)
    S->>S: client lié, règles du formulaire, canal TELEGRAM, outbox Kafka
    S-->>B: référence
    B-->>C: Référence CR-AAAAMMJJ-XXXXXX
    C->>T: /mesdemandes
    B->>S: MCP getMyCreditRequests(identifiant Telegram)
    S-->>B: ses demandes, statut et motif
```

### 13.2 Ce qui garantit l'identité

| Règle | Mise en œuvre |
|---|---|
| Le client associe Telegram depuis une session Angular authentifiée | Le code de liaison est créé par `POST /telegram/link-code`, avec le token Keycloak du client. Il sert une seule fois et expire après 10 minutes. |
| La demande est rattachée à l'identité vérifiée | Les outils MCP reçoivent l'identifiant Telegram que Telegram a mis dans le message, jamais une valeur écrite dans la conversation. `credit-service` retrouve le client lié à cet identifiant. |
| Seul le bot appelle les outils MCP | `/mcp` exige le rôle `EBANK_BOT`, porté uniquement par le compte de service `ebank-bot` (client credentials). Un token client reçoit 403. |
| L'agent Gemini ne peut pas déposer | Le client MCP vers `credit-service` est créé par le code du bot (`CreditDesk`) et n'est pas donné à l'agent. |
| Un échange interrompu ne crée rien | Le brouillon reste dans la mémoire du bot jusqu'au « oui ». « non », `/annuler` ou 15 minutes sans réponse l'effacent. |
| Une liaison par personne | Un compte Telegram par client, un client par compte Telegram. Le client peut délier depuis Angular. |

Le secret du compte de service n'est pas dans le dépôt : `scripts/start-all.ps1` le crée dans `.env`
(`EBANK_BOT_CLIENT_SECRET`) et le donne à Keycloak par `docker-compose.yml`.

### 13.3 Outils MCP de credit-service

| Outil | Rôle |
|---|---|
| `linkTelegramAccount(code, telegramUserId)` | Lie le compte Telegram au client qui a créé le code |
| `getTelegramLink(telegramUserId)` | Indique si le compte est lié, et à qui |
| `submitCreditRequest(telegramUserId, amount, durationMonths)` | Enregistre la demande du client lié, canal `TELEGRAM`, après le « oui » |
| `getMyCreditRequests(telegramUserId)` | Extension : liste les demandes du client lié, avec statut et motif |

### 13.4 Commandes du bot

| Commande | Effet |
|---|---|
| `/link CODE` | Lie le compte Telegram (le bouton « Open Telegram » d'E-Bank envoie aussi `/start CODE`) |
| `/credit` | Démarre une demande : montant, durée, récapitulatif, puis « oui » ou « non » |
| `/credit 50000 24` | Les deux réponses en une fois, puis le récapitulatif |
| `/mesdemandes` | Statut des demandes du client, web et Telegram, avec le motif du conseiller |
| `/annuler` | Abandonne la demande en cours, rien n'est envoyé |
| `/aide` | Aide |

Un compte Telegram non lié reçoit les étapes de liaison. Les identifiants de `TELEGRAM_ALLOWED_USERS` gardent
en plus l'accès à l'agent Gemini, qui connaît tous les clients.

### 13.5 Configuration

| Variable | Utilité |
|---|---|
| `TELEGRAM_BOT_TOKEN` | Token du bot (@BotFather) |
| `TELEGRAM_BOT_USERNAME` | Nom du bot sans @, affiché dans E-Bank à côté du code |
| `EBANK_BOT_CLIENT_SECRET` | Secret du compte de service, créé par `start-all.ps1` |

### 13.6 Démonstration

Le script pas à pas est dans [docs/DEMO.md](docs/DEMO.md). Les vérifications automatiques :

```powershell
node tests\telegram.test.mjs
```

