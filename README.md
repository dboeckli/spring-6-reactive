# Spring 6 Reactive

[![Maven Build](https://github.com/dboeckli/spring-6-reactive/actions/workflows/maven-build.yml/badge.svg)](https://github.com/dboeckli/spring-6-reactive/actions/workflows/maven-build.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=dboeckli_spring-6-reactive&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=dboeckli_spring-6-reactive)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=dboeckli_spring-6-reactive&metric=coverage)](https://sonarcloud.io/summary/new_code?id=dboeckli_spring-6-reactive)
[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=dboeckli_spring-6-reactive&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=dboeckli_spring-6-reactive)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=dboeckli_spring-6-reactive&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=dboeckli_spring-6-reactive)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=dboeckli_spring-6-reactive&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=dboeckli_spring-6-reactive)

## Abstract

`spring-6-reactive` is a reactive REST API for managing beers and customers, built to explore Spring Framework 6 and
Spring Boot 4 with Java 25. It combines Spring WebFlux (`Mono`/`Flux`) with R2DBC and an in-memory H2 database, secures
the API as an OAuth2 JWT resource server with scope-based authorization, and maps DTOs and entities with MapStruct.
The application ships with OpenAPI/Swagger UI, Actuator metrics, bootstrap data, Kubernetes/Helm deployment assets, and
documented IntelliJ HTTP request flows for the beer and customer endpoints.

## Architecture

```mermaid
flowchart LR
  subgraph Client
    HTTP[HTTP Client]
  end

  subgraph Auth["Auth Server (Docker, port 9000)"]
    AuthServer[Spring Authorization Server<br/>OAuth2 token endpoint<br/>/oauth2/token]
  end

  subgraph Security
    OAuth2[OAuth2 Resource Server<br/>JWT / scope validation]
  end

  subgraph API["Spring WebFlux (port 8082)"]
    Beer[BeerController<br/>/api/v2/beer]
    Customer[CustomerController<br/>/api/v2/customer]
    Actuator[Actuator Endpoints<br/>/actuator/*]
    OpenAPI[OpenAPI / Swagger UI]
  end

  subgraph Service
    BeerService[BeerService]
    CustomerService[CustomerService]
    Mapper[MapStruct Mappers]
  end

  subgraph Data["R2DBC / H2 (in-memory)"]
    Schema[schema.sql]
    Bootstrap[BootstrapData<br/>3 beers + 4 customers]
    BeerRepo[BeerRepository]
    CustomerRepo[CustomerRepository]
    DB[(H2 Database)]
  end

  HTTP -->|"client credentials"| AuthServer
  HTTP -->|"Bearer JWT"| OAuth2
  OAuth2 -->|"validate JWT / JWKS"| AuthServer
  OAuth2 --> API
  Beer --> BeerService
  Customer --> CustomerService
  BeerService --> Mapper
  CustomerService --> Mapper
  Mapper --> BeerRepo
  Mapper --> CustomerRepo
  BeerRepo --> DB
  CustomerRepo --> DB
  Schema --> DB
  Bootstrap --> DB
```

## Database Schema

```mermaid
erDiagram
    beer {
        INTEGER      id PK
        VARCHAR(255) beer_name
        VARCHAR(255) beer_style
        VARCHAR(25)  upc
        INTEGER      quantity_on_hand
        DECIMAL      price
        TIMESTAMP    created_date
        TIMESTAMP    last_modified_date
    }

    customer {
        INTEGER      id PK
        VARCHAR(255) customer_name
        TIMESTAMP    created_date
        TIMESTAMP    last_modified_date
    }
```

## Getting Started

Server runs on port 8082/30082. Requires the auth server running on port 9000/30900.
The auth-server starts automatically via Docker Compose (`compose.yaml`) because `spring.docker.compose.enabled=true` in application.yaml.

Use the checked-in IntelliJ run configuration `.run/Spring6ReactiveApplication.run.xml` to start the app locally (no manual setup required).

## Sandbox

The sandbox consists of the app (Spring Boot, port 8082) plus an auth-server (port 9000) provided by Docker Compose. The auth-server starts automatically via `spring.docker.compose.enabled=true` when the app boots, so usually one step is enough.

Initial setup (one-time, allow sandbox kit sources):

```powershell
sbx settings set kit.allowedSources --% "[\"docker.io/\",\"github.com/dboeckli/\",\"codeberg.org/dboeckli/\"]"
```

Start the sandbox (usually from PowerShell):

```powershell
sbx run docker.io/domboeckli/sbx-opencode:latest `
    --skills=off `
    --static-mcp idea,k8s,docker `
    . `
    "C:\development\maven-repo:ro"
```

Remove the sandbox:

```powershell
sbx remove opencode-spring-6-reactive
```

### Start the app

```shell
docker compose up        # optional: start auth-server manually (else it starts with the app)
```

Then run the `Spring6ReactiveApplication` run configuration in IntelliJ (`.run/Spring6ReactiveApplication.run.xml`, main class `guru.springframework.spring6reactive.Spring6ReactiveApplication`).

The compose file brings up:

- `auth-server` (port 9000, override via `AUTH_SERVER_HOST_PORT`) — required by the OAuth2 resource server
- `busybox` sidecar — polls the auth-server readiness every 10s and prints the health status

`compose.yaml` keeps the dev defaults (`AUTH_SERVER_HOST_PORT=9000`, issuer `http://localhost:9000`).
The Helm deployment sets `SPRING_DOCKER_COMPOSE_ENABLED=false`.

### Tests

Docker is required for integration tests. Run all checks with:

```shell
./mvnw clean verify
```

- `*Test` (Surefire) are unit tests without containers (H2 in-memory).
- `*IT` (Failsafe) use Testcontainers `ComposeContainer` on `compose.yaml`
  (`Spring6ReactiveApplicationComposeIT`, `AuthServerHealthIndicatorIT`) via `ComposeTestSupport`
  with an own compose project name and dynamic auth-server host port. No test or test profile uses
  `spring.docker.compose.*`; the Maven `spring-boot:start`/`stop` execution keeps using it for
  app boot and `springdoc-openapi` generation.

### Verify

- Swagger UI: http://localhost:8082/swagger-ui/index.html
- OpenAPI json: http://localhost:8082/v3/api-docs
- h2 console: http://localhost:8088
- auth-server readiness: http://localhost:9000/actuator/health/readiness

### Stop / clean up

```shell
docker compose down      # stop and remove containers
docker compose down -v   # additionally remove volumes
```

## Project Structure:

`pom.xml`: This is your main Maven configuration file. It manages dependencies, plugins, and build settings.
`src` Directory: Contains your main Java source code and resources, as well as test code.
`restRequests` Directory: Houses resources for REST requests, including authentication HTTP requests, HTTP client
configurations and documented request flows (`*-flow-*` directories with `.http` and `.md` files; shared pre-request
scripts in `scripts/`).

## Urls

- h2 console:
  - http://localhost:8088
  - http://localhost:30088
- openapi api-docs:
  - http://localhost:8082/v3/api-docs
  - http://localhost:30082/v3/api-docs
- openapi gui:
  - http://localhost:8082/swagger-ui/index.html
  - http://localhost:30082/swagger-ui/index.html
- openapi-yaml:
  - http://localhost:8082/v3/api-docs.yaml
  - http://localhost:30082/v3/api-docs.yaml

## Kubernetes

To run maven filtering for destination target/k8s and target target/helm run:

```bash
mvn clean install -DskipTests 
```

### Deployment with Kubernetes

Deployment goes into the default namespace.

To deploy all resources:

```bash
kubectl apply -f target/k8s/
```

To remove all resources:

```bash
kubectl delete -f target/k8s/
```

Check

```bash
kubectl get deployments -o wide
kubectl get pods -o wide
```

You can use the actuator rest call to verify via port 30082

### Deployment with Helm

Be aware that we are using a different namespace here (not default).

Go to the directory where the tgz file has been created after 'mvn install'

```powershell
cd target/helm/repo
```

unpack

```powershell
$file = Get-ChildItem -Filter spring-6-reactive-v*.tgz | Select-Object -First 1
tar -xvf $file.Name
```

install

```powershell
$APPLICATION_NAME = Get-ChildItem -Directory | Where-Object { $_.LastWriteTime -ge $file.LastWriteTime } | Select-Object -ExpandProperty Name
helm upgrade --install $APPLICATION_NAME ./$APPLICATION_NAME --namespace spring-6-reactive --create-namespace --wait --timeout 5m --debug --render-subchart-notes
```

show logs and show event

```powershell
kubectl get pods -n spring-6-reactive
```

replace $POD with pods from the command above

```powershell
kubectl logs $POD -n spring-6-reactive --all-containers
```

Show Details and Event

$POD_NAME can be: spring-6-reactivedb, spring-6-reactive

```powershell
kubectl describe pod $POD_NAME -n spring-6-reactive
```

Show Endpoints

```powershell
kubectl get endpoints -n spring-6-reactive
```

test

```powershell
helm test $APPLICATION_NAME --namespace spring-6-reactive --logs
```

uninstall

```powershell
helm uninstall $APPLICATION_NAME --namespace spring-6-reactive
```

delete all

```powershell
kubectl delete all --all -n spring-6-reactive
```

create busybox sidecar

```powershell
kubectl run busybox-test --rm -it --image=busybox:1.36 --namespace=spring-6-reactive --command -- sh
```

You can use the actuator rest call to verify via port 30082

## Docker

### create image

```shell
.\mvnw clean package spring-boot:build-image
```

or just run

```shell
.\mvnw clean install
```

### run image

Hint: remove the daemon flag -d to see what is happening, else it run in background

```shell
docker run --name reactive -d -p 8082:8080 -e SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI=http://auth-server:9000 -e SERVER_PORT=8080 --link auth-server:auth-server spring-6-reactive:0.0.1-SNAPSHOT
 
docker stop reactive
docker rm reactive
docker start reactive
docker logs reactive
```

## Credits

Many thanks to **John Thompson** ([@springframeworkguru](https://github.com/springframeworkguru), [springframework.guru](https://springframework.guru))
for his excellent Spring Framework / Spring Boot courses on Udemy.
