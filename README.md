# DigitalFix

Plataforma cloud-native para gestionar órdenes de trabajo de mantención
eléctrica. El frontend se mantiene en **React**, según la indicación del curso,
con Azure AD/MSAL, microservicios Java con Spring Boot, PostgreSQL, RabbitMQ y
Kafka.

## Arquitectura actual

```text
React + MSAL
      │ JWT /api/*
      ▼
Spring Boot BFF
      ├── ms-digitalfix-workorders ── PostgreSQL (workorders_db)
      │          ├── RabbitMQ: comandos email, despacho e informe
      │          └── Kafka: workorders.events
      ├── ms-digitalfix-catalog ───── PostgreSQL (catalog_db)
      │          └── descuento atómico de stock al asignar
      ├── ms-digitalfix-notify ◄───── RabbitMQ: email/push y tickets
      ├── ms-digitalfix-audit ◄────── Kafka: workorders.events
      │          └── PostgreSQL (audit_db) + audit.timeline
      └── ms-digitalfix-report ◄───── Kafka: workorders.events
                 ├── PostgreSQL (report_db)
                 └── RabbitMQ: q.cmd.report ── PDF persistente
```

React envía las solicitudes al BFF, que valida el JWT y las reenvía al servicio
correspondiente. Los servicios de dominio mantienen bases PostgreSQL separadas.
RabbitMQ transporta comandos asíncronos; Kafka conserva el flujo de eventos de
órdenes para auditoría y reportería.

## Servicios

| Servicio | Puerto interno | Responsabilidad |
|---|---:|---|
| `digitalfix-react` | 80 | SPA React servida por nginx |
| `ms-digitalfix-bff` | 8080 | Entrada API, validación JWT y proxy |
| `ms-digitalfix-workorders` | 8081 | Órdenes, estados e integración con eventos |
| `ms-digitalfix-catalog` | 8082 | Catálogo de servicios, repuestos e inventario |
| `ms-digitalfix-notify` | 8083 | Consumidor de notificaciones y tickets |
| `ms-digitalfix-audit` | 8084 | Persistencia de auditoría desde Kafka |
| `ms-digitalfix-report` | 8085 | KPIs y generación/descarga de PDF |
| `ms-digitalfix-rabbitadmin` | 8086 | API de administración RabbitMQ |
| `ms-digitalfix-kafkaadmin` | 8087 | API de administración Kafka |

En Compose solo se publican el frontend y el BFF para el uso normal de la
aplicación. Las API de administración se mantienen en la red Docker.

## Tecnologías

- **Frontend:** React 18, MSAL React, MSAL Browser y Axios.
- **Backend:** Java 21, Spring Boot 3.3, Spring Security y Spring Data JPA.
- **Seguridad:** OAuth 2.0 / OpenID Connect con Azure AD y JWT.
- **Persistencia:** PostgreSQL 16 con una base independiente para cada servicio
  de órdenes, catálogo, auditoría e informes.
- **Comandos asíncronos:** RabbitMQ 3.13 en un clúster de dos nodos con Spring
  AMQP.
- **Eventos:** Apache Kafka con tres brokers y tres nodos ZooKeeper.
- **Desarrollo/despliegue actual:** Docker Compose local o en una instancia
  AWS EC2 de demostración.

## Órdenes de trabajo e inventario

Las transiciones válidas son
`CREADA → ASIGNADA → EN_DESPLAZAMIENTO → EN_EJECUCIÓN → CERRADA`. Se puede
cancelar una orden desde un estado no terminal; las órdenes canceladas se ocultan
del listado principal, pero se conservan en PostgreSQL y en los reportes.

Una orden puede incluir repuesto y cantidad. Al asignarla, WorkOrders envía el
token del usuario al Catálogo, que descuenta el stock con una actualización
condicional atómica. Si el stock no alcanza, la asignación responde con conflicto
y la orden conserva su estado anterior. El correo del cliente es obligatorio
para poder procesar las notificaciones.

## Mensajería asíncrona (RabbitMQ)

WorkOrders publica los comandos en exchanges durables. El consumidor de
notificaciones y tickets está en `ms-digitalfix-notify`; la generación PDF la
consume `ms-digitalfix-report`.

| Exchange | Routing key | Cola | Tarea | DLQ |
|---|---|---|---|---|
| `cmd.direct` | `email.send` | `q.cmd.email` | Email y push | `q.cmd.email.dlq` |
| `cmd.topic` | `email.*` | `q.cmd.email` | Email y push | `q.cmd.email.dlq` |
| `cmd.topic` | `dispatch.ticket` | `q.cmd.dispatch` | Generación de ticket al asignar | `q.cmd.dispatch.dlq` |
| `cmd.topic` | `report.gen` | `q.cmd.report` | Generación PDF al cerrar | `q.cmd.report.dlq` |

Las colas principales usan `cmd.dead.dlx` como dead-letter exchange; cada cola
tiene su propia routing key y DLQ. La topología se declara en la configuración
de RabbitMQ de Notify y Report. El clúster local usa dos nodos y la formación
estática está en `infrastructure/rabbitmq/rabbitmq.conf`.

La publicación desde WorkOrders es *best-effort*: los errores del broker se
registran y no revierten la operación principal. Los consumidores de Notify
confirman manualmente cada mensaje:

- Éxito: ACK explícito.
- Error transitorio: reintentos configurados; si persiste, NACK sin requeue y
  envío a la DLQ.
- Mensaje inválido: NACK directo a la DLQ, sin reintentos.

### Demo de RabbitMQ

Con el stack levantado, crea una orden desde React y revisa el procesamiento en
los logs de Notify y Report. La consola de administración está en
[http://localhost:15672](http://localhost:15672) (nodo 1) y
[http://localhost:15673](http://localhost:15673) (nodo 2). El usuario y la
contraseña están en `infrastructure/.env`; no se deben publicar credenciales
reales.

### Administración de RabbitMQ (`ms-digitalfix-rabbitadmin`)

API REST protegida con JWT y rol `Admin`. Está disponible dentro de la red
Docker como `http://ms-digitalfix-rabbitadmin:8086`.

| Método | Ruta | Descripción |
|---|---|---|
| POST | `/api/rabbit/queues` | Crea una cola con parámetros validados |
| GET | `/api/rabbit/queues/{name}` | Consulta mensajes y consumidores |
| DELETE | `/api/rabbit/queues/{name}` | Elimina una cola |
| POST | `/api/rabbit/exchanges` | Crea un exchange |
| DELETE | `/api/rabbit/exchanges/{name}` | Elimina un exchange |
| POST | `/api/rabbit/bindings` | Crea un binding |
| DELETE | `/api/rabbit/bindings?exchange=&destination=&destinationType=&routingKey=` | Elimina un binding |

La API valida nombres y tipos de recursos, y rechaza nombres reservados. Los
errores de validación, recursos inexistentes y conflictos devuelven códigos HTTP
explícitos.

## Mensajería asíncrona (Kafka)

Kafka es un log distribuido, no una cola: conserva eventos durante el período de
retención, y cada grupo consumidor mantiene sus propios offsets. Audit y Report
consumen el mismo flujo de WorkOrders de forma independiente.

| Topic | Particiones | Réplicas | Productor | Consumidores |
|---|---:|---:|---|---|
| `workorders.events` | 3 | 3 | WorkOrders | `ms-digitalfix-audit`, `ms-digitalfix-report` |
| `audit.timeline` | 3 | 3 | Audit | Timeline compacto para consulta/replay |
| `workorders.events.ms-digitalfix-audit.DLT` | 3 | 3 | Error handler de Audit | Mensajes fallidos de Audit |
| `workorders.events.ms-digitalfix-report.DLT` | 3 | 3 | Error handler de Report | Mensajes fallidos de Report |

Los eventos usan `eventId` como clave. Audit persiste los eventos y publica el
timeline para consulta y replay. Los consumidores reintentan mensajes fallidos
tres veces antes de enviarlos a su DLT independiente.

El Compose local ejecuta Confluent Platform `7.8.0` (Kafka 3.x), con tres nodos
ZooKeeper y tres brokers persistentes. Se usa esta versión porque la
configuración requerida es ZooKeeper: **Kafka 4.x ya no es compatible con
ZooKeeper y requiere KRaft**. La UI Kafka está en
[http://localhost:8090](http://localhost:8090); los listeners externos locales
de los brokers están en los puertos 9092, 9093 y 9094.

### Demo de Kafka

1. Levanta el stack según la sección «Ejecución local».
2. Crea o actualiza una orden para producir eventos.
3. Revisa el consumo en los logs de Audit y Report.
4. En Kafka UI inspecciona los topics, particiones, offsets y consumer groups.

### Administración de Kafka (`ms-digitalfix-kafkaadmin`)

API REST protegida con JWT y rol `Admin`, disponible dentro de Docker como
`http://ms-digitalfix-kafkaadmin:8087`.

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/kafka/topics` | Lista topics |
| POST | `/api/kafka/topics` | Crea un topic |
| GET | `/api/kafka/topics/{name}` | Describe particiones, réplicas y configuración |
| PATCH | `/api/kafka/topics/{name}` | Actualiza configuración o aumenta particiones |
| DELETE | `/api/kafka/topics/{name}` | Elimina un topic |
| GET | `/api/kafka/consumer-groups` | Lista grupos consumidores |
| GET | `/api/kafka/consumer-groups/{groupId}` | Consulta estado y miembros de un grupo |
| DELETE | `/api/kafka/consumer-groups/{groupId}` | Elimina un grupo consumidor |

El servicio valida nombres, particiones, réplicas y políticas de limpieza antes
de aplicar cambios con Kafka `AdminClient`.

## Reportes PDF

Al cerrar una orden, WorkOrders publica el comando `report.gen`. Report consume
`q.cmd.report`, genera `work-order-{id}.pdf` y lo guarda en el volumen Docker
`report-files`. El frontend permite descargarlo desde Reportería mediante
`GET /api/report/workorders/{id}/pdf`. La descarga devuelve `404` mientras la
generación asíncrona todavía no haya terminado.

## Ejecución local

Requisitos: Docker Compose, Java 21, Node.js 20 y una configuración válida de
Azure AD.

1. Copia `infrastructure/.env.example` a `infrastructure/.env`. Configura los
   IDs de Azure y contraseñas locales propias.
2. Copia `frontend/digitalfix-react/.env.example` a
   `frontend/digitalfix-react/.env`. Configura el client ID de la SPA, tenant,
   URI de redirección y scope de la API. React incorpora estos valores al
   compilar; reconstruye el frontend tras cambiarlos.
3. Levanta los componentes en este orden:

```powershell
docker network create digitalfix-net
docker compose -f infrastructure\compose.postgres.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.rabbitmq.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.kafka.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.kafka-ui.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.apps.yml --env-file infrastructure\.env up -d --build
```

La aplicación queda en [http://localhost:3000](http://localhost:3000), el BFF en
`http://localhost:8080` y su health check en
`http://localhost:8080/actuator/health`.

PostgreSQL crea `workorders_db`, `catalog_db`, `audit_db` y `report_db` al
inicializar un volumen nuevo mediante `infrastructure/init-dbs.sh`. Si el volumen
ya contiene datos, Compose no vuelve a inicializar las bases; no elimines
volúmenes para conservarlos.

Para ejecutar pruebas de un servicio backend:

```powershell
Set-Location backend\ms-digitalfix-workorders
.\mvnw.cmd -q -B verify
```

Para ejecutar React fuera de Docker:

```powershell
Set-Location frontend\digitalfix-react
npm ci
npm start
```

## GitHub Actions

El workflow `.github/workflows/ci.yml` ejecuta CI al hacer push, al abrir o
actualizar un pull request, y también permite ejecución manual desde GitHub
Actions. Comprueba con `mvnw verify` los ocho módulos backend y construye React
con la configuración de `.env.example`.

Este workflow valida y compila el proyecto; **todavía no publica imágenes ni
despliega automáticamente a EC2 o EKS**. El repositorio actualmente usa
Docker Compose para EC2 y no contiene manifiestos Kubernetes.

## Variables de entorno

Las variables principales de los servicios están documentadas en
`infrastructure/.env.example`:

- Azure backend: `AZURE_TENANT_ID` y `AZURE_API_CLIENT_ID`.
- PostgreSQL: `POSTGRES_USER` y `POSTGRES_PASSWORD`.
- RabbitMQ: `RABBITMQ_USER`, `RABBITMQ_PASSWORD` y `RABBITMQ_ERLANG_COOKIE`.
- Kafka: `KAFKA_ADVERTISED_HOST` y `KAFKA_BOOTSTRAP_SERVERS`.
- Hosts externos de mensajería: `RABBITMQ_HOST` y
  `KAFKA_BOOTSTRAP_SERVERS`.

El frontend usa su propio archivo `frontend/digitalfix-react/.env`:

- `REACT_APP_AZURE_CLIENT_ID`
- `REACT_APP_AZURE_TENANT_ID`
- `REACT_APP_AZURE_REDIRECT_URI`
- `REACT_APP_API_SCOPE`
- `REACT_APP_API_BASE_URL`

No uses valores de ejemplo ni archivos `.env` con credenciales reales en
commits. Los `.env` locales están ignorados por Git. En una instalación
distribuida, configura los endpoints internos y limita los grupos de seguridad;
no expongas PostgreSQL, ZooKeeper ni los puertos internos de microservicios a
Internet.

## Estructura

```text
.github/workflows/ci.yml
frontend/digitalfix-react/
backend/ms-digitalfix-bff/
backend/ms-digitalfix-workorders/
backend/ms-digitalfix-catalog/
backend/ms-digitalfix-notify/
backend/ms-digitalfix-audit/
backend/ms-digitalfix-report/
backend/ms-digitalfix-rabbitadmin/
backend/ms-digitalfix-kafkaadmin/
infrastructure/
```

## Despliegue AWS

El script `infrastructure/aws/deploy-aws.ps1` prepara una **EC2 de demostración
de una sola instancia** con Docker Compose. Usa `t3.xlarge` por defecto y la
región `us-east-1`; requiere AWS CLI con una sesión válida y un CIDR
administrativo. Los IDs de Azure se pasan al script. La instancia genera
contraseñas en tiempo de ejecución y las guarda en
`/etc/digitalfix-secrets.env` con permisos restrictivos.

```powershell
.\infrastructure\aws\deploy-aws.ps1 `
  -TenantId "<TENANT_ID>" `
  -ApiClientId "<API_CLIENT_ID>" `
  -AdminCidr "<TU_IP_PUBLICA>/32"
```

La instancia compila las imágenes y levanta PostgreSQL, RabbitMQ, ZooKeeper,
Kafka, los microservicios y React. El script restringe SSH y las consolas
administrativas al CIDR indicado, pero publica el frontend y el BFF para la
demostración. Revisa las reglas de seguridad y los costos de EC2/EBS antes de
usarlo; termina la instancia y sus recursos cuando ya no la necesites.

El despliegue automatizado de varias EC2 y el despliegue a EKS no están
implementados. El workflow de GitHub Actions actual solo ejecuta las pruebas y
el build descritos en la sección anterior.
