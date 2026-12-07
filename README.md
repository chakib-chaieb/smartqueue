# SmartQueue

Système distribué de gestion des files d'attente — Spring Boot 3 (Java 17), PostgreSQL, REST + WebSocket, JWT.

## Lancer
1. PostgreSQL : `SMARTQUEUE_DB_PASSWORD=xxx docker compose up -d` (ou une base `smartqueue` existante).
2. Variables d'environnement (voir `.env.example`) : `SMARTQUEUE_DB_PASSWORD`, `SMARTQUEUE_JWT_SECRET` (32+ caractères), `SMARTQUEUE_ADMIN_PASSWORD` (crée le premier admin).
3. `mvn spring-boot:run` puis ouvrir http://localhost:8080
   - `/index.html` client · `/staff.html` employé · `/admin.html` administrateur
4. Admin : créer un service, un employé, puis un guichet (service + employé). Les clients s'inscrivent eux-mêmes.

## Architecture
![Architecture de SmartQueue](docs/architecture.png)

`api` (REST) / `realtime` (WebSocket `/ws?token=`) → `service` (Auth, Ticket, Queue, Stats, Notification, Admin) → `repo` (Spring Data JPA) → PostgreSQL. Le schéma est généré par Hibernate (`ddl-auto=update`, adapté au MVP).

**Documentation complète : [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)** : vue d'ensemble, couches, modèle de données, cycle de vie d'un ticket, diagrammes de séquence, accès simultanés, temps réel, sécurité, choix techniques, déploiement et limites.

## API (en-tête `Authorization: Bearer <jwt>`)
| Rôle | Endpoints |
|---|---|
| public | `POST /api/auth/register` (crée un CLIENT), `POST /api/auth/login` |
| tout utilisateur | `GET /api/auth/me`, `GET /api/services`, `GET /api/notifications`, `POST /api/notifications/{id}/read` |
| CLIENT | `POST /api/tickets {serviceId}`, `GET /api/tickets/me`, `GET /api/tickets/{id}`, `POST /api/tickets/{id}/cancel` |
| EMPLOYEE | `GET /api/counter/me`, `GET /api/counter/queue`, `POST /api/counter/call-next`, `POST /api/counter/tickets/{id}/start\|complete\|no-show` |
| ADMIN | `/api/admin/users`, `/services`, `/counters` (GET/POST/PUT), `PUT /users/{id}/active`, `GET /tickets?status=`, `GET /stats` |

Événements WebSocket : `QUEUE_UPDATED {serviceId}` (public, sans donnée personnelle) et `TICKET_UPDATED {ticketId,status,message}` (envoyé uniquement au propriétaire du ticket).

## Règles implémentées
- Cycle `WAITING → CALLED → IN_PROGRESS → COMPLETED`, plus `CANCELLED` (client, seulement en WAITING) et `NO_SHOW` (employé, après appel). Les transitions sont dans l'entité `Ticket`.
- Numéro unique `SQ-001…` : ligne de séquence verrouillée (`SELECT … FOR UPDATE`) + contrainte `UNIQUE`.
- Appel FIFO : le guichet est verrouillé (un seul ticket actif) et le ticket choisi avec `FOR UPDATE SKIP LOCKED` (deux guichets ne prennent jamais le même ticket).
- Un client ne peut avoir qu'un ticket actif par service ; un employé n'agit que sur les tickets de son guichet ; un client ne lit/annule que ses tickets.
- Position = tickets WAITING créés avant le sien + 1 ; attente estimée = tickets devant × durée moyenne (moyenne des 50 derniers tickets terminés, 5 min par défaut).
- Notifications : appel, début, fin, absence, « votre tour approche » (2 premiers de la file).
- Mots de passe BCrypt ; JWT HS256 ; rôle et état actif relus en base à chaque requête (un compte désactivé perd l'accès immédiatement).

## Tests (`mvn test`, H2 en mode PostgreSQL)
Cycle de vie complet, positions/estimation, annulation, règles de sécurité (401/403), compte désactivé, **10 clients simultanés** (numéros distincts, positions 1..10), **4 guichets simultanés** (tickets distincts), WebSocket (événement reçu, token invalide refusé).

## Non fait / à voir
Priorités avancées, QR code, SMS/e-mail, multi-établissements (périmètre « facultatif » du cahier). Tests Postman : la collection n'est pas fournie, mais tous les endpoints sont listés ci-dessus.

## Interface
Trois espaces avec un design commun (`static/style.css`) : **citoyen** (`index.html` : services, ticket électronique avec position et attente estimée, notifications en direct), **guichet** (`staff.html` : client en cours, appel du suivant, file d'attente) et **administration** (`admin.html` : tableau de bord, services, guichets, utilisateurs, historique).

## Démonstration vidéo (voix et sous-titres français)
`demo/SmartQueue_demo.mp4` (+ `demo/sous-titres-fr.srt`) : scénario complet joué dans l'application réelle, avec voix off (voix Windows « Hortense ») et sous-titres incrustés.

Pour la régénérer (Windows, Edge installé) :
```bash
pip install playwright imageio-ffmpeg
run.cmd                      # démarre SmartQueue en mode démo (nouvelle base H2 vide à chaque démarrage)
python demo/make_video.py    # voix + enregistrement + montage -> demo/SmartQueue_demo.mp4
```
Le texte de la voix est dans `src/main/resources/static/demo/narration.json` ; le scénario dans `static/demo.js`. On peut aussi ouvrir `http://localhost:8090/demo.html` et l'enregistrer avec l'enregistreur Windows (sans voix).
