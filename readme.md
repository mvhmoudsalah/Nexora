# Nexora

**Nexora** is a social network built around one idea: everything is a node in a graph. Friends, followers and groups are connected, and the app can show you the shortest path between any two people.

It is a university project for Computer & Systems Engineering (Java OOP + databases + graph algorithms), with a Java backend, a MySQL database and a dark-themed single-page frontend.

## Features

**Social graph**
- Friend requests (send, accept, decline, cancel) and friendships
- Follow / unfollow
- Mutual friends between two users
- "People you may know" recommendations based on mutual friends
- Shortest path between two users ("How you're connected", found with BFS)
- Block users

**Posts**
- Text posts with #hashtags, photos and videos
- Visibility: public, friends, or only me
- Likes, comments, saved posts
- Share a post to your profile with an optional caption (Facebook style), with a share count on the original
- Trending hashtags and hashtag search

**Messaging and groups**
- Direct messages and group chats
- Groups with owner / admin / member roles, ownership transfer

**Account and safety**
- Register, log in, edit profile and avatar
- Privacy settings (private account, default post visibility, who can message me)
- Notifications
- Report posts and users, with a moderation page
- Dark and light themes with five color palettes

## Project structure

```
Social_Network/
├── web/            Single-page app (HTML, CSS, vanilla JS)
│   ├── index.html
│   ├── app.js           UI and routing
│   ├── api.js           The only file that talks to the backend (plus a demo mode)
│   └── style.css
├── src/
│   ├── controller/      ApiController: the API layer
│   ├── service/         SocialNetworkService, GroupService, MessagingService, ModerationService
│   ├── database/        ConnectDB, DbUtil, Sql, DuplicateEntryException
│   ├── graph/           SocialGraph, GraphAlgorithms (BFS, recommendations)
│   └── model/           content, enums, group, messaging, social, system, user
├── database/            SQL schema
├── lib/                 jbcrypt, mysql-connector-j
└── build.xml
```

The layers are: `controller` → `service` → `database` → `model`, with `graph` kept independent of the database.

## Tech stack

- **Backend:** Java, JDBC
- **Database:** MySQL
- **Libraries:** jBCrypt (password hashing), MySQL Connector/J
- **Frontend:** HTML, CSS, vanilla JavaScript (no framework)

## Getting started

### Try the frontend in demo mode (no backend needed)

1. Open the `frontend/` folder.
2. In `api.js`, make sure `USE_MOCK: true`.
3. Open `index.html` in a browser (or use a simple static server such as the VS Code Live Server extension).
4. Log in with `7ooqa` / `password123`.

Demo data lives in the browser and resets when you reload the page.

## API overview

The frontend sends every request as `POST {BASE_URL}/{methodName}` with a JSON body, and the server replies with:

```json
{ "ok": true, "data": { }, "error": null }
```

Each method in `ApiController` is one endpoint (for example `login`, `createPost`, `sharePost`, `getShortestPath`). Enums travel as lowercase strings, dates as ISO strings. File uploads go to `POST {BASE_URL}/upload`. See the comments at the top of `frontend/api.js` for the full contract.

## Graph algorithms

| Feature | Algorithm |
|---|---|
| Shortest path between two users | Breadth-first search over friendships |
| Mutual friends | Intersection of two friend sets |
| Friend recommendations | Count friends-of-friends, ranked by number of mutual friends |

## Author

**NexoraTeam**
Computer & Systems Engineering, Zagazig University