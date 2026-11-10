// Playwright llama a este archivo automáticamente; funciona tanto en Windows como en Linux.
import { spawn } from 'node:child_process';
import { mkdirSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';

const backend = fileURLToPath(new URL('../../Springboot-Backend/', import.meta.url));
const temporaryDirectory = path.join(backend, 'target', 'e2e-runtime');
mkdirSync(temporaryDirectory, { recursive: true });

// Estas propiedades tienen prioridad sobre el entorno habitual: nunca se abre el archivo H2 real
// ni se envían correos, aunque el equipo tenga credenciales SMTP configuradas.
const environment = {
  ...process.env,
  SPRING_APPLICATION_JSON: JSON.stringify({
    'spring.profiles.active': 'default',
    'spring.datasource.url': 'jdbc:h2:mem:atlan_e2e;DB_CLOSE_DELAY=-1',
    'spring.jpa.hibernate.ddl-auto': 'create-drop',
    'spring.h2.console.enabled': false,
    'app.mail.enabled': false,
    'google.client-id': '',
    'server.port': 8080,
    'logging.level.org.hibernate.SQL': 'OFF',
    'logging.level.org.springframework': 'INFO',
  }),
  // La carpeta temporal pertenece al proyecto y evita conflictos con temporales de otros usuarios.
  JAVA_TOOL_OPTIONS: `${process.env.JAVA_TOOL_OPTIONS ?? ''} -Dspring.devtools.restart.enabled=false -Djava.io.tmpdir="${temporaryDirectory}"`,
};

// El wrapper conserva la misma versión de Maven en ambos sistemas; sh evita depender del permiso +x.
const windows = process.platform === 'win32';
const child = spawn(
  windows ? (process.env.ComSpec ?? 'cmd.exe') : 'sh',
  windows ? ['/d', '/s', '/c', 'mvnw.cmd spring-boot:run'] : ['mvnw', 'spring-boot:run'],
  { cwd: backend, env: environment, stdio: 'inherit', windowsHide: true },
);

// Se propaga el resultado para que Playwright detecte un fallo de arranque y cierre sus servidores.
child.on('error', (error) => {
  console.error('No se pudo iniciar el backend de la prueba:', error.message);
  process.exitCode = 1;
});
child.on('exit', (code) => { process.exitCode = code ?? 1; });
