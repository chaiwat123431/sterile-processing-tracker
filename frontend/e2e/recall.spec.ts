import { expect, test, type Page } from '@playwright/test'

const password = process.env.DEMO_PASSWORD ?? ''

// New for every run, so the test also works on a database that is already in use.
const barcode = `E2E-${Date.now()}`

test('a failed indicator recalls the load and shows the set that is in use', async ({ page }) => {
  await test.step('a supervisor registers a set', async () => {
    await page.goto('/')
    await logIn(page, 'demo-supervisor')
    await expect(page.getByRole('heading', { name: 'Overview' })).toBeVisible()
    await openPage(page, 'Sets')
    // The demo data is created just after the backend starts to answer.
    await expect(async () => {
      await page.reload()
      await expect(page.getByRole('link', { name: 'DEMO-08' })).toBeVisible({ timeout: 1_000 })
    }).toPass()
    await page.getByLabel('Barcode', { exact: true }).fill(barcode)
    await page.getByLabel('Name').fill('Test set')
    await page.getByRole('button', { name: 'Register set' }).click()
    await expect(page.getByText(`${barcode} was registered.`)).toBeVisible()
    await page.getByRole('button', { name: 'Log out' }).click()
  })

  await test.step('a technician washes the set', async () => {
    await logIn(page, 'demo-technician')
    await openPage(page, 'Washing')
    await page.getByLabel('Machine').selectOption('WD-DEMO-01')
    await createAndStartLoad(page)
    // The demo washer sends its record after a few seconds.
    await expect(setRow(page)).toContainText('Inspection', { timeout: 20_000 })
  })

  await test.step('the set passes inspection', async () => {
    await openPage(page, 'Inspection')
    await scan(page, 'Set to inspect')
    await saveResult(page, 'Passed')
    await expect(page.getByText('Passed. The set can go into a sterilizer load.')).toBeVisible()
  })

  await test.step('the set is sterilized', async () => {
    await openPage(page, 'Sterilizing')
    await page.getByLabel('Machine').selectOption('ST-DEMO-01')
    await createAndStartLoad(page)
    await saveResult(page, 'Passed')
    await expect(setRow(page)).toContainText('Storage')
    await expect(page.getByText('Only a supervisor can record the indicator result.')).toBeVisible()
  })
  const loadPage = page.url()

  await test.step('the set is issued before the indicator result is known', async () => {
    await openPage(page, 'Issue')
    await scan(page, 'Set to issue')
    await page.getByLabel('Case reference').fill('CASE-0042')
    await page.getByRole('button', { name: 'Issue set' }).click()
    await expect(page.getByText(`${barcode} was issued to CASE-0042.`)).toBeVisible()
    await page.getByRole('button', { name: 'Log out' }).click()
  })

  await test.step('a supervisor records a failed indicator', async () => {
    await logIn(page, 'demo-supervisor')
    await page.goto(loadPage)
    await saveResult(page, 'Failed')
  })

  await test.step('the recall report shows the set and where it is now', async () => {
    await expect(page.getByRole('heading', { name: /^Recall of sterilizer load/ })).toBeVisible()
    await expect(page.getByText('Biological indicator failed')).toBeVisible()
    await expect(setRow(page)).toContainText('In use now')
    await expect(setRow(page)).toContainText('CASE-0042')

    await setRow(page).getByRole('link').click()
    await page.getByRole('button', { name: 'Return after use to decontamination' }).click()
    await expect(page.getByText('Scan this set into a washer load.')).toBeVisible()
    await page.goBack()
    await expect(setRow(page)).toContainText('Used and returned')
    await expect(setRow(page)).toContainText('Decontamination')
  })
})

async function logIn(page: Page, username: string) {
  await page.getByLabel('Username').fill(username)
  await page.getByLabel('Password').fill(password)
  await page.getByRole('button', { name: 'Log in' }).click()
  await expect(page.getByRole('button', { name: 'Log out' })).toBeVisible()
}

async function openPage(page: Page, name: string) {
  await page.getByRole('navigation').getByRole('link', { name }).click()
}

/** Like a USB scanner: types the barcode and presses Enter. */
async function scan(page: Page, label: string) {
  await page.getByLabel(label).pressSequentially(barcode)
  await page.keyboard.press('Enter')
}

async function createAndStartLoad(page: Page) {
  await page.getByRole('button', { name: 'Create load' }).click()
  await scan(page, 'Set barcode')
  await expect(setRow(page)).toBeVisible()
  await page.getByRole('button', { name: 'Start load' }).click()
}

async function saveResult(page: Page, result: 'Passed' | 'Failed') {
  await page.getByRole('radio', { name: result }).check()
  await page.getByRole('button', { name: 'Save result' }).click()
}

function setRow(page: Page) {
  return page.getByRole('row').filter({ hasText: barcode })
}
