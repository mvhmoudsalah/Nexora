# Nexora

A social network with graph analysis, built with **plain Java 17** and **vanilla JavaScript**. No Spring and no front-end framework: the HTTP server is the JDK's `HttpServer`, data access is hand-written JDBC, and the friend graph algorithms are implemented from scratch.

![Java](https://img.shields.io/badge/Java-17-orange)
![MySQL](https://img.shields.io/badge/MySQL-8-blue)
![Maven](https://img.shields.io/badge/build-Maven-C71A36)
![Docker](https://img.shields.io/badge/deploy-Docker-2496ED)

## Features

- **Accounts:** register, log in with username or email, profiles, privacy settings, deactivate or delete.
- **Posts:** public, friends-only or private posts with hashtags, trending tags, and image or video attachments.
- **Interactions:** comments, likes, saves, shares and notifications.
- **Social graph:** friend requests, follows, mutual friends, friend recommendations and shortest connection path.
- **Messaging:** direct chats and group chats with unread counts.
- **Groups:** owner, admin and member roles, with ownership transfer.
- **Safety:** blocking, reporting and a moderator queue.

## Graph algorithms

The friendship graph lives in memory (`SocialGraph`) and is loaded from the database at startup. The database remains the source of truth.

| Algorithm | Technique | Used for |
|---|---|---|
| Shortest path | Breadth-first search | How two users are connected |
| Recommendations | Friends of friends, ranked by mutual count | "People you may know" |
| Mutual friends | Set intersection | Profile comparison |
| Connected components | Breadth-first search | Separate friend networks (service layer only) |
| Communities | Label propagation | Tighter clusters (service layer only) |

## Architecture

```mermaid
flowchart LR
    UI[web/ : HTML, CSS, JS] -->|POST /api/method| Main[web.Main]
    Main --> API[ApiController]
    API --> S[Services]
    S --> M[Models + JDBC]
    S --> G[SocialGraph]
    M --> DB[(MySQL / TiDB)]
    UI -->|file upload| C[Cloudinary]
```

```
├── src/
│   ├── web/         HTTP server, sessions, JSON, static files
│   ├── controller/  ApiController (one instance per session)
│   ├── service/     Business logic
│   ├── model/       Entities, rules and SQL
│   ├── graph/       In-memory graph and algorithms
│   └── database/    Connection pool and JDBC helpers
├── web/             Front end
├── database/        schema.sql
├── Dockerfile
└── pom.xml
```

## Getting started

### Try the front end only (demo mode)

Set `USE_MOCK: true` in `web/api.js` and open `web/index.html`. Everything runs in the browser and resets on reload.

Demo login: `7ooqa` / `password123`

### Run the full application

**Requirements:** JDK 17+, Maven 3.9+, and MySQL 8.0.19+ or a TiDB Cloud cluster.

**1. Clone the repository**

```bash
git clone <your-repository-url>
cd <repository-folder>
```

**2. Create the database**

```bash
mysql -h <host> -P <port> -u <user> -p < database/schema.sql
```

> **TiDB users:** TiDB does not support triggers. Remove everything from `DELIMITER $$` to the end of `schema.sql` before importing. The database-level safety checks in that section will not apply.

Then create the table used for remember-me tokens:

```sql
USE social_network;

CREATE TABLE remember_tokens (
  token_hash CHAR(64) PRIMARY KEY,
  user_id    INT NOT NULL,
  expires_at DATETIME NOT NULL,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);
```

**3. Set environment variables**

| Variable | Required | Description |
|---|---|---|
| `DB_HOST` | Yes | Database host |
| `DB_PORT` | Yes | `3306` for MySQL, `4000` for TiDB Cloud |
| `DB_NAME` | Yes | `social_network` |
| `DB_USER` | Yes | Database user |
| `DB_PASSWORD` | Yes | Database password |
| `PORT` | No | HTTP port (default `8080`) |
| `WEB_DIR` | No | Front-end folder (default `web`) |

The connection requires verified TLS (`sslMode=VERIFY_IDENTITY`). For a local MySQL server without a trusted certificate, change it to `sslMode=PREFERRED` in `ConnectDB.java` for development only.

**4. Build and run**

```bash
mvn -DskipTests package
java -jar target/nexora.jar
```

Open <http://localhost:8080>.

### Run with Docker

Create a `.env` file with the variables above (do not commit it), then:

```bash
docker build -t nexora .
docker run -p 8080:8080 --env-file .env nexora
```

## Media uploads

The browser uploads files directly to [Cloudinary](https://cloudinary.com) using an unsigned preset. To use your own account, edit `CONFIG.CLOUDINARY` in `web/api.js`. Limits checked in the browser: 10 MB per image, 100 MB per video.

## API

Every public `ApiController` method that returns `ApiResponse` is available as `POST /api/{method}`. The JSON body uses the Java parameter names.

```bash
curl -c cookies.txt -H "Content-Type: application/json" \
  -d '{"usernameOrEmail":"alice","password":"your-password"}' \
  http://localhost:8080/api/login

curl -b cookies.txt -H "Content-Type: application/json" \
  -d '{"content":"Hello #nexora","visibility":"public"}' \
  http://localhost:8080/api/createPost
```

Response format:

```json
{ "ok": true, "data": {}, "error": null }
```

`GET /health` returns `ok`.

| Area | Example methods |
|---|---|
| Account | `register`, `login`, `logout`, `getProfile`, `searchUsers` |
| Posts | `createPost`, `editPost`, `getUserPosts`, `searchByHashtag` |
| Interactions | `likePost`, `addComment`, `savePost`, `sharePost` |
| Social | `addFriend`, `followUser`, `getRecommendations`, `getShortestPath` |
| Messaging | `openChat`, `sendMessage`, `getMessages` |
| Groups | `createGroup`, `joinGroup`, `changeGroupRole` |
| Moderation | `blockUser`, `reportPost`, `getReports`, `resolveReport` |

To make a user a moderator:

```sql
UPDATE users SET is_moderator = TRUE WHERE username = 'your_username';
```

## Security

- Passwords are hashed with BCrypt (cost 12).
- SQL values are passed through prepared statements.
- Session cookies are `HttpOnly` and `SameSite=Lax`, plus `Secure` behind HTTPS.
- API requests are checked for same origin.
- Login and registration are rate limited per IP.

## Current limitations

- Sessions and the social graph are held in memory, so run a single instance. A restart logs users out.
- API calls are processed one at a time.
- There are no automated tests yet.

## Author

**Nexora**
