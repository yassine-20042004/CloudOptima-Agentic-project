# CloudOptima — Scénarios de tests Playwright (Ingestion)

Suite de tests **Playwright (E2E + API)** composée de **10 scénarios nominaux (Happy Paths)** et **4 scénarios d'erreur (Sad Paths)** pour présenter et vérifier l'interface **Ingestion** dans le frontend global.

## Configuration et exécution

- Interface testée : `http://localhost:4200/#ingestion`
- API proxifiée : `/api/ingestion` (via API Gateway `8090` → `ingestion-service:8081`)
- Comptes simulés : `aws-prod-101` (AWS) et `az-sub-202` (Azure) — aucune donnée réelle, aucune suppression de données
- Fichier de tests : `frontend/e2e/ingestion.spec.ts`

```powershell
cd frontend

# Lancer en mode visible (démonstration au professeur)
npm run test:e2e:headed

# Lancer en mode visible ralenti pour suivre chaque action
npx playwright test --headed --slow-mo=600

# Interface interactive Playwright (inspecter chaque étape)
npm run test:e2e:ui

# Exécution rapide sans fenêtre
npm run test:e2e

# Ouvrir le rapport HTML du dernier lancement
npm run test:e2e:report
```

## 10 scénarios nominaux (Happy Paths)

| ID | Scénario | Préconditions et actions | Résultat attendu |
| --- | --- | --- | --- |
| TC01 | Afficher le tableau de bord Ingestion | Ouvrir `/#ingestion` et appeler `GET /api/ingestion/summary`. | HTTP 200 sur `/summary`. Titre `Ingestion multi-cloud.`, badge `Données simulées`, 4 KPIs (`COÛT DU MOIS`, `NOMBRE DE RESSOURCES`, `DERNIÈRE COLLECTE`, `RESSOURCES PEU UTILISÉES`) et 2 graphiques (`Coût par cloud`, `Coût par équipe`) visibles. |
| TC02 | Mettre en pause et reprendre le rafraîchissement auto | Ouvrir `/#ingestion`, vérifier `Dernière mise à jour :`, cliquer sur `Pause`, puis sur `Reprendre`. | Le bouton passe de `Pause` à `Reprendre`, puis revient à `Pause`. |
| TC03 | Lister les ressources et paginer | Aller sur `Ressources`, choisir `5 / page`, cliquer sur `Suivant`, puis `Précédent`. | Tableau non vide, passage à `Page 2 / ...` puis retour à `Page 1 / ...`. |
| TC04 | Rechercher sans sensibilité à la casse | Aller sur `Ressources`, saisir `AZURE`, puis `gpu`. | Les résultats affichés correspondent au terme recherché sans tenir compte des majuscules/minuscules. |
| TC05 | Filtrer par cloud et par alertes | Aller sur `Ressources`, filtrer par `AWS`, puis par `Peu utilisées (CPU < 10 %)`, puis par `Non attachées`. | Seules les lignes AWS sont affichées ; le filtre `Peu utilisées` affiche le badge `Peu utilisé` ; le filtre `Non attachées` affiche le badge `Non attaché`. |
| TC06 | Trier par coût croissant et décroissant | Aller sur `Ressources`, mettre en `Pause`, sélectionner `Coût croissant` puis `Coût décroissant`. | Les montants affichés sont strictement ordonnés du plus petit au plus grand, puis du plus grand au plus petit. |
| TC07 | Inspecter le détail et la métrique réseau | Aller sur `Ressources`, cliquer sur `Détail` sur une ligne, puis sur `Fermer`. | Le panneau `Détail de la ressource` s'ouvre avec `CPU`, `Mémoire (RAM)`, `Stockage`, `Réseau` (format `XX.X Mbps`) et `Clé d'idempotence (SHA-256)`, puis se ferme. |
| TC08 | Collecter AWS depuis l'interface sans doublons | Lire le nombre de ressources du mois (`GET /api/ingestion/records/current-month`), puis cliquer sur `Collecter` (`AWS` / `aws-prod-101`). | Bannière verte `Collecte AWS terminée` visible et le nombre total de ressources du mois reste identique (0 doublon). |
| TC09 | Consulter et filtrer l'historique des collectes | Appeler `GET /api/ingestion/history`, ouvrir l'onglet `Historique`, filtrer sur `Réussies`. | HTTP 200, titre `Historique des collectes`, mention `Topic Kafka : cloudoptima.ingestion.status`, lignes affichées avec badge `Réussie`. |
| TC10 | Exécuter le job Spring Batch CSV sans doublons | Appeler deux fois `POST /api/ingestion/batch/csv` avec `{}` (sans paramètres), vérifier le nombre de ressources après chaque appel, puis ouvrir `Historique`. | Les deux appels retournent 200, `status: COMPLETED`, `readCount: 6`, `writeCount: 6`. Le nombre de ressources ne change pas au 2e appel (0 doublon) et `CSV_BATCH` apparaît dans l'historique. |

## 4 scénarios d'erreur (Sad Paths)

| ID | Scénario | Préconditions et actions | Résultat attendu |
| --- | --- | --- | --- |
| TC11 | Collecte UI avec numéro de compte vide | Aller sur `Ressources`, vider `N° de compte`, cliquer sur `Collecter`. | Bannière d'erreur visible avec le message `Veuillez saisir un N° de compte`. |
| TC12 | Collecte API avec fournisseur invalide | `POST /api/ingestion/collect` avec `{ "provider": "GCP", "accountId": "gcp-test" }`. | HTTP 400, `error: "INVALID_REQUEST"`, message contenant `AWS ou AZURE`. |
| TC13 | Ressource inexistante ou ID invalide | `GET /api/ingestion/records/999999` puis `GET /api/ingestion/records/0`. | HTTP 404 (`NOT_FOUND`) pour `999999` et HTTP 400 (`INGESTION_ERROR`) pour `0`. |
| TC14 | Intervalle auto-collect invalide et CSV introuvable | `PUT /api/ingestion/auto-collect` avec `{ "intervalMinutes": 0 }` et `POST /api/ingestion/batch/csv` avec `{ "filePath": "fichier-inexistant.csv" }`. | HTTP 400 dans les deux cas : messages contenant `au moins 1 minute` et `Fichier CSV introuvable`. |
