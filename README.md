English | [Español](README.es.md)

# FileGuard API

[![CI](https://github.com/ManuelJesusPascual/Fileguard/actions/workflows/ci.yml/badge.svg)](https://github.com/ManuelJesusPascual/Fileguard/actions/workflows/ci.yml)

A REST API that validates CSV files against a JSON schema and reports every problem by row and column.

## Why

Batch files such as payment or reconciliation exports often come from systems you do not control. Checking them before they reach your database stops bad data at the door and tells the sender exactly what to fix.

## Features

- Per-column rules: `required`, `type`, `min`, `max`
- Detection of duplicate rows, empty rows and columns missing from the file
- Exact decimal comparison with `BigDecimal`
- All errors in one response, with row and column
- Errors as [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details
- No cell values in the application logs
- OpenAPI documentation with Swagger UI

## Stack

Java 21, Spring Boot 4.1, OpenCSV, Lombok, springdoc-openapi, JUnit 5, Maven, Docker.

## Run

With Docker:

```bash
git clone https://github.com/ManuelJesusPascual/Fileguard.git
cd Fileguard
docker compose up --build
```

Without Docker (JDK 21 required):

```bash
./mvnw spring-boot:run      # Windows: .\mvnw.cmd spring-boot:run
```

The service listens on `http://localhost:8080`. Swagger UI is at `http://localhost:8080/swagger-ui.html`.

## Usage

`POST /api/validate` takes a `multipart/form-data` request with two parts:

| Part | Content |
|---|---|
| `file` | A UTF-8, comma-separated file with a `.csv` name. The first line is the header |
| `schema` | The validation schema, as JSON text |

From the repository root (in Windows PowerShell, use `curl.exe`):

```bash
curl -F "file=@examples/payments.csv" -F "schema=<examples/schema.json" http://localhost:8080/api/validate
```

[`examples/payments.csv`](examples/payments.csv):

```csv
transaction_id,amount,customer_email
1001,250.00,ana@example.com
1002,0.00,luis@example.com
1003,99.90,not-an-email
1001,250.00,ana@example.com
```

[`examples/schema.json`](examples/schema.json):

```json
{
  "columns": {
    "transaction_id": { "required": true, "type": "integer", "min": 1 },
    "amount": { "required": true, "type": "number", "min": 0.01, "max": 10000 },
    "customer_email": { "required": true, "type": "email" }
  },
  "options": { "allowEmptyRows": false, "allowDuplicates": false }
}
```

Response (`200 OK`):

```json
{
  "valid": false,
  "errors": [
    { "row": 2, "column": "amount", "message": "Value less than the minimum allowed" },
    { "row": 3, "column": "customer_email", "message": "Invalid email format" },
    { "row": 4, "column": null, "message": "Duplicate of row 1" }
  ]
}
```

`row` counts data rows from 1. It is `0` for an error about a whole column, such as one missing from the header. `column` is `null` for an error about a whole row.

## Schema reference

| Field | Description |
|---|---|
| `columns` | Required. Maps each header name to its rule. Every listed column must exist in the file |
| `columns.*.type` | Required. `string`, `integer` (32-bit), `number` (decimal) or `email` (basic format check) |
| `columns.*.required` | The value must not be blank. Default `false` |
| `columns.*.min`, `max` | Inclusive limits for `integer` and `number` |
| `options.allowEmptyRows` | Accept rows with no values. Default `false` |
| `options.allowDuplicates` | Accept rows identical in every column to an earlier one. Default `false` |

Columns in the file that the schema does not list are not checked.

## HTTP statuses

| Status | Meaning |
|---|---|
| `200` | The file was validated. Read `valid` for the outcome |
| `400` | A request part is missing, or the schema is malformed or has unknown fields |
| `413` | The upload is too large |
| `415` | The request is not multipart, or the file is not a `.csv` |
| `422` | The schema or the CSV cannot be used: no columns, unsupported type, unreadable CSV, no data rows, repeated header names, wrong number of fields |
| `500` | Unexpected error |

Example error:

```json
{
  "detail": "Unknown schema field: pattern",
  "instance": "/api/validate",
  "status": 400,
  "title": "Bad Request"
}
```

## Tests

```bash
./mvnw verify
```

## Limitations

- Files up to 1 MB (Spring's default, `spring.servlet.multipart.max-file-size`). The whole file is loaded into memory.
- A backslash in the CSV is read as an escape character, which differs from RFC 4180.
- No authentication or rate limiting: do not expose it publicly as it is.

## License

[MIT](LICENSE)
