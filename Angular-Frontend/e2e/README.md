# Segunda prueba e2e

Comprueba con Chromium y la aplicación real este recorrido: Liam inicia sesión, encuentra su
reserva anterior `ATL-2026-0014` entre las próximas, y un operador inicia sesión en otra pestaña,
hace check-in, añade lavandería ($30.000 COP) y minibar ($20.000 COP), cobra los $50.000 COP
pendientes y hace check-out. El cliente verifica que su reserva terminó con saldo cero.

La estancia de demostración ya estaba pagada. La prueba calcula el total original a partir de
las noches y cargos, comprueba el incremento de los dos servicios y verifica que se registró
un único pago aprobado por el valor correcto. También comprueba los estados en ambas pestañas.
El reloj de pruebas adelanta la estancia hasta la fecha de salida; no es necesario esperar días.

## Preparación (una sola vez)

Desde la raíz del repositorio:

```powershell
cd Angular-Frontend
npm ci
npx playwright install chromium
```

Los mismos comandos funcionan en Linux. Si faltan dependencias del sistema para el navegador,
se pueden instalar con `npx playwright install --with-deps chromium`.
Se necesitan Node/npm y el Java que requiere el backend; Maven se ejecuta con el wrapper del proyecto.

## Ejecutar

Detén antes el backend y frontend habituales: la prueba necesita los puertos 8080 y 4200 libres.
Desde `Angular-Frontend`:

```powershell
npm run e2e
```

Para observar los pasos en el navegador:

```powershell
npm run e2e:headed
```

Playwright inicia y detiene ambos servidores. Usa una base H2 **en memoria**, con los datos de
demostración del DataLoader, y desactiva los correos. No utiliza el archivo de la base habitual.
Cada ejecución comienza con datos nuevos. No se reutilizan servidores ya abiertos.

## Revisar resultados

```powershell
npm run e2e:report
```

La terminal indica si pasó la prueba. El reporte HTML está en `playwright-report/index.html`:
incluye los cinco pasos, capturas de las etapas principales y un resumen de los importes.
Si falla, conserva además la traza y una captura para identificar el paso que no funcionó.
Los reportes se generan localmente y están excluidos de Git.
