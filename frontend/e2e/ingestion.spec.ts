import { expect, Page, test } from '@playwright/test';

function parseFrenchAmount(text: string): number {
  const cleaned = text.replace(/[^\d,-]/g, '').replace(',', '.');
  const value = Number(cleaned);
  expect(Number.isNaN(value), `Montant invalide : "${text}"`).toBe(false);
  return value;
}

async function readDisplayedAmounts(page: Page): Promise<number[]> {
  const texts = await page.locator('table tbody tr .table-amount').allInnerTexts();
  return texts.map(parseFrenchAmount);
}

test.describe('Happy Paths — Interface & API Ingestion (TC01–TC10)', () => {
  test('TC01 — Afficher le tableau de bord Ingestion', async ({ page, request }) => {
    const summaryRes = await request.get('/api/ingestion/summary');
    expect(summaryRes.status()).toBe(200);
    const summary = await summaryRes.json();
    expect(summary.totalNormalizedRecords).toBeGreaterThanOrEqual(1);

    await page.goto('/#ingestion');

    await expect(page.getByRole('heading', { level: 1 })).toContainText('Ingestion multi-cloud.');
    await expect(page.getByText('Données simulées', { exact: true })).toBeVisible();
    await expect(page.getByText('COÛT DU MOIS', { exact: true })).toBeVisible();
    await expect(page.getByText('NOMBRE DE RESSOURCES', { exact: true })).toBeVisible();
    await expect(page.getByText('DERNIÈRE COLLECTE', { exact: true })).toBeVisible();
    await expect(page.getByText('RESSOURCES PEU UTILISÉES', { exact: true })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Coût par cloud' })).toBeVisible();
    await expect(page.getByRole('heading', { name: 'Coût par équipe' })).toBeVisible();
  });

  test('TC02 — Mettre en pause et reprendre le rafraîchissement automatique', async ({ page }) => {
    await page.goto('/#ingestion');

    await expect(page.getByText(/Dernière mise à jour\s*:/)).toBeVisible();

    const pauseBtn = page.getByRole('button', { name: 'Pause', exact: true });
    await expect(pauseBtn).toBeVisible();
    await pauseBtn.click();

    const resumeBtn = page.getByRole('button', { name: 'Reprendre', exact: true });
    await expect(resumeBtn).toBeVisible();
    await resumeBtn.click();

    await expect(page.getByRole('button', { name: 'Pause', exact: true })).toBeVisible();
  });

  test('TC03 — Lister les ressources et utiliser la pagination', async ({ page }) => {
    await page.goto('/#ingestion');

    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    const rows = page.locator('table tbody tr');
    await expect(rows.first()).toBeVisible();

    const pageSizeSelect = page.locator('.ing-pager select');
    await pageSizeSelect.selectOption('5');
    await expect(page.getByText(/Page 1 \/ /)).toBeVisible();
    expect(await rows.count()).toBeLessThanOrEqual(5);

    const nextBtn = page.getByRole('button', { name: 'Suivant', exact: true });
    if (await nextBtn.isEnabled()) {
      await nextBtn.click();
      await expect(page.getByText(/Page 2 \/ /)).toBeVisible();
      await page.getByRole('button', { name: 'Précédent', exact: true }).click();
      await expect(page.getByText(/Page 1 \/ /)).toBeVisible();
    }
  });

  test('TC04 — Rechercher sans sensibilité à la casse', async ({ page }) => {
    await page.goto('/#ingestion');

    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    const rows = page.locator('table tbody tr');
    await expect(rows.first()).toBeVisible();

    const searchInput = page.locator('.ing-search input[type="search"]');
    await searchInput.fill('AZURE');
    await expect(rows.first()).toBeVisible();
    const azureTexts = await rows.allInnerTexts();
    expect(azureTexts.length).toBeGreaterThanOrEqual(1);
    for (const rowText of azureTexts) {
      expect(rowText.toLowerCase()).toContain('azure');
    }

    await searchInput.fill('gpu');
    await expect(rows.first()).toBeVisible();
    const gpuTexts = await rows.allInnerTexts();
    expect(gpuTexts.length).toBeGreaterThanOrEqual(1);
    for (const rowText of gpuTexts) {
      expect(rowText.toLowerCase()).toContain('gpu');
    }
  });

  test('TC05 — Filtrer par cloud et par alertes', async ({ page }) => {
    await page.goto('/#ingestion');

    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    const rows = page.locator('table tbody tr');
    await expect(rows.first()).toBeVisible();

    const cloudFilter = page.locator('.ing-controls select').filter({ hasText: 'Tous les clouds' });
    await cloudFilter.selectOption('AWS');
    await expect(rows.first()).toBeVisible();
    for (const text of await rows.allInnerTexts()) {
      expect(text).toContain('AWS');
    }
    await cloudFilter.selectOption('');

    const alertFilter = page.locator('.ing-controls select').filter({ hasText: 'Toutes les ressources' });
    await alertFilter.selectOption('LOW_CPU');
    await expect(rows.first()).toBeVisible();
    await expect(rows.first().getByText('Peu utilisé', { exact: true })).toBeVisible();

    await alertFilter.selectOption('UNATTACHED');
    await expect(rows.first()).toBeVisible();
    await expect(rows.first().getByText('Non attaché', { exact: true })).toBeVisible();
  });

  test('TC06 — Trier les ressources par coût croissant puis décroissant', async ({ page }) => {
    await page.goto('/#ingestion');

    // Mettre en pause le rafraîchissement auto pour figer la liste pendant la vérification de tri
    await page.getByRole('button', { name: 'Pause', exact: true }).click();
    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    const rows = page.locator('table tbody tr');
    await expect(rows.first()).toBeVisible();

    const sortSelect = page.locator('.ing-controls select').filter({ hasText: 'Coût décroissant' });

    await sortSelect.selectOption('cost-asc');
    await page.waitForTimeout(200);
    const ascAmounts = await readDisplayedAmounts(page);
    expect(ascAmounts.length).toBeGreaterThanOrEqual(2);
    for (let i = 1; i < ascAmounts.length; i++) {
      expect(ascAmounts[i]).toBeGreaterThanOrEqual(ascAmounts[i - 1]);
    }

    await sortSelect.selectOption('cost-desc');
    await page.waitForTimeout(200);
    const descAmounts = await readDisplayedAmounts(page);
    expect(descAmounts.length).toBeGreaterThanOrEqual(2);
    for (let i = 1; i < descAmounts.length; i++) {
      expect(descAmounts[i]).toBeLessThanOrEqual(descAmounts[i - 1]);
    }
  });

  test('TC07 — Inspecter le détail d’une ressource et la métrique Réseau', async ({ page }) => {
    await page.goto('/#ingestion');

    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    const rows = page.locator('table tbody tr');
    await expect(rows.first()).toBeVisible();

    await rows.first().getByRole('button', { name: 'Détail' }).click();

    const dialog = page.getByRole('dialog');
    await expect(dialog).toBeVisible();
    await expect(dialog.getByRole('heading', { name: 'Détail de la ressource' })).toBeVisible();
    await expect(dialog.locator('.ing-detail-grid dt', { hasText: 'CPU' })).toBeVisible();
    await expect(dialog.locator('.ing-detail-grid dt', { hasText: 'Mémoire (RAM)' })).toBeVisible();
    await expect(dialog.locator('.ing-detail-grid dt', { hasText: 'Stockage' })).toBeVisible();
    await expect(dialog.locator('.ing-detail-grid dt', { hasText: "Clé d'idempotence (SHA-256)" })).toBeVisible();

    const networkLabel = dialog.locator('.ing-detail-grid dt', { hasText: 'Réseau' });
    await expect(networkLabel).toBeVisible();
    const networkValue = networkLabel.locator('xpath=following-sibling::dd[1]');
    await expect(networkValue).toHaveText(/\d+\.\d+\s*Mbps/);

    await dialog.getByRole('button', { name: 'Fermer' }).click();
    await expect(dialog).toBeHidden();
  });

  test('TC08 — Lancer une collecte simulée AWS sans créer de doublon', async ({ page, request }) => {
    const beforeRes = await request.get('/api/ingestion/records/current-month');
    expect(beforeRes.status()).toBe(200);
    const beforeRecords = await beforeRes.json();
    const countBefore = beforeRecords.length;

    await page.goto('/#ingestion');
    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    await expect(page.locator('table tbody tr').first()).toBeVisible();

    await page.locator('.ing-bar button', { hasText: 'Collecter' }).click();
    await expect(page.locator('.toast-banner')).toContainText('Collecte AWS terminée');

    const afterRes = await request.get('/api/ingestion/records/current-month');
    expect(afterRes.status()).toBe(200);
    const afterRecords = await afterRes.json();
    expect(afterRecords.length).toBe(countBefore);
  });

  test('TC09 — Consulter et filtrer l’historique des collectes', async ({ page, request }) => {
    const histRes = await request.get('/api/ingestion/history');
    expect(histRes.status()).toBe(200);
    const hist = await histRes.json();
    expect(hist.length).toBeGreaterThanOrEqual(1);

    await page.goto('/#ingestion');
    await page.locator('button.ing-subtab', { hasText: /Historique/ }).click();

    await expect(page.getByRole('heading', { name: 'Historique des collectes' })).toBeVisible();
    await expect(page.getByText('Topic Kafka : cloudoptima.ingestion.status')).toBeVisible();

    const historyFilter = page.locator('.table-header select');
    await historyFilter.selectOption('SUCCESS');

    const rows = page.locator('table tbody tr');
    await expect(rows.first()).toBeVisible();
    await expect(rows.first().locator('.compliance-pill')).toHaveText('Réussie');
  });

  test('TC10 — Importer le CSV via Spring Batch deux fois sans doublons', async ({ page, request }) => {
    const firstBatch = await request.post('/api/ingestion/batch/csv', { data: {} });
    expect(firstBatch.status()).toBe(200);
    const firstBody = await firstBatch.json();
    expect(firstBody.status).toBe('COMPLETED');
    expect(firstBody.readCount).toBe(6);
    expect(firstBody.writeCount).toBe(6);

    const afterFirstCount = (await (await request.get('/api/ingestion/records/current-month')).json()).length;

    const secondBatch = await request.post('/api/ingestion/batch/csv', { data: {} });
    expect(secondBatch.status()).toBe(200);
    const secondBody = await secondBatch.json();
    expect(secondBody.status).toBe('COMPLETED');
    expect(secondBody.readCount).toBe(6);
    expect(secondBody.writeCount).toBe(6);

    const afterSecondCount = (await (await request.get('/api/ingestion/records/current-month')).json()).length;
    expect(afterSecondCount).toBe(afterFirstCount);

    await page.goto('/#ingestion');
    await page.locator('button.ing-subtab', { hasText: /Historique/ }).click();
    await expect(page.locator('table tbody tr', { hasText: 'CSV_BATCH' }).first()).toBeVisible();
  });
});

test.describe('Sad Paths — Gestion des erreurs Ingestion (TC11–TC14)', () => {
  test('TC11 — Refuser une collecte UI avec un numéro de compte vide', async ({ page }) => {
    await page.goto('/#ingestion');
    await page.locator('button.ing-subtab', { hasText: /Ressources/ }).click();
    await expect(page.locator('table tbody tr').first()).toBeVisible();

    await page.locator('.ing-bar input[type="text"]').fill('   ');
    await page.locator('.ing-bar button', { hasText: 'Collecter' }).click();

    await expect(page.locator('.error-banner')).toBeVisible();
    await expect(page.locator('.error-banner')).toContainText('Veuillez saisir un N° de compte');
  });

  test('TC12 — Rejeter un fournisseur cloud invalide (GCP)', async ({ request }) => {
    const res = await request.post('/api/ingestion/collect', {
      data: {
        provider: 'GCP',
        accountId: 'gcp-test-01',
        asyncViaRabbitMq: false
      }
    });
    expect(res.status()).toBe(400);
    const body = await res.json();
    expect(body.error).toBe('INVALID_REQUEST');
    expect(body.message).toContain('AWS ou AZURE');
  });

  test('TC13 — Rejeter une ressource inexistante (404) et un ID invalide (400)', async ({ request }) => {
    const notFound = await request.get('/api/ingestion/records/999999');
    expect(notFound.status()).toBe(404);
    const notFoundBody = await notFound.json();
    expect(notFoundBody.error).toBe('NOT_FOUND');

    const invalidId = await request.get('/api/ingestion/records/0');
    expect(invalidId.status()).toBe(400);
    const invalidIdBody = await invalidId.json();
    expect(invalidIdBody.error).toBe('INGESTION_ERROR');
  });

  test('TC14 — Rejeter un intervalle auto-collect invalide et un CSV introuvable', async ({ request }) => {
    const badInterval = await request.put('/api/ingestion/auto-collect', {
      data: { intervalMinutes: 0 }
    });
    expect(badInterval.status()).toBe(400);
    const badIntervalBody = await badInterval.json();
    expect(badIntervalBody.message).toContain('au moins 1 minute');

    const missingCsv = await request.post('/api/ingestion/batch/csv', {
      data: { filePath: 'fichier-inexistant.csv' }
    });
    expect(missingCsv.status()).toBe(400);
    const missingCsvBody = await missingCsv.json();
    expect(missingCsvBody.message).toContain('Fichier CSV introuvable');
  });
});
