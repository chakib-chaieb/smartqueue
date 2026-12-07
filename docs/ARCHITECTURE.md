# Architecture de SmartQueue

SmartQueue est une application web de gestion de files d'attente : un citoyen prend un ticket à distance, un employé appelle le suivant depuis son guichet, un administrateur supervise. Tout le monde voit les changements **en temps réel**.

![Architecture de SmartQueue](architecture.png)

## 1. Vue d'ensemble

```mermaid
flowchart TB
  subgraph Clients["Navigateurs : HTML, CSS, JavaScript"]
    C1["Espace citoyen<br/>index.html"]
    C2["Espace guichet<br/>staff.html"]
    C3["Administration<br/>admin.html"]
  end
  subgraph Backend["Serveur Spring Boot"]
    SEC["Sécurité JWT<br/>JwtAuthFilter, SecurityConfig"]
    API["API REST<br/>contrôleurs"]
    WS["WebSocket /ws<br/>RealtimeHub"]
    SVC["Services métier<br/>Ticket, Queue, Auth, Admin, Stats, Notification"]
    REPO["Repositories<br/>Spring Data JPA et Hibernate"]
  end
  DB[("PostgreSQL")]
  C1 & C2 & C3 -->|"HTTP JSON + jeton JWT"| SEC
  SEC --> API --> SVC --> REPO --> DB
  SVC -->|"événements après commit"| WS
  WS -.->|"WebSocket"| C1 & C2 & C3
```

Deux canaux de communication, avec des rôles différents :

| Canal | Sert à | Exemple |
|---|---|---|
| **REST (HTTP + JSON)** | Les actions : question → réponse | `POST /api/tickets` : « je prends un ticket » |
| **WebSocket** | Les mises à jour : le serveur prévient tout seul | « Ahmed, c'est ton tour ! » |

## 2. Les couches (chacune a un seul rôle)

| Couche | Package | Rôle |
|---|---|---|
| Présentation | `static/` | Pages HTML/CSS/JS (citoyen, guichet, admin) |
| Sécurité | `security/` | Lit le jeton JWT, identifie l'utilisateur, protège les routes par rôle |
| API | `api/` | Contrôleurs REST, objets d'échange (DTO), gestion des erreurs |
| Métier | `service/` | Toutes les règles : statuts, attribution, estimation, statistiques |
| Temps réel | `realtime/` | Connexions WebSocket et envoi des événements |
| Données | `repo/` et `domain/` | Entités JPA et requêtes vers PostgreSQL |
| Configuration | `config/` | Initialisation (séquence de tickets, premier administrateur) |

```
src/main/java/com/smartqueue
├── SmartQueueApplication.java
├── api/        AuthController, TicketController, CounterController, AdminController, Dtos, GlobalExceptionHandler
├── security/   SecurityConfig, JwtService, JwtAuthFilter, CurrentUser
├── service/    AuthService, TicketService, QueueService, AdminService, StatsService, NotificationService, QueueMetrics
├── realtime/   WebSocketConfig, QueueSocketHandler, RealtimeHub
├── repo/       UserRepository, TicketRepository, CounterRepository, ...
├── domain/     AppUser, ServiceType, Counter, Ticket, Notification, TicketSequence + énumérations
└── config/     DataInitializer
```

## 3. Modèle de données

```mermaid
erDiagram
  USERS ||--o{ TICKETS : "demande"
  SERVICES ||--o{ TICKETS : "concerne"
  SERVICES ||--o{ COUNTERS : "dispose de"
  COUNTERS ||--o{ TICKETS : "traite"
  USERS ||--o| COUNTERS : "est affecté à"
  TICKETS ||--o{ NOTIFICATIONS : "génère"
  USERS ||--o{ NOTIFICATIONS : "reçoit"
  USERS {
    bigint id PK
    string full_name
    string email UK
    string password "haché avec BCrypt"
    string role "CLIENT, EMPLOYEE, ADMIN"
    boolean active
  }
  SERVICES {
    bigint id PK
    string name
    string description
    boolean is_active
  }
  COUNTERS {
    bigint id PK
    string name
    bigint service_id FK
    bigint employee_id FK "unique"
    string status "ACTIVE, CLOSED"
  }
  TICKETS {
    bigint id PK
    string ticket_number UK "SQ-001"
    bigint user_id FK
    bigint service_id FK
    bigint counter_id FK
    string status
    timestamp created_at
    timestamp called_at
    timestamp completed_at
    bigint version "verrou optimiste"
  }
  NOTIFICATIONS {
    bigint id PK
    bigint user_id FK
    bigint ticket_id FK
    string message
    boolean is_read
    timestamp created_at
  }
  TICKET_SEQUENCE {
    string name PK
    bigint current_value
  }
```

`TICKET_SEQUENCE` est une table à une seule ligne, utilisée pour fabriquer des numéros de ticket sans doublon (voir section 5).

## 4. Cycle de vie d'un ticket

```mermaid
stateDiagram-v2
  [*] --> WAITING : prise du ticket
  WAITING --> CALLED : appel par un guichet
  WAITING --> CANCELLED : annulation par le client
  CALLED --> IN_PROGRESS : début du traitement
  CALLED --> NO_SHOW : client absent
  IN_PROGRESS --> COMPLETED : fin du traitement
  COMPLETED --> [*]
  CANCELLED --> [*]
  NO_SHOW --> [*]
```

Les transitions sont codées dans l'entité `Ticket` : un changement de statut impossible lève une erreur (HTTP 409). Un client ne peut annuler que tant que son ticket est `WAITING`.

## 5. Scénarios principaux

### Prendre un ticket

```mermaid
sequenceDiagram
  actor Client
  participant UI as Navigateur
  participant API as TicketController
  participant S as TicketService
  participant DB as PostgreSQL
  participant H as RealtimeHub
  Client->>UI: clic sur Prendre un ticket
  UI->>API: POST /api/tickets avec jeton JWT
  API->>S: create(userId, serviceId)
  S->>DB: verrou de la ligne ticket_sequence
  S->>DB: INSERT du ticket SQ-00N
  S->>H: queueChanged(serviceId) après commit
  API-->>UI: 201 avec numéro, position, attente estimée
  H-->>UI: WebSocket QUEUE_UPDATED vers tous les écrans
```

### Appeler le suivant

```mermaid
sequenceDiagram
  actor Employe as Employé
  participant Q as QueueService
  participant DB as PostgreSQL
  participant N as NotificationService
  participant H as RealtimeHub
  actor Client
  Employe->>Q: POST /api/counter/call-next
  Q->>DB: verrou du guichet
  Q->>DB: plus ancien ticket WAITING avec SKIP LOCKED
  Q->>DB: statut CALLED et guichet affecté
  Q->>N: notify(ticket)
  N->>H: TICKET_UPDATED vers le propriétaire seulement
  H-->>Client: Le ticket SQ-001 est appelé au Guichet 1
```

## 6. Accès simultanés (le point délicat)

| Problème | Solution dans le code |
|---|---|
| 10 clients prennent un ticket en même temps : risque de **numéros en double** | Une ligne `ticket_sequence` verrouillée (`SELECT ... FOR UPDATE`) : un seul client passe à la fois. En plus, contrainte `UNIQUE` sur `ticket_number` |
| 2 guichets appellent en même temps : risque de **prendre le même client** | Le ticket est choisi avec `FOR UPDATE SKIP LOCKED` : un ticket déjà pris par un collègue est ignoré |
| Un guichet appelle 2 fois de suite : risque de **2 clients actifs** | La ligne du guichet est verrouillée, et l'appel est refusé (409) tant que le ticket en cours n'est pas terminé |
| Deux modifications du même ticket | Verrou optimiste : colonne `version` sur `Ticket` |

Ces cas sont couverts par des tests automatiques (`ConcurrencyTest`) : 10 clients simultanés obtiennent 10 numéros distincts, et 4 guichets simultanés appellent 4 tickets différents.

## 7. Temps réel

- Le navigateur ouvre `ws://serveur/ws?token=<jeton JWT>`. Le jeton est vérifié à la connexion, sinon la connexion est fermée.
- `RealtimeHub` garde les connexions ouvertes et envoie les messages **après le commit** de la transaction, pour ne jamais annoncer un changement qui n'est pas encore enregistré.
- Deux types d'événements :
  - `QUEUE_UPDATED {serviceId}` : envoyé à tous, **sans donnée personnelle**. Les écrans se rafraîchissent.
  - `TICKET_UPDATED {ticketId, status, message}` : envoyé **uniquement au propriétaire** du ticket.
- Notification « votre tour approche » : envoyée une seule fois aux deux premiers de la file.

## 8. Sécurité

| Mesure | Détail |
|---|---|
| Mots de passe | Hachés avec **BCrypt**, jamais stockés en clair |
| Authentification | Jeton **JWT** (HS256), durée limitée. Le rôle et l'état « actif » sont relus en base à chaque requête : un compte désactivé perd l'accès immédiatement |
| Autorisations | `/api/admin/**` : ADMIN, `/api/counter/**` : EMPLOYEE, `/api/tickets/**` : CLIENT, le reste : utilisateur connecté, tout le reste est refusé par défaut |
| Contrôle côté serveur | Un client ne lit et n'annule que **ses** tickets. Un employé n'agit que sur les tickets de **son** guichet |
| Inscription | Toujours en rôle CLIENT. Les comptes employé et admin sont créés par un administrateur |
| Secrets | Variables d'environnement (`SMARTQUEUE_DB_PASSWORD`, `SMARTQUEUE_JWT_SECRET`...). Rien dans le dépôt, sauf des valeurs de démonstration signalées comme telles |
| Erreurs | Même message pour « compte inconnu » et « mauvais mot de passe » |

## 9. API REST

| Rôle | Routes |
|---|---|
| Public | `POST /api/auth/register`, `POST /api/auth/login` |
| Tout utilisateur connecté | `GET /api/auth/me`, `GET /api/services`, `GET /api/notifications`, `POST /api/notifications/{id}/read` |
| CLIENT | `POST /api/tickets`, `GET /api/tickets/me`, `GET /api/tickets/{id}`, `POST /api/tickets/{id}/cancel` |
| EMPLOYEE | `GET /api/counter/me`, `GET /api/counter/queue`, `POST /api/counter/call-next`, `POST /api/counter/tickets/{id}/start`, `.../complete`, `.../no-show` |
| ADMIN | `/api/admin/users`, `/api/admin/services`, `/api/admin/counters`, `GET /api/admin/tickets`, `GET /api/admin/stats` |

Codes HTTP : 200/201 succès, 400 données invalides, 401 non connecté, 403 rôle interdit, 404 introuvable, 409 conflit (statut impossible, ticket déjà pris).

## 10. Pourquoi ces technologies ?

| Technologie | Pourquoi |
|---|---|
| **Java 17 + Spring Boot 3** | Serveur web, sécurité et accès aux données prêts à l'emploi. On code surtout les règles métier |
| **Spring Security + JWT** | Authentification sans session côté serveur : simple à répartir sur plusieurs machines |
| **Spring Web (REST)** | Échanges simples en JSON, faciles à tester avec Postman |
| **Spring WebSocket** | Le serveur peut pousser les changements sans que le navigateur redemande en boucle |
| **PostgreSQL** | Base relationnelle fiable, avec verrous de lignes (`FOR UPDATE`, `SKIP LOCKED`) indispensables ici |
| **JPA / Hibernate** | On écrit des classes Java, les tables sont générées. Peu de SQL à la main |
| **BCrypt** | Hachage lent et salé, adapté aux mots de passe |
| **HTML / CSS / JavaScript** | Pas de framework lourd : trois pages simples qui parlent à l'API |
| **H2 (tests et démo)** | Base en mémoire : tests et démonstration sans installer PostgreSQL |
| **JUnit + MockMvc** | Tests automatiques du cycle de vie, de la sécurité, de la concurrence et du WebSocket |

## 11. Déploiement

| Mode | Comment |
|---|---|
| **Démo** | `run.cmd` : base H2 en mémoire, identifiants de test, page sur `http://localhost:8090` |
| **Avec PostgreSQL** | `run-postgres.cmd` (ou `docker compose up -d` pour la base), variables d'environnement pour les mots de passe |
| **Réparti** (cahier des charges) | Machine 1 : client web, machine 2 : interfaces employé/admin, machine 3 : serveur Spring Boot, machine 4 : PostgreSQL. Les navigateurs parlent au serveur en HTTP et WebSocket, le serveur parle à la base en JDBC |

## 12. Tests

9 tests automatiques (`mvn test`), sur une base H2 en mode PostgreSQL :

- `ApiFlowTest` (5) : cycle de vie complet, position et estimation, annulation, règles de sécurité (401/403), compte désactivé.
- `ConcurrencyTest` (2) : 10 clients simultanés, 4 guichets simultanés.
- `WebSocketTest` (2) : événement reçu en temps réel, jeton invalide refusé.

## 13. Limites connues et évolutions

- Le schéma est généré par Hibernate (`ddl-auto=update`) : pratique pour le projet, mais en production on utiliserait des migrations (Flyway).
- `RealtimeHub` garde les connexions en mémoire : une seule instance du serveur. Pour plusieurs instances, il faudrait un courtier de messages (Redis, RabbitMQ).
- Le jeton JWT est conservé dans le navigateur (`localStorage`) : à compléter par HTTPS en production.
- Pistes du cahier des charges : priorités avancées, QR code, SMS ou e-mail, plusieurs établissements, estimation basée sur l'historique.
