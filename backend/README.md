# Hoodie Backend

REST API built with Ktor (Netty). It listens on `0.0.0.0:8080` and uses a Neon PostgreSQL
database. Endpoint contract: [../docs/API.md](../docs/API.md).

## File layout

```
backend/
├─ build.gradle.kts          Plugins, dependencies; `run` loads .env
├─ gradle/libs.versions.toml All versions (version catalog)
├─ .env.example              Template for .env (copy it to .env)
├─ uploads/                  Uploaded photos (ignored by git), served at /uploads/...
└─ src/main/
   ├─ resources/logback.xml  Logging settings
   └─ kotlin/com/hoodie/
      ├─ Application.kt      main() and module(): installs the plugins in order
      ├─ plugins/            Ktor plugins, one per file
      │  ├─ Serialization.kt   JSON (kotlinx.serialization)
      │  ├─ Security.kt        JWT verification (JWT_SECRET)
      │  ├─ StatusPages.kt     Error → HTTP status code
      │  ├─ Database.kt        HikariCP + Exposed connection (DATABASE_URL)
      │  └─ Routing.kt         Collects all routes; /health lives here
      ├─ routes/             One route file per feature (fun Route.xxxRoutes())
      │  ├─ AuthRoutes.kt      /auth/register, /auth/login, /auth/me
      │  ├─ PlaceRoutes.kt     /places, /places/mine, /places/{id}, /places/{id}/photos
      │  ├─ PlaceDetailQueries.kt  Database reads shared by the detail, review and favorite routes
      │  ├─ ReviewRoutes.kt    /places/{id}/reviews
      │  └─ FavoriteRoutes.kt  /favorites, /favorites/{placeId}
      ├─ db/
      │  ├─ Tables.kt          Exposed table definitions
      │  └─ Seed.kt            Sample data for development
      └─ models/             Request/response models (@Serializable), one file per feature
         ├─ AuthDto.kt         Register, login, user
         ├─ PlaceDto.kt        Place list, creating and changing a place, photos
         ├─ PlaceSchedule.kt   Opening hours and event dates: validation
         ├─ ReviewDto.kt       Place detail, reviews
         ├─ FavoriteDto.kt     Adding a favorite
         └─ ErrorResponse.kt   Error body: {"error": "..."}
```

When you add an endpoint: put its models in the matching file under `models/` and its route in
the matching file under `routes/`. The Android app has files with the same names under
`data/remote/dto/`; field names must be identical on both sides.
If you create a new route file, call it from `plugins/Routing.kt`.

## Requirements

- JDK 17 (check with `java -version`)
- You do not need to install Gradle; `./gradlew` downloads the right version itself.

## Environment variables

The server reads these variables at startup. If one is missing, it stops with an error that
names the missing variable.

| Variable | Required | Description |
|----------|----------|-------------|
| `DATABASE_URL` | yes | Neon connection string, pasted as Neon shows it: `postgresql://<user>:<password>@<host>/<db>?sslmode=require`. A JDBC URL (`jdbc:postgresql://...`) also works. |
| `JWT_SECRET` | no | Secret used to sign login tokens. If it is not set, the server picks a random one at each start, so users have to log in again after a restart. |
| `DATABASE_USER` | no | Overrides the user name in `DATABASE_URL`. Needed only if the URL has no credentials. |
| `DATABASE_PASSWORD` | no | Overrides the password in `DATABASE_URL`. Needed only if the URL has no credentials. |

Keep the values in `backend/.env`. Start by copying the template:

```sh
cp .env.example .env
```

```sh
DATABASE_URL=postgresql://user:password@ep-example-123456.eu-central-1.aws.neon.tech/neondb?sslmode=require
```

`DATABASE_URL` is the only value you need. Add `JWT_SECRET` (e.g. from `openssl rand -base64 48`)
only if restarting the server and logging in again gets annoying.

`./gradlew run` loads `backend/.env` by itself (see the `run` task in `build.gradle.kts`), on
Linux, macOS and Windows alike. A variable that is already set in the shell wins over the file.
If you start the server from IntelliJ IDEA instead, enter the variables under
Run Configuration → *Environment variables*.

## Database and sample data

Each developer uses their own Neon **branch** (Neon dashboard → Branches → create from `main`),
so test data does not mix. Put that branch's connection string into your own `backend/.env`.

At startup the server:

1. creates the tables from `db/Tables.kt` that do not exist yet, and adds the columns listed in
   `addNewColumns()` to an existing `places` table (add a column there when you add one later);
2. inserts the sample data from `db/Seed.kt` that is missing. This is idempotent: restarting the
   server never creates duplicates. Sample events that are over get a new date in the future.

Sample data: 2 users, 8 places and 4 events around Kadıköy (every category), 8 reviews and 3 favorites.
**Place `1`** ("Moda Kahve") always exists and has two reviews, so the detail screen can be tested
with `placeId = 1`.

Test accounts (sample data, not secrets):

| E-mail | Password | Display name |
|--------|----------|--------------|
| `test@hoodie.dev` | `test123` | Test User |
| `ayse@hoodie.dev` | `test123` | Ayşe |

## Writing routes

Three helpers cover what most routes need:

```kotlin
authenticate(JWT_AUTH) {                       // 🔒 endpoints: no valid token → 401 {"error": ...}
    post("/favorites") {
        val userId = call.userId()             // signed-in user's id, read from the token
        val body = call.receive<FavoriteRequest>()   // bad JSON / missing field → 400
        val exists = dbQuery {                 // database work, off the request threads
            !Places.selectAll().where { Places.id eq body.placeId }.empty()
        }
        if (!exists) throw ApiException(HttpStatusCode.NotFound, "Place not found")
        ...
    }
}
```

- `authenticate(JWT_AUTH) { }` and `call.userId()` are in `plugins/Security.kt`. `call.userId()`
  only works inside an `authenticate` block.
- `dbQuery { }` is in `plugins/Database.kt`. It moves the blocking JDBC call off Ktor's request
  threads and wraps the block in a transaction.
- `throw ApiException(status, "message")` (in `plugins/StatusPages.kt`) answers with
  `{"error": "message"}` and the given status, as described in docs/API.md. Unexpected
  exceptions become `500 {"error": "Internal server error"}` and are logged.
- Never log passwords or tokens, and never put them in an error message.

## Commands

Run every command inside `backend/` (on Windows use `gradlew.bat` instead of `./gradlew`).

| Command | What it does |
|---------|--------------|
| `./gradlew build` | Compiles and packages the server (there are no automated tests; see [../docs](../docs)) |
| `./gradlew run` | Starts the server at `http://localhost:8080` |
| `./gradlew clean` | Deletes build output |

Check that the server is running:

```sh
curl http://localhost:8080/health
# ok
```

The Android emulator reaches the server at `http://10.0.2.2:8080/`.
