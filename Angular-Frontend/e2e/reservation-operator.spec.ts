/*
 * Segunda prueba e2e. Ejecutar desde Angular-Frontend: npm run e2e.
 * Para ver el navegador: npm run e2e:headed. Para revisar resultados: npm run e2e:report.
 * Los servidores y la base H2 en memoria se crean y cierran automáticamente.
 */
import { expect, test, type APIRequestContext, type Locator, type Page } from '@playwright/test';
import type { ReservationDetails } from '../src/app/models/booking';

// Son credenciales públicas de demostración del DataLoader, nunca cuentas reales de los clientes.
const API = 'http://localhost:8080';
const CODE = 'ATL-2026-0014';
const CLIENT_ID = 2;
const LAUNDRY = 30_000;
const MINIBAR = 20_000;
const SERVICES_BALANCE = LAUNDRY + MINIBAR;

// La lectura de la API comprueba la persistencia real; las acciones del cliente y operador usan la UI.
async function readDetails(request: APIRequestContext, id: number): Promise<ReservationDetails> {
  const response = await request.get(`${API}/reservations/${id}/details`);
  expect(response.ok(), 'La API debe devolver el detalle de la reserva').toBeTruthy();
  return response.json();
}

// Se comparan importes numéricos para que espacios o símbolos de moneda no oculten errores de cobro.
async function expectMoney(locator: Locator, amount: number): Promise<void> {
  await expect(locator).toBeVisible();
  await expect.poll(async () => Number((await locator.innerText()).replace(/[^\d.-]/g, ''))).toBe(amount);
}

// La barra de navegación evita construir una URL de operador sin pasar por los enlaces de la página.
async function openFrontDesk(operator: Page): Promise<void> {
  await operator.getByRole('navigation', { name: 'Administrative navigation' })
    .getByRole('link', { name: 'Front desk', exact: true }).click();
  await expect(operator.locator('#arrivals')).toBeVisible();
}

test('Cliente y operador: check-in, dos servicios, pago exacto y check-out', async ({ context, page: client, request }, testInfo) => {
  // Se fija solo el idioma de la interfaz; no se inyectan sesiones ni se simulan respuestas HTTP.
  await context.addInitScript(() => localStorage.setItem('atlan-language', 'en'));

  // El endpoint puede responder antes de que termine el DataLoader; esperamos la reserva sembrada.
  let initial!: ReservationDetails;
  await expect.poll(async () => {
    const response = await request.get(`${API}/reservations/history?clientId=${CLIENT_ID}`);
    if (!response.ok()) return false;
    const history: ReservationDetails[] = await response.json();
    const found = history.find((item) => item.reservation.reservationCode === CODE);
    if (found) initial = found;
    return !!found;
  }, { message: 'El DataLoader debe preparar la reserva anterior de Liam', timeout: 30_000 }).toBe(true);

  // La estancia ya está pagada: por ello, al agregar servicios solo deben quedar pendientes $50.000 COP.
  const id = initial.reservation.reservationId;
  const originalTotal = initial.nightlyPrice * initial.nights
    + initial.charges.reduce((sum, charge) => sum + charge.unitPrice * charge.quantity, 0);
  const expectedTotal = originalTotal + SERVICES_BALANCE;
  expect(initial.reservation.status).toBe('CONFIRMED');
  expect(initial.createdAt.slice(0, 10) < initial.reservation.checkInDate).toBe(true);
  expect(initial.discountApplied).toBe(false);
  expect(initial.total).toBe(originalTotal);
  expect(initial.paidTotal).toBe(originalTotal);
  expect(initial.balance).toBe(0);

  await test.step('1. El cliente inicia sesión y encuentra su reserva anterior entre las próximas', async () => {
    await client.goto('/login?portal=client');
    await client.locator('#client-login-email').fill('liam.anderson@example.com');
    await client.locator('#client-login-password').fill('Liam2026!');
    await client.getByRole('button', { name: 'Sign In', exact: true }).click();
    await expect(client.getByRole('heading', { name: 'Liam Anderson', exact: true, level: 1 })).toBeVisible();
    await client.getByRole('button', { name: 'Upcoming', exact: true }).click();
    const card = client.getByRole('article').filter({ hasText: CODE });
    await expect(card.locator('.booking-status')).toHaveText('Confirmed');
    await expect(card.locator('.booking-created time')).toHaveAttribute('datetime', initial.createdAt);
    await testInfo.attach('01-reserva-proxima', { body: await client.screenshot(), contentType: 'image/png' });
  });
  const profileUrl = client.url();

  // Dos páginas del mismo navegador representan las dos pestañas solicitadas, con sus propios portales.
  const operator = await context.newPage();
  await test.step('2. En otra pestaña el operador inicia sesión y realiza el check-in', async () => {
    await operator.goto('/login?portal=staff');
    await operator.locator('#staff-login-email').fill('operator1@atlansuites.com');
    await operator.locator('#staff-login-password').fill('Operator2026!');
    await operator.getByRole('button', { name: 'Enter Hotel Management', exact: true }).click();
    await expect(operator).toHaveURL(/\/operator\/1$/);
    const arrival = operator.locator('#arrivals').getByRole('row').filter({ hasText: CODE });
    await arrival.getByRole('button', { name: `Check in ${CODE}`, exact: true }).click();
    await expect(operator.locator('#in-house').getByRole('row').filter({ hasText: CODE })).toBeVisible();
    await expect(arrival).toHaveCount(0);
    expect((await readDetails(request, id)).reservation.status).toBe('CHECKED_IN');

    // La pestaña del cliente también debe reflejar el nuevo estado al actualizar sus reservas.
    await client.goto(profileUrl);
    await client.getByRole('button', { name: 'In progress', exact: true }).click();
    await expect(client.getByRole('article').filter({ hasText: CODE }).locator('.booking-status')).toHaveText('Checked in');
  });

  await test.step('3. El operador agrega lavandería y minibar; se verifica el total y el saldo en ambas pestañas', async () => {
    await operator.locator('#in-house').getByRole('link', { name: CODE, exact: true }).click();
    await operator.getByRole('link', { name: 'Edit reservation', exact: true }).click();
    await operator.getByRole('checkbox', { name: /Laundry Service/ }).check();
    await operator.getByRole('checkbox', { name: /In-room Minibar/ }).check();
    await expectMoney(operator.locator('.preview-panel dd').first(), expectedTotal);
    await operator.getByRole('button', { name: 'Save reservation', exact: true }).click();
    await expect(operator.getByRole('status')).toContainText('Reservation updated successfully.');
    await expectMoney(operator.locator('app-reservation-finance .total dd'), expectedTotal);
    await expectMoney(operator.locator('app-reservation-finance .balance dd'), SERVICES_BALANCE);

    const updated = await readDetails(request, id);
    expect(updated.reservation.status).toBe('CHECKED_IN');
    expect(updated.charges).toHaveLength(initial.charges.length + 2);
    expect(updated.charges).toEqual(expect.arrayContaining([
      expect.objectContaining({ concept: 'Laundry Service', unitPrice: LAUNDRY, quantity: 1, subtotal: LAUNDRY }),
      expect.objectContaining({ concept: 'In-room Minibar', unitPrice: MINIBAR, quantity: 1, subtotal: MINIBAR }),
    ]));
    expect(updated.total).toBe(expectedTotal);
    expect(updated.paidTotal).toBe(originalTotal);
    expect(updated.balance).toBe(SERVICES_BALANCE);

    await client.reload();
    await client.getByRole('button', { name: 'In progress', exact: true }).click();
    await client.getByRole('article').filter({ hasText: CODE }).getByRole('button', { name: 'Details', exact: true }).click();
    await expectMoney(client.locator('app-reservation-finance .balance dd'), SERVICES_BALANCE);
    await expectMoney(client.locator('app-reservation-finance .total dd'), expectedTotal);
    await testInfo.attach('02-servicios-pendientes', { body: await operator.screenshot(), contentType: 'image/png' });
  });

  await test.step('4. Termina la estancia; el operador cobra exactamente los $50.000 COP pendientes', async () => {
    // Única preparación temporal por API: adelantar el reloj del backend aislado hasta la salida.
    // No cambia estados de reservas ni registra pagos; esas acciones se hacen en los botones reales.
    const advance = await request.post(`${API}/time/advance?adminId=1`, {
      data: { destination: `${initial.reservation.checkOutDate}T12:00:00` },
    });
    expect(advance.ok()).toBeTruthy();
    await expect.poll(async () => {
      const clock = await (await request.get(`${API}/time`)).json();
      expect(clock.error).toBeFalsy();
      return !clock.advancing && clock.currentDateTime.startsWith(initial.reservation.checkOutDate);
    }).toBe(true);

    await openFrontDesk(operator);
    const departure = operator.locator('#departures').getByRole('row').filter({ hasText: CODE });
    await expect(departure).toBeVisible();
    // Con deuda la interfaz exige cobrar y todavía no ofrece finalizar la reserva.
    await expect(departure.getByRole('button', { name: `Check out ${CODE}`, exact: true })).toHaveCount(0);
    await departure.getByRole('link', { name: `Collect balance for ${CODE}`, exact: true }).click();
    await operator.getByRole('button', { name: 'Receive cash payment', exact: true }).click();
    await expect(operator.getByLabel('Amount received', { exact: true })).toHaveValue(String(SERVICES_BALANCE));
    await expect(operator.getByLabel('Amount received', { exact: true })).toHaveAttribute('max', String(SERVICES_BALANCE));
    await operator.getByRole('button', { name: 'Record cash payment', exact: true }).click();
    await expect(operator.getByRole('status')).toContainText('Payment approved. Your balance has been updated.');
    await expectMoney(operator.locator('app-reservation-finance .balance dd'), 0);
    await expectMoney(operator.locator('app-reservation-finance .total dd'), expectedTotal);

    // Se comprueba que el cobro quedó aprobado, una sola vez, por el valor y operador correctos.
    const paid = await readDetails(request, id);
    expect(paid.payments).toHaveLength(initial.payments.length + 1);
    const addedPayments = paid.payments.filter((payment) => !initial.payments.some((old) => old.paymentId === payment.paymentId));
    expect(addedPayments).toEqual([expect.objectContaining({
      amount: SERVICES_BALANCE, paymentMethod: 'CASH', status: 'APPROVED', operatorName: 'Operator 01',
    })]);
    expect(paid.paidTotal).toBe(expectedTotal);
    expect(paid.balance).toBe(0);
    expect(paid.folioStatus).toBe('PAID');
  });

  await test.step('5. El operador finaliza la reserva y el cliente ve el check-out con saldo cero', async () => {
    await openFrontDesk(operator);
    const departure = operator.locator('#departures').getByRole('row').filter({ hasText: CODE });
    await departure.getByRole('button', { name: `Check out ${CODE}`, exact: true }).click();
    await expect(departure).toHaveCount(0);
    await expect(operator.locator('#in-house').getByRole('row').filter({ hasText: CODE })).toHaveCount(0);

    await client.goto(profileUrl);
    await client.getByRole('button', { name: 'Awaiting review', exact: true }).click();
    const finished = client.getByRole('article').filter({ hasText: CODE });
    await expect(finished.locator('.booking-status')).toHaveText('Checked out');
    await finished.getByRole('button', { name: 'Details', exact: true }).click();
    await expect(client.locator('#reservation-title')).toHaveText('Checked out');
    await expectMoney(client.locator('app-reservation-finance .balance dd'), 0);
    const final = await readDetails(request, id);
    expect(final.reservation.status).toBe('CHECKED_OUT');
    expect(final.total).toBe(expectedTotal);
    expect(final.balance).toBe(0);
    expect(final.payments).toHaveLength(initial.payments.length + 1);
    await testInfo.attach('03-reserva-finalizada', { body: await client.screenshot(), contentType: 'image/png' });
    // Este resumen deja los valores exactos disponibles en el reporte sin consultar la base manualmente.
    await testInfo.attach('importes-verificados', {
      body: JSON.stringify({ reserva: CODE, estanciaPagada: originalTotal, lavanderia: LAUNDRY,
        minibar: MINIBAR, cobroFinal: SERVICES_BALANCE, total: expectedTotal, saldoFinal: final.balance }, null, 2),
      contentType: 'application/json',
    });
  });
});
