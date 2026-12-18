# Pràctica Quality Engineering i Continuous Testing — Spring PetClinic

Repositori principal (backend i pipeline CI/CD) de la pràctica de **Quality Engineering i Continuous Testing**.

## Repositoris

| Component | Repositori | Branca |
|---|---|---|
| Backend (Spring PetClinic REST) + `Jenkinsfile` + `postman/` + `playwright/` | [AbrilVilaltaEscabias/petclinic-rest-practice-Quality-Engineering-](https://github.com/AbrilVilaltaEscabias/petclinic-rest-practice-Quality-Engineering-) | `main` |
| Frontend (Spring PetClinic Angular) | [AbrilVilaltaEscabias/spring-petclinic-angular-Quality-Engineering-](https://github.com/AbrilVilaltaEscabias/spring-petclinic-angular-Quality-Engineering-) | `master` |

## Eines i entorn utilitzats

- **Sistema:** Windows 11
- **Backend:** JDK 21 (Temurin 21.0.13.1), Maven Wrapper 3.9.9, Spring Boot 3.5.4, JaCoCo 0.8.13
- **Frontend:** Node.js, npm, Angular 16 (`karma-coverage` per a cobertura)
- **Qualitat estàtica:** SonarQube Community 26.12.0 (Docker), `sonar-maven-plugin` 5.9.0.7382, `@sonar/scan` 5.1.0
- **CI/CD:** Jenkins (servei de Windows a `http://localhost:8080`) + HTML Publisher
- **Proves API:** Postman + Newman (`newman`, `newman-reporter-htmlextra`)
- **Proves E2E:** Playwright (`@playwright/test` `^1.50.0`)

## Resum del que s'ha fet (Fases 1 a 7)

### Fase 1 — Baseline de qualitat amb SonarQube
- Desplegat **SonarQube Community** amb Docker (`http://localhost:9000`) i creats els projectes `petclinic-backend` i `petclinic-frontend`.
- Reparada l'execució de cobertura al frontend (`karma-coverage` a `karma.conf.js` i eliminació de `bootstrap.css` duplicat a `angular.json` per als tests): **43/43 tests** en verd.
- **Baseline backend:** 27 tests, cobertura SonarQube **27,0%** (JaCoCo: 21% instruccions, 13% branques, 25% línies), Reliability **D** (9), Security **D** (18), Maintainability **A** (14).
- **Baseline frontend:** cobertura SonarQube **42,8%**, Reliability **C** (62), Security **A** (0), Maintainability **A** (9).

### Fase 2 — Quality Gates (`QG-Backend` i `QG-Frontend`)
- Creats i assignats Quality Gates propis amb condicions de **New Code** (cobertura mínima 80%, duplicació màxima 3%, 0 issues nous) i **Overall Code** (cobertura mínima 80% al backend i 40% al frontend, duplicació màxima 3%, i control de Security/Reliability).
- Verificat amb el codi inicial que `QG-Backend` bloqueja el pipeline (`FAILED`) quan no es compleixen les condicions.

### Fase 3 — Cobertura, proves unitàries i correccions (backend)
- Afegides proves noves a `src/test/java/org/springframework/samples/petclinic/`:
  - `MapperTests.java` (9 tests unitaris de conversió entitat ↔ DTO).
  - `RepositoryTests.java` (15 tests d'integració en memòria sobre JDBC, JPA i Spring Data JPA).
  - `ControllerTests.java` (12 tests unitaris amb Mockito i MockMvc).
- **Error real detectat i corregit:** `JpaVisitRepositoryImpl.delete()` no esborrava visites amb JPA; corregit amb consulta explícita `DELETE FROM Visit v WHERE v.id = :id` i `em.detach()`.
- **Evolució de la cobertura (backend):** de 27 a **64 tests**; JaCoCo passa del 21% al **94% d'instruccions** (**86% de branques**, **94% de línies**); SonarQube arriba al **91,8%**.
- **Correccions per fer passar el Quality Gate:**
  - Assignat el valor retornat per `em.merge()` als 7 `Jpa*RepositoryImpl`.
  - Passada la injecció de dependències a constructor a `BasicAuthenticationConfig` i `UserServiceImpl`.
  - Substituït el `PasswordEncoder` en text pla per `BCryptPasswordEncoder` amb `@Bean public static PasswordEncoder passwordEncoder()`.
  - Acceptats amb justificació tècnica a SonarQube els 2 avisos de CSRF (API REST stateless consumida per SPA i configuració `DisableSecurityConfig` per a perfil de proves).

### Fase 4 — Pipeline Jenkins (`Jenkinsfile`)
- Pipeline declaratiu a [Jenkinsfile](Jenkinsfile) amb paràmetre `QUALITY_GATE_BLOCKING` (`true` per defecte), credencial `sonar-token` i variable global `JAVA_HOME`.
- Etapes automatitzades: `Checkout` (backend + frontend), build i tests del backend + JaCoCo, tests i cobertura del frontend, anàlisi SonarQube amb `-Dsonar.qualitygate.wait=true` (bloquejant), arrencada del backend, proves API amb Newman, arrencada del frontend i smoke E2E amb Playwright.
- Publicació d'informes HTML (**JaCoCo**, **Newman**, **Playwright**) i arxivament d'artefactes i logs al `post { always }`.

### Fase 5 — Arrencada automàtica del backend
- Arrencada desvinculada del JAR generat (`target/*.jar`, excloent `*original*`) mitjançant `Win32_Process` perquè el pas de Jenkins no quedi bloquejat.
- Health check amb reintents (fins a 40 intents cada 3 s) contra `http://localhost:9966/petclinic/actuator/health`, sense `sleep` fix.
- Aturada neta del procés (`backend.pid`) al bloc `post` amb `taskkill /PID ... /T /F`.

### Fase 6 — Proves API amb Postman i Newman (`postman/`)
- Col·lecció [PetClinic.postman_collection.json](postman/PetClinic.postman_collection.json) i entorn [Jenkins.postman_environment.json](postman/Jenkins.postman_environment.json) (sense secrets) amb dependències locals a [postman/package.json](postman/package.json).
- **25 peticions en 4 carpetes:** cicle CRUD complet sobre 3 dominis (**Owners**, **Pet Types**, **Specialties**) reutilitzant `id` per variables + **4 casos negatius** (404/400).
- Assercions sobre codis HTTP, contingut JSON, absència d'errors 5xx i temps de resposta (`< 2000 ms`).
- **Defecte real detectat:** `POST /api/owners` amb telèfon de 9 dígits retorna **500** (`ConstraintViolationException` en JPA) en lloc de **400**.
- Execució integrada a Jenkins (build #11 en verd) amb informe `newman-report/report.html`.

### Fase 7 — Smoke E2E amb Playwright (`playwright/`)
- Configuració a [playwright/playwright.config.ts](playwright/playwright.config.ts) (`headless: true`, `workers: 1`, reporter `list` i `html` amb `open: 'never'`).
- **3 proves smoke** a [playwright/tests/smoke.spec.ts](playwright/tests/smoke.spec.ts):
  1. Càrrega de la pàgina principal (`Welcome to Petclinic`).
  2. Navegació a `Owners` i validació de dades carregades del backend (`George Franklin`).
  3. Creació d'un propietari (`Playwright Smoke`, telèfon de 10 dígits) i cerca pel cognom per validar la integració completa frontend-backend.
- Arrencada automàtica del frontend (`npx ng serve --port 4200`) desvinculada amb `Win32_Process` i `NG_CLI_ANALYTICS=false`, health check contra `http://localhost:4200`, execució de Playwright i aturada neta al `post` (build #12 en verd).

## Execució ràpida en local

```powershell
# Backend: build, tests unitaris/integració i JaCoCo
.\mvnw.cmd -B clean verify

# Proves API amb Newman (amb el backend arrencat al port 9966)
cd postman
npm ci
npx newman run PetClinic.postman_collection.json -e Jenkins.postman_environment.json -r cli,htmlextra --reporter-htmlextra-export ..\newman-report\report.html

# Smoke E2E amb Playwright (amb backend al 9966 i frontend al 4200)
cd ..\playwright
npm ci
npx playwright install chromium
npx playwright test
```

## Pendent
- **Fase 8:** GitHub Webhook amb `ngrok` i execució automàtica per `push`.
- **Fase 9:** Impact analysis en mode *headless* amb agent d'IA dins del pipeline.
- **Fase 10:** Mutation testing amb PIT.

---

# REST version of Spring PetClinic Sample Application (spring-framework-petclinic extension)

[![Java Build Status](https://github.com/spring-petclinic/spring-petclinic-rest/actions/workflows/maven-build-master.yml/badge.svg)](https://github.com/spring-petclinic/spring-petclinic-rest/actions/workflows/maven-build-master.yml)
[![Docker Build Status](https://github.com/spring-petclinic/spring-petclinic-rest/actions/workflows/docker-build.yml/badge.svg)](https://github.com/spring-petclinic/spring-petclinic-rest/actions/workflows/docker-build.yml)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=spring-petclinic_spring-petclinic-rest&metric=alert_status)](https://sonarcloud.io/dashboard?id=spring-petclinic_spring-petclinic-rest)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=spring-petclinic_spring-petclinic-rest&metric=coverage)](https://sonarcloud.io/dashboard?id=spring-petclinic_spring-petclinic-rest)

This backend version of the Spring Petclinic application only provides a REST API. **There is no UI**.
The [spring-petclinic-angular project](https://github.com/spring-petclinic/spring-petclinic-angular) is a Angular front-end application which consumes the REST API.

## Understanding the Spring Petclinic application with a few diagrams

[See the presentation of the Spring Petclinic Framework version](http://fr.slideshare.net/AntoineRey/spring-framework-petclinic-sample-application)

### Petclinic ER Model

![alt petclinic-ermodel](petclinic-ermodel.png)

## Running Petclinic locally

### With Maven command line
```sh
git clone https://github.com/spring-petclinic/spring-petclinic-rest.git
cd spring-petclinic-rest
./mvnw spring-boot:run
```

### With Docker
```sh
docker run -p 9966:9966 springcommunity/spring-petclinic-rest
```

You can then access petclinic here: [http://localhost:9966/petclinic/](http://localhost:9966/petclinic/)

There is an actuator health check route as well:
* [http://localhost:9966/petclinic/actuator/health](http://localhost:9966/petclinic/actuator/health)

## 📖 OpenAPI REST API Documentation
This project provides a RESTful API for managing a veterinary clinic's **owners, pets, veterinarians, visits, and specialties**.

### **Access Swagger UI**
Swagger UI is available at: [http://localhost:9966/petclinic/swagger-ui.html](http://localhost:9966/petclinic/swagger-ui.html).

API documentation (OAS 3.1) is accessible at: [http://localhost:9966/petclinic/v3/api-docs](http://localhost:9966/petclinic/v3/api-docs).


## 📌 API Endpoints Overview

| **Method** | **Endpoint** | **Description** |
|-----------|------------|----------------|
| **Owners** |  |  |
| **GET** | `/api/owners` | Retrieve all pet owners |
| **GET** | `/api/owners/{ownerId}` | Get a pet owner by ID |
| **POST** | `/api/owners` | Add a new pet owner |
| **PUT** | `/api/owners/{ownerId}` | Update an owner’s details |
| **DELETE** | `/api/owners/{ownerId}` | Delete an owner |
| **GET** | `/api/owners/{ownerId}/pets/{petId}` | Get a pet by ID (owner’s pet) |
| **PUT** | `/api/owners/{ownerId}/pets/{petId}` | Update pet details (owner’s pet) |
| **POST** | `/api/owners/{ownerId}/pets` | Add a new pet to an owner |
| **POST** | `/api/owners/{ownerId}/pets/{petId}/visits` | Add a vet visit for a pet |
| **Pets** |  |  |
| **GET** | `/api/pets` | Retrieve all pets |
| **GET** | `/api/pets/{petId}` | Get a pet by ID |
| **PUT** | `/api/pets/{petId}` | Update pet details |
| **DELETE** | `/api/pets/{petId}` | Delete a pet |
| **Vets** |  |  |
| **GET** | `/api/vets` | Retrieve all veterinarians |
| **GET** | `/api/vets/{vetId}` | Get a vet by ID |
| **POST** | `/api/vets` | Add a new vet |
| **PUT** | `/api/vets/{vetId}` | Update vet details |
| **DELETE** | `/api/vets/{vetId}` | Delete a vet |
| **Pet Types** |  |  |
| **GET** | `/api/pettypes` | Retrieve all pet types |
| **GET** | `/api/pettypes/{petTypeId}` | Get a pet type by ID |
| **POST** | `/api/pettypes` | Add a new pet type |
| **PUT** | `/api/pettypes/{petTypeId}` | Update pet type details |
| **DELETE** | `/api/pettypes/{petTypeId}` | Delete a pet type |
| **Specialties** |  |  |
| **GET** | `/api/specialties` | Retrieve all vet specialties |
| **GET** | `/api/specialties/{specialtyId}` | Get a specialty by ID |
| **POST** | `/api/specialties` | Add a new specialty |
| **PUT** | `/api/specialties/{specialtyId}` | Update a specialty |
| **DELETE** | `/api/specialties/{specialtyId}` | Delete a specialty |
| **Visits** |  |  |
| **GET** | `/api/visits` | Retrieve all vet visits |
| **GET** | `/api/visits/{visitId}` | Get a visit by ID |
| **POST** | `/api/visits` | Add a new visit |
| **PUT** | `/api/visits/{visitId}` | Update a visit |
| **DELETE** | `/api/visits/{visitId}` | Delete a visit |
| **Users** |  |  |
| **POST** | `/api/users` | Create a new user |


## Screenshot of the Angular client

See its repository here: https://github.com/spring-petclinic/spring-petclinic-angular

<img width="1427" alt="spring-petclinic-angular2" src="https://cloud.githubusercontent.com/assets/838318/23263243/f4509c4a-f9dd-11e6-951b-69d0ef72d8bd.png">

## In case you find a bug/suggested improvement for Spring Petclinic
Our issue tracker is available here: https://github.com/spring-petclinic/spring-petclinic-rest/issues

## Database configuration

By default, Petclinic uses an **in-memory H2 database**, which is automatically populated with sample data at startup.

### **Supported Databases**

Petclinic supports the following databases:

- **H2 (Default, In-Memory)**
- **HSQLDB (Alternative In-Memory Option)**
- **MySQL (Persistent)**
- **PostgreSQL (Persistent)**

### **Switching Databases**

You can change the database by updating the `spring.profiles.active` property in `application.properties`:

| Database  | Profile Configuration |
|-----------|----------------------|
| **H2** (Default)  | `spring.profiles.active=h2,spring-data-jpa` |
| **HSQLDB** (Alternative In-Memory) | `spring.profiles.active=hsqldb,spring-data-jpa` |
| **MySQL** (Persistent) | `spring.profiles.active=mysql,spring-data-jpa` |
| **PostgreSQL** (Persistent) | `spring.profiles.active=postgres,spring-data-jpa` |

For more details, see the [Spring Boot documentation](https://docs.spring.io/spring-boot/how-to/properties-and-configuration.html#howto.properties-and-configuration.set-active-spring-profiles).

### **Using H2 (Default)**
- No additional setup is required.
- The database schema and sample data are loaded automatically from `src/main/resources/db/h2/`.
- You can access the **H2 Console** to inspect the database.

### **Accessing the H2 Console**
1. **Run the application:**
   ```sh
   mvn spring-boot:run
   ```
2. **Open H2 Console in your browser:**
   - **URL**: http://localhost:9966/petclinic/h2-console
   - **JDBC URL**: `jdbc:h2:mem:petclinic`
   - **Username**: `sa`
   - **Password**: _(leave blank)_

### **Using HSQLDB**
- HSQLDB works similarly to H2 as an **in-memory database**.
- No additional setup is required—schema and sample data are loaded automatically from `src/main/resources/db/hsqldb/`.
- Swtich to **HSQLDB** by modifying `application.properties`:

    ```properties
    spring.profiles.active=hsqldb,spring-data-jpa
    ```

### **Using MySQL**
Modify `application.properties`:

```properties
spring.profiles.active=mysql,spring-data-jpa
```
Start a MySQL database using Docker:
```bash
docker run -e MYSQL_USER=petclinic -e MYSQL_PASSWORD=petclinic -e MYSQL_ROOT_PASSWORD=root -e MYSQL_DATABASE=petclinic -p 3306:3306 mysql:8.4
```

### **Using PostgreSQL**
Modify application.properties:

```properties
spring.profiles.active=postgres,spring-data-jpa
```
Start a PostgreSQL database using Docker:
```bash
docker run -e POSTGRES_USER=petclinic -e POSTGRES_PASSWORD=petclinic -e POSTGRES_DB=petclinic -p 5432:5432 postgres:16.3
```

Instead of manually running containers, you can also use `docker-compose.yml`:

```sh
docker-compose --profile mysql up
docker-compose --profile postgres up
```

### **Further Documentation**
- [HSQLDB](http://hsqldb.org/doc/2.0/guide/index.html)
- [MySQL](https://github.com/spring-projects/spring-petclinic/blob/main/src/main/resources/db/mysql/petclinic_db_setup_mysql.txt)
- [PostgreSQL](https://github.com/spring-projects/spring-petclinic/blob/main/src/main/resources/db/postgres/petclinic_db_setup_postgres.txt)

## API First Approach

This API is built following some [API First approach principles](https://swagger.io/resources/articles/adopting-an-api-first-approach/).

It is specified through the [OpenAPI](https://oai.github.io/Documentation/).
It is specified in this [file](./src/main/resources/openapi.yml).

Some of the required classes are generated during the build time. 
Here are the generated file types:
* DTOs
* API template interfaces specifying methods to override in the controllers

To see how to get them generated you can read the next chapter. 

## Generated code

Some of the required classes are generated during the build time using maven or any IDE (e.g., IntelliJ Idea or Eclipse).

All of these classes are generated into the ``target/generated-sources`` folder.

Here is a list of the generated packages and the corresponding tooling:

| Package name                                   | Tool             |
|------------------------------------------------|------------------|
| org.springframework.samples.petclinic.mapper   | [MapStruct](https://mapstruct.org/)        |
| org.springframework.samples.petclinic.rest.dto | [OpenAPI Generator maven plugin](https://github.com/OpenAPITools/openapi-generator/) |


To get both, you have to run the following command:

```jshelllanguage
mvn clean install
```

## Security configuration
In its default configuration, Petclinic doesn't have authentication and authorization enabled.

### Basic Authentication
In order to use the basic authentication functionality, turn in on from the `application.properties` file
```properties
petclinic.security.enable=true
```
This will secure all APIs and in order to access them, basic authentication is required.
Apart from authentication, APIs also require authorization. This is done via roles that a user can have.
The existing roles are listed below with the corresponding permissions 

* `OWNER_ADMIN` -> `OwnerController`, `PetController`, `PetTypeController` (`getAllPetTypes` and `getPetType`), `VisitController`
* `VET_ADMIN`   -> `PetTypeController`, `SpecialityController`, `VetController`
* `ADMIN`       -> `UserController`

There is an existing user with the username `admin` and password `admin` that has access to all APIs.
 In order to add a new user, please make `POST /api/users` request with the following payload:

```json
{
    "username": "secondAdmin",
    "password": "password",
    "enabled": true,
    "roles": [
    	{ "name" : "OWNER_ADMIN" }
    ]
}
```

## Working with Petclinic in Eclipse/STS

### prerequisites
The following items should be installed in your system:
* Maven 3 (https://maven.apache.org/install.html)
* git command line tool (https://help.github.com/articles/set-up-git)
* Eclipse with the m2e plugin (m2e is installed by default when using the STS (http://www.springsource.org/sts) distribution of Eclipse)

Note: when m2e is available, there is an m2 icon in Help -> About dialog.
If m2e is not there, just follow the install process here: http://eclipse.org/m2e/download/
* Eclipse with the [mapstruct plugin](https://mapstruct.org/documentation/ide-support/) installed.

### Steps:

1) In the command line
```sh
git clone https://github.com/spring-petclinic/spring-petclinic-rest.git
```
2) Inside Eclipse
```
File -> Import -> Maven -> Existing Maven project
```

## Looking for something in particular?

| Layer | Source |
|--|--|
| REST API controllers | [REST folder](src/main/java/org/springframework/samples/petclinic/rest) |
| Service | [ClinicServiceImpl.java](src/main/java/org/springframework/samples/petclinic/service/ClinicServiceImpl.java) |
| JDBC | [jdbc folder](src/main/java/org/springframework/samples/petclinic/repository/jdbc) |
| JPA | [jpa folder](src/main/java/org/springframework/samples/petclinic/repository/jpa) |
| Spring Data JPA | [springdatajpa folder](src/main/java/org/springframework/samples/petclinic/repository/springdatajpa) |
| Tests | [AbstractClinicServiceTests.java](src/test/java/org/springframework/samples/petclinic/service/clinicService/AbstractClinicServiceTests.java) |

## Publishing a Docker image

This application uses [Google Jib](https://github.com/GoogleContainerTools/jib) to build an optimized Docker image into the [Docker Hub](https://cloud.docker.com/u/springcommunity/repository/docker/springcommunity/spring-petclinic-rest/) repository.
The [pom.xml](pom.xml) has been configured to publish the image with name: `springcommunity/spring-petclinic-rest`

Command line to run:
```sh
mvn compile jib:build -X -DjibSerialize=true -Djib.to.auth.username=xxx -Djib.to.auth.password=xxxxx
```

## Interesting Spring Petclinic forks

The Spring Petclinic master branch in the main [spring-projects](https://github.com/spring-projects/spring-petclinic)
GitHub org is the "canonical" implementation, currently based on Spring Boot and Thymeleaf.

This [spring-petclinic-rest](https://github.com/spring-petclinic/spring-petclinic-rest/) project is one of the [several forks](https://spring-petclinic.github.io/docs/forks.html) 
hosted in a special GitHub org: [spring-petclinic](https://github.com/spring-petclinic).
If you have a special interest in a different technology stack
that could be used to implement the Pet Clinic then please join the community there.

# Contributing

The [issue tracker](https://github.com/spring-petclinic/spring-petclinic-rest/issues) is the preferred channel for bug reports, features requests and submitting pull requests.

For pull requests, editor preferences are available in the [editor config](https://github.com/spring-petclinic/spring-petclinic-rest/blob/master/.editorconfig) for easy use in common text editors. Read more and download plugins at <http://editorconfig.org>.
