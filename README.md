# DigitalFix

Plataforma cloud-native para gestionar órdenes de trabajo de mantención eléctrica.
La solución usa React, Azure AD/MSAL, microservicios Java con Spring Boot, PostgreSQL,
AWS API Gateway y Docker Compose sobre AWS EC2.

## Arquitectura

```text
React + MSAL
    │ /api/*
    ▼
Spring Boot BFF
    ├── workorders ── PostgreSQL
    │      ├── RabbitMQ: comandos de email, despacho e informe
    │      └── Kafka: workorders.events
    ├── catalog ───── PostgreSQL ◄── descuento atómico de stock al asignar
    ├── notify ◄───── RabbitMQ: email/push y ticket
    ├── audit ◄────── Kafka: workorders.events ── PostgreSQL
    └── report ◄───── Kafka: workorders.events ── PostgreSQL
           ▲          RabbitMQ: q.cmd.report ── PDF persistente
           └───────── audit.timeline (eventos auditados)
```

Los servicios de dominio persisten en PostgreSQL, con una base independiente
para WorkOrders, Catálogo, Auditoría e Informes. RabbitMQ transporta
comandos asíncronos y Kafka conserva los eventos para auditoría y reportería.
El catálogo descuenta repuestos mediante una actualización condicional atómica;
la orden no se asigna si el repuesto no tiene stock suficiente.

## Servicios

| Servicio | Puerto interno | Función |
|---|---:|---|
| `digitalfix-react` | 80 | SPA React servida por nginx; `/api` pasa por el BFF |
| `ms-digitalfix-bff` | 8080 | Proxy y validación JWT |
| `ms-digitalfix-workorders` | 8081 | Órdenes, estados y publicación de eventos |
| `ms-digitalfix-catalog` | 8082 | Servicios y stock de repuestos |
| `ms-digitalfix-notify` | 8083 | Email/push simulado y tickets desde RabbitMQ |
| `ms-digitalfix-audit` | 8084 | Persistencia de auditoría desde Kafka |
| `ms-digitalfix-report` | 8085 | KPIs Kafka y generación/descarga de PDF |
| `ms-digitalfix-rabbitadmin` | 8086 | Administración REST de RabbitMQ |
| `ms-digitalfix-kafkaadmin` | 8087 | Administración REST de Kafka |

Los puertos de microservicios no se publican en el host: el acceso se hace por
el BFF en la red Docker.

## Reglas de órdenes e inventario

Transiciones válidas: `CREADA → ASIGNADA → EN_DESPLAZAMIENTO → EN_EJECUCIÓN →
CERRADA`; se puede cancelar desde estados no terminales. Las órdenes terminales
no aceptan cambios. Una orden puede incluir repuesto y cantidad; al asignarla,
WorkOrders envía el token del usuario al Catálogo y este descuenta el stock solo
si la cantidad está disponible. Si no alcanza el stock, la asignación responde
con conflicto y conserva su estado anterior.

El correo del cliente es obligatorio al crear una orden para que las
notificaciones no terminen en la DLQ por falta de destinatario.

## RabbitMQ

Topología declarada en `ms-digitalfix-notify`:

| Exchange | Cola | Consumo | DLQ |
|---|---|---|---|
| `cmd.direct` / `cmd.topic` | `q.cmd.email` | Email y push | `q.cmd.email.dlq` |
| `cmd.direct` / `cmd.topic` | `q.cmd.dispatch` | Generación de ticket | `q.cmd.dispatch.dlq` |
| `cmd.direct` / `cmd.topic` | `q.cmd.report` | PDF al cerrar una orden | `q.cmd.report.dlq` |

Los tres comandos principales usan `cmd.dead.dlx`, con una routing key y DLQ
propias. RabbitMQ está configurado como clúster de dos nodos; la formación
estática está en `infrastructure/rabbitmq/rabbitmq.conf`, sin ejecutar `reset`
en cada reinicio.

## Kafka

La topología local contiene tres nodos ZooKeeper y tres brokers Kafka, con
volúmenes persistentes. Para cumplir el requisito de ZooKeeper se usa Confluent
Platform `7.8.0` (Kafka 3.x): **Kafka 4.x ya no es compatible con ZooKeeper** y
requiere KRaft.

| Topic | Productor | Consumidores |
|---|---|---|
| `workorders.events` | WorkOrders | `ms-digitalfix-audit`, `ms-digitalfix-report` |
| `audit.timeline` | Audit | Timeline compacto para consulta/replay |

Los topics principales tienen 3 particiones y factor de replicación 3. Cada
grupo maneja sus errores con reintentos y un topic DLT independiente. Kafka UI
está disponible en el puerto 8090.

## Informe PDF

Al cerrar una orden, WorkOrders publica `report.gen`. Report consume
`q.cmd.report`, genera `work-order-{id}.pdf` y lo guarda en el volumen Docker
`report-files`. El frontend permite descargarlo desde Reportería mediante
`GET /api/report/workorders/{id}/pdf`. La descarga devuelve `404` mientras el
comando todavía no haya terminado.

## Ejecución local

Requisitos: Docker Compose, Java 21, Node.js 20 y configuración de Azure AD.

1. Copiar `infrastructure\.env.example` a `infrastructure\.env` y configurar
   los IDs de Azure y contraseñas locales propias.
2. Copiar `frontend\digitalfix-react\.env.example` a
   `frontend\digitalfix-react\.env` y configurar el client ID de la SPA, tenant,
   URI de redirección y scope de la API. React incorpora estas variables al
   compilar; reconstruye el frontend tras cambiarlas.
3. Levantar los componentes:

```powershell
docker network create digitalfix-net
docker compose -f infrastructure\compose.postgres.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.rabbitmq.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.kafka.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.kafka-ui.yml --env-file infrastructure\.env up -d
docker compose -f infrastructure\compose.apps.yml --env-file infrastructure\.env up -d --build
```

PostgreSQL crea las bases de datos de cada servicio al inicializar el volumen.
Docker Compose define un healthcheck. No elimines volúmenes si deseas conservar
los datos.

Para desarrollo aislado, cada microservicio Java incluye `mvnw.cmd`; por ejemplo:

```powershell
Set-Location backend\ms-digitalfix-workorders
.\mvnw.cmd -q verify
```

El frontend está en `frontend\digitalfix-react`.

## Variables de entorno

`infrastructure\.env.example` documenta las variables principales:

- `AZURE_TENANT_ID` y `AZURE_API_CLIENT_ID`.
- `POSTGRES_USER` y `POSTGRES_PASSWORD`.
- `RABBITMQ_USER`, `RABBITMQ_PASSWORD` y `RABBITMQ_ERLANG_COOKIE`.
- `KAFKA_ADVERTISED_HOST` y `KAFKA_BOOTSTRAP_SERVERS`.
- `RABBITMQ_HOST` para conectar aplicaciones con RabbitMQ en otro host.

No usar los valores de ejemplo en despliegues. En una instalación separada por
EC2, `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_ADVERTISED_HOST`, `RABBITMQ_HOST` y
`POSTGRES_JDBC_URL` debe apuntar a DNS/IP privada dentro de la VPC; limita los
grupos de seguridad a los security groups correspondientes y no expongas
PostgreSQL, ZooKeeper ni los puertos de microservicios a Internet.

## Despliegue AWS

El script de demostración despliega los Compose en una EC2. Usa una instancia
`t3.xlarge` por los brokers, ZooKeeper, PostgreSQL y los servicios; restringe SSH y
las consolas administrativas al CIDR indicado. Genera contraseñas aleatorias
en la instancia y guarda `infrastructure/.env` con permisos solo para root.

```powershell
.\infrastructure\aws\deploy-aws.ps1 `
  -TenantId "<TENANT_ID>" `
  -ApiClientId "<API_CLIENT_ID>" `
  -AdminCidr "<TU_IP_PUBLICA>/32"
```

Para un despliegue distribuido en EC2 separadas, publica cada Compose en el host
correspondiente y configura los endpoints internos por variables de entorno;
el script de demostración de una sola instancia no crea esas EC2 ni sus reglas
de seguridad entre grupos.
