[English](README.md) | Español

# FileGuard API

[![CI](https://github.com/ManuelJesusPascual/Fileguard/actions/workflows/ci.yml/badge.svg)](https://github.com/ManuelJesusPascual/Fileguard/actions/workflows/ci.yml)

Una API REST que valida ficheros CSV contra un esquema JSON e informa de cada problema por fila y columna.

## Por qué

Los ficheros por lotes, como las exportaciones de pagos o de conciliación, suelen venir de sistemas que no controlas. Revisarlos antes de que lleguen a tu base de datos frena los datos erróneos en la puerta y le dice al remitente exactamente qué corregir.

## Funcionalidades

- Reglas por columna: `required`, `type`, `min`, `max`
- Detección de filas duplicadas, filas vacías y columnas que faltan en el fichero
- Comparación decimal exacta con `BigDecimal`
- Todos los errores en una sola respuesta, con fila y columna
- Errores en formato problem details ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457))
- Sin valores de celda en los logs de la aplicación
- Documentación OpenAPI con Swagger UI

## Stack

Java 21, Spring Boot 4.1, OpenCSV, Lombok, springdoc-openapi, JUnit 5, Maven, Docker.

## Arranque

Con Docker:

```bash
git clone https://github.com/ManuelJesusPascual/Fileguard.git
cd Fileguard
docker compose up --build
```

Sin Docker (necesita JDK 21):

```bash
./mvnw spring-boot:run      # Windows: .\mvnw.cmd spring-boot:run
```

El servicio escucha en `http://localhost:8080`. Swagger UI está en `http://localhost:8080/swagger-ui.html`.

## Uso

`POST /api/validate` recibe una petición `multipart/form-data` con dos partes:

| Parte | Contenido |
|---|---|
| `file` | Un fichero UTF-8 separado por comas, con nombre `.csv`. La primera línea es la cabecera |
| `schema` | El esquema de validación, como texto JSON |

Desde la raíz del repositorio (en PowerShell de Windows, usa `curl.exe`):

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

Respuesta (`200 OK`):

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

`row` cuenta las filas de datos desde 1. Vale `0` en un error sobre una columna entera, como una que falta en la cabecera. `column` es `null` en un error sobre una fila entera.

## Referencia del esquema

| Campo | Descripción |
|---|---|
| `columns` | Obligatorio. Asocia cada nombre de cabecera con su regla. Todas las columnas indicadas deben existir en el fichero |
| `columns.*.type` | Obligatorio. `string`, `integer` (32 bits), `number` (decimal) o `email` (comprobación básica de formato) |
| `columns.*.required` | El valor no puede estar en blanco. Por defecto `false` |
| `columns.*.min`, `max` | Límites inclusivos para `integer` y `number` |
| `options.allowEmptyRows` | Acepta filas sin valores. Por defecto `false` |
| `options.allowDuplicates` | Acepta filas idénticas en todas las columnas a otra anterior. Por defecto `false` |

Las columnas del fichero que el esquema no menciona no se comprueban.

## Códigos HTTP

| Código | Significado |
|---|---|
| `200` | El fichero se ha validado. El resultado está en `valid` |
| `400` | Falta una parte de la petición, o el esquema está mal formado o tiene campos desconocidos |
| `413` | El fichero subido es demasiado grande |
| `415` | La petición no es multipart, o el fichero no es `.csv` |
| `422` | El esquema o el CSV no se pueden usar: sin columnas, tipo no admitido, CSV ilegible, sin filas de datos, cabeceras repetidas, número de campos incorrecto |
| `500` | Error inesperado |

Ejemplo de error:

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

## Limitaciones

- Ficheros de hasta 1 MB (valor por defecto de Spring, `spring.servlet.multipart.max-file-size`). El fichero completo se carga en memoria.
- Una barra invertida en el CSV se interpreta como carácter de escape, a diferencia de RFC 4180.
- Sin autenticación ni límite de peticiones: no lo expongas públicamente tal como está.

## Licencia

[MIT](LICENSE)
