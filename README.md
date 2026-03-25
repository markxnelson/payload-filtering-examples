# Student Service & Gateway

This repo contains two Spring Boot applications and an APISIX route configuration for proxying the student service with PII field filtering.

---

## Services

| Service | Directory | Port |
|---------|-----------|------|
| Student Service | `student/` | 8080 |
| Spring Cloud Gateway | `gateway/` | 8081 |

---

## Running the Spring Applications

Start each service in its own terminal:

```bash
# Terminal 1 — Student Service
cd student
mvn spring-boot:run

# Terminal 2 — Spring Cloud Gateway (optional, see below)
cd gateway
mvn spring-boot:run
```

### Student Service endpoint

```
GET http://localhost:8080/student/{id}
```

Returns full student data including PII:

```json
{
  "id": 1,
  "firstName": "Jane",
  "lastName": "Smith",
  "email": "jane.smith@example.com",
  "phone": "555-867-5309",
  "street": "123 Maple Street",
  "city": "Springfield",
  "state": "IL",
  "zipCode": "62701",
  "dateOfBirth": "2000-04-15"
}
```

### Spring Cloud Gateway endpoint

```
GET http://localhost:8081/student/{id}
```

Proxies to the student service and strips `email`, `phone`, and `dateOfBirth` from the response.

---

## APISIX Route

As an alternative to the Spring Cloud Gateway, the same filtering can be achieved using APISIX with the `serverless-post-function` plugin.

### Route definition

```json
{
  "uri": "/student/*",
  "upstream": {
    "type": "roundrobin",
    "nodes": {
      "localhost:8080": 1
    }
  },
  "plugins": {
    "serverless-post-function": {
      "phase": "body_filter",
      "functions": [
        "return function(conf, ctx)\n  local cjson = require(\"cjson.safe\")\n  local chunk = ngx.arg[1]\n  local is_last = ngx.arg[2]\n  ctx._buf = (ctx._buf or \"\") .. (chunk or \"\")\n  if is_last then\n    local data = cjson.decode(ctx._buf)\n    if data then\n      data.email = nil\n      data.phone = nil\n      data.dateOfBirth = nil\n      ngx.arg[1] = cjson.encode(data)\n    else\n      ngx.arg[1] = ctx._buf\n    end\n    ctx._buf = nil\n  else\n    ngx.arg[1] = nil\n  end\nend"
      ]
    }
  }
}
```

### Registering the route

Save the JSON above to a file (e.g. `apisix-student-route.json`) and send it to the APISIX Admin API:

```bash
curl -X PUT http://localhost:9180/apisix/admin/routes/1 \
  -H "X-API-KEY: your-admin-key" \
  -H "Content-Type: application/json" \
  -d @apisix-student-route.json
```

Replace `your-admin-key` with the value of `apisix.admin_key` from your APISIX `config.yaml`.

### Verifying the route

```bash
curl http://localhost:9080/student/1
```

The response will have `email`, `phone`, and `dateOfBirth` removed:

```json
{
  "id": 1,
  "firstName": "Jane",
  "lastName": "Smith",
  "street": "123 Maple Street",
  "city": "Springfield",
  "state": "IL",
  "zipCode": "62701"
}
```

### How the Lua filter works

The `serverless-post-function` plugin runs in the `body_filter` phase, which is invoked once per response chunk. The function:

1. Buffers all chunks into `ctx._buf` as they arrive
2. Suppresses intermediate chunks (`ngx.arg[1] = nil`) to avoid sending partial data
3. On the final chunk (`is_last = true`), decodes the complete JSON body, removes the three PII fields, re-encodes, and writes the result
4. Falls back to passing the raw body through if JSON parsing fails

---

## APISIX Route — Whitelist approach using `body-transformer`

The `serverless-post-function` approach above is a **blacklist** — it removes named fields and passes everything else through. A safer pattern is a **whitelist**, where only explicitly declared fields are included in the response. Any new field added to the upstream (e.g. a future `nationalInsuranceNumber`) is automatically excluded until you consciously add it to the template.

The `body-transformer` plugin supports this via a response template. Note that this plugin must be enabled in your APISIX `config.yaml` under `plugins:` — it is bundled but not active by default.

### Route definition

```json
{
  "uri": "/student/*",
  "upstream": {
    "type": "roundrobin",
    "nodes": {
      "localhost:8080": 1
    }
  },
  "plugins": {
    "body-transformer": {
      "response": {
        "input_format": "json",
        "template": "{\"id\":{{id}},\"firstName\":\"{{firstName}}\",\"lastName\":\"{{lastName}}\",\"street\":\"{{street}}\",\"city\":\"{{city}}\",\"state\":\"{{state}}\",\"zipCode\":\"{{zipCode}}\"}"
      }
    }
  }
}
```

### Registering the route

```bash
curl -X PUT http://localhost:9180/apisix/admin/routes/2 \
  -H "X-API-KEY: your-admin-key" \
  -H "Content-Type: application/json" \
  -d @apisix-student-route-whitelist.json
```

### How the template works

- `input_format: json` tells the plugin to parse the upstream response body as JSON and make each field available as a template variable
- The `template` string is rendered using those variables — only fields referenced in the template appear in the output
- Numeric fields (e.g. `id`) are interpolated without quotes; string fields need surrounding quotes
- Any field not mentioned in the template — including `email`, `phone`, `dateOfBirth`, or any future PII field — is silently dropped

### Blacklist vs whitelist — which to use

| | `serverless-post-function` (blacklist) | `body-transformer` (whitelist) |
|---|---|---|
| New upstream fields | Pass through automatically | Blocked until added to template |
| Config change needed when upstream adds a safe field | No | Yes |
| Config change needed when upstream adds a PII field | Yes (or it leaks) | No (blocked by default) |
| Complexity | Requires Lua code | Declarative template |

For a PII-filtering use case the whitelist approach is generally safer — a missed field in a blacklist leaks data silently, whereas a missed field in a whitelist is simply absent from the response.
