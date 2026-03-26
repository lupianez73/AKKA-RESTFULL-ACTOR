# Fotones — Akka HTTP REST API

Image search and composition service built with Akka HTTP and the actor model. Searches for images via Google Custom Search, downloads them, and composes them into a single foton saved as `<uuid>-foton.jpg`.

---

## Requirements

- **Java 8** (`JAVA_HOME` must point to a JDK 1.8 installation)
- **sbt** 1.x — [install guide](https://www.scala-sbt.org/download.html)
- **Scala** 2.12 (managed by sbt, no manual install needed)

---

## Dependencies

Managed by sbt via `build.sbt`:

| Library | Version | Purpose |
|---|---|---|
| akka-actor | 2.5.0 | Actor model |
| akka-http | 10.1.5 | HTTP server & client |
| akka-stream | 2.5.17 | Stream processing |
| akka-http-spray-json | 10.1.5 | JSON marshalling |
| play-json | 2.6.10 | JSON parsing |
| mongo-scala-driver | 2.4.2 | MongoDB client |
| jwt-core | 0.19.0 | JWT authentication |
| scrimage-core | 2.1.8 | Image processing & composition |
| scala-logging / logback | 3.9.0 / 1.2.3 | Logging |

sbt downloads all dependencies automatically on first run.

---

## Configuration

Create `src/main/resources/local.conf` (gitignored) to override defaults:

```hocon
mock {
  enabled = true   # set to false to use live Google Custom Search
}

googleSearch {
  key = "key=YOUR_GOOGLE_API_KEY"
  cx  = "cx=YOUR_CUSTOM_SEARCH_ENGINE_ID"
}

paths {
  uploadPath = "/absolute/path/to/uploads"
}

app {
  auth {
    secretKey = "your-strong-secret"
  }
}

db {
  host     = "your-mongo-host:port"
  port     = 27017
  name     = "fotones"
  user     = "your-user"
  password = "your-password"
}
```

Create the uploads directory:

```bash
mkdir -p /absolute/path/to/uploads
```

---

## Running

**Development** (auto-restart on file change):

```bash
npm run dev
# or directly:
JAVA_HOME=$(/usr/libexec/java_home -v 1.8) sbt ~reStart
```

**Production:**

```bash
npm start
# or directly:
JAVA_HOME=$(/usr/libexec/java_home -v 1.8) sbt run
```

**Stop:**

```bash
npm run stop
# or:
JAVA_HOME=$(/usr/libexec/java_home -v 1.8) sbt reStop
```

Server starts on `http://localhost:9099` by default. Override with `SERVER_PORT` env var.

---

## Debug

```bash
sbt -jvm-debug 5006 "~reStart"
```

Connect your IDE remote debugger to port `5006`.

---

## API

The full OpenAPI 3.0 spec is at [`src/main/resources/swagger.yaml`](src/main/resources/swagger.yaml).
Paste it into [editor.swagger.io](https://editor.swagger.io) to browse the interactive docs.



### POST /v1/upload

Triggers image search, download, and composition. Returns immediately while processing happens in the background.

**Request:**

```bash
curl -X POST http://localhost:9099/v1/upload \
  -H "Content-Type: application/json" \
  -d '{"q": "finding nemo", "num": 5}'
```

**Response:**

```
images are being processed
```

**Output:**

Composed image saved to `<uploadPath>/<uuid>-foton.jpg`. Each request produces a new file; previous fotons are preserved.

---

## Project Structure

```
src/main/scala/com/
├── actors/
│   ├── ImageProcessor.scala          # Composes downloaded images into foton
│   └── supervisors/
│       └── ImageTaskDistributor.scala # Downloads images, dispatches composition
├── routes/
│   └── RestRoutes.scala              # HTTP route definitions
├── services/
│   └── HttpClient.scala              # Akka HTTP client wrapper
└── utils/
    └── HttpUtils.scala               # URL building helpers
src/main/resources/
├── application.conf                  # Base config
├── local.conf                        # Local overrides (gitignored)
└── customsearch.json                 # Mock search response for development
```
