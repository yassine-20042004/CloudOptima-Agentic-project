# Rapport Technique d'Architecture – CloudOptima Agentic

**Projet :** Plateforme Intelligente d'Optimisation des Ressources Cloud et de Réduction des Coûts  
**Stack :** Java 17, Spring Boot 3.2.5, Spring Cloud 2023.0.1 (Eureka & API Gateway), Apache Kafka, RabbitMQ (AMQP + DLQ), Spring Data JPA (H2 / PostgreSQL), OpenAPI 3.1  
**Conformité :** Cahier des Charges v1.0 (Modules `EF-ING`, `Allocation`, `EF-ANA`, `EF-AGC`)

---

## 1. Vue d'ensemble de l'Architecture Microservices

Le projet suit rigoureusement une structure multi-modules Maven compatible IntelliJ IDEA :

```text
cloudoptima-agentic/
├── pom.xml                                  (POM parent Maven : Boot 3.2.5, Cloud 2023.0.1, Java 17)
├── docker-compose.yml                       (Zookeeper, Kafka, Kafka UI, RabbitMQ, PostgreSQL)
├── README.md
├── RAPPORT_ARCHITECTURE.md
├── infrastructure/
│   ├── eureka-server/                       (Port 8761 – Service Discovery)
│   ├── api-gateway/                         (Port 8080 – Spring Cloud Gateway + Interface Web Console)
│   └── postgres-init/                       (Script SQL d'initialisation des 4 bases)
└── services/
    ├── ingestion-service/                   (Port 8081 – EF-ING)
    ├── cost-allocation-service/             (Port 8082 – Allocation & Tagging)
    ├── analytics-service/                   (Port 8083 – EF-ANA)
    └── agent-orchestrator/                  (Port 8084 – EF-AGC)
```

Chaque microservice respecte la même architecture en couches Maven/Spring Boot :
- `config/` : Configuration Kafka (`NewTopic`), RabbitMQ (`TopicExchange`, `DirectExchange` DLX, `Queue`, `Binding`, `RabbitAdmin`), OpenAPI 3.1.
- `model/` : Entités JPA et énumérations métier.
- `dto/` : Contrats d'API REST et événements JSON Kafka/RabbitMQ.
- `repository/` : Interfaces Spring Data JPA (`JpaRepository`).
- `service/` & `service/impl/` : Interfaces métier Java et implémentations transactionnelles.
- `messaging/` & `messaging/impl/` : Producteurs/consommateurs Kafka et RabbitMQ orientés interfaces.
- `controller/` : Contrôleurs REST exposés via l'API Gateway (`/api/ingestion/**`, `/api/cost/**`, `/api/analytics/**`, `/api/agent/**`).
- `exception/` : Exceptions métier et `@RestControllerAdvice`.
- `src/test/java/` : Tests unitaires JUnit 5.

---

## 2. Détail des 4 Services Principaux et leurs Interfaces

### 2.1 `ingestion-service` (Port `8081` — Module `EF-ING`)
**Responsabilité :** Collecter les données de facturation et métriques (AWS & Azure), normaliser vers un modèle canonique unifié, garantir l'idempotence (SHA-256 + checkpointing) et enrichir les tags organisationnels.

- **Interfaces principales :**
  - `CloudProviderConnector` (`connector/CloudProviderConnector.java`) : Abstraction multi-cloud implémentée par `AwsBillingConnectorImpl` et `AzureBillingConnectorImpl`.
  - `CanonicalDataNormalizer` (`normalizer/CanonicalDataNormalizer.java`) : Normalisation du schéma et enrichissement des tags (`team`, `product`, `environment`) via `CanonicalDataNormalizerImpl`.
  - `IngestionService` (`service/IngestionService.java`) : Orchestration de la collecte synchrone/asynchrone et de la reprise par checkpoint (`IngestionServiceImpl`).
  - `IngestionKafkaProducer` & `IngestionRabbitProducer` : Interfaces de publication vers Kafka et RabbitMQ.
  - `NormalizedResourceRepository` & `IngestionCheckpointRepository` : Persistance JPA.
- **Endpoints REST (`/api/ingestion`) :**
  - `POST /api/ingestion/collect` : Déclenche la collecte AWS/Azure (synchrone ou en file RabbitMQ).
  - `POST /api/ingestion/collect/raw` : Ingère un payload multi-cloud personnalisé.
  - `GET /api/ingestion/records` : Liste les enregistrements normalisés.
  - `GET /api/ingestion/checkpoints` : Liste les points de reprise par compte cloud.
  - `GET /api/ingestion/summary` : Agrégats de collecte.

### 2.2 `cost-allocation-service` (Port `8082` — Imputation & Tagging)
**Responsabilité :** Consommer les événements normalisés, imputer les coûts aux équipes/produits/centres de coûts via règles de tagging intelligentes, calculer le score de gaspillage (`wasteScore`) et suivre les budgets mensuels.

- **Interfaces principales :**
  - `AllocationEngine` (`engine/AllocationEngine.java`) : Implémentée par `IntelligentTaggingAllocationEngineImpl` (tags explicites, fallback par règles regex/pattern, pool partagé, calcul `wasteScore`).
  - `CostAllocationService` (`service/CostAllocationService.java`) : Gestion des allocations, règles, budgets et recalculs asynchrones (`CostAllocationServiceImpl`).
  - `CostKafkaProducer` & `CostRabbitProducer` : Interfaces d'émission Kafka/RabbitMQ.
  - `CostAllocationRepository`, `TaggingRuleRepository`, `TeamBudgetRepository`.
- **Endpoints REST (`/api/cost`) :**
  - `POST /api/cost/allocate` : Alloue un événement de coût.
  - `GET /api/cost/allocations` : Liste toutes les imputations.
  - `GET /api/cost/breakdown/teams` : Ventilation des coûts, waste score et consommation budgétaire par équipe.
  - `POST /api/cost/rules` & `GET /api/cost/rules` : Gestion des règles de tagging.
  - `POST /api/cost/budgets` & `GET /api/cost/budgets` : Gestion des budgets d'équipes.
  - `POST /api/cost/recalculate/{team}` : Enfile une commande de recalcul dans RabbitMQ.

### 2.3 `analytics-service` (Port `8083` — Module `EF-ANA`)
**Responsabilité :** Détection d'anomalies en temps réel, prévision des dépenses à horizon 24h, identification des ressources orphelines et génération de recommandations de rightsizing.

- **Interfaces principales :**
  - `AnomalyDetector` (`detector/AnomalyDetector.java`) : Implémentée par `HybridIsolationForestVaeDetectorImpl` (détection `COST_SPIKE`, `GRADUAL_DRIFT`, `IDLE_GPU`, `ORPHAN_RESOURCE`).
  - `CostForecaster` (`forecaster/CostForecaster.java`) : Implémentée par `HybridGbmLstmForecasterImpl` (horizon 24h avec MAPE ≤ 15% et bornes inférieure/supérieure).
  - `RightsizingRecommender` (`recommender/RightsizingRecommender.java`) : Implémentée par `RightsizingRecommenderImpl` (détection disques non attachés, VMs déallouées, IPs orphelines, surprovisionnement CPU).
  - `AnalyticsService` (`service/AnalyticsService.java`) + `AnalyticsKafkaProducer` + `AnalyticsRabbitProducer`.
- **Endpoints REST (`/api/analytics`) :**
  - `POST /api/analytics/analyze` : Analyse un événement normalisé et publie toute anomalie sur Kafka.
  - `GET /api/analytics/anomalies` : Liste les anomalies détectées.
  - `POST /api/analytics/forecast/{team}` : Calcule une prévision 24h synchrone.
  - `POST /api/analytics/batch/forecast/{team}` : Enfile un batch de prévision via RabbitMQ.
  - `GET /api/analytics/forecasts`, `GET /api/analytics/recommendations`, `GET /api/analytics/orphans`.

### 2.4 `agent-orchestrator` (Port `8084` — Module `EF-AGC`)
**Responsabilité :** Orchestration du **Comité d'Agents IA (Agentic FinOps Committee)** reposant sur la séparation constitutionnelle des pouvoirs, le consensus inter-agents, le moteur de politiques YAML, l'approbation humaine (`human-in-the-loop`), le mode simulation (`dry-run`) et un journal d'audit immuable chaîné par hachage SHA-256.

- **Interfaces principales :**
  - `FinOpsAgent` (`agent/FinOpsAgent.java`) : Interface socle des agents (`getRole()`, `getMandate()`).
  - `TelemetryAgent` (`agent/TelemetryAgent.java`) -> `TelemetryAgentImpl` : Lecture seule, transforme une anomalie en signal inter-agents Kafka.
  - `AnalysisAgent` (`agent/AnalysisAgent.java`) -> `AnalysisAgentImpl` : Analyse du graphe de dépendances, calcul du `blastRadiusScore`, estimation des économies et signature cryptographique d'un jeton d'approbation.
  - `ExecutionAgent` (`agent/ExecutionAgent.java`) -> `ExecutionAgentImpl` : Exécution contrôlée ; bloque toute action sans jeton signé valide et validation humaine (en mode `SUPERVISED`), crée un snapshot automatique (`snap-backup-*`), et supporte `SIMULATION` (dry-run).
  - `ConsensusEngine` (`consensus/ConsensusEngine.java`) -> `ConstitutionalConsensusEngineImpl` : Signature et vérification HMAC-SHA256 + règles de quorum/HITL.
  - `PolicyEvaluator` (`policy/PolicyEvaluator.java`) -> `YamlPolicyEvaluatorImpl` : Parse et évalue les politiques YAML (`maxBlastRadius`, `allowDestructive`).
  - `AgentOrchestratorService` (`service/AgentOrchestratorService.java`) + `AgentKafkaProducer` + `AgentRabbitProducer`.
- **Endpoints REST (`/api/agent`) :**
  - `POST /api/agent/propose` : Soumet une proposition au comité (`SUPERVISED`, `AUTONOMOUS` ou `SIMULATION`).
  - `POST /api/agent/simulate` : Exécute le workflow en mode simulation dry-run sans effet réel.
  - `POST /api/agent/sessions/{correlationId}/approve` : Validation humaine déclenchant l'Agent Exécution.
  - `POST /api/agent/sessions/{correlationId}/reject` : Rejet humain tracé dans l'audit.
  - `GET /api/agent/sessions`, `GET /api/agent/audit-logs`, `POST /api/agent/policies`, `GET /api/agent/policies`.

---

## 3. Architecture Dual-Broker : Apache Kafka & RabbitMQ

La plateforme combine intelligemment **Apache Kafka** (streaming événementiel haute volumétrie et bus inter-agents) et **RabbitMQ** (files de commandes fiables, routage par topic, retries et Dead-Letter Queues).

### 3.1 Topics Apache Kafka

| Topic | Producteur | Consommateur(s) | Rôle |
| --- | --- | --- | --- |
| `cloudoptima.billing.normalized` | `ingestion-service` | `cost-allocation-service`, `analytics-service` | Flux canonique des coûts & métriques multi-cloud |
| `cloudoptima.metrics.raw` | `ingestion-service` | Pipeline télémétrie | Rétention / streaming brut |
| `cloudoptima.cost.allocated` | `cost-allocation-service` | Reporting / consommateurs aval | Événements d'imputation budgétaire |
| `cloudoptima.anomalies.detected` | `analytics-service` | `agent-orchestrator` | Alertes anomalies déclenchant le comité d'agents |
| `cloudoptima.agents.telemetry-signals` | `agent-orchestrator` (`TelemetryAgent`) | Bus inter-agents | Signaux d'optimisation émis |
| `cloudoptima.agents.proposals` | `agent-orchestrator` (`AnalysisAgent`) | Bus inter-agents | Propositions signées avec preuves |
| `cloudoptima.agents.decisions` | `agent-orchestrator` (`ExecutionAgent`) | Bus inter-agents | Décisions exécutées & IDs de snapshots |
| `cloudoptima.audit.events` | `agent-orchestrator` | Audit externe / SIEM | Streaming immuable des logs chaînés SHA-256 |

### 3.2 Exchanges, Queues et Dead-Letter Queues (DLQ) RabbitMQ

- **Exchange principal :** `cloudoptima.commands.exchange` (`TopicExchange`)
- **Dead-Letter Exchange (DLX) :** `cloudoptima.dlx` (`DirectExchange`)

| Queue principale | Routing Key | Service | Dead-Letter Queue (DLQ) | Rôle |
| --- | --- | --- | --- | --- |
| `ingestion.collect.queue` | `ingestion.collect.command` | `ingestion-service` | `ingestion.collect.dlq` | Collectes asynchrones AWS/Azure |
| `cost.recalculate.queue` | `cost.recalculate.command` | `cost-allocation-service` | `cost.recalculate.dlq` | Recalculs budgétaires par équipe |
| `analytics.forecast.queue` | `analytics.forecast.command` | `analytics-service` | `analytics.forecast.dlq` | Jobs batch de prévision 24h GBM-LSTM |
| `agent.approval.queue` | `agent.approval.request` | `agent-orchestrator` | `agent.approval.dlq` | Demandes d'approbation humaine (HITL) |
| `agent.notification.queue` | `agent.notification.chatops` | `agent-orchestrator` | `agent.notification.dlq` | Notifications proactives Slack/Teams |

---

## 4. Interface Utilisateur & API Gateway

L'`api-gateway` (`http://localhost:8080`) joue le rôle de point d'entrée unique vers les 4 microservices et expose également une **Console Web interactive** (`http://localhost:8080/`) permettant de :
1. Déclencher les collectes AWS/Azure (synchrones ou via RabbitMQ).
2. Consulter la ventilation des coûts et budgets par équipe.
3. Visualiser les anomalies, ressources orphelines et lancer les prévisions 24h.
4. Tester le comité d'agents en mode **Supervisé** ou **Simulation (Dry-Run)**, approuver/rejeter les actions en attente et inspecter le journal d'audit SHA-256.

Chaque microservice expose en outre sa documentation **OpenAPI / Swagger UI** :
- Ingestion : `http://localhost:8081/api/ingestion/swagger-ui.html`
- Cost Allocation : `http://localhost:8082/api/cost/swagger-ui.html`
- Analytics : `http://localhost:8083/api/analytics/swagger-ui.html`
- Agent Orchestrator : `http://localhost:8084/api/agent/swagger-ui.html`

---

## 5. Guide d'Exécution dans IntelliJ IDEA

1. **Démarrer sans Docker (mode H2 embarqué) :**
   - Ouvrir le projet Maven racine (`pom.xml`) dans IntelliJ IDEA et recharger le projet Maven (`Reload All Maven Projects`).
   - Les profils par défaut utilisent H2 en mémoire et désactivent le blocage sur les listeners Kafka/RabbitMQ (`auto-startup: false`), ce qui permet de lancer immédiatement les 6 applications (`EurekaServerApplication`, les 4 microservices et `ApiGatewayApplication`) sans dépendance externe.
2. **Démarrer avec Kafka, RabbitMQ et PostgreSQL (Docker Compose) :**
   - Exécuter `docker compose up -d` à la racine.
   - Lancer les 4 microservices avec `-Dspring.profiles.active=postgres` (ce qui active automatiquement PostgreSQL ainsi que les listeners Kafka et RabbitMQ).
