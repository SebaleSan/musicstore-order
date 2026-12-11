# order

Order and simulated payment microservice

Microservicio Spring Boot generado desde `microservice-base-archetype`. Incluye la base técnica común y no trae dominio de negocio.

## Contenido

| Paquete | Contenido |
|---|---|
| `com.duoc.order` | `OrderApplication`, clase principal |
| `controller` | `StatusController`, endpoint `GET /api/status` |
| `dto` | `StatusResponse` |
| `error` | `ErrorResponse`, `GlobalExceptionHandler`, `ResourceNotFoundException` |
| `pattern` | `ErrorResponseBuilder`, patrón Builder para las respuestas de error |
| `security` | `SecurityConfig`, `JwtConfig` |
| `model`, `repository`, `service` | Vacíos, para el dominio del microservicio |

Las migraciones de base de datos van en `src/main/resources/db/migration`.

## Requisitos

- Java 21
- Oracle Cloud con wallet
- Token JWT emitido por el microservicio de usuarios para las rutas protegidas

## Variables de entorno

| Variable | Descripción | Valor por defecto |
|---|---|---|
| `DB_URL` | URL JDBC de Oracle | obligatoria |
| `DB_USER` | Usuario de la base de datos | obligatoria |
| `DB_PASSWORD` | Contraseña de la base de datos | obligatoria |
| `SERVER_PORT` | Puerto HTTP | `8082` |
| `JWT_SECRET` | Clave compartida con el microservicio de usuarios para validar los tokens, mínimo 32 caracteres | obligatoria |
| `CORS_ORIGIN` | Origen permitido del frontend | `http://localhost:4200` |

Con wallet de Oracle Cloud, la URL indica el alias de `tnsnames.ora` y la ruta del wallet, sin espacios:

```text
jdbc:oracle:thin:@alias_tp?TNS_ADMIN=C:/ruta/wallet
```

## Base de datos

Flyway ejecuta los scripts de `src/main/resources/db/migration` al iniciar, en orden de versión:

```text
V1__create_table.sql
V2__insert_initial_data.sql
```

Hibernate usa `ddl-auto=validate`: comprueba que las entidades coincidan con las tablas y no crea ni modifica nada.

## Seguridad

Las rutas protegidas reciben el token JWT emitido por el microservicio de usuarios en el encabezado `Authorization: Bearer <token>`. `JwtConfig` valida la firma HS256 con `JWT_SECRET`, el emisor `musicstore-user` y la expiración, y toma el rol del claim `roles`. La validación es local, sin llamar al microservicio de usuarios.

| Ruta | Anónimo | `USER` | `ADMIN` |
|---|---|---|---|
| `GET /api/status` | Sí | Sí | Sí |
| `GET /api/**` | No (401) | Sí | Sí |
| `POST`, `PUT`, `DELETE /api/**` | No (401) | No (403) | Sí |
| Cualquier otra | No | No | No |

Los rechazos de seguridad responden con el mismo JSON de error que el resto de la API, construido con `ErrorResponseBuilder`:

| Código | Caso |
|---|---|
| 401 | Sin token, o token inválido, alterado o vencido |
| 403 | El rol no tiene permiso para la operación |

## Ejecución

```powershell
.\mvnw.cmd spring-boot:run
```

```powershell
Invoke-RestMethod http://localhost:8082/api/status
```

## Pruebas

```powershell
.\mvnw.cmd test
```

Las pruebas no necesitan base de datos ni el microservicio de usuarios:

- `ErrorResponseBuilderTest`: construcción y validaciones del patrón Builder.
- `SecurityRulesTest`: acceso por rol con tokens JWT de Spring Security Test y respuestas 401 y 403 en JSON.
