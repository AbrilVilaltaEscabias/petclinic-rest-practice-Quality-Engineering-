import { test, expect } from '@playwright/test';

test.describe('PetClinic Smoke E2E', () => {
  test('carrega la pàgina principal', async ({ page }) => {
    await page.goto('/');

    await expect(page).toHaveTitle(/PetClinic/i);
    await expect(page.locator('h1.title')).toHaveText('Welcome to Petclinic');
    await expect(page.getByAltText('pets logo')).toBeVisible();
  });

  test('accedeix a Owners i mostra dades del backend', async ({ page }) => {
    await page.goto('/');

    await page.getByRole('button', { name: /Owners/i }).click();
    await page.getByRole('link', { name: /Search/i }).click();

    await expect(page.getByRole('heading', { name: 'Owners' })).toBeVisible();
    await expect(page.locator('#ownersTable')).toBeVisible();
    await expect(page.locator('#ownersTable')).toContainText('George Franklin');
  });

  test('crea i cerca un propietari (integració frontend-backend)', async ({ page }) => {
    await page.goto('/');

    await page.getByRole('button', { name: /Owners/i }).click();
    await page.getByRole('link', { name: /Search/i }).click();
    await page.getByRole('button', { name: 'Add Owner' }).click();

    await expect(page.getByRole('heading', { name: 'New Owner' })).toBeVisible();

    await page.locator('#firstName').fill('Playwright');
    await page.locator('#lastName').fill('Smoke');
    await page.locator('#address').fill('Carrer de Prova 1');
    await page.locator('#city').fill('Vic');
    await page.locator('#telephone').fill('6001234567');

    await page.getByRole('button', { name: 'Add Owner' }).click();

    await expect(page.locator('#ownersTable')).toBeVisible();
    await page.locator('#lastName').fill('Smoke');
    await page.getByRole('button', { name: 'Find Owner' }).click();

    await expect(page.locator('#ownersTable')).toContainText('Playwright Smoke');
  });
});
