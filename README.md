# order

Microservicio de pedidos de Music Store. Registra las compras de los clientes con sus datos de despacho y un pago simulado, descuenta el stock en el microservicio de catálogo (`album`) y entrega el historial de compras: cada cliente ve el suyo y el administrador ve todos.

Fue generado desde `microservice-base-archetype` 1.1.0.

## Contenido

| Paquete | Contenido |
|---|---|
| `com.duoc.order` | `OrderApplication`, clase principal |
| `controller` | `OrderController` (`/api/orders`) y `StatusController` (`GET /api/status`) |
| `service` | `OrderService`, creación y consulta de pedidos |
| `client` | `AlbumClient` y `AlbumStock`, llamada al microservicio de catálogo para descontar stock |
| `model` | `PurchaseOrder`, `OrderItem` y `PaymentMethod` |
| `repository` | `PurchaseOrderRepository` |
| `dto` | `OrderRequest`, `OrderItemRequest`, `ShippingDetails`, `OrderResponse`, `OrderItemResponse`, `StatusResponse` |
| `error` | `ErrorResponse`, `GlobalExceptionHandler`, `ResourceNotFoundException` |
| `pattern` | `ErrorResponseBuilder`, patrón Builder para las respuestas de error |
| `security` | `SecurityConfig`, `JwtConfig`, `ServiceTokenIssuer` |

## Requisitos

- Java 21
- Oracle Cloud con wallet y un esquema propio para los pedidos (`ORDERS`)
- Token JWT emitido por el microservicio de usuarios
- Microservicio de catálogo en ejecución para crear pedidos

## Variables de entorno

| Variable | Descripción | Valor por defecto |
|---|---|---|
| `DB_URL` | URL JDBC de Oracle | obligatoria |
| `DB_USER` | Usuario del esquema de pedidos | obligatoria |
| `DB_PASSWORD` | Contraseña del esquema de pedidos | obligatoria |
| `SERVER_PORT` | Puerto HTTP | `8082` |
| `JWT_SECRET` | Clave compartida con el microservicio de usuarios para validar los tokens, mínimo 32 caracteres | obligatoria |
| `ALBUM_SERVICE_URL` | URL del microservicio de catálogo | `http://localhost:8080` |
| `CORS_ORIGIN` | Origen permitido del frontend | `http://localhost:4200` |

Con wallet de Oracle Cloud, la URL indica el alias de `tnsnames.ora` y la ruta del wallet, sin espacios:

```text
jdbc:oracle:thin:@alias_tp?TNS_ADMIN=C:/ruta/wallet
```

## Base de datos

Flyway ejecuta `V1__create_order_tables.sql` al iniciar y crea dos tablas:

- `purchase_order`: el pedido. Guarda el usuario, la fecha, el total, el pago simulado (`payment_method` y `payment_reference`) y los datos de despacho.
- `order_item`: el detalle. Cada fila guarda el álbum, la cantidad y una copia del título, el artista y el precio al momento de la compra, para que el historial no cambie si después se modifica el catálogo.

`username` no es clave foránea porque los usuarios viven en otro esquema. Hibernate usa `ddl-auto=validate`: comprueba que las entidades coincidan con las tablas y no crea ni modifica nada.

## Endpoints

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| `POST` | `/api/orders` | `USER` | Crea un pedido y descuenta el stock |
| `GET` | `/api/orders/mine` | `USER` | Pedidos del usuario del token, del más reciente al más antiguo |
| `GET` | `/api/orders/{id}` | `USER` dueño o `ADMIN` | Un pedido. Si es de otro usuario responde 404 |
| `GET` | `/api/orders` | `ADMIN` | Pedidos de todos los usuarios |
| `GET` | `/api/status` | Público | Estado del servicio |

### Crear un pedido

```json
{
  "items": [
    { "albumId": 3, "quantity": 2 },
    { "albumId": 7, "quantity": 1 }
  ],
  "shipping": {
    "fullName": "Ana Pérez",
    "phone": "912345678",
    "address": "Av. Siempre Viva 123",
    "city": "Santiago",
    "region": "Metropolitana de Santiago"
  },
  "paymentMethod": "CARD"
}
```

- El usuario se toma del token, no del cuerpo.
- `items`: al menos un ítem, sin álbumes repetidos y con cantidad de 1 o más.
- Los campos de despacho se recortan antes de validar. `fullName` debe tener entre 3 y 100 caracteres, `address` entre 5 y 150 y `city` entre 3 y 60.
- `phone`: 9 dígitos que comienzan con 9.
- `region`: una de las 16 regiones de Chile.
- `paymentMethod`: `CARD` o `TRANSFER`.

El precio no se recibe del cliente. El servicio llama a `POST /api/albums/stock/decrease` del catálogo con un token propio, no con el del usuario (ver Seguridad). El catálogo descuenta el stock de todos los ítems en una sola transacción y devuelve el título, el artista y el precio real de cada álbum. Con esos datos se calcula el total, se genera una referencia de pago simulada (`PAY-` seguido de 8 caracteres) y se guarda el pedido. La respuesta es 201 con el pedido completo.

## Seguridad

Las rutas protegidas reciben el token JWT emitido por el microservicio de usuarios en el encabezado `Authorization: Bearer <token>`. `JwtConfig` valida la firma HS256 con `JWT_SECRET`, el emisor `musicstore-user` y la expiración, y toma el rol del claim `roles`. Cualquier ruta que no esté en la tabla de endpoints se rechaza.

Para descontar stock, el microservicio no reenvía el token del cliente. `ServiceTokenIssuer` firma en cada llamada un token propio de 60 segundos, con emisor `musicstore-order`, sujeto `order-service` y rol `ORDER_SERVICE`. El catálogo solo acepta ese rol en su endpoint de stock, así que un cliente no puede descontar stock llamando directamente al catálogo con su propio token. Este microservicio rechaza su propio token de servicio, porque solo acepta el emisor `musicstore-user`.

## Errores

Todos los errores responden con el mismo JSON, construido con `ErrorResponseBuilder`:

| Código | Caso |
|---|---|
| 400 | Datos inválidos, con el detalle por campo en `fields`, o álbumes repetidos |
| 401 | Sin token, o token inválido, alterado o vencido |
| 403 | El rol no tiene permiso, por ejemplo un `ADMIN` que intenta comprar |
| 404 | Pedido inexistente o de otro usuario, o álbum inexistente en el catálogo |
| 409 | Stock insuficiente. No se descuenta nada |
| 503 | El microservicio de catálogo no responde |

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

Las pruebas no necesitan base de datos ni los otros microservicios:

- `OrderServiceTest`: creación del pedido con precios del catálogo, álbumes repetidos, stock rechazado y acceso a pedidos propios y ajenos, con Mockito.
- `AlbumClientTest`: llamada al catálogo con el token de servicio (emisor, rol y vigencia) y manejo de 404, 409 y caídas, con `MockRestServiceServer`.
- `OrderControllerTest`: validaciones, recorte de los datos de despacho, roles y respuestas de error.
- `SecurityRulesTest`: rutas públicas, token ausente o inválido, rechazo del token de servicio y rutas no permitidas.
- `ErrorResponseBuilderTest`: construcción y validaciones del patrón Builder.
